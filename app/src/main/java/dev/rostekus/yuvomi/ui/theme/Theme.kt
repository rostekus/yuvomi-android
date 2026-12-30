package dev.rostekus.yuvomi.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = Color(0xFF6C3AED),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE7DDFD),
    onPrimaryContainer = Color(0xFF321477),
    secondary = Color(0xFF625B71),
    onSecondary = Color.White,
    background = Color(0xFFF5F3ED),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEDEAE3),
    outline = Color(0xFFE4E0D7),
    onSurface = Color(0xFF1D1B17),
    onSurfaceVariant = Color(0xFF63615B),
    error = Color(0xFFD70015)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA78BFA),
    onPrimary = Color(0xFF241A45),
    primaryContainer = Color(0xFF38266B),
    onPrimaryContainer = Color(0xFFE7DDFD),
    secondary = Color(0xFFB4AEA5),
    onSecondary = Color(0xFF191816),
    background = Color(0xFF191816),
    surface = Color(0xFF2B2825),
    surfaceVariant = Color(0xFF37332E),
    outline = Color(0xFF47423B),
    onSurface = Color(0xFFF5F3ED),
    onSurfaceVariant = Color(0xFFB4AEA5)
)

@Composable
fun YuvomiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        shapes = Shapes(
            extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
            small = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
            medium = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
            large = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
            extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp)
        ),
        content = content
    )
}
