package ovh.battistella.sillon.desktop.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Dp
import ovh.battistella.sillon.data.settings.ThemeAccent
import ovh.battistella.sillon.ui.kit.LocalCompact
import ovh.battistella.sillon.ui.theme.TokensTheme
import ovh.battistella.sillon.ui.theme.sillonColorScheme
import ovh.battistella.sillon.ui.theme.sillonTypography

val Fraunces = FontFamily(Font(resource = "font/fraunces_semibold.ttf", weight = FontWeight.SemiBold))

val DmSans = FontFamily(
    Font(resource = "font/dmsans_regular.ttf", weight = FontWeight.Normal),
    Font(resource = "font/dmsans_medium.ttf", weight = FontWeight.Medium),
    Font(resource = "font/dmsans_semibold.ttf", weight = FontWeight.SemiBold),
    Font(resource = "font/dmsans_bold.ttf", weight = FontWeight.Bold),
)

private val SillonTypography = sillonTypography(DmSans)

@Composable
fun SillonTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accent: ThemeAccent = ThemeAccent.NEUTRAL,
    pureBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    TokensTheme(sillonColorScheme(darkTheme, accent, pureBlack), SillonTypography) {
        CompositionLocalProvider(
            LocalCompact provides true,
            LocalMinimumInteractiveComponentSize provides Dp.Unspecified,
            content = content,
        )
    }
}
