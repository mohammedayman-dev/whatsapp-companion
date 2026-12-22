package com.wa.beastclient.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WaColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize

/**
 * The card a group sits on. Dark themes use a slightly lifted near-black rather than the page
 * colour, so the group separates from the background the way an iOS inset group does; light themes
 * use the same elevated bar as the rest of the app.
 */
val WaColors.groupedCard: Color
    get() = if (isDark) Color(0xFF1A1B1E) else elevatedBar

/** The hairline between rows: a white wash on dark themes, the theme divider on light ones. */
val WaColors.groupedHairline: Color
    get() = if (isDark) Color.White.copy(alpha = 0.08f) else divider

/**
 * One inset grouped block of settings, the way iOS groups them: a quiet caption above, then a
 * single rounded card holding the rows, with hairlines between them instead of borders around each.
 *
 * Every settings screen builds from this so the shape, the card colour, the caption size and the
 * hairline all come from one place and from the theme the person chose. Settings that already exist
 * keep their own rows and behaviour; only the container is shared.
 */
@Composable
fun WuppGroupedSection(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalWaColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title.uppercase(),
                color = colors.textSecondary,
                fontSize = WuppTextSize.Label,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.6.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
            )
        }
        Surface(
            shape = RoundedCornerShape(WuppRadius.XLarge),
            color = colors.groupedCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }
    }
}

/**
 * The hairline between two rows of a group. It starts under the text rather than at the card edge,
 * which is what makes a group read as one list instead of a stack of separate items.
 */
@Composable
fun WuppGroupedDivider(startPadding: Dp = 54.dp) {
    val colors = LocalWaColors.current
    HorizontalDivider(
        color = colors.groupedHairline,
        thickness = 0.5.dp,
        modifier = Modifier.padding(start = startPadding)
    )
}

/**
 * One tappable row inside a group: a plain line icon, a title, an optional second line, an optional
 * attention dot, and the chevron that says it opens something. Nothing here draws its own card.
 */
@Composable
fun WuppGroupedRow(
    label: String,
    icon: ImageVector? = null,
    subtitle: String? = null,
    showDot: Boolean = false,
    showChevron: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = LocalWaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.textPrimary.copy(alpha = 0.82f),
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = colors.textPrimary,
                fontSize = WuppTextSize.BodyLarge,
                fontWeight = FontWeight.Normal
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = colors.textSecondary,
                    fontSize = WuppTextSize.BodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.accentGreen)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        if (trailing != null) {
            // Whatever a row puts on the right inherits the secondary text colour, so a caller that
            // passes a plain Text does not end up with unreadable text on a dark theme.
            CompositionLocalProvider(LocalContentColor provides colors.textSecondary) {
                trailing()
            }
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textSecondary.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
