package eu.cleartasks.app.ui

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.R
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.ui.theme.ClearColors
import eu.cleartasks.app.ui.theme.ClearTasksTheme
import eu.cleartasks.app.ui.theme.clearColors
import eu.cleartasks.app.ui.theme.color
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The widget takes its colours from the resources, the screens theirs from the theme. */
@RunWith(AndroidJUnit4::class)
class ColorsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun theLightResourcesAreTheLightTheme() = compare(dark = false)

    @Test
    fun theDarkResourcesAreTheDarkTheme() = compare(dark = true)

    @Test
    fun theColoursAreThoseOfTheTemplate() {
        val (light, dark) = themes { clearColors }
        assertEquals(
            listOf(0xFFF7F9FB, 0xFFEEF2F5, 0xFFFFFFFF, 0xFFE0E7EC).map { Color(it) },
            light.run { listOf(page, card, raised, soft) },
        )
        assertEquals(
            listOf(0xFF0D1216, 0xFF151B20, 0xFF1D252B, 0xFF283239).map { Color(it) },
            dark.run { listOf(page, card, raised, soft) },
        )
    }

    @Test
    fun theMainButtonIsNavyAndFieldsHaveAGreyFrame() {
        val (light, dark) = themes { MaterialTheme.colorScheme }
        assertEquals(Color(0xFF0F304A), light.primaryContainer)
        assertEquals(Color(0xFF6C7A85), light.outline)
        assertEquals(Color(0xFF7F8D97), dark.outline)
    }

    /** What [read] gives in the light theme and in the dark one. */
    private fun <T : Any> themes(read: @Composable () -> T): Pair<T, T> {
        lateinit var light: T
        lateinit var dark: T
        compose.setContent {
            ClearTasksTheme(darkTheme = false) { light = read() }
            ClearTasksTheme(darkTheme = true) { dark = read() }
        }
        compose.waitForIdle()
        return light to dark
    }

    private fun compare(dark: Boolean) {
        lateinit var theme: ClearColors
        lateinit var lists: Map<ListColor, Color>
        compose.setContent {
            ClearTasksTheme(darkTheme = dark) {
                theme = clearColors
                lists = ListColor.entries.associateWith { it.color() }
            }
        }
        compose.waitForIdle()
        val night = if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        val themed = context.createConfigurationContext(
            Configuration(context.resources.configuration).apply {
                uiMode = uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or night
            },
        )

        val expected = mapOf(
            R.color.page to theme.page,
            R.color.raised to theme.raised,
            R.color.heading to theme.heading,
            R.color.body to theme.body,
            R.color.mark to theme.mark,
            R.color.error to theme.error,
            R.color.list_red to lists.getValue(ListColor.RED),
            R.color.list_orange to lists.getValue(ListColor.ORANGE),
            R.color.list_yellow to lists.getValue(ListColor.YELLOW),
            R.color.list_green to lists.getValue(ListColor.GREEN),
            R.color.list_teal to lists.getValue(ListColor.TEAL),
            R.color.list_blue to lists.getValue(ListColor.BLUE),
            R.color.list_purple to lists.getValue(ListColor.PURPLE),
            R.color.list_pink to lists.getValue(ListColor.PINK),
        )

        val names = context.resources::getResourceEntryName
        assertEquals(
            expected.entries.associate { (id, color) -> names(id) to color.toArgb() },
            expected.keys.associate { id -> names(id) to themed.getColor(id) },
        )
    }
}
