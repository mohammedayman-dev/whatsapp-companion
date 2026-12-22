package com.wa.beastclient.ui.components

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.R
import com.wa.beastclient.data.media.CustomStickerItem
import com.wa.beastclient.data.media.CustomStickerStore
import com.wa.beastclient.data.media.StickerPack
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Pictures of the sticker packs work: the dock with Studio stickers under two pack headers, and
 * the pack chips Sticker Studio saves through. The stickers are real PNG files drawn here, so the
 * grid shows shapes instead of empty tiles.
 *
 * Refresh with:
 *   gradle :app:testDebugUnitTest --tests "*StickerPackScreenshotTest" -Proborazzi.record=true
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class StickerPackScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun phoneSize() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-xxhdpi")
    }

    private fun stickerItem(dir: File, id: String, packId: String, tint: Int): CustomStickerItem {
        val file = File(dir, "$id.png")
        if (!file.exists()) {
            val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.TRANSPARENT)
            canvas.drawCircle(256f, 256f, 210f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tint })
            val eye = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            canvas.drawCircle(186f, 214f, 30f, eye)
            canvas.drawCircle(326f, 214f, 30f, eye)
            FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
            bitmap.recycle()
        }
        return CustomStickerItem(
            id = id,
            label = "Studio Sticker",
            filePath = file.absolutePath,
            createdAt = 0L,
            packId = packId
        )
    }

    @Test
    fun stickerDockUnderTwoPackHeaders() {
        val dir = File(RuntimeEnvironment.getApplication().cacheDir, "sticker_shots").apply { mkdirs() }
        val mine = StickerPack(CustomStickerStore.DEFAULT_PACK_ID, CustomStickerStore.PACK_NAME, 0L)
        val cats = StickerPack("pack_cats", "Cats", 1L)
        val stickers = listOf(
            stickerItem(dir, "studio_1", mine.id, 0xFF2BC46D.toInt()),
            stickerItem(dir, "studio_2", mine.id, 0xFF3B82F6.toInt()),
            stickerItem(dir, "studio_3", mine.id, 0xFFF59E0B.toInt()),
            stickerItem(dir, "studio_4", cats.id, 0xFFEC4899.toInt()),
            stickerItem(dir, "studio_5", cats.id, 0xFF8B5CF6.toInt()),
            stickerItem(dir, "studio_6", cats.id, 0xFF14B8A6.toInt())
        )

        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.AMOLED, assetManager = LocalContext.current.assets) {
                Box(modifier = Modifier.fillMaxSize().background(LocalWaColors.current.appSurface)) {
                    ChatEmojiPickerDock(
                        dockHeight = 430.dp,
                        colors = LocalWaColors.current,
                        customStickers = stickers,
                        customStickerPacks = listOf(mine, cats)
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/sticker_dock_packs.png")
    }

    @Test
    fun studioPackChips() {
        composeRule.setContent {
            WuppTheme(themeMode = WuppThemeMode.AMOLED, assetManager = LocalContext.current.assets) {
                val colors = LocalWaColors.current
                Box(modifier = Modifier.fillMaxSize().background(colors.appSurface).padding(16.dp)) {
                    Column {
                        Text(
                            text = stringResource(R.string.sticker_pack_save_to),
                            color = colors.textSecondary
                        )
                        StickerPackChipRow(
                            packs = listOf(
                                StickerPack(CustomStickerStore.DEFAULT_PACK_ID, CustomStickerStore.PACK_NAME, 0L),
                                StickerPack("pack_cats", "Cats", 1L),
                                StickerPack("pack_work", "Work", 2L)
                            ),
                            selectedPackId = "pack_cats",
                            newPackOpen = false,
                            onSelectPack = {},
                            onNewPackClick = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/sticker_studio_pack_chips.png")
    }
}
