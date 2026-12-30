package dev.rostekus.yuvomi.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

data class SwipeAction(val icon: ImageVector, val description: String, val color: Color, val onTrigger: () -> Unit)

/**
 * Swipe right = [startAction], swipe left = [endAction]. The row springs back after the action fires;
 * the caller refreshes its list so the item moves or disappears.
 */
@Composable
fun SwipeRow(
    modifier: Modifier = Modifier,
    startAction: SwipeAction? = null,
    endAction: SwipeAction? = null,
    shape: Shape = MaterialTheme.shapes.large,
    content: @Composable () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        val action = when (value) {
            SwipeToDismissBoxValue.StartToEnd -> startAction
            SwipeToDismissBoxValue.EndToStart -> endAction
            else -> null
        }
        action?.let { haptics.performHapticFeedback(HapticFeedbackType.LongPress); it.onTrigger() }
        false
    })
    SwipeToDismissBox(
        state = state,
        modifier = modifier.clip(shape),
        enableDismissFromStartToEnd = startAction != null,
        enableDismissFromEndToStart = endAction != null,
        backgroundContent = {
            val action = when (state.dismissDirection) {
                SwipeToDismissBoxValue.StartToEnd -> startAction
                SwipeToDismissBoxValue.EndToStart -> endAction
                else -> null
            }
            if (action != null) Box(
                Modifier.fillMaxSize().background(action.color).padding(horizontal = 24.dp),
                contentAlignment = if (state.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
            ) { Icon(action.icon, action.description, tint = Color.White) }
        }
    ) { content() }
}
