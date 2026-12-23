package eu.cleartasks.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement

/** A text of Material's time picker; its resources are not part of the library's interface. */
@SuppressLint("DiscouragedApi")
private fun material(context: Context, name: String): String =
    context.getString(context.resources.getIdentifier("m3c_time_picker_$name", "string", context.packageName))

fun ComposeTestRule.timeFields(context: Context) = onAllNodes(
    hasSetTextAction() and (
        hasContentDescription(material(context, "hour_text_field"), substring = true) or
            hasContentDescription(material(context, "minute_text_field"), substring = true)
        ),
)

fun ComposeTestRule.toTyping(context: Context) {
    onNode(hasContentDescription(material(context, "toggle_keyboard"))).performClick()
    waitForIdle()
}

fun ComposeTestRule.typingToggle(context: Context) =
    onNode(hasContentDescription(material(context, "toggle_keyboard")))

fun ComposeTestRule.clockToggle(context: Context) =
    onNode(hasContentDescription(material(context, "toggle_touch")))

/** Types 18:37, in the 12 or 24 hour form of the device. */
fun ComposeTestRule.type1837(context: Context) {
    val whole = DateFormat.is24HourFormat(context)
    timeFields(context)[0].performTextReplacement(if (whole) "18" else "6")
    timeFields(context)[1].performTextReplacement("37")
    if (!whole) onNode(hasText(material(context, "pm"))).performClick()
    waitForIdle()
}
