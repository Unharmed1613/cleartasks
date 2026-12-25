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
    /** The cards the tasks lie on, darker than the page in light and dark. */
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
    page = Color(0xFFFFFFFF),
    card = Color(0xFFEAF2F8),
    raised = Color(0xFFFFFFFF),
    soft = Color(0xFFD5E6F5),
    tint = Color(0xFFC3D8E9),
    action = Color(0xFF0F304A),
    onAction = Color(0xFFFFFFFF),
    heading = Color(0xFF0F304A),
    body = Color(0xFF38566E),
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
    page = Color(0xFF132431),
    card = Color(0xFF081521),
    raised = Color(0xFF142C3E),
    soft = Color(0xFF0B1F2E),
    tint = Color(0xFF23445D),
    action = Color(0xFFB6CFE3),
    onAction = Color(0xFF00070D),
    heading = Color(0xFFFFFFFF),
    body = Color(0xFFFFFFFF),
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
    val base = if (darkTheme) darkColorScheme() else lightColorScheme()
    CompositionLocalProvider(LocalClearColors provides colors) {
        val scrim = if (darkTheme) colors.onAction else colors.heading
        MaterialTheme(colorScheme = base.with(colors, scrim), content = content)
    }
}

/** Fills the Material roles from the table, so that no Material default colour shows. */
private fun ColorScheme.with(c: ClearColors, scrim: Color) = copy(
    primary = c.action,
    onPrimary = c.onAction,
    primaryContainer = c.action,
    onPrimaryContainer = c.onAction,
    inversePrimary = c.tint,
    secondary = c.mark,
    onSecondary = c.raised,
    secondaryContainer = c.tint,
    onSecondaryContainer = c.heading,
    tertiary = c.mark,
    onTertiary = c.raised,
    tertiaryContainer = c.tint,
    onTertiaryContainer = c.heading,
    background = c.page,
    onBackground = c.heading,
    surface = c.page,
    onSurface = c.heading,
    surfaceVariant = c.soft,
    onSurfaceVariant = c.body,
    surfaceTint = c.action,
    inverseSurface = c.heading,
    inverseOnSurface = c.page,
    surfaceBright = c.raised,
    surfaceDim = c.soft,
    surfaceContainerLowest = c.raised,
    surfaceContainerLow = c.raised,
    surfaceContainer = c.raised,
    surfaceContainerHigh = c.raised,
    surfaceContainerHighest = c.soft,
    outline = c.mark,
    outlineVariant = c.tint,
    error = c.error,
    onError = c.page,
    errorContainer = c.soft,
    onErrorContainer = c.error,
    scrim = scrim,
    primaryFixed = c.tint,
    primaryFixedDim = c.soft,
    onPrimaryFixed = c.heading,
    onPrimaryFixedVariant = c.body,
    secondaryFixed = c.tint,
    secondaryFixedDim = c.soft,
    onSecondaryFixed = c.heading,
    onSecondaryFixedVariant = c.body,
    tertiaryFixed = c.tint,
    tertiaryFixedDim = c.soft,
    onTertiaryFixed = c.heading,
    onTertiaryFixedVariant = c.body,
)
