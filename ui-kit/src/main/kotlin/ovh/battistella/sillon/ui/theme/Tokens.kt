package ovh.battistella.sillon.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ovh.battistella.sillon.data.settings.ThemeAccent
import ovh.battistella.sillon.ui.kit.FlatIndication

object Brand {
    val Vinyl = Color(0xFF15120F)
    val Groove = Color(0xFF2A241E)
    val Sleeve = Color(0xFFF6EFE4)
    val Label = Color(0xFFE8A33D)
    val Rust = Color(0xFFC2552B)
}

private object Stone {
    val S50 = Color(0xFFFAFAF9)
    val S100 = Color(0xFFF5F5F4)
    val S200 = Color(0xFFE7E5E4)
    val S400 = Color(0xFFA8A29E)
    val S500 = Color(0xFF78716C)
    val S600 = Color(0xFF57534E)
    val S700 = Color(0xFF44403C)
    val S800 = Color(0xFF292524)
    val S900 = Color(0xFF1C1917)
    val S950 = Color(0xFF0C0A09)
}

private val LightColors = lightColorScheme(
    background = Color.White,
    onBackground = Stone.S950,
    surface = Color.White,
    onSurface = Stone.S950,
    surfaceVariant = Stone.S100,
    onSurfaceVariant = Stone.S600,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Stone.S50,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Stone.S100,
    surfaceContainerHighest = Stone.S200,
    secondary = Color(0xFFA0401C),
    onSecondary = Color.White,
    secondaryContainer = Stone.S200,
    onSecondaryContainer = Stone.S900,
    tertiary = Stone.S600,
    onTertiary = Color.White,
    tertiaryContainer = Stone.S200,
    onTertiaryContainer = Stone.S900,
    outline = Stone.S500,
    outlineVariant = Stone.S200,
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEF2F2),
    onErrorContainer = Color(0xFF991B1B),
    inverseSurface = Stone.S900,
    inverseOnSurface = Stone.S50,
)

private val DarkColors = darkColorScheme(
    background = Stone.S950,
    onBackground = Stone.S50,
    surface = Stone.S950,
    onSurface = Stone.S50,
    surfaceVariant = Stone.S800,
    onSurfaceVariant = Stone.S400,
    surfaceContainerLowest = Stone.S950,
    surfaceContainerLow = Color(0xFF120F0E),
    surfaceContainer = Color(0xFF171412),
    surfaceContainerHigh = Color(0xFF211E1C),
    surfaceContainerHighest = Color(0xFF322E2B),
    secondary = Color(0xFFFFB59E),
    onSecondary = Color(0xFF5A1900),
    secondaryContainer = Color(0xFF322E2B),
    onSecondaryContainer = Stone.S50,
    tertiary = Stone.S400,
    onTertiary = Stone.S950,
    tertiaryContainer = Color(0xFF322E2B),
    onTertiaryContainer = Stone.S50,
    outline = Stone.S500,
    outlineVariant = Color(0xFF2B2725),
    error = Color(0xFFF87171),
    onError = Color(0xFF2A0A0A),
    errorContainer = Color(0xFF2A1313),
    onErrorContainer = Color(0xFFFECACA),
    inverseSurface = Stone.S50,
    inverseOnSurface = Stone.S900,
)

fun sillonColorScheme(dark: Boolean, accent: ThemeAccent = ThemeAccent.NEUTRAL, pureBlack: Boolean = false): ColorScheme {
    val tones = accent.tones(dark)
    val scheme = (if (dark) DarkColors else LightColors).copy(
        primary = Color(tones.primary),
        onPrimary = Color(tones.onPrimary),
        primaryContainer = Color(tones.primaryContainer),
        onPrimaryContainer = Color(tones.onPrimaryContainer),
        inversePrimary = Color(accent.tones(!dark).primary),
        surfaceTint = Color(tones.primary),
    )
    return if (dark && pureBlack) scheme.blackened() else scheme
}

fun ColorScheme.blackened(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF090807),
    surfaceContainer = Color(0xFF0E0C0B),
    surfaceContainerHigh = Color(0xFF1A1716),
    surfaceContainerHighest = Color(0xFF2B2725),
)

val SillonShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp),
)

fun sillonTypography(sans: FontFamily): Typography {
    fun title(size: Int, line: Int) =
        TextStyle(fontFamily = sans, fontWeight = FontWeight.SemiBold, fontSize = size.sp, lineHeight = line.sp, letterSpacing = (-0.02 * size).sp)

    fun text(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
        TextStyle(fontFamily = sans, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp)
    return Typography(
        displayLarge = title(48, 52),
        displayMedium = title(40, 44),
        displaySmall = title(32, 38),
        headlineLarge = title(30, 36),
        headlineMedium = title(26, 32),
        headlineSmall = title(22, 28),
        titleLarge = title(20, 28),
        titleMedium = text(16, 24, FontWeight.Medium),
        titleSmall = text(14, 20, FontWeight.Medium),
        bodyLarge = text(16, 24),
        bodyMedium = text(14, 20),
        bodySmall = text(13, 18),
        labelLarge = text(14, 20, FontWeight.Medium),
        labelMedium = text(13, 18, FontWeight.Medium),
        labelSmall = text(12, 16, FontWeight.Medium),
    )
}

@Composable
fun TokensTheme(colors: ColorScheme, typography: Typography, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, shapes = SillonShapes) {
        CompositionLocalProvider(LocalIndication provides FlatIndication, content = content)
    }
}
