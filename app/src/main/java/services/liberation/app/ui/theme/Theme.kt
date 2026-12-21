package services.liberation.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF0F0F17)
val SurfaceDark = Color(0xFF181826)
val SurfaceVariantDark = Color(0xFF232336)
val AccentOrange = Color(0xFFF27A4B)
val ZcashGold = Color(0xFFF4B728)
val SuccessGreen = Color(0xFF2ECC71)
val ErrorRed = Color(0xFFFF6B6B)
val WarningYellow = Color(0xFFF1C40F)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFFA6A6BE)

private val LiberationColorScheme = darkColorScheme(
    primary = AccentOrange,
    onPrimary = Color.White,
    secondary = AccentOrange,
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = TextSecondary,
    error = ErrorRed,
    onError = Color.White,
)

@Composable
fun LiberationTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LiberationColorScheme,
        content = content,
    )
}
