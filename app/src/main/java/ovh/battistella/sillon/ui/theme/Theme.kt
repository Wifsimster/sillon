package ovh.battistella.sillon.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import ovh.battistella.sillon.data.settings.ThemeAccent
import ovh.battistella.sillon.data.settings.ThemePreferences

@Composable
fun SillonTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    wallpaperColors: Boolean = false,
    accent: ThemeAccent = ThemeAccent.NEUTRAL,
    pureBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        wallpaperColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            val dynamic = if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            if (darkTheme && pureBlack) dynamic.blackened() else dynamic
        }
        else -> sillonColorScheme(darkTheme, accent, pureBlack)
    }
    TokensTheme(colorScheme, SillonTypography, content)
}

/** The app's theme as chosen on the theme page. */
@Composable
fun SillonTheme(preferences: ThemePreferences, content: @Composable () -> Unit) {
    SillonTheme(
        darkTheme = preferences.isDark(isSystemInDarkTheme()),
        wallpaperColors = preferences.wallpaperColors,
        accent = preferences.accent,
        pureBlack = preferences.pureBlack,
        content = content,
    )
}
