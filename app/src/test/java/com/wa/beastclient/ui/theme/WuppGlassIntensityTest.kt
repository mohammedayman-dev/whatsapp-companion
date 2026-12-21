package com.wa.beastclient.ui.theme

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The one knob that scales the Liquid Glass look: blur radius and tint alpha.
 *
 * A wrong scale here is not a crash, it is an app that looks washed out or unreadable on a bright
 * screen, which is exactly the kind of thing that ships unnoticed. These numbers are the design
 * contract: 0 is a solid panel, 1 is the designed look, above 1 is glassier.
 */
class WuppGlassIntensityTest {

    @Test
    fun `the levels go from no glass to the glassiest`() {
        assertEquals(
            listOf(0f, 0.6f, 1f, 1.4f),
            WuppGlassIntensity.entries.map { it.scale }
        )
    }

    @Test
    fun `blur follows the chosen strength`() {
        assertEquals(0f, WuppGlassIntensity.OFF.scaleBlur(24.dp).value, 0.001f)
        assertEquals(14.4f, WuppGlassIntensity.SUBTLE.scaleBlur(24.dp).value, 0.001f)
        assertEquals(24f, WuppGlassIntensity.BALANCED.scaleBlur(24.dp).value, 0.001f)
        assertEquals(33.6f, WuppGlassIntensity.STRONG.scaleBlur(24.dp).value, 0.001f)
    }

    @Test
    fun `off draws a fully solid surface`() {
        assertEquals(1f, WuppGlassIntensity.OFF.applyToAlpha(0.4f), 0.0001f)
        assertEquals(1f, WuppGlassIntensity.OFF.applyToAlpha(1f), 0.0001f)
    }

    @Test
    fun `balanced keeps the alpha the design asks for`() {
        assertEquals(0.4f, WuppGlassIntensity.BALANCED.applyToAlpha(0.4f), 0.0001f)
        assertEquals(0.94f, WuppGlassIntensity.BALANCED.applyToAlpha(0.94f), 0.0001f)
    }

    @Test
    fun `subtle and strong thin the tint by their own scale`() {
        assertEquals(1f - (1f - 0.4f) * 0.6f, WuppGlassIntensity.SUBTLE.applyToAlpha(0.4f), 0.0001f)
        assertEquals(1f - (1f - 0.4f) * 1.4f, WuppGlassIntensity.STRONG.applyToAlpha(0.4f), 0.0001f)
    }

    @Test
    fun `the tint stays between solid and invisible`() {
        WuppGlassIntensity.entries.forEach { level ->
            listOf(0f, 0.2f, 0.5f, 1f).forEach { alpha ->
                val result = level.applyToAlpha(alpha)
                assertTrue("$level on $alpha gave $result", result in 0f..1f)
            }
        }
        // A fully clear surface can go to nothing but never below it.
        assertEquals(0f, WuppGlassIntensity.STRONG.applyToAlpha(0f), 0.0001f)
    }

    @Test
    fun `more glass means a thinner tint`() {
        // A higher alpha is a more solid panel, so the order runs from solid to see-through.
        val off = WuppGlassIntensity.OFF.applyToAlpha(0.4f)
        val subtle = WuppGlassIntensity.SUBTLE.applyToAlpha(0.4f)
        val balanced = WuppGlassIntensity.BALANCED.applyToAlpha(0.4f)
        val strong = WuppGlassIntensity.STRONG.applyToAlpha(0.4f)

        assertTrue("off $off vs subtle $subtle", off > subtle)
        assertTrue("subtle $subtle vs balanced $balanced", subtle > balanced)
        assertTrue("balanced $balanced vs strong $strong", balanced > strong)
    }
}
