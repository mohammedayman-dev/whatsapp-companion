package com.wa.beastclient.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wa.beastclient.R
import com.wa.beastclient.core.i18n.appString
import com.wa.beastclient.ui.theme.LocalWaColors

/**
 * Swipe actions for a chat row: swipe right to pin, swipe left to archive.
 *
 * The row never leaves the list by swiping. The gesture runs the action and the row springs back,
 * so a mis-swipe costs one tap to undo rather than losing the chat from the screen. An action that
 * has no handler is not offered at all, which keeps the row inert where it has no meaning.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeActionRow(
    modifier: Modifier = Modifier,
    onSwipeToPin: (() -> Unit)? = null,
    onSwipeToArchive: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val colors = LocalWaColors.current
    val pinAction = rememberUpdatedState(onSwipeToPin)
    val archiveAction = rememberUpdatedState(onSwipeToArchive)
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> pinAction.value?.invoke()
                SwipeToDismissBoxValue.EndToStart -> archiveAction.value?.invoke()
                else -> Unit
            }
            false
        }
    )
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = onSwipeToPin != null,
        enableDismissFromEndToStart = onSwipeToArchive != null,
        backgroundContent = {
            val archiving = state.dismissDirection == SwipeToDismissBoxValue.EndToStart
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (archiving) {
                            colors.accentGreen.copy(alpha = 0.22f)
                        } else {
                            colors.elevatedBar.copy(alpha = 0.55f)
                        }
                    )
                    .padding(horizontal = 22.dp),
                contentAlignment = if (archiving) Alignment.CenterEnd else Alignment.CenterStart
            ) {
                Icon(
                    imageVector = if (archiving) Icons.Rounded.Archive else Icons.Rounded.PushPin,
                    contentDescription = appString(
                        if (archiving) R.string.chat_swipe_archive else R.string.chat_swipe_pin
                    ),
                    tint = if (archiving) colors.accentGreen else colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    ) {
        content()
    }
}
