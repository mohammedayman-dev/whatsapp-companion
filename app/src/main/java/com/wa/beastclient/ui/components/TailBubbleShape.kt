package com.wa.beastclient.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.wa.beastclient.ui.theme.WuppRadius

/**
 * Chat bubble with a small curved tail on the sender's side. The tail sits at the bottom
 * corner by default, or at the top corner when [tailOnTop] is set (#481).
 */
class TailBubbleShape(
    private val isFromMe: Boolean,
    private val showTail: Boolean,
    private val cornerRadiusDp: Int = 15,
    private val tailOnTop: Boolean = false
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val maxR = minOf(size.width, size.height) / 2f
        val r = minOf(with(density) { cornerRadiusDp.coerceIn(4, 24).dp.toPx() }, maxR)
        if (!showTail) {
            return Outline.Rounded(
                RoundRect(
                    rect = Rect(0f, 0f, size.width, size.height),
                    cornerRadius = CornerRadius(r)
                )
            )
        }

        val tailW = with(density) { 5.5.dp.toPx() }
        val tailRise = with(density) { 11.dp.toPx() }.coerceAtMost(size.height * 0.55f)
        val w = size.width
        val h = size.height

        // Our own messages sit at the end of the row, which is the left edge when the app runs
        // right to left. The outline is drawn in left-to-right coordinates, so mirror it there:
        // the tail then still points out of the bubble toward the screen edge, not into the
        // conversation. Incoming bubbles are mirrored the same way, so their tail moves to the
        // right edge where those bubbles now sit.
        val mirror = layoutDirection == LayoutDirection.Rtl
        fun mx(value: Float): Float = if (mirror) w - value else value

        val path = Path().apply {
            if (tailOnTop && isFromMe) {
                // Square top corner with the tail running out from it, toward the sender's side.
                val bodyRight = (w - tailW).coerceAtLeast(r * 1.5f)
                moveTo(mx(r), 0f)
                lineTo(mx(w - 3.5f), 0f)
                quadraticTo(mx(w + 0.5f), 0f, mx(w - 1f), 1.5f)
                quadraticTo(mx(bodyRight), 3f, mx(bodyRight), tailRise)
                lineTo(mx(bodyRight), h - r)
                quadraticTo(mx(bodyRight), h, mx(bodyRight - r), h)
                lineTo(mx(r), h)
                quadraticTo(mx(0f), h, mx(0f), h - r)
                lineTo(mx(0f), r)
                quadraticTo(mx(0f), 0f, mx(r), 0f)
                close()
            } else if (tailOnTop) {
                val bodyLeft = tailW.coerceAtMost(w * 0.25f)
                moveTo(mx(3.5f), 0f)
                lineTo(mx(w - r), 0f)
                quadraticTo(mx(w), 0f, mx(w), r)
                lineTo(mx(w), h - r)
                quadraticTo(mx(w), h, mx(w - r), h)
                lineTo(mx(bodyLeft + r), h)
                quadraticTo(mx(bodyLeft), h, mx(bodyLeft), h - r)
                lineTo(mx(bodyLeft), tailRise)
                quadraticTo(mx(bodyLeft), 3f, mx(1f), 1.5f)
                quadraticTo(mx(-0.5f), 0f, mx(3.5f), 0f)
                close()
            } else if (isFromMe) {
                val bodyRight = (w - tailW).coerceAtLeast(r * 1.5f)
                moveTo(mx(r), 0f)
                lineTo(mx(bodyRight - r), 0f)
                quadraticTo(mx(bodyRight), 0f, mx(bodyRight), r)
                lineTo(mx(bodyRight), h - tailRise)
                quadraticTo(mx(bodyRight), h - 3f, mx(w - 1f), h - 1.5f)
                quadraticTo(mx(w + 0.5f), h, mx(w - 3.5f), h)
                lineTo(mx(r), h)
                quadraticTo(mx(0f), h, mx(0f), h - r)
                lineTo(mx(0f), r)
                quadraticTo(mx(0f), 0f, mx(r), 0f)
                close()
            } else {
                val bodyLeft = tailW.coerceAtMost(w * 0.25f)
                moveTo(mx(bodyLeft + r), 0f)
                lineTo(mx(w - r), 0f)
                quadraticTo(mx(w), 0f, mx(w), r)
                lineTo(mx(w), h - r)
                quadraticTo(mx(w), h, mx(w - r), h)
                lineTo(mx(3.5f), h)
                quadraticTo(mx(-0.5f), h, mx(1f), h - 1.5f)
                quadraticTo(mx(bodyLeft), h - 3f, mx(bodyLeft), h - tailRise)
                lineTo(mx(bodyLeft), r)
                quadraticTo(mx(bodyLeft), 0f, mx(bodyLeft + r), 0f)
                close()
            }
        }
        return Outline.Generic(path)
    }
}

val ClusterInnerShape = RoundedCornerShape(WuppRadius.Large)

fun whatsAppClusterInnerShape(cornerRadiusDp: Int): RoundedCornerShape =
    RoundedCornerShape(cornerRadiusDp.coerceIn(4, 24).dp)

/**
 * Bubble outline for the chosen [WuppBubbleStyle]. [isFromMe] decides which side is the
 * sender's; first/last tell where the bubble sits in a run of messages from one person.
 */
fun styledBubbleShape(
    style: com.wa.beastclient.ui.theme.WuppBubbleStyle,
    isFromMe: Boolean,
    showTail: Boolean,
    isFirstInCluster: Boolean,
    isLastInCluster: Boolean,
    cornerRadiusDp: Int,
    tailOnTop: Boolean = false
): Shape {
    val r = cornerRadiusDp.coerceIn(4, 24).dp
    return when (style) {
        com.wa.beastclient.ui.theme.WuppBubbleStyle.AUTO,
        com.wa.beastclient.ui.theme.WuppBubbleStyle.CLASSIC ->
            if (showTail) TailBubbleShape(isFromMe, true, cornerRadiusDp, tailOnTop) else whatsAppClusterInnerShape(cornerRadiusDp)

        com.wa.beastclient.ui.theme.WuppBubbleStyle.ROUND -> RoundedCornerShape(maxOf(r, 20.dp))

        com.wa.beastclient.ui.theme.WuppBubbleStyle.STACK -> {
            // Joined corners on the sender's side, so a run of messages reads as one block.
            val big = maxOf(r, 18.dp)
            val joined = 5.dp
            val senderTop = if (isFirstInCluster) big else joined
            val senderBottom = if (isLastInCluster) big else joined
            if (isFromMe) {
                RoundedCornerShape(topStart = big, topEnd = senderTop, bottomEnd = senderBottom, bottomStart = big)
            } else {
                RoundedCornerShape(topStart = senderTop, topEnd = big, bottomEnd = big, bottomStart = senderBottom)
            }
        }

        com.wa.beastclient.ui.theme.WuppBubbleStyle.LEAF -> {
            val big = maxOf(r, 18.dp)
            val small = 4.dp
            if (isFromMe) {
                RoundedCornerShape(topStart = big, topEnd = small, bottomEnd = big, bottomStart = small)
            } else {
                RoundedCornerShape(topStart = small, topEnd = big, bottomEnd = small, bottomStart = big)
            }
        }

        com.wa.beastclient.ui.theme.WuppBubbleStyle.SQUARE -> RoundedCornerShape(3.dp)

        com.wa.beastclient.ui.theme.WuppBubbleStyle.OUTLINE -> RoundedCornerShape(r)
    }
}
