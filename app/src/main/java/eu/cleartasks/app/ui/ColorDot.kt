package eu.cleartasks.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.ui.theme.color

/**
 * The colour of a list, beside its name. A screen reader says nothing about it: it only repeats
 * what the name says.
 */
@Composable
fun ColorDot(color: ListColor, modifier: Modifier = Modifier, size: Dp = 10.dp) {
    Spacer(modifier.size(size).background(color.color(), CircleShape).testTag(colorDotTag(color)))
}

/** Tests find the dot by this; it has nothing else to be found by. */
internal fun colorDotTag(color: ListColor) = "dot ${color.name}"
