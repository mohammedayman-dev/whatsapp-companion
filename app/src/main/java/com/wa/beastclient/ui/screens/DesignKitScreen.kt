package com.wa.beastclient.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppIconSize
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppSpacing
import com.wa.beastclient.ui.theme.WuppTextSize

/**
 * The one place that shows the visual system: the type steps, the spacing steps, the corner
 * radii, the palette and the icon sizes, each on its own with the number it stands for.
 *
 * Screens are being moved onto these tokens a group at a time. This screen is what that means
 * before it spreads: if a step is missing here, it does not get invented inside a screen.
 */
@Composable
fun DesignKitScreen(modifier: Modifier = Modifier) {
    val colors = LocalWaColors.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.appSurface)
            .verticalScroll(rememberScrollState())
            .padding(WuppSpacing.ScreenEdge),
        verticalArrangement = Arrangement.spacedBy(WuppSpacing.Section)
    ) {
        KitHeading("Wupp visual kit")

        KitGroup("Type scale") {
            TextRow("DisplayLarge", WuppTextSize.DisplayLarge, "32")
            TextRow("Display", WuppTextSize.Display, "28")
            TextRow("HeadlineLarge", WuppTextSize.HeadlineLarge, "24")
            TextRow("Headline", WuppTextSize.Headline, "20")
            TextRow("TitleLarge", WuppTextSize.TitleLarge, "18")
            TextRow("Title", WuppTextSize.Title, "16")
            TextRow("BodyLarge", WuppTextSize.BodyLarge, "15")
            TextRow("Body", WuppTextSize.Body, "14")
            TextRow("BodySmall", WuppTextSize.BodySmall, "13")
            TextRow("Label", WuppTextSize.Label, "12")
            TextRow("Caption", WuppTextSize.Caption, "11")
            TextRow("Micro", WuppTextSize.Micro, "10")
        }

        KitGroup("Spacing") {
            SpaceRow("Hairline", WuppSpacing.Hairline)
            SpaceRow("XSmall", WuppSpacing.XSmall)
            SpaceRow("Small", WuppSpacing.Small)
            SpaceRow("Medium", WuppSpacing.Medium)
            SpaceRow("Large", WuppSpacing.Large)
            SpaceRow("XLarge", WuppSpacing.XLarge)
            SpaceRow("XXLarge", WuppSpacing.XXLarge)
            SpaceRow("Section", WuppSpacing.Section)
        }

        KitGroup("Corner radius") {
            RadiusRow("XSmall", WuppRadius.XSmall)
            RadiusRow("Small", WuppRadius.Small)
            RadiusRow("Medium", WuppRadius.Medium)
            RadiusRow("Large", WuppRadius.Large)
            RadiusRow("XLarge", WuppRadius.XLarge)
            RadiusRow("XXLarge", WuppRadius.XXLarge)
            RadiusRow("Sheet", WuppRadius.Sheet)
        }

        KitGroup("Palette") {
            SwatchRow("appSurface", colors.appSurface)
            SwatchRow("elevatedBar", colors.elevatedBar)
            SwatchRow("sheetSurface", colors.sheetSurface)
            SwatchRow("chatCanvas", colors.chatCanvas)
            SwatchRow("outgoingBubble", colors.outgoingBubble)
            SwatchRow("incomingBubble", colors.incomingBubble)
            SwatchRow("accentGreen", colors.accentGreen)
            SwatchRow("brightGreen", colors.brightGreen)
            SwatchRow("textPrimary", colors.textPrimary)
            SwatchRow("textSecondary", colors.textSecondary)
            SwatchRow("divider", colors.divider)
            SwatchRow("warningAmber", colors.warningAmber)
        }

        KitGroup("Icons, rounded set only") {
            IconRow("Small", WuppIconSize.Small)
            IconRow("Medium", WuppIconSize.Medium)
            IconRow("Default", WuppIconSize.Default)
            IconRow("Large", WuppIconSize.Large)
        }

        KitGroup("Specimens") {
            Button(
                onClick = {},
                shape = RoundedCornerShape(WuppRadius.Medium),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentGreen,
                    contentColor = colors.appSurface
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
            ) {
                Text("Primary action", fontSize = WuppTextSize.Body, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(WuppSpacing.Medium))
            SpecimenRow()
            Spacer(Modifier.height(WuppSpacing.Medium))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(WuppSpacing.Small)
            ) {
                Bubble("Incoming message", colors.incomingBubble, colors.textPrimary)
                Spacer(Modifier.weight(1f))
                Bubble("Outgoing message", colors.outgoingBubble, colors.textPrimary)
            }
        }
    }
}

@Composable
private fun KitHeading(text: String) {
    val colors = LocalWaColors.current
    Text(
        text = text,
        color = colors.textPrimary,
        fontSize = WuppTextSize.HeadlineLarge,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun KitGroup(title: String, content: @Composable () -> Unit) {
    val colors = LocalWaColors.current
    Column(verticalArrangement = Arrangement.spacedBy(WuppSpacing.Small)) {
        Text(
            text = title,
            color = colors.textSecondary,
            fontSize = WuppTextSize.Label,
            fontWeight = FontWeight.SemiBold
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.elevatedBar, RoundedCornerShape(WuppRadius.Large))
                .padding(WuppSpacing.Medium)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(WuppSpacing.Small)) { content() }
        }
    }
}

@Composable
private fun TextRow(name: String, size: androidx.compose.ui.unit.TextUnit, number: String) {
    val colors = LocalWaColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Aa $name",
            color = colors.textPrimary,
            fontSize = size
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = number,
            color = colors.textSecondary,
            fontSize = WuppTextSize.Caption
        )
    }
}

@Composable
private fun SpaceRow(name: String, value: Dp) {
    val colors = LocalWaColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = name,
            color = colors.textSecondary,
            fontSize = WuppTextSize.Caption,
            modifier = Modifier.width(72.dp)
        )
        Box(
            modifier = Modifier
                .width(value)
                .height(12.dp)
                .background(colors.accentGreen, RoundedCornerShape(WuppRadius.XSmall))
        )
        Spacer(Modifier.width(WuppSpacing.Small))
        Text(
            text = "${value.value.toInt()} dp",
            color = colors.textSecondary,
            fontSize = WuppTextSize.Caption
        )
    }
}

@Composable
private fun RadiusRow(name: String, radius: Dp) {
    val colors = LocalWaColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = name,
            color = colors.textSecondary,
            fontSize = WuppTextSize.Caption,
            modifier = Modifier.width(72.dp)
        )
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(colors.accentGreen.copy(alpha = 0.22f), RoundedCornerShape(radius))
                .border(1.dp, colors.accentGreen, RoundedCornerShape(radius))
        )
        Spacer(Modifier.width(WuppSpacing.Small))
        Text(
            text = "${radius.value.toInt()} dp",
            color = colors.textSecondary,
            fontSize = WuppTextSize.Caption
        )
    }
}

@Composable
private fun SwatchRow(name: String, color: androidx.compose.ui.graphics.Color) {
    val colors = LocalWaColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .background(color, RoundedCornerShape(WuppRadius.Small))
                .border(1.dp, colors.divider, RoundedCornerShape(WuppRadius.Small))
        )
        Spacer(Modifier.width(WuppSpacing.Small))
        Text(
            text = name,
            color = colors.textPrimary,
            fontSize = WuppTextSize.Caption
        )
    }
}

@Composable
private fun IconRow(name: String, size: Dp) {
    val colors = LocalWaColors.current
    val icons: List<ImageVector> = listOf(
        Icons.Rounded.Call,
        Icons.Rounded.Videocam,
        Icons.Rounded.Search,
        Icons.Rounded.Add,
        Icons.Rounded.Edit,
        Icons.Rounded.Check,
        Icons.Rounded.Close
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = name,
            color = colors.textSecondary,
            fontSize = WuppTextSize.Caption,
            modifier = Modifier.width(72.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(WuppSpacing.Small)) {
            icons.forEach { icon ->
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(size)
                )
            }
        }
    }
}

@Composable
private fun SpecimenRow() {
    val colors = LocalWaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.sheetSurface, RoundedCornerShape(WuppRadius.Medium))
            .padding(WuppSpacing.Medium),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(WuppIconSize.Medium)
        )
        Spacer(Modifier.width(WuppSpacing.Medium))
        Column(Modifier.weight(1f)) {
            Text("List row title", color = colors.textPrimary, fontSize = WuppTextSize.Body)
            Text("Second line", color = colors.textSecondary, fontSize = WuppTextSize.Caption)
        }
        Text("12:40", color = colors.textSecondary, fontSize = WuppTextSize.Caption)
    }
}

@Composable
private fun Bubble(text: String, background: androidx.compose.ui.graphics.Color, content: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .background(background, RoundedCornerShape(WuppRadius.Large))
            .padding(horizontal = WuppSpacing.Medium, vertical = WuppSpacing.Small)
    ) {
        Text(text = text, color = content, fontSize = WuppTextSize.Body)
    }
}
