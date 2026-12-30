package eu.cleartasks.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import eu.cleartasks.app.core.ListColor

/** The app's colour roles. No other colours are used. */
@Immutable
data class ClearColors(
    /** Screen background. */
    val page: Color,
    /** The cards the tasks lie on: darker than the page in light, lighter than it in dark. */
    val card: Color,
    /** Sheets, dialogs. */
    val raised: Color,
    /** Quiet areas. */
    val soft: Color,
    /** Selected chips. */
    val tint: Color,
    /** Buttons. */
    val action: Color,
    val onAction: Color,
    /** Titles. */
    val heading: Color,
    /** Dates and additions. */
    val body: Color,
    /** Tabs and links. */
    val mark: Color,
    /** Overdue. */
    val error: Color,
    /** The dots of the lists. */
    val lists: Map<ListColor, Color>,
)

private val LightColors = ClearColors(
    page = Color(0xFFF7F9FB),
    card = Color(0xFFEEF2F5),
    raised = Color(0xFFFFFFFF),
    soft = Color(0xFFE0E7EC),
    tint = Color(0xFFC3D8E9),
    action = Color(0xFF0F304A),
    onAction = Color(0xFFFFFFFF),
    heading = Color(0xFF16222C),
    body = Color(0xFF47545E),
    mark = Color(0xFF2D628C),
    error = Color(0xFFA4161A),
    lists = mapOf(
        ListColor.RED to Color(0xFFC62828),
        ListColor.ORANGE to Color(0xFFC75300),
        ListColor.YELLOW to Color(0xFF8F6B00),
        ListColor.GREEN to Color(0xFF2E7D32),
        ListColor.TEAL to Color(0xFF00796B),
        ListColor.BLUE to Color(0xFF1F6FC4),
        ListColor.PURPLE to Color(0xFF7B3FB5),
        ListColor.PINK to Color(0xFFB8337A),
    ),
)

private val DarkColors = ClearColors(
    page = Color(0xFF0D1216),
    card = Color(0xFF151B20),
    raised = Color(0xFF1D252B),
    soft = Color(0xFF283239),
    tint = Color(0xFF23445D),
    action = Color(0xFFB6CFE3),
    onAction = Color(0xFF00070D),
    heading = Color(0xFFEEF2F5),
    body = Color(0xFFC5CDD3),
    mark = Color(0xFF8FB9DC),
    error = Color(0xFFFFB4AB),
    lists = mapOf(
        ListColor.RED to Color(0xFFFF8A80),
        ListColor.ORANGE to Color(0xFFFFB074),
        ListColor.YELLOW to Color(0xFFFFD95A),
        ListColor.GREEN to Color(0xFF81D087),
        ListColor.TEAL to Color(0xFF5CD6C6),
        ListColor.BLUE to Color(0xFF82B8FF),
        ListColor.PURPLE to Color(0xFFCBA0FF),
        ListColor.PINK to Color(0xFFFF9CCB),
    ),
)

private val LocalClearColors = staticCompositionLocalOf { LightColors }

val clearColors: ClearColors
    @Composable @ReadOnlyComposable get() = LocalClearColors.current

@Composable @ReadOnlyComposable
fun ListColor.color(): Color = clearColors.lists.getValue(this)

@Composable
fun ClearTasksTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColors else LightColors
    val base = if (darkTheme) ClearDark else ClearLight
    CompositionLocalProvider(LocalClearColors provides colors) {
        val scrim = if (darkTheme) colors.onAction else colors.heading
        MaterialTheme(colorScheme = base.with(colors, scrim), content = content)
    }
}

/**
 * Where the app differs from the template [ClearLight] and [ClearDark]: main buttons keep the strong color, as there
 * are no active cards; chosen chips are tinted; sheets, dialogs and menus are all [ClearColors.raised].
 */
private fun ColorScheme.with(c: ClearColors, scrim: Color) = copy(
    primaryContainer = c.action,
    onPrimaryContainer = c.onAction,
    secondaryContainer = c.tint,
    onSecondaryContainer = c.heading,
    surfaceContainerLowest = c.raised,
    surfaceContainerLow = c.raised,
    surfaceContainer = c.raised,
    surfaceContainerHigh = c.raised,
    scrim = scrim,
)
