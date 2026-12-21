package com.wa.beastclient.ui.theme

import androidx.annotation.StringRes
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import com.wa.beastclient.R

/**
 * How much of the Liquid Glass effect the app draws.
 *
 * Glass is the app's whole look, but on a bright screen, an older phone or a low-power mode the
 * blur and the see-through tint cost battery and can make text harder to read. This is the one
 * knob that scales the effect instead of replacing it: the surfaces, shapes and spacing stay the
 * same, only the blur radius and how solid the tint is move.
 *
 * [scale] multiplies blur radii and thins the tint: 0 turns every glass surface into a solid
 * panel, 1 keeps the designed look, and above 1 makes the surfaces glassier.
 */
enum class WuppGlassIntensity(
    val storageKey: String,
    @StringRes val labelRes: Int,
    val scale: Float
) {
    OFF("off", R.string.glass_intensity_off, 0f),
    SUBTLE("subtle", R.string.glass_intensity_subtle, 0.6f),
    BALANCED("balanced", R.string.glass_intensity_balanced, 1f),
    STRONG("strong", R.string.glass_intensity_strong, 1.4f);

    val label: String get() = com.wa.beastclient.core.i18n.appString(labelRes)

    companion object {
        fun fromStorageKey(key: String?): WuppGlassIntensity =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: BALANCED
    }
}

/** The glass strength in effect, provided by [WuppTheme] from the saved setting. */
val LocalWuppGlassIntensity = staticCompositionLocalOf { WuppGlassIntensity.BALANCED }

/** Blur radius for a surface at this intensity. Zero means the surface draws no blur at all. */
fun WuppGlassIntensity.scaleBlur(radius: Dp): Dp = radius * scale

/**
 * Tint alpha for a surface at this intensity: at 0 the panel is fully solid, at 1 it keeps the
 * alpha the design asks for, and above 1 it gets thinner.
 */
fun WuppGlassIntensity.applyToAlpha(alpha: Float): Float {
    val strength = scale.coerceIn(0f, 2f)
    return (1f - (1f - alpha) * strength).coerceIn(0f, 1f)
}
