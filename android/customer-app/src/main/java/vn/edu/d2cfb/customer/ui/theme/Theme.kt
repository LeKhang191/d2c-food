package vn.edu.d2cfb.customer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AppColors = lightColorScheme(
    primary = Ink, onPrimary = Paper,
    secondary = Muted, onSecondary = Paper,
    background = Canvas, onBackground = Ink,
    surface = Paper, onSurface = Ink,
    surfaceVariant = Color(0xFFEEEEEE), onSurfaceVariant = Muted,
    outline = Line
)

private val DarkColors = darkColorScheme(
    primary = Paper, onPrimary = Ink,
    secondary = Color(0xFFBBBBBB), onSecondary = Ink,
    background = Color(0xFF101010), onBackground = Paper,
    surface = Color(0xFF1D1D1D), onSurface = Paper,
    surfaceVariant = Color(0xFF2A2A2A), onSurfaceVariant = Color(0xFFBBBBBB),
    outline = Color(0xFF555555)
)

@Composable
fun D2CFoodTheme(darkTheme: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else AppColors,
        typography = Typography, content = content)
}
