package com.wa.beastclient.ui.theme

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A theme the user built and named themselves.
 *
 * It is a saved preset, not a new rendering path: applying one just writes the same settings the
 * pickers already write (base theme, accent, bubble colours, glass strength, bubble radius), so
 * everything that reads the theme keeps working unchanged. Built-in themes are never touched.
 */
@Serializable
data class WuppCustomTheme(
    val id: String,
    val name: String,
    val baseThemeKey: String,
    val accentKey: String,
    val outgoingBubbleArgb: Long = 0L,
    val incomingBubbleArgb: Long = 0L,
    val glassIntensityKey: String = WuppGlassIntensity.BALANCED.storageKey,
    val bubbleCornerRadiusDp: Int = 15
) {
    val baseTheme: WuppThemeMode get() = WuppThemeMode.fromStorageKey(baseThemeKey, legacyDarkFallback = true)
    val accent: WuppAccentColor get() = WuppAccentColor.fromStorageKey(accentKey)
    val glassIntensity: WuppGlassIntensity get() = WuppGlassIntensity.fromStorageKey(glassIntensityKey)
}

private val customThemeJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** Reads the saved custom themes; a corrupt or half-written list reads as empty rather than crashing. */
fun decodeCustomThemes(raw: String?): List<WuppCustomTheme> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching { customThemeJson.decodeFromString<List<WuppCustomTheme>>(raw) }.getOrDefault(emptyList())
}

fun encodeCustomThemes(themes: List<WuppCustomTheme>): String =
    runCatching { customThemeJson.encodeToString(themes) }.getOrDefault("[]")
