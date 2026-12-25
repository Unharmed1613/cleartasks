package eu.cleartasks.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eu.cleartasks.app.R
import eu.cleartasks.app.core.SwipeAction
import eu.cleartasks.app.ui.theme.clearColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long a row that has been swiped away waits for its task to go before it slides back. */
private const val STAY_AWAY_MILLIS = 300L

/**
 * A task row that can be swiped. [right] and [left] are directions on the screen, whatever the
 * layout's direction is. [done] says whether the task is done, so that [SwipeAction.DONE] opens it.
 */
@Composable
fun SwipeRow(
    right: SwipeAction,
    left: SwipeAction,
    done: Boolean,
    onAction: (SwipeAction) -> Unit,
    modifier: Modifier = Modifier,
    place: CardPlace = CardPlace(),
    content: @Composable () -> Unit,
) {
    // Not saved: a task brought back by undo would still be swiped away.
    val state = remember {
        SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, positionalThreshold = { it / 2 })
    }
    val scope = rememberCoroutineScope()
    val leftToRight = LocalLayoutDirection.current == LayoutDirection.Ltr
    val fromStart = if (leftToRight) right else left
    val fromEnd = if (leftToRight) left else right
    fun actionOf(direction: SwipeToDismissBoxValue) = when (direction) {
        SwipeToDismissBoxValue.StartToEnd -> fromStart
        SwipeToDismissBoxValue.EndToStart -> fromEnd
        SwipeToDismissBoxValue.Settled -> SwipeAction.NONE
    }
    val currentAction by rememberUpdatedState(onAction)
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            Behind(
                action = actionOf(state.dismissDirection),
                done = done,
                atStart = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd,
                place = place,
            )
        },
        modifier = modifier,
        enableDismissFromStartToEnd = fromStart != SwipeAction.NONE,
        enableDismissFromEndToStart = fromEnd != SwipeAction.NONE,
        gesturesEnabled = fromStart != SwipeAction.NONE || fromEnd != SwipeAction.NONE,
        onDismiss = { direction ->
            val action = actionOf(direction)
            if (action != SwipeAction.NONE) currentAction(action)
            scope.launch {
                delay(STAY_AWAY_MILLIS)
                state.reset()
            }
        },
    ) {
        content()
    }
}

/** What shows behind the row while it moves, on the side that it leaves free. */
@Composable
private fun Behind(action: SwipeAction, done: Boolean, atStart: Boolean, place: CardPlace) {
    if (action == SwipeAction.NONE) return
    val deletes = action == SwipeAction.DELETE
    val label = when {
        deletes -> R.string.delete
        done -> R.string.reopen
        else -> R.string.checked_off
    }
    val color = if (deletes) clearColors.raised else clearColors.heading
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(CARD_MARGIN)
            .background(if (deletes) clearColors.error else clearColors.tint, place.shape())
            .padding(horizontal = 20.dp)
            // Nothing a screen reader could reach; it has the actions of the row.
            .clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(8.dp, if (atStart) Alignment.Start else Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(if (deletes) R.drawable.ic_delete else R.drawable.ic_check),
            contentDescription = null,
            tint = color,
        )
        Text(
            text = stringResource(label),
            color = color,
            overflow = TextOverflow.Ellipsis,
            maxLines = 1,
            style = MaterialTheme.typography.titleSmall,
        )
    }
}
