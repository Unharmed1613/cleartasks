package eu.cleartasks.app.ui

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick

/** Taps a button of the main screen, which is only there once the lists are loaded. */
fun ComposeTestRule.tapButton(description: String) {
    waitUntil(5_000) { onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty() }
    onNodeWithContentDescription(description).performClick()
}
