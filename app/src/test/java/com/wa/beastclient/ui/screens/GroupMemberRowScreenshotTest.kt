package com.wa.beastclient.ui.screens

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppTheme
import com.wa.beastclient.ui.theme.WuppThemeMode
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pictures of the group member list's nickname affordance: rows with and without a local name,
 * and the field that sets one. Both render the composables Contact info itself calls.
 *
 * Refresh with:
 *   gradle :app:testDebugUnitTest --tests "*GroupMemberRowScreenshotTest" -Proborazzi.record=true
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class GroupMemberRowScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun memberRows() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-xxhdpi")
        composeRule.setContent {
            WuppTheme(
                themeMode = WuppThemeMode.AMOLED,
                assetManager = LocalContext.current.assets
            ) {
                val colors = LocalWaColors.current
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.appSurface)
                        .padding(vertical = 12.dp)
                ) {
                    GroupMemberRow(
                        jid = "201111111111@s.whatsapp.net",
                        avatarPath = null,
                        displayName = "Ahmed Hassan",
                        localName = null,
                        phone = "+20 111 111 1111",
                        isAdmin = true,
                        onClick = {},
                        onEditName = {}
                    )
                    GroupMemberRow(
                        jid = "202222222222@s.whatsapp.net",
                        avatarPath = null,
                        displayName = "Mona Saleh",
                        localName = "Mona from work",
                        phone = "+20 222 222 2222",
                        isAdmin = false,
                        onClick = {},
                        onEditName = {}
                    )
                    GroupMemberRow(
                        jid = "203333333333@s.whatsapp.net",
                        avatarPath = null,
                        displayName = "+20 333 333 3333",
                        localName = "Neighbour",
                        phone = "",
                        isAdmin = false,
                        onClick = {},
                        onEditName = {}
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/group_member_rows.png")
    }

    @Test
    fun nicknameDialog() {
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-xxhdpi")
        composeRule.setContent {
            WuppTheme(
                themeMode = WuppThemeMode.AMOLED,
                assetManager = LocalContext.current.assets
            ) {
                GroupNicknameDialog(
                    memberName = "Mona Saleh",
                    initialName = "Mona from work",
                    onDismiss = {},
                    onSave = {},
                    onRemove = {}
                )
            }
        }
        composeRule.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/group_nickname_dialog.png")
    }
}
