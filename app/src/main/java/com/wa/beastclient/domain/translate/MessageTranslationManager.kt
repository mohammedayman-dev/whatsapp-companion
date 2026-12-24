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
import com.wa.beastclient.core.logging.AppLogManager
import com.wa.beastclient.domain.accounts.AccountManager
import kotlinx.coroutines.CancellationException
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
    /** How long a message that just failed is left alone by the automatic path. */
    private const val FAILURE_COOLDOWN_MS = 10 * 60 * 1000L
    private const val MAX_TRACKED_FAILURES = 256

    private lateinit var appContext: Context
    private lateinit var prefs: SharedPreferences
    private lateinit var cache: TranslationCacheStore
    /** Four pairs is more than a conversation needs; the rest are closed rather than kept. */
    private const val MAX_CACHED_TRANSLATORS = 4
    private val translators = TranslatorCache<Translator>(MAX_CACHED_TRANSLATORS)
    private val identifier by lazy { LanguageIdentification.getClient() }
    private val flushHandler = Handler(Looper.getMainLooper())
    @Volatile private var flushScheduled = false

    /** Chats whose incoming messages are translated without asking, from the contact info switch. */
    private var autoChats: SharedPreferences? = null

    private val _states = MutableStateFlow<Map<String, TranslationState>>(emptyMap())

    /** Message id to when it last failed, so the automatic path does not retry in a tight loop. */
    private val recentFailures = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /**
     * Test seam: stands in for ML Kit's detector. The failure this guards against — the client
     * failing to come up inside the detector — cannot be produced on a JVM, and it is the one that
     * took the app down on a real phone, so the path has to be exercisable without it.
     */
    internal var detectorForTest: (suspend (String) -> String?)? = null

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
        // Written before anything can fail, so a log with no line for a tap means the tap never
        // reached this class — which is a different problem from a translation that failed.
        logTranslate("$messageId: asked to translate")
        val state = try {
            val target = targetLanguage()
            val plan = planTranslation(text, target, detectLanguage(text), deviceLanguage())
            when (plan) {
                TranslationPlan.Empty -> TranslationState.Failed(TranslationFailure.NOTHING_TO_TRANSLATE)
                is TranslationPlan.AlreadyThere -> TranslationState.AlreadyInLanguage(plan.language)
                is TranslationPlan.Unsupported -> TranslationState.Failed(TranslationFailure.UNSUPPORTED_LANGUAGE)
                TranslationPlan.Undetectable -> TranslationState.Failed(TranslationFailure.UNKNOWN_LANGUAGE)
                is TranslationPlan.Translate -> translatePlanned(messageId, text.trim(), plan)
            }
        } catch (cancelled: CancellationException) {
            // Leaving the screen mid-translation cancels this coroutine. Drop the "Translating…"
            // line instead of leaving a spinner under the message for good.
            clear(messageId)
            throw cancelled
        } catch (failure: Throwable) {
            // Nothing this library throws may reach the UI as a crash: a translation that cannot
            // happen is a sentence with a retry, never a dead app.
            logMlKitFailure("translating one message failed", failure)
            recordFailure(messageId)
            TranslationState.Failed(TranslationFailure.UNKNOWN)
        }
        runCatching { publish(messageId, state) }
        return state
    }

    /**
     * The call the chat makes when someone taps Translate. It exists so the UI never has to trust
     * that the manager cannot throw: if anything does escape, the message gets the failure line
     * instead of the coroutine dying with nothing on screen.
     */
    suspend fun translateMessageOrReport(messageId: String, text: String) {
        runCatching { translateMessage(messageId, text) }.onFailure { failure ->
            logMlKitFailure("translating a message threw past its own handling", failure)
            runCatching { publish(messageId, TranslationState.Failed(TranslationFailure.UNKNOWN)) }
        }
    }

    /**
     * Translates a whole conversation in order, skipping messages that are already showing.
     *
     * Returns how many messages came out translated, so the caller can say what happened instead
     * of how many it tried. [automatic] is the pass that runs on its own when a chat is set to
     * translate what arrives: it leaves a message that just failed alone for
     * [FAILURE_COOLDOWN_MS], because otherwise every new message retries the same failures.
     */
    suspend fun translateConversation(
        messages: List<Pair<String, String>>,
        automatic: Boolean = false
    ): Int {
        if (messages.isEmpty()) return 0
        // Nothing in here may reach the caller as an exception: a whole-chat translate runs from a
        // coroutine the UI does not wrap, so a throw would be a crash, not a sentence.
        return try {
            translateConversationInner(messages, automatic)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            logMlKitFailure("translating a conversation failed", failure)
            0
        }
    }

    private suspend fun translateConversationInner(
        messages: List<Pair<String, String>>,
        automatic: Boolean
    ): Int {
        val target = targetLanguage()
        var translated = 0
        _busy.value = true
        try {
            for ((id, body) in messages) {
                if (_states.value[id] is TranslationState.Ready) continue
                if (automatic && isRecentFailure(id)) continue
                val source = body.trim()
                if (source.isEmpty()) continue
                val state = try {
                    val plan = planTranslation(source, target, detectLanguage(source), deviceLanguage())
                    when (plan) {
                        TranslationPlan.Empty -> continue
                        is TranslationPlan.AlreadyThere -> TranslationState.AlreadyInLanguage(plan.language)
                        is TranslationPlan.Unsupported -> TranslationState.Failed(TranslationFailure.UNSUPPORTED_LANGUAGE)
                        TranslationPlan.Undetectable -> TranslationState.Failed(TranslationFailure.UNKNOWN_LANGUAGE)
                        is TranslationPlan.Translate -> translatePlanned(id, source, plan)
                    }
                } catch (cancelled: CancellationException) {
                    clear(id)
                    throw cancelled
                } catch (failure: Throwable) {
                    logMlKitFailure("translating a conversation failed", failure)
                    TranslationState.Failed(TranslationFailure.UNKNOWN)
                }
                publish(id, state)
                when (state) {
                    is TranslationState.Ready -> translated++
                    is TranslationState.Failed -> recordFailure(id)
                    else -> Unit
                }
            }
        } finally {
            _busy.value = false
        }
        return translated
    }

    private suspend fun translatePlanned(
        messageId: String,
        text: String,
        plan: TranslationPlan.Translate
    ): TranslationState {
        cache.get(text, plan.target)?.let {
            logTranslate("$messageId: served from the cache for ${plan.target}")
            return TranslationState.Ready(it, plan.target)
        }
        publish(messageId, TranslationState.Working)
        _busy.value = true
        try {
            logTranslate("$messageId: ${plan.source}->${plan.target}, ${text.length} chars")
            val translator = translatorFor(plan.source, plan.target)
                ?: return TranslationState.Failed(TranslationFailure.UNKNOWN)
            val modelStarted = System.currentTimeMillis()
            val model = runCatching { translator.ensureModelReady() }
            // A model that was already on the phone comes back in milliseconds; a first-use
            // download takes seconds. The number is what tells the two apart in a report.
            val modelMs = System.currentTimeMillis() - modelStarted
            model.exceptionOrNull()?.let { logMlKitFailure("the model could not be downloaded after ${modelMs}ms", it) }
            model.getOrNull()?.let { logTranslate("$messageId: model ready in ${modelMs}ms") }
            return model.fold(
                onSuccess = {
                    runCatching { translator.runTranslation(text) }.fold(
                        onSuccess = { translated ->
                            cache.put(text, plan.target, translated)
                            TranslationState.Ready(translated, plan.target)
                        },
                        onFailure = {
                            logMlKitFailure("the engine refused the text", it)
                            TranslationState.Failed(TranslationFailure.UNKNOWN)
                        }
                    )
                },
                onFailure = {
                    TranslationState.Failed(
                        if (hasNetwork()) TranslationFailure.MODEL_DOWNLOAD_FAILED else TranslationFailure.NO_NETWORK
                    )
                }
            )
        } finally {
            _busy.value = false
        }
    }

    private fun publish(messageId: String, state: TranslationState) {
        _states.value = _states.value + (messageId to state)
        // Every outcome, including the six failures, leaves one line naming it. A report that says
        // "translation did not work" is only useful if it also says which of the six it was.
        val outcome = when (state) {
            TranslationState.Working -> "working"
            is TranslationState.Ready -> "ready in ${state.language}"
            is TranslationState.AlreadyInLanguage -> "already in ${state.language}"
            is TranslationState.Failed -> "failed: ${state.reason.name}"
        }
        logTranslate("$messageId: $outcome")
    }

    /**
     * The message's own language, or null when the detector is not sure.
     *
     * ML Kit's client is built on first use and can fail to come up at all — that construction is
     * outside any listener, so it is caught here. A detector that cannot be built means "language
     * unknown", which is a sentence on screen, not a crash on the main thread.
     */
    private suspend fun detectLanguage(text: String): String? {
        detectorForTest?.let { return it(text) }
        val sample = text.trim().take(DETECT_SAMPLE_CHARS)
        if (sample.isEmpty()) return null
        val detector = runCatching { identifier }.getOrElse { failure ->
            logMlKitFailure("the language detector is unavailable", failure)
            return null
        }
        return suspendCancellableCoroutine<String?> { cont ->
            runCatching {
                detector.identifyLanguage(sample)
                    .addOnSuccessListener { tag ->
                        logTranslate("detected language: ${tag ?: "none"}")
                        if (cont.isActive) cont.resume(tag?.takeIf { it.isNotBlank() && it != "und" })
                    }
                    .addOnFailureListener { failure ->
                        logMlKitFailure("identifying the language failed", failure)
                        if (cont.isActive) cont.resume(null)
                    }
            }.onFailure { failure ->
                logMlKitFailure("the language detector could not start", failure)
                if (cont.isActive) cont.resume(null)
            }
        }
    }

    /** The engine for one language pair, or null when ML Kit cannot hand one over. */
    private fun translatorFor(source: String, target: String): Translator? = runCatching {
        val key = "$source>$target"
        translators.get(key) ?: Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(source)
                .setTargetLanguage(target)
                .build()
        ).also { engine ->
            translators.put(key, engine).forEach { pushed ->
                runCatching { pushed.close() }
                logTranslate("closed the $key cache neighbour to free native memory")
            }
        }
    }.onFailure {
        logMlKitFailure("the engine for $source>$target is unavailable", it)
    }.getOrNull()

    /**
     * Gives every engine back. Downloaded models are the heaviest thing this app keeps in native
     * memory, and they are cheap to hand out again when a translation is actually asked for.
     */
    fun releaseEngines(reason: String) {
        val released = translators.clear()
        if (released.isEmpty()) return
        released.forEach { engine -> runCatching { engine.close() } }
        logTranslate("released ${released.size} translation engine(s): $reason")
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

    /** One line per step of a translation, so an exported log shows the path it took. */
    private fun logTranslate(message: String) {
        runCatching { AppLogManager.log("INFO", "Translate", message) }
    }

    /** ML Kit is the one dependency that fails for reasons outside the app; keep them in the log. */
    private fun logMlKitFailure(what: String, failure: Throwable) {
        runCatching {
            AppLogManager.log("ERROR", "Translate", "$what: ${failure.javaClass.name}: ${failure.message}", failure)
        }
    }

    private fun recordFailure(messageId: String) {
        recentFailures[messageId] = System.currentTimeMillis()
        if (recentFailures.size > MAX_TRACKED_FAILURES) {
            val cutoff = System.currentTimeMillis() - FAILURE_COOLDOWN_MS
            recentFailures.entries.removeIf { it.value < cutoff }
        }
    }

    private fun isRecentFailure(messageId: String): Boolean {
        val at = recentFailures[messageId] ?: return false
        if (System.currentTimeMillis() - at < FAILURE_COOLDOWN_MS) return true
        recentFailures.remove(messageId)
        return false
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
