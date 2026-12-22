package eu.cleartasks.app.ui

import androidx.compose.ui.unit.LayoutDirection

/** How far the arrow is turned: along the reading direction while folded, else down. */
internal fun chevronRotation(unfolded: Boolean, direction: LayoutDirection): Float = when {
    !unfolded -> 0f
    direction == LayoutDirection.Ltr -> 90f
    // The mirrored arrow points left, so it turns the other way to point down.
    else -> -90f
}
