package eu.cleartasks.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import eu.cleartasks.app.ui.edit.ListChevron
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The arrow beside the list of a task, as it is drawn. */
@RunWith(AndroidJUnit4::class)
class ListChevronTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun itPointsDownFromLeftToRight() = assertPointsDown(LayoutDirection.Ltr)

    @Test
    fun itPointsDownFromRightToLeft() = assertPointsDown(LayoutDirection.Rtl)

    private fun assertPointsDown(direction: LayoutDirection) {
        compose.setContent {
            CompositionLocalProvider(
                LocalLayoutDirection provides direction,
                LocalContentColor provides Color.Black,
            ) {
                Box(Modifier.testTag("chevron").background(Color.White)) { ListChevron() }
            }
        }

        val pixels = compose.onNodeWithTag("chevron").captureToImage().toPixelMap()
        val rows = (0 until pixels.height).mapNotNull { y ->
            val ink = (0 until pixels.width).filter { x -> pixels[x, y].red < 0.5f }
            if (ink.isEmpty()) null else ink.last() - ink.first()
        }

        // A down arrow is wide at the top and comes to its point at the bottom.
        assertTrue("top ${rows.first()}, bottom ${rows.last()}", rows.first() > rows.last() * 2)
    }
}
