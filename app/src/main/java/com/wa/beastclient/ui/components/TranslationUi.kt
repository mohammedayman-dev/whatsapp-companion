package com.wa.beastclient.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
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

/**
 * The translation, drawn under the original message inside the same bubble column, never in a
 * popup. Tapping it hides it again.
 */
@Composable
fun TranslatedMessageLine(
    text: String,
    isOutgoing: Boolean,
    onHide: () -> Unit
) {
    val colors = LocalWaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = if (isOutgoing) 0.dp else 10.dp,
                end = if (isOutgoing) 10.dp else 0.dp,
                top = 3.dp
            ),
        horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start
    ) {
        Text(
            text = text,
            color = colors.textSecondary,
            fontSize = WuppTextSize.BodySmall,
            fontStyle = FontStyle.Italic,
            modifier = Modifier
                .clip(RoundedCornerShape(WuppRadius.Small))
                .clickable(onClick = onHide)
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
