package com.wa.beastclient.domain.settings

import com.wa.beastclient.domain.stealth.GlobalStealthConfig
import com.wa.beastclient.domain.stealth.StealthMatrixManager
import com.wa.beastclient.ui.theme.WuppAccentColor
import com.wa.beastclient.ui.theme.WuppCustomTheme
import com.wa.beastclient.ui.theme.WuppGlassIntensity
import com.wa.beastclient.ui.theme.WuppThemeMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The whole backup trip a user takes: export the settings, keep the JSON, restore it later.
 *
 * This goes through the real save and restore code ([StealthMatrixManager.exportPortableSettings]
 * and [StealthMatrixManager.importPortableSettings]) and the real file format, so a change to a
 * settings key, its type, or the format itself fails here instead of on a phone.
 *
 * The backup file is plain readable JSON. Nothing in it is encrypted, and app lock secrets, the
 * vault lock and wallpaper paths are deliberately left out.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsBackupRestoreRoundTripTest {

    @Before
    fun resetBefore() {
        StealthMatrixManager.updateConfig { GlobalStealthConfig() }
    }

    @After
    fun resetAfter() {
        StealthMatrixManager.updateConfig { GlobalStealthConfig() }
    }

    private fun exportJson(): String = SettingsBackupFormat.build(
        settings = StealthMatrixManager.exportPortableSettings(),
        homeLayout = emptyMap(),
        appVersion = "test",
        exportedAtMs = 0L
    )

    private fun restore(json: String): Int {
        val parsed = SettingsBackupFormat.parse(json)
        assertTrue("backup should parse: $parsed", parsed is SettingsBackupParseResult.Success)
        return StealthMatrixManager.importPortableSettings((parsed as SettingsBackupParseResult.Success).settings)
    }

    @Test
    fun `theme, glass and the look settings survive an export and restore`() {
        StealthMatrixManager.updateConfig {
            it.copy(
                themeMode = WuppThemeMode.SAKURA,
                glassIntensity = WuppGlassIntensity.STRONG,
                accentColor = WuppAccentColor.OCEAN,
                bubbleCornerRadiusDp = 18,
                chatFontScale = 1.15f
            )
        }
        val json = exportJson()

        // The phone is set back to defaults, the way a fresh install would be.
        StealthMatrixManager.updateConfig { GlobalStealthConfig() }
        assertEquals(WuppThemeMode.AMOLED, StealthMatrixManager.config.value.themeMode)
        assertEquals(WuppGlassIntensity.BALANCED, StealthMatrixManager.config.value.glassIntensity)

        val applied = restore(json)
        val restored = StealthMatrixManager.config.value

        assertEquals(WuppThemeMode.SAKURA, restored.themeMode)
        assertEquals(WuppGlassIntensity.STRONG, restored.glassIntensity)
        assertEquals(WuppAccentColor.OCEAN, restored.accentColor)
        assertEquals(18, restored.bubbleCornerRadiusDp)
        assertEquals(1.15f, restored.chatFontScale, 0.0001f)
        assertTrue("a full backup should apply many settings, applied=$applied", applied > 10)
    }

    @Test
    fun `custom themes survive an export and restore`() {
        val themes = listOf(
            WuppCustomTheme(
                id = "t1",
                name = "Midnight",
                baseThemeKey = "amoled",
                accentKey = "violet",
                outgoingBubbleArgb = 0xFF123456L,
                incomingBubbleArgb = 0xFF654321L,
                glassIntensityKey = "subtle",
                bubbleCornerRadiusDp = 20
            ),
            WuppCustomTheme(id = "t2", name = "Paper", baseThemeKey = "paper_ink", accentKey = "amber")
        )
        StealthMatrixManager.updateConfig { it.copy(customThemes = themes) }
        val json = exportJson()

        StealthMatrixManager.updateConfig { GlobalStealthConfig() }
        restore(json)

        assertEquals(themes, StealthMatrixManager.config.value.customThemes)
    }

    @Test
    fun `device only settings never leave the phone and are never restored`() {
        StealthMatrixManager.updateConfig {
            it.copy(vaultLockEnabled = true, historyLockEnabled = true, storageLockEnabled = true)
        }
        val json = exportJson()

        assertFalse(json.contains("vault_lock_enabled"))
        assertFalse(json.contains("history_lock_enabled"))
        assertFalse(json.contains("storage_lock_enabled"))

        StealthMatrixManager.updateConfig { GlobalStealthConfig() }
        val applied = StealthMatrixManager.importPortableSettings(
            mapOf(
                "vault_lock_enabled" to true,
                "history_lock_enabled" to true,
                "storage_lock_enabled" to true
            )
        )

        assertEquals(0, applied)
        assertFalse(StealthMatrixManager.config.value.vaultLockEnabled)
        assertFalse(StealthMatrixManager.config.value.historyLockEnabled)
        assertFalse(StealthMatrixManager.config.value.storageLockEnabled)
    }

    @Test
    fun `unknown keys and wrong value types are ignored`() {
        val before = StealthMatrixManager.config.value
        val applied = StealthMatrixManager.importPortableSettings(
            mapOf(
                "not_a_wupp_setting" to true,
                "app_glass_intensity" to 3,
                "ghost_presence" to "yes"
            )
        )

        assertEquals(0, applied)
        assertEquals(before, StealthMatrixManager.config.value)
    }

    @Test
    fun `restoring one setting leaves the rest of the phone alone`() {
        StealthMatrixManager.updateConfig {
            it.copy(themeMode = WuppThemeMode.EMBER, ghostPresence = false)
        }

        val applied = StealthMatrixManager.importPortableSettings(
            mapOf("app_glass_intensity" to WuppGlassIntensity.OFF.storageKey)
        )

        assertEquals(1, applied)
        assertEquals(WuppGlassIntensity.OFF, StealthMatrixManager.config.value.glassIntensity)
        assertEquals(WuppThemeMode.EMBER, StealthMatrixManager.config.value.themeMode)
        assertFalse(StealthMatrixManager.config.value.ghostPresence)
    }

    @Test
    fun `the exported file is readable json with the documented header`() {
        val json = exportJson()
        val root = Json.parseToJsonElement(json) as JsonObject

        assertEquals("wupp-settings", root["format"]!!.jsonPrimitive.content)
        assertEquals(2L, root["formatVersion"]!!.jsonPrimitive.longOrNull)
        assertEquals("1970-01-01T00:00:00Z", root["exportedAt"]!!.jsonPrimitive.content)
        // App lock secrets live in their own file and must never be copied into a backup.
        assertFalse(json.contains("applock_pin"))
        assertFalse(json.contains("applock_secret"))
    }

    @Test
    fun `every glass level round trips through its storage key`() {
        WuppGlassIntensity.entries.forEach { level ->
            assertEquals(level, WuppGlassIntensity.fromStorageKey(level.storageKey))
            assertEquals(level, WuppGlassIntensity.fromStorageKey(level.storageKey.uppercase()))
        }
        assertEquals(WuppGlassIntensity.BALANCED, WuppGlassIntensity.fromStorageKey(null))
        assertEquals(WuppGlassIntensity.BALANCED, WuppGlassIntensity.fromStorageKey(""))
        assertEquals(WuppGlassIntensity.BALANCED, WuppGlassIntensity.fromStorageKey("glassier"))
    }

    @Test
    fun `a backup made by an older build still restores its theme`() {
        // "dark" was the old name of AMOLED; the file a user saved last year still has to work.
        val legacy = """{"format":"wupp-settings","formatVersion":1,"appVersion":"1.0.0",
            "settings":{"app_theme_mode":"dark","app_glass_intensity":"subtle","ghost_presence":false}}"""
        StealthMatrixManager.updateConfig {
            it.copy(themeMode = WuppThemeMode.LIGHT, glassIntensity = WuppGlassIntensity.STRONG)
        }

        val applied = restore(legacy)

        assertEquals(3, applied)
        assertEquals(WuppThemeMode.AMOLED, StealthMatrixManager.config.value.themeMode)
        assertEquals(WuppGlassIntensity.SUBTLE, StealthMatrixManager.config.value.glassIntensity)
        assertFalse(StealthMatrixManager.config.value.ghostPresence)
    }
}
