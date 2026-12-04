package dk.hopdiary.ui

import android.os.Build
import dk.hopdiary.R
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Material 3 tonal palette from seed #8B5000 (amber), used when dynamic color (Android 12+) is unavailable.
private val Light = lightColorScheme(
    primary = Color(0xFF8B5000), onPrimary = Color.White, primaryContainer = Color(0xFFFFDCBE), onPrimaryContainer = Color(0xFF2C1600),
    secondary = Color(0xFF725A42), onSecondary = Color.White, secondaryContainer = Color(0xFFFFDCBE), onSecondaryContainer = Color(0xFF291806),
    tertiary = Color(0xFF58633A), onTertiary = Color.White, tertiaryContainer = Color(0xFFDCE8B4), onTertiaryContainer = Color(0xFF161E01),
    background = Color(0xFFFFF8F5), onBackground = Color(0xFF211A14), surface = Color(0xFFFFF8F5), onSurface = Color(0xFF211A14),
    surfaceVariant = Color(0xFFF2DFD1), onSurfaceVariant = Color(0xFF51443A), outline = Color(0xFF837468), outlineVariant = Color(0xFFD5C3B5),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFFF1E7), surfaceContainer = Color(0xFFFCEBDF),
    surfaceContainerHigh = Color(0xFFF6E5D9), surfaceContainerHighest = Color(0xFFF0DFD3),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFFB870), onPrimary = Color(0xFF4A2800), primaryContainer = Color(0xFF693C00), onPrimaryContainer = Color(0xFFFFDCBE),
    secondary = Color(0xFFE1C1A4), onSecondary = Color(0xFF402C18), secondaryContainer = Color(0xFF59422C), onSecondaryContainer = Color(0xFFFFDCBE),
    tertiary = Color(0xFFC0CC9A), onTertiary = Color(0xFF2A3410), tertiaryContainer = Color(0xFF414B24), onTertiaryContainer = Color(0xFFDCE8B4),
    background = Color(0xFF19120C), onBackground = Color(0xFFF0DFD3), surface = Color(0xFF19120C), onSurface = Color(0xFFF0DFD3),
    surfaceVariant = Color(0xFF51443A), onSurfaceVariant = Color(0xFFD5C3B5), outline = Color(0xFF9E8E81), outlineVariant = Color(0xFF51443A),
    surfaceContainerLowest = Color(0xFF130D07), surfaceContainerLow = Color(0xFF211A14), surfaceContainer = Color(0xFF261E17),
    surfaceContainerHigh = Color(0xFF312821), surfaceContainerHighest = Color(0xFF3C332B),
)

enum class ThemeMode(@androidx.annotation.StringRes val label: Int) { SYSTEM(R.string.theme_system), LIGHT(R.string.theme_light), DARK(R.string.theme_dark) }

@Composable
fun ThemeMode.isDark() = when (this) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun OlTheme(dark: Boolean, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
