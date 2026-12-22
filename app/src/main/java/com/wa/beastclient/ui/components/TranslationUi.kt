package com.wa.beastclient.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import java.util.Locale
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.domain.translate.TranslationFailure
import com.wa.beastclient.domain.translate.TranslationState
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize

/** A language the translation can target, as ML Kit names it. */
internal data class TranslationLanguageOption(val code: String, val label: String)

internal val translationLanguageOptions = listOf(
    TranslationLanguageOption("en", "English"),
    TranslationLanguageOption("ar", "العربية"),
    TranslationLanguageOption("es", "Español"),
    TranslationLanguageOption("fr", "Français"),
    TranslationLanguageOption("de", "Deutsch"),
    TranslationLanguageOption("tr", "Türkçe"),
    TranslationLanguageOption("hi", "हिन्दी"),
    TranslationLanguageOption("ur", "اردو"),
    TranslationLanguageOption("ru", "Русский"),
    TranslationLanguageOption("pt", "Português"),
    TranslationLanguageOption("it", "Italiano"),
    TranslationLanguageOption("id", "Bahasa Indonesia")
)

/**
 * Asks which language to translate into. The choice is remembered, so this appears once and then
 * every later tap translates straight away.
 */
@Composable
fun TranslationLanguageDialog(
    currentLanguageCode: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalWaColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevatedBar,
        title = {
            Text(
                text = appString(R.string.chat_translate_pick_language),
                color = colors.textPrimary,
                fontSize = WuppTextSize.TitleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                translationLanguageOptions.forEach { option ->
                    val selected = option.code == currentLanguageCode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(WuppRadius.Small))
                            .background(if (selected) colors.pillActiveBg else colors.appSurface.copy(alpha = 0.4f))
                            .clickable { onPick(option.code) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = option.label,
                            color = if (selected) colors.accentGreen else colors.textPrimary,
                            fontSize = WuppTextSize.Body
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(appString(R.string.chat_translate_cancel))
            }
        }
    )
}

/** The name of a language code as the app writes it, for the lines under a translated message. */
internal fun translationLanguageLabel(code: String): String =
    translationLanguageOptions.firstOrNull { it.code == code }?.label ?: code.uppercase(Locale.ROOT)

/** The one line the user reads when a translation did not happen, and why. */
internal fun translationFailureText(reason: TranslationFailure): String = when (reason) {
    TranslationFailure.NO_NETWORK -> appString(R.string.chat_translate_error_offline)
    TranslationFailure.MODEL_DOWNLOAD_FAILED -> appString(R.string.chat_translate_error_download)
    TranslationFailure.UNSUPPORTED_LANGUAGE -> appString(R.string.chat_translate_error_unsupported)
    TranslationFailure.UNKNOWN_LANGUAGE -> appString(R.string.chat_translate_error_unknown_language)
    TranslationFailure.NOTHING_TO_TRANSLATE -> appString(R.string.chat_translate_error_empty)
    TranslationFailure.UNKNOWN -> appString(R.string.chat_translate_error_unknown)
}

/**
 * The translation of one message, drawn under it inside the same bubble column, never in a popup.
 *
 * A finished translation carries a labelled "Show original" control instead of hiding on a blind
 * tap, and switching back to the translation is free because the manager keeps the result. Every
 * outcome that is not a translation says why in one short line, with a retry where retrying helps.
 */
@Composable
fun TranslatedMessageBlock(
    state: TranslationState,
    isOutgoing: Boolean,
    showOriginal: Boolean,
    onToggleOriginal: () -> Unit,
    onRetry: () -> Unit
) {
    val colors = LocalWaColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (isOutgoing) 0.dp else 10.dp,
                end = if (isOutgoing) 10.dp else 0.dp,
                top = 3.dp
            ),
        horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start
    ) {
        when (state) {
            TranslationState.Working -> TranslatedStatusText(appString(R.string.chat_translate_translating))

            is TranslationState.Ready -> {
                if (!showOriginal) {
                    Text(
                        text = state.text,
                        color = colors.textSecondary,
                        fontSize = WuppTextSize.BodySmall,
                        fontStyle = FontStyle.Italic,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    Text(
                        text = appString(R.string.chat_translate_to_language, translationLanguageLabel(state.language)),
                        color = colors.accentGreen.copy(alpha = 0.85f),
                        fontSize = WuppTextSize.Caption,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
                TextButton(
                    onClick = onToggleOriginal,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Text(
                        text = if (showOriginal) {
                            appString(R.string.chat_translate_show_translation)
                        } else {
                            appString(R.string.chat_translate_show_original)
                        },
                        color = colors.accentGreen,
                        fontSize = WuppTextSize.Caption
                    )
                }
            }

            is TranslationState.AlreadyInLanguage -> TranslatedStatusText(
                appString(R.string.chat_translate_already_in, translationLanguageLabel(state.language))
            )

            is TranslationState.Failed -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                TranslatedStatusText(translationFailureText(state.reason))
                if (state.reason != TranslationFailure.NOTHING_TO_TRANSLATE) {
                    TextButton(
                        onClick = onRetry,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text(
                            text = appString(R.string.chat_translate_retry),
                            color = colors.accentGreen,
                            fontSize = WuppTextSize.Caption
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslatedStatusText(text: String) {
    Text(
        text = text,
        color = LocalWaColors.current.textSecondary,
        fontSize = WuppTextSize.Caption,
        modifier = Modifier.padding(horizontal = 6.dp)
    )
}
