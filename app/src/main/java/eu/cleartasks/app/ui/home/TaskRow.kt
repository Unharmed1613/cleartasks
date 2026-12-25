package eu.cleartasks.app.ui.home

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.cleartasks.app.R
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.subtaskCount
import eu.cleartasks.app.ui.ColorDot
import eu.cleartasks.app.ui.theme.clearColors

internal val CARD_MARGIN = PaddingValues(horizontal = 12.dp)

/** Where a row lies on the card it shares with its neighbours: only the ends of a card are round. */
data class CardPlace(val first: Boolean = true, val last: Boolean = true)

@Composable
internal fun CardPlace.shape(): Shape {
    val top by animateDpAsState(if (first) 16.dp else 0.dp)
    val bottom by animateDpAsState(if (last) 16.dp else 0.dp)
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

/**
 * One task: the circle that checks it off or opens it again, and beside it the text, which opens
 * the task while it is not done.
 * A screen reader finds [onDelete] among the actions of the text, and [onMoveUp] and [onMoveDown]
 * where they are given. A row that is [lifted] is held by the finger.
 * [due] is the due date as written, [listName] and [listColor] the list where rows of several
 * lists are mixed, [noteLine] what stands below the title in place of the note's first line.
 * [place] is where the row lies on its card.
 * [unfolded] says whether the subtasks show, which [onUnfold] changes; [onTag] gets the tag that was tapped.
 */
@Composable
fun TaskRow(
    task: Task,
    due: String?,
    overdue: Boolean,
    listName: String?,
    onToggle: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    listColor: ListColor? = null,
    noteLine: String? = null,
    lifted: Boolean = false,
    place: CardPlace = CardPlace(),
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null,
    unfolded: Boolean = false,
    onUnfold: () -> Unit = {},
    onToggleSubtask: (Subtask) -> Unit = {},
    onTag: (String) -> Unit = {},
) {
    val done = task.completedAt != null
    val actions = listOf(R.string.move_up to onMoveUp, R.string.move_down to onMoveDown, R.string.delete to onDelete)
        .mapNotNull { (label, act) -> act?.let { CustomAccessibilityAction(stringResource(label)) { it(); true } } }
    val elevation by animateDpAsState(if (lifted) 6.dp else 0.dp)
    Surface(
        modifier = modifier.fillMaxWidth().padding(CARD_MARGIN),
        // Held by the finger, it is a card of its own that stands out from the one below.
        shape = (if (lifted) CardPlace() else place).shape(),
        color = if (lifted) clearColors.raised else clearColors.card,
        shadowElevation = elevation,
    ) {
        Column {
            Row {
                CheckCircle(task.title, done, onToggle)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        // A done task cannot be edited; its lines are still read as one.
                        .then(
                            if (done) Modifier.semantics(mergeDescendants = true) {}
                            else Modifier.clickable(role = Role.Button, onClick = onOpen),
                        )
                        .semantics { customActions = actions }
                        .padding(start = 4.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (done) clearColors.body else clearColors.heading,
                            textDecoration = if (done) TextDecoration.LineThrough else null,
                        )
                        if (task.tags.isNotEmpty()) TagLine(task.tags, onTag)
                        val firstLine = task.note.lineSequence().firstOrNull { it.isNotBlank() }
                        (noteLine ?: firstLine)?.let { line ->
                            Text(
                                text = line.trim(),
                                modifier = Modifier.padding(top = 2.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = clearColors.body,
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 1,
                            )
                        }
                        val count = task.subtaskCount
                        if (due != null || listName != null || count != null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (due != null || listName != null) {
                                    Box(Modifier.weight(1f, fill = false)) {
                                        DueLine(due, overdue, listName, listColor, task.recurrence != null)
                                    }
                                }
                                if (count != null) CountButton(
                                    count = count,
                                    unfolded = unfolded,
                                    onUnfold = onUnfold,
                                    // In line with the title where nothing stands before it.
                                    modifier = Modifier.padding(start = if (due == null && listName == null) 0.dp else 8.dp),
                                )
                            }
                        }
                    }
                    if (task.important) {
                        Icon(
                            painter = painterResource(R.drawable.ic_star),
                            contentDescription = stringResource(R.string.important),
                            modifier = Modifier.padding(start = 8.dp).size(20.dp),
                            tint = clearColors.mark,
                        )
                    }
                }
            }
            if (unfolded) SubtaskRows(task.subtasks, locked = done, onToggleSubtask)
        }
    }
}

@Composable
private fun TagLine(tags: List<String>, onTag: (String) -> Unit) {
    FlowRow(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tags.forEach { tag ->
            Text(
                text = "#$tag",
                modifier = Modifier.clickable(role = Role.Button) { onTag(tag) },
                style = MaterialTheme.typography.bodyMedium,
                color = clearColors.mark,
            )
        }
    }
}

@Composable
private fun DueLine(due: String?, overdue: Boolean, listName: String?, listColor: ListColor?, repeats: Boolean) {
    val style = MaterialTheme.typography.bodyMedium
    val dueParts = listOfNotNull(stringResource(R.string.overdue).takeIf { overdue }, due)
    val parts = dueParts + listOfNotNull(listName)
    val part = @Composable { index: Int, modifier: Modifier ->
        // The separator stays with the word before it, so that no line starts with one.
        val separated = index < parts.lastIndex || repeats
        Text(
            text = if (separated) "${parts[index]} ·" else parts[index],
            modifier = modifier,
            style = style,
            // By position: a list may be named like a part of the due date.
            color = if (overdue && index < dueParts.size) clearColors.error else clearColors.body,
        )
    }
    // Wraps as a whole, so that large text does not cut anything off.
    FlowRow(
        modifier = Modifier.padding(top = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(parts.size - 1) { part(it, Modifier) }
        // The last part and the repeat sign wrap together, so that the sign never stands alone.
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The name of the list is always the last part.
            if (listName != null && listColor != null) ColorDot(listColor)
            if (parts.isNotEmpty()) part(parts.lastIndex, Modifier.weight(1f, fill = false))
            if (repeats) {
                Icon(
                    painter = painterResource(R.drawable.ic_repeat),
                    contentDescription = stringResource(R.string.repeats),
                    modifier = Modifier.size(with(LocalDensity.current) { style.lineHeight.toDp() }),
                    tint = clearColors.body,
                )
            }
        }
    }
}

/** A circle that is a checkbox named after its task, on a target of 56 dp. */
@Composable
private fun CheckCircle(title: String, done: Boolean, onToggle: () -> Unit) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .toggleable(
                value = done,
                interactionSource = null,
                indication = ripple(),
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            )
            .semantics { contentDescription = title },
        contentAlignment = Alignment.Center,
    ) {
        CircleMark(done, 24.dp)
    }
}

@Composable
internal fun CircleMark(done: Boolean, size: Dp) {
    val ring = clearColors.mark
    val tick = clearColors.card
    Canvas(Modifier.size(size)) {
        val line = 2.dp.toPx()
        if (!done) {
            drawCircle(ring, radius = (this.size.minDimension - line) / 2, style = Stroke(line))
        } else {
            drawCircle(ring)
            val path = Path().apply {
                val at = { x: Float, y: Float -> Offset(this@Canvas.size.width * x, this@Canvas.size.height * y) }
                at(0.28f, 0.52f).let { moveTo(it.x, it.y) }
                at(0.44f, 0.68f).let { lineTo(it.x, it.y) }
                at(0.73f, 0.36f).let { lineTo(it.x, it.y) }
            }
            drawPath(path, tick, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}
