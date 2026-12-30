package eu.cleartasks.app.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import eu.cleartasks.app.core.SectionOfTasks
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.arrangedAs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** How near the finger has to be to the edge of the list for it to scroll. */
private val SCROLL_ZONE = 72.dp

/** How far the list scrolls in a second with the finger right at the edge. */
private val SCROLL_SPEED = 900.dp

/** How long the order that was dropped is shown while it is not stored yet. */
private const val STORING_MILLIS = 1_000L

/**
 * Puts the open tasks of a list into the user's own order: a long press lifts a row, which then
 * follows the finger among the tasks of its group, the important ones or the others. In a list
 * that is sorted in another way, dropping it elsewhere makes the order the user's own.
 */
@Stable
internal class Dragging(
    private val list: LazyListState,
    private val scope: CoroutineScope,
    private val haptic: HapticFeedback,
    /** Puts a task next to its neighbour, below or above it. */
    private val move: (id: Long, neighbour: Long, below: Boolean) -> Unit,
) {
    /** The task that is held. */
    var held by mutableStateOf<Long?>(null)
        private set

    /** The order as it is shown from the start of a drag until it is stored. */
    private var order by mutableStateOf<List<Long>?>(null)

    /** The open tasks as stored. */
    private var stored by mutableStateOf(emptyList<Task>())

    /** The list is not in the user's own order yet. */
    private var switches = false

    /** The task that was lifted last, and the one it has passed last. */
    private var lifted: Long? = null
    private var beside: Long? = null

    /** The task whose move is about to switch the order of the list. */
    private var switching: Long? = null

    private var heldImportant = false
    private var finger by mutableFloatStateOf(0f)

    /** Where the finger holds the row, from its top. */
    private var grip = 0f
    private var fingerHasMoved by mutableStateOf(false)

    /** The row that was let go slides into its place. */
    private var dropped by mutableStateOf<Long?>(null)
    private val rest = Animatable(0f)

    fun arranged(open: List<Task>): List<Task> = order?.let { open.arrangedAs(it, held) } ?: open

    fun arrangedSections(sections: List<SectionOfTasks>): List<SectionOfTasks> =
        order?.let { sections.arrangedAs(it, held, lifted, beside) } ?: sections

    /**
     * Tells which tasks there are now, and whether the list [switches] to the user's own order with a
     * move. The drag ends if the task that is held is not what it was.
     */
    fun update(open: List<Task>, switches: Boolean) {
        stored = open
        this.switches = switches
        if (held != null && open.none { it.id == held && it.important == heldImportant }) cancel()
        // What has come has its place now, whatever the row that is held passes next.
        if (held != null) order = arranged(open).map { it.id }
    }

    private fun group(important: Boolean): List<Long> =
        arranged(stored).filter { it.important == important }.map { it.id }

    /** The task that [task] could change places with. */
    fun neighbour(task: Task, below: Boolean): Long? {
        val group = group(task.important)
        val index = group.indexOf(task.id).takeIf { it >= 0 } ?: return null
        return group.getOrNull(if (below) index + 1 else index - 1)
    }

    private var stepped: Long? = null

    /** One place up or down, for a screen reader. */
    fun step(task: Task, below: Boolean) {
        val neighbour = neighbour(task, below) ?: return
        stepped = task.id
        if (switches) switching = task.id
        move(task.id, neighbour, below)
    }

    /** The task that has just made a step, told once. */
    fun takeStepped(): Long? = stepped.also { stepped = null }

    /** The task that has just switched the order, and where its row is; told once. */
    fun takeSwitching(): Pair<Long, Int>? =
        switching.also { switching = null }?.let { id -> item(id)?.let { id to it.offset } }

    // Offsets are those of the list's items: 0 is where the first one starts.

    private fun item(id: Long?) = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }

    /** Lifts the row at [y] of the list; false if there is none that could be moved. */
    fun start(y: Float): Boolean {
        val at = y + list.layoutInfo.viewportStartOffset
        val item = list.layoutInfo.visibleItemsInfo.firstOrNull { at >= it.offset && at < it.offset + it.size }
        val task = stored.firstOrNull { it.id == item?.key } ?: return false
        order = arranged(stored).map { it.id }
        heldImportant = task.important
        grip = at - item!!.offset
        finger = at
        fingerHasMoved = false
        dropped = null
        lifted = task.id
        beside = null
        switching = null
        held = task.id
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        return true
    }

    fun moveTo(y: Float) {
        val at = y + list.layoutInfo.viewportStartOffset
        if (at != finger) fingerHasMoved = true
        finger = at
        settle()
    }

    /** Where the top of the row is that is held: at the finger, but never outside its group. */
    private fun top(size: Int): Float {
        val group = group(heldImportant)
        val first = item(group.firstOrNull())
        val last = item(group.lastOrNull())
        var top = finger - grip
        if (last != null) top = top.coerceAtMost((last.offset + last.size - size).toFloat())
        if (first != null) top = top.coerceAtLeast(first.offset.toFloat())
        return top
    }

    /** How far the row of [id] is from its place in the list. */
    fun shift(id: Long): Float = when (id) {
        held -> item(id)?.let { top(it.size) - it.offset } ?: 0f
        dropped -> rest.value
        else -> 0f
    }

    /** Lets the row that is held change places with those whose middle it has passed. */
    private fun settle() {
        val id = held ?: return
        val group = group(heldImportant)
        val rows = list.layoutInfo.visibleItemsInfo.filter { it.key in group }
        // Not measured since the last change: the next frame will do.
        if (rows.map { it.key } != group.filter { task -> rows.any { it.key == task } }) return
        val index = rows.indexOfFirst { it.key == id }.takeIf { it >= 0 } ?: return
        val top = top(rows[index].size)
        val bottom = top + rows[index].size
        val passed = rows.drop(index + 1).lastOrNull { bottom > it.offset + it.size / 2f }
            ?: rows.take(index).firstOrNull { top < it.offset + it.size / 2f }
            ?: return
        val below = passed.index > rows[index].index
        val ids = (arranged(stored).map { it.id } - id).toMutableList()
        ids.add(ids.indexOf(passed.key as Long) + if (below) 1 else 0, id)
        beside = passed.key as Long
        order = ids
    }

    /**
     * How deep the finger is in the [zone] at an edge behind which the group goes on: from -1 at the
     * top to 1 at the bottom, 0 outside.
     */
    private fun depth(zone: Float): Float {
        if (!fingerHasMoved) return 0f
        val end = (list.layoutInfo.viewportEndOffset - list.layoutInfo.afterContentPadding).toFloat()
        val group = group(heldImportant)
        val first = item(group.firstOrNull())
        val last = item(group.lastOrNull())
        return when {
            finger < zone && (first == null || first.offset < 0) -> (finger - zone) / zone
            finger > end - zone && (last == null || last.offset + last.size > end) -> (finger - end + zone) / zone
            else -> 0f
        }.coerceIn(-1f, 1f)
    }

    /** Scrolls while the finger is near an edge. No frames are asked for while it is not. */
    suspend fun scrollAlong(zone: Float, speed: Float) {
        while (true) {
            snapshotFlow { depth(zone) }.first { it != 0f }
            var before = withFrameNanos { it }
            while (depth(zone) != 0f) {
                val now = withFrameNanos { it }
                list.scrollBy(depth(zone) * speed * (now - before) / 1e9f)
                before = now
            }
        }
    }

    /** Settles again whenever the list has been measured: rows have moved under the finger. */
    suspend fun settleAlong() = snapshotFlow { list.layoutInfo }.collect { if (fingerHasMoved) settle() }

    fun drop() {
        val id = held ?: return
        val group = group(heldImportant)
        val index = group.indexOf(id)
        val shift = shift(id)
        held = null
        dropped = id
        scope.launch {
            rest.snapTo(shift)
            rest.animateTo(0f)
            if (dropped == id) dropped = null
        }
        // Back where it was: a list that is sorted in another way must stay so.
        if (order == stored.map { it.id }) return
        if (switches) switching = id
        if (index > 0) move(id, group[index - 1], true) else group.getOrNull(1)?.let { move(id, it, false) }
    }

    fun cancel() {
        held = null
        order = null
    }

    /** Shows the stored order again once it is the one that was dropped. */
    suspend fun forgetOrder() {
        val shown = order ?: return
        withTimeoutOrNull(STORING_MILLIS) { snapshotFlow { stored.map { it.id } }.first { it == shown } }
        order = null
    }
}

/** The dragging in a list with the [open] tasks. */
@Composable
internal fun rememberDragging(
    list: LazyListState,
    open: List<Task>,
    switches: Boolean,
    move: (id: Long, neighbour: Long, below: Boolean) -> Unit,
): Dragging {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val dragging = remember(list) { Dragging(list, scope, haptic, move) }
    SideEffect { dragging.update(open, switches) }
    val zone = with(LocalDensity.current) { SCROLL_ZONE.toPx() }
    val speed = with(LocalDensity.current) { SCROLL_SPEED.toPx() }
    LaunchedEffect(dragging, dragging.held != null) {
        if (dragging.held == null) {
            dragging.forgetOrder()
        } else {
            launch { dragging.settleAlong() }
            dragging.scrollAlong(zone, speed)
        }
    }
    return dragging
}

/** On the list, whose rows a long press lifts. */
internal fun Modifier.dragsTasks(dragging: Dragging): Modifier = pointerInput(dragging) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
        if (!dragging.start(press.position.y)) return@awaitEachGesture
        var let = false
        try {
            while (true) {
                // Before the rows and the list see it: neither may open, swipe or scroll now.
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == press.id }
                // The system takes a gesture away with an event that is consumed already.
                let = change != null && !change.pressed && !change.isConsumed
                event.changes.forEach { it.consume() }
                if (change == null || !change.pressed) break
                dragging.moveTo(change.position.y)
            }
        } finally {
            if (let) dragging.drop() else dragging.cancel()
        }
    }
}
