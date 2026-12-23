package app.obsilearn.ui

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.obsi.core.phone.Haptics

/**
 * Where a dragged row goes: one place up or down once it has been pulled past [share] of a row. Pure, so the
 * thresholds can be tested. Gives the new index and the pull left over, measured from the new place.
 */
object QueueDragMath {
    fun step(pull: Float, rowPx: Float, at: Int, last: Int, share: Float = 0.6f): Pair<Int, Float> {
        if (rowPx <= 0f) return at to pull
        return when {
            pull > rowPx * share && at < last -> (at + 1) to (pull - rowPx)
            pull < -rowPx * share && at > 0 -> (at - 1) to (pull + rowPx)
            else -> at to pull
        }
    }
}

/**
 * One queue row that you can drag by its handle to a new place. The row follows the finger and the others make
 * way one at a time, so it never jumps. A screen reader gets Move up and Move down instead.
 * [indexOf] reads the queue as it is now (not as it was drawn), so a fast drag over several rows stays right.
 */
@Composable
fun QueueDragRow(
    id: String,
    count: Int,
    indexOf: (String) -> Int,
    onMove: (String, Int) -> Unit,
    /** The list's own placement animation, given whether this row is being dragged (it must not animate then). */
    placement: (dragging: Boolean) -> Modifier = { Modifier },
    modifier: Modifier = Modifier,
    content: @Composable (handle: @Composable () -> Unit) -> Unit,
) {
    val view = LocalView.current
    var pull by remember(id) { mutableFloatStateOf(0f) }
    var rowPx by remember(id) { mutableIntStateOf(0) }
    var dragging by remember(id) { mutableStateOf(false) }
    val last by rememberUpdatedState(count - 1)
    val handle: @Composable () -> Unit = {
        Icon(
            Icons.Rounded.DragHandle, "Drag to reorder",
            Modifier.padding(horizontal = 8.dp, vertical = 12.dp).pointerInput(id) {
                detectDragGestures(
                    onDragStart = { dragging = true; Haptics.start(view) },
                    onDragEnd = { dragging = false; pull = 0f },
                    onDragCancel = { dragging = false; pull = 0f },
                ) { change, amount ->
                    change.consume()
                    val at = indexOf(id)
                    if (at < 0) return@detectDragGestures
                    val (to, left) = QueueDragMath.step(pull + amount.y, rowPx.toFloat(), at, last)
                    if (to != at) { onMove(id, to); view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
                    pull = left
                }
            },
            tint = MaterialTheme.colorScheme.outline,
        )
    }
    Box(
        modifier
            .then(placement(dragging))
            .zIndex(if (dragging) 1f else 0f)
            .onSizeChanged { rowPx = it.height }
            .graphicsLayer { translationY = pull }
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Move up") { val at = indexOf(id); if (at > 0) { onMove(id, at - 1); true } else false },
                    CustomAccessibilityAction("Move down") { val at = indexOf(id); if (at in 0 until last) { onMove(id, at + 1); true } else false },
                )
            },
    ) {
        Surface(
            color = if (dragging) MaterialTheme.colorScheme.surfaceContainerHigh else androidx.compose.ui.graphics.Color.Transparent,
            shadowElevation = if (dragging) 6.dp else 0.dp,
        ) { content(handle) }
    }
}
