package com.wa.beastclient.domain.translate

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.wa.beastclient.domain.accounts.AccountManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** What the chat draws for one message's translation. */
sealed interface TranslationState {
    /** The phone is working on it. */
    data object Working : TranslationState

    /** [text] is the message in [language] (an ML Kit code). */
    data class Ready(val text: String, val language: String) : TranslationState

    /** The message is already in the language translations go to, so there is nothing to do. */
    data class AlreadyInLanguage(val language: String) : TranslationState

    /** Nothing came back, and [reason] says what to tell the user. */
    data class Failed(val reason: TranslationFailure) : TranslationState
}

/** Why a translation did not happen, in terms a short line of UI can name. */
enum class TranslationFailure {
    /** The first use of this language pair and the phone has no connection to fetch the model. */
    NO_NETWORK,

    /** The model download failed for some other reason. */
    MODEL_DOWNLOAD_FAILED,

    /** The message is in a language the on-device engine cannot translate. */
    UNSUPPORTED_LANGUAGE,

    /** The detector could not tell what language the message is in. */
    UNKNOWN_LANGUAGE,

    /** Nothing to translate, such as a message with only an attachment. */
    NOTHING_TO_TRANSLATE,

    /** The engine refused the text. */
    UNKNOWN
}

/** What translating this text should do, decided before any model is touched. */
internal sealed interface TranslationPlan {
    data class Translate(val source: String, val target: String) : TranslationPlan
    data class AlreadyThere(val language: String) : TranslationPlan
    data class Unsupported(val detectedTag: String) : TranslationPlan
    data object Undetectable : TranslationPlan
    data object Empty : TranslationPlan
}

/**
 * Decides what to do with one message.
 *
 * The source language comes from the message itself, never from the phone's language: a phone set
 * to Arabic still has to read an English message as English. When the detector cannot tell, the
 * phone's language is the fallback, and English after that so a source and target never collide.
 */
internal fun planTranslation(
    text: String,
    target: String,
    detectedTag: String?,
    deviceLanguage: String
): TranslationPlan {
    if (text.isBlank()) return TranslationPlan.Empty
    val detected = detectedTag?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() && it != "und" }
    if (detected != null) {
        if (detected == target) return TranslationPlan.AlreadyThere(target)
        val mapped = TranslateLanguage.fromLanguageTag(detected)
            ?: return TranslationPlan.Unsupported(detected)
        return TranslationPlan.Translate(source = mapped, target = target)
    }
    // Detection failed and the phone already speaks the target language: translating the text as
    // English would be a guess dressed up as an answer, so say the language could not be told.
    if (deviceLanguage == target) return TranslationPlan.Undetectable
    return TranslationPlan.Translate(source = deviceLanguage, target = target)
}

/**
 * On-device message translation.
 *
 * Everything happens on the phone through ML Kit: no message text leaves the device, and there is
 * no API key or account behind it. The message's own language is detected per message with ML Kit's
 * on-device identifier. The first use of a language pair downloads that language model, which needs
 * a connection; after that the model is local and works offline.
 *
 * Every outcome is published per message id, including the ones that fail, because a translation
 * that silently does nothing is indistinguishable from a broken button.
 */
object MessageTranslationManager {
    private const val PREFS = "wupp_translate_prefs"
    private const val KEY_TARGET_LANGUAGE = "translate_target_language"
    private const val PREFS_AUTO_CHATS = "wupp_translate_auto_chats"
    private const val KEY_AUTO_CHATS = "auto_chats"
    /** Writes to disk are coalesced: a whole conversation translates in one burst, not 40 writes. */
    private const val CACHE_FLUSH_DELAY_MS = 2_000L
    /** The identifier only needs a sentence to work, and long bodies waste its time. */
    private const val DETECT_SAMPLE_CHARS = 400

    private lateinit var appContext: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var cache: TranslationCacheStore
    private val translators = mutableMapOf<String, Translator>()
    private val identifier by lazy { LanguageIdentification.getClient() }
    private val flushHandler = Handler(Looper.getMainLooper())
    @Volatile private var flushScheduled = false

    /** Chats whose incoming messages are translated without asking, from the contact info switch. */
    private var autoChats: SharedPreferences? = null

    private val _states = MutableStateFlow<Map<String, TranslationState>>(emptyMap())

    /** Message id to what the chat should draw under it. */
    val states: StateFlow<Map<String, TranslationState>> = _states.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        synchronized(this) {
            if (::prefs.isInitialized) return
            appContext = context.applicationContext
            prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            cache = TranslationCacheStore(prefs, scheduleFlush = { flush ->
                if (!flushScheduled) {
                    flushScheduled = true
                    flushHandler.postDelayed({
                        flushScheduled = false
                        flush()
                    }, CACHE_FLUSH_DELAY_MS)
                }
            })
            cache.load()
            autoChats = AccountManager.getScopedPreferences(appContext, PREFS_AUTO_CHATS)
        }
    }

    /** Whether this chat translates what arrives in it on its own. */
    fun isChatAutoTranslate(chatJid: String): Boolean {
        val clean = chatJid.trim()
        if (clean.isEmpty()) return false
        val prefs = autoChats ?: return false
        return prefs.getStringSet(KEY_AUTO_CHATS, emptySet()).orEmpty().contains(clean)
    }

    fun setChatAutoTranslate(chatJid: String, enabled: Boolean) {
        val clean = chatJid.trim()
        if (clean.isEmpty()) return
        val prefs = autoChats ?: return
        val current = prefs.getStringSet(KEY_AUTO_CHATS, emptySet()).orEmpty().toMutableSet()
        val changed = if (enabled) current.add(clean) else current.remove(clean)
        if (changed) prefs.edit().putStringSet(KEY_AUTO_CHATS, current).apply()
    }

    /** The language translations are shown in; the phone's own language until the user picks one. */
    fun targetLanguage(): String {
        val saved = if (::prefs.isInitialized) prefs.getString(KEY_TARGET_LANGUAGE, null) else null
        return saved?.takeIf { it.isNotBlank() } ?: deviceLanguage()
    }

    fun hasChosenTargetLanguage(): Boolean =
        ::prefs.isInitialized && !prefs.getString(KEY_TARGET_LANGUAGE, null).isNullOrBlank()

    fun setTargetLanguage(languageCode: String) {
        if (!::prefs.isInitialized) return
        prefs.edit().putString(KEY_TARGET_LANGUAGE, languageCode).apply()
    }

    /** Drops the line under one message. The cache keeps the result, so asking again is free. */
    fun clear(messageId: String) {
        _states.value = _states.value - messageId
    }

    fun hideAllTranslations() {
        _states.value = emptyMap()
    }

    /** What is currently drawn for [messageId], if anything. */
    fun stateOf(messageId: String): TranslationState? = _states.value[messageId]

    /**
     * Translates one message and publishes the outcome under [messageId]. The returned state is the
     * same one the chat will draw, so a caller can report it without re-reading the flow.
     */
    suspend fun translateMessage(messageId: String, text: String): TranslationState {
        val target = targetLanguage()
        val plan = planTranslation(text, target, detectLanguage(text), deviceLanguage())
        val state = when (plan) {
            TranslationPlan.Empty -> TranslationState.Failed(TranslationFailure.NOTHING_TO_TRANSLATE)
            is TranslationPlan.AlreadyThere -> TranslationState.AlreadyInLanguage(plan.language)
            is TranslationPlan.Unsupported -> TranslationState.Failed(TranslationFailure.UNSUPPORTED_LANGUAGE)
            TranslationPlan.Undetectable -> TranslationState.Failed(TranslationFailure.UNKNOWN_LANGUAGE)
            is TranslationPlan.Translate -> translatePlanned(messageId, text.trim(), plan)
        }
        publish(messageId, state)
        return state
    }

    /** Translates a whole conversation in order, skipping messages that are already showing. */
    suspend fun translateConversation(messages: List<Pair<String, String>>) {
        if (messages.isEmpty()) return
        val target = targetLanguage()
        _busy.value = true
        try {
            for ((id, body) in messages) {
                if (_states.value[id] is TranslationState.Ready) continue
                val source = body.trim()
                if (source.isEmpty()) continue
                val plan = planTranslation(source, target, detectLanguage(source), deviceLanguage())
                val state = when (plan) {
                    TranslationPlan.Empty -> continue
                    is TranslationPlan.AlreadyThere -> TranslationState.AlreadyInLanguage(plan.language)
                    is TranslationPlan.Unsupported -> TranslationState.Failed(TranslationFailure.UNSUPPORTED_LANGUAGE)
                    TranslationPlan.Undetectable -> TranslationState.Failed(TranslationFailure.UNKNOWN_LANGUAGE)
                    is TranslationPlan.Translate -> translatePlanned(id, source, plan)
                }
                publish(id, state)
            }
        } finally {
            _busy.value = false
        }
    }

    private suspend fun translatePlanned(
        messageId: String,
        text: String,
        plan: TranslationPlan.Translate
    ): TranslationState {
        cache.get(text, plan.target)?.let { return TranslationState.Ready(it, plan.target) }
        publish(messageId, TranslationState.Working)
        _busy.value = true
        val translator = translatorFor(plan.source, plan.target)
        val model = runCatching { translator.ensureModelReady() }
        val state = model.fold(
            onSuccess = {
                runCatching { translator.runTranslation(text) }.fold(
                    onSuccess = { translated ->
                        cache.put(text, plan.target, translated)
                        TranslationState.Ready(translated, plan.target)
                    },
                    onFailure = { TranslationState.Failed(TranslationFailure.UNKNOWN) }
                )
            },
            onFailure = {
                TranslationState.Failed(
                    if (hasNetwork()) TranslationFailure.MODEL_DOWNLOAD_FAILED else TranslationFailure.NO_NETWORK
                )
            }
        )
        _busy.value = false
        return state
    }

    private fun publish(messageId: String, state: TranslationState) {
        _states.value = _states.value + (messageId to state)
    }

    /** The message's own language, or null when the detector is not sure. */
    private suspend fun detectLanguage(text: String): String? {
        val sample = text.trim().take(DETECT_SAMPLE_CHARS)
        if (sample.isEmpty()) return null
        return suspendCancellableCoroutine<String?> { cont ->
            identifier.identifyLanguage(sample)
                .addOnSuccessListener { tag ->
                    if (cont.isActive) cont.resume(tag?.takeIf { it.isNotBlank() && it != "und" })
                }
                .addOnFailureListener { if (cont.isActive) cont.resume(null) }
        }
    }

    private fun translatorFor(source: String, target: String): Translator = synchronized(translators) {
        translators.getOrPut("$source>$target") {
            Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(source)
                    .setTargetLanguage(target)
                    .build()
            )
        }
    }

    /** Fetches the model the first time this pair is used; later calls return at once. */
    private suspend fun Translator.ensureModelReady() {
        suspendCancellableCoroutine<Unit> { cont ->
            downloadModelIfNeeded(DownloadConditions.Builder().build())
                .addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
                .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
        }
    }

    private suspend fun Translator.runTranslation(text: String): String =
        suspendCancellableCoroutine<String> { cont ->
            translate(text)
                .addOnSuccessListener { if (cont.isActive) cont.resume(it) }
                .addOnFailureListener { if (cont.isActive) cont.resumeWithException(it) }
        }

    private fun hasNetwork(): Boolean = runCatching {
        val manager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    private fun deviceLanguage(): String {
        val tag = Locale.getDefault().language
        return TranslateLanguage.fromLanguageTag(tag) ?: TranslateLanguage.ENGLISH
    }
}
