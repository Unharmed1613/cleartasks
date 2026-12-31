package eu.cleartasks.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import kotlinx.coroutines.awaitCancellation

/**
 * Keeps the keyboard away from [content]. Android opens it when it likes and Compose does not wait
 * for it: the sheet moves while a test taps, and the tap lands on something else.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WithoutKeyboard(content: @Composable () -> Unit) =
    InterceptPlatformTextInput({ _, _ -> awaitCancellation() }, content)
