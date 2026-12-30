package dev.rostekus.yuvomi.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Per-module accent colours that stay readable in both light and dark mode. */
data class Accents(
    val calendar: Color, val tasks: Color, val meals: Color, val shopping: Color, val notes: Color,
    val calendarContainer: Color, val tasksContainer: Color, val mealsContainer: Color, val shoppingContainer: Color, val notesContainer: Color
)

private val LightAccents = Accents(
    calendar = Color(0xFF0B6E99), tasks = Color(0xFF1B7F46), meals = Color(0xFFC2410C), shopping = Color(0xFFB4236B), notes = Color(0xFF4A5F8A),
    calendarContainer = Color(0xFFD9EEF8), tasksContainer = Color(0xFFDCF3E4), mealsContainer = Color(0xFFFCE6D9), shoppingContainer = Color(0xFFF9DDEA), notesContainer = Color(0xFFE0E6F3)
)
private val DarkAccents = Accents(
    calendar = Color(0xFF6FC3EA), tasks = Color(0xFF7DD79C), meals = Color(0xFFFFA070), shopping = Color(0xFFF08DBA), notes = Color(0xFF9DB4E0),
    calendarContainer = Color(0xFF12394B), tasksContainer = Color(0xFF16402A), mealsContainer = Color(0xFF4A2412), shoppingContainer = Color(0xFF4C1B34), notesContainer = Color(0xFF263250)
)

val LocalAccents = staticCompositionLocalOf { LightAccents }

val MaterialTheme.accents: Accents
    @Composable get() = LocalAccents.current

private val LightColors = lightColorScheme(
    primary = Color(0xFF6C3AED),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9DFFE),
    onPrimaryContainer = Color(0xFF2A0F6B),
    secondary = Color(0xFF625B71),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8E0F0),
    onSecondaryContainer = Color(0xFF1E1830),
    tertiary = Color(0xFF0B6E99),
    background = Color(0xFFF7F5F0),
    onBackground = Color(0xFF1D1B17),
    surface = Color(0xFFF7F5F0),
    onSurface = Color(0xFF1D1B17),
    surfaceVariant = Color(0xFFEAE6DE),
    onSurfaceVariant = Color(0xFF5F5C55),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFF1EEE7),
    surfaceContainerHigh = Color(0xFFEBE8E0),
    surfaceContainerHighest = Color(0xFFE5E1D8),
    outline = Color(0xFF8C887F),
    outlineVariant = Color(0xFFE2DED5),
    error = Color(0xFFD70015)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB69CFF),
    onPrimary = Color(0xFF2A1560),
    primaryContainer = Color(0xFF3F2A7A),
    onPrimaryContainer = Color(0xFFE9DFFE),
    secondary = Color(0xFFC9C2D6),
    onSecondary = Color(0xFF312B3F),
    secondaryContainer = Color(0xFF433D52),
    onSecondaryContainer = Color(0xFFE8E0F0),
    tertiary = Color(0xFF6FC3EA),
    background = Color(0xFF151413),
    onBackground = Color(0xFFF1EEE7),
    surface = Color(0xFF151413),
    onSurface = Color(0xFFF1EEE7),
    surfaceVariant = Color(0xFF38342F),
    onSurfaceVariant = Color(0xFFB9B3A9),
    surfaceContainerLowest = Color(0xFF100F0E),
    surfaceContainerLow = Color(0xFF1F1D1B),
    surfaceContainer = Color(0xFF252321),
    surfaceContainerHigh = Color(0xFF2F2C29),
    surfaceContainerHighest = Color(0xFF3A3733),
    outline = Color(0xFF8F897F),
    outlineVariant = Color(0xFF45413B),
    error = Color(0xFFFF6B7A)
)

private val YuvomiTypography = Typography().let { base ->
    base.copy(
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    )
}

@Composable
fun YuvomiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    CompositionLocalProvider(LocalAccents provides if (darkTheme) DarkAccents else LightAccents) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = YuvomiTypography,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(10.dp),
                small = RoundedCornerShape(14.dp),
                medium = RoundedCornerShape(20.dp),
                large = RoundedCornerShape(26.dp),
                extraLarge = RoundedCornerShape(32.dp)
            ),
            content = content
        )
    }
}
