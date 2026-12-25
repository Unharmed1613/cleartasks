package eu.cleartasks.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChangeIgnoreConsumed
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import eu.cleartasks.app.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** How far the column scrolls in a second while the row that is held reaches out of sight. */
private val SCROLL_SPEED = 600.dp

/** How long the order that was dropped is shown while the caller does not have it yet. */
private const val STORING_MILLIS = 1_000L

@Stable
private class Reordering {
    /** The key of the row that is held. */
    var held by mutableStateOf<String?>(null)

    /** The order as it is shown from the start of a drag until the caller has it. */
    var order by mutableStateOf<List<String>?>(null)

    /** How far the row that is held is from its place. */
    var shift by mutableFloatStateOf(0f)

    /** Where the row that is held reaches out of sight: -1 at the top, 1 at the bottom, else 0. */
    var edge by mutableStateOf(0)

    var stored = emptyList<String>()
    val rows = mutableMapOf<String, LayoutCoordinates>()

    fun shown(keys: List<String>): List<String> = order?.takeIf { it.size == keys.size && it.toSet() == keys.toSet() } ?: keys

    fun moveBy(y: Float) {
        shift += y
        settle()
        look()
    }

    /** Lets the row that is held change places with those whose middle it has passed. */
    private fun settle() {
        val key = held ?: return
        val keys = shown(stored).toMutableList()
        var index = keys.indexOf(key).takeIf { it >= 0 } ?: return
        fun height(at: Int) = keys.getOrNull(at)?.let { rows[it]?.size?.height }?.toFloat()
        while (true) {
            val below = height(index + 1)
            val above = height(index - 1)
            val step = when {
                below != null && shift > below / 2 -> 1
                above != null && shift < -above / 2 -> -1
                else -> break
            }
            shift -= step * height(index + step)!!
            keys.add(index + step, keys.removeAt(index))
            index += step
        }
        // Not beyond the first and the last place.
        if (index == 0) shift = shift.coerceAtLeast(0f)
        if (index == keys.lastIndex) shift = shift.coerceAtMost(0f)
        order = keys
    }

    private fun look() {
        val row = held?.let { rows[it] }?.takeIf { it.isAttached } ?: return
        val seen = row.boundsInRoot()
        val top = row.positionInRoot().y
        edge = when {
            // Wholly out of sight: on in the same direction.
            seen.isEmpty -> edge
            seen.top > top + 1 -> -1
            seen.bottom < top + row.size.height - 1 -> 1
            else -> 0
        }
    }

    /** Scrolls while the row that is held reaches out of sight. No frames are asked for while it does not. */
    suspend fun scrollAlong(scroll: ScrollState, speed: Float) {
        while (true) {
            snapshotFlow { edge }.first { it != 0 }
            var before = withFrameNanos { it }
            while (edge != 0) {
                val now = withFrameNanos { it }
                val scrolled = scroll.scrollBy(edge * speed * (now - before) / 1e9f)
                before = now
                // The finger rests on the screen while the rows go by. At the end there is nothing left to do.
                if (scrolled == 0f) edge = 0 else moveBy(scrolled)
            }
        }
    }
}

/**
 * [items] below each other, to be moved by a long press on the part of a [row] that has the
 * modifier `grip`, or by the actions `moves`, which the row gives to a screen reader. [onMove] is
 * called once a row has been let go. [scroll] is that of the surroundings, which then goes along.
 */
@Composable
fun <T> ReorderColumn(
    items: List<T>,
    key: (T) -> String,
    onMove: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    scroll: ScrollState? = null,
    row: @Composable (item: T, lifted: Boolean, grip: Modifier, moves: List<CustomAccessibilityAction>) -> Unit,
) {
    val state = remember { Reordering() }
    val haptic = LocalHapticFeedback.current
    val keys = items.map(key)
    val move by rememberUpdatedState(onMove)
    SideEffect {
        state.stored = keys
        state.rows.keys.retainAll(keys.toSet())
        if (state.held != null && state.held !in keys) state.held = null
    }
    LaunchedEffect(state.held, state.order) {
        if (state.held != null) return@LaunchedEffect
        if (state.order != keys) delay(STORING_MILLIS)
        state.order = null
    }
    val speed = with(LocalDensity.current) { SCROLL_SPEED.toPx() }
    if (scroll != null && state.held != null) LaunchedEffect(scroll) { state.scrollAlong(scroll, speed) }

    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)
    val byKey = items.associateBy(key)
    Column(modifier) {
        state.shown(keys).forEachIndexed { index, id ->
            key(id) {
                val lifted = state.held == id
                val moves = listOfNotNull(
                    CustomAccessibilityAction(up) { move(index, index - 1); true }.takeIf { index > 0 },
                    CustomAccessibilityAction(down) { move(index, index + 1); true }.takeIf { index < keys.lastIndex },
                )
                val grip = Modifier.pointerInput(id) {
                    awaitEachGesture {
                        val finger = awaitFirstDown(requireUnconsumed = false)
                        val press = awaitLongPressOrCancellation(finger.id) ?: return@awaitEachGesture
                        state.order = state.shown(state.stored)
                        state.shift = 0f
                        state.edge = 0
                        state.held = id
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        var let = false
                        try {
                            while (state.held == id) {
                                // Before anything else sees it: nothing may scroll or be tapped now.
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == press.id }
                                // The system takes a gesture away with an event that is consumed already.
                                let = change != null && !change.pressed && !change.isConsumed
                                val by = change?.positionChangeIgnoreConsumed()?.y ?: 0f
                                event.changes.forEach { it.consume() }
                                if (change == null || !change.pressed) break
                                state.moveBy(by)
                            }
                        } finally {
                            val from = state.stored.indexOf(id)
                            val to = state.shown(state.stored).indexOf(id)
                            state.held = null
                            if (let && from >= 0 && from != to) move(from, to) else state.order = null
                        }
                    }
                }
                Box(
                    Modifier
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer { translationY = if (state.held == id) state.shift else 0f }
                        .onGloballyPositioned { state.rows[id] = it },
                ) {
                    row(byKey.getValue(id), lifted, grip, moves)
                }
            }
        }
    }
}
