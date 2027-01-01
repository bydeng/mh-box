package io.singbox.compose.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import io.singbox.compose.data.AppThemeStyle
import io.singbox.compose.data.ThemeMode

/**
 * 当前正在使用的主题风格。
 *
 * CLASSIC 走原来未改动的 MorandiTheme；SIGNAL_DESK 走本文件新增的「信号台」主题。
 * 个别需要改变结构而不是只换颜色的组件（首页仪表、底部导航）会读取这个 Local。
 */
val LocalAppThemeStyle = staticCompositionLocalOf { AppThemeStyle.CLASSIC }

@Composable
fun MhxAppTheme(
    themeMode: ThemeMode,
    themeStyle: AppThemeStyle = AppThemeStyle.CLASSIC,
    content: @Composable () -> Unit,
) {
    when (themeStyle) {
        AppThemeStyle.SIGNAL_DESK -> {
            CompositionLocalProvider(LocalAppThemeStyle provides AppThemeStyle.SIGNAL_DESK) {
                SignalDeskTheme(themeMode, content)
            }
        }
        AppThemeStyle.OBSIDIAN_GLASS -> {
            CompositionLocalProvider(LocalAppThemeStyle provides AppThemeStyle.OBSIDIAN_GLASS) {
                ObsidianGlassTheme(themeMode, content)
            }
        }
        AppThemeStyle.SKY_LAVENDER -> {
            CompositionLocalProvider(LocalAppThemeStyle provides AppThemeStyle.SKY_LAVENDER) {
                SkyLavenderTheme(themeMode, content)
            }
        }
        AppThemeStyle.CLASSIC -> {
            CompositionLocalProvider(LocalAppThemeStyle provides AppThemeStyle.CLASSIC) {
                MorandiTheme(themeMode, content)
            }
        }
    }
}

/* ---------- 信号台 / Signal Desk 色板 ---------- */

internal val SignalLightColors = lightColorScheme(
    primary = Color(0xFF0E3A2F),
    onPrimary = Color(0xFFF2F7F0),
    primaryContainer = Color(0xFFEAF5C6),
    onPrimaryContainer = Color(0xFF182D0B),
    secondary = Color(0xFF1E4C6B),
    onSecondary = Color(0xFFF4F9FD),
    secondaryContainer = Color(0xFFDDEBF5),
    onSecondaryContainer = Color(0xFF16384F),
    tertiary = Color(0xFF8C3118),
    background = Color(0xFFEEF1EB),
    onBackground = Color(0xFF0D1F1A),
    surface = Color(0xFFFAFBF7),
    onSurface = Color(0xFF0D1F1A),
    surfaceVariant = Color(0xFFE5EAE3),
    onSurfaceVariant = Color(0xFF5C6E66),
    surfaceContainerLowest = Color(0xFFFDFEFB),
    surfaceContainerLow = Color(0xFFF5F7F2),
    surfaceContainer = Color(0xFFF0F3EE),
    surfaceContainerHigh = Color(0xFFE9EEE8),
    surfaceContainerHighest = Color(0xFFE2E8E1),
    outline = Color(0xFFA8B5AC),
    error = Color(0xFFC24A52),
    onError = Color(0xFFFFF7F7),
    errorContainer = Color(0xFFF6DEE0),
    onErrorContainer = Color(0xFF7F2830),
)

internal val SignalDarkColors = darkColorScheme(
    primary = Color(0xFFD9F36A),
    onPrimary = Color(0xFF16290D),
    primaryContainer = Color(0xFF243A2F),
    onPrimaryContainer = Color(0xFFE7F3E9),
    secondary = Color(0xFF9FCBEA),
    onSecondary = Color(0xFF0D2A3C),
    secondaryContainer = Color(0xFF1C3444),
    onSecondaryContainer = Color(0xFFD6EAF8),
    tertiary = Color(0xFFD8AC64),
    background = Color(0xFF0B1512),
    onBackground = Color(0xFFECF3EE),
    surface = Color(0xFF13211C),
    onSurface = Color(0xFFECF3EE),
    surfaceVariant = Color(0xFF1A2C26),
    onSurfaceVariant = Color(0xFF98ABA2),
    surfaceContainerLowest = Color(0xFF09120F),
    surfaceContainerLow = Color(0xFF0F1B17),
    surfaceContainer = Color(0xFF16261F),
    surfaceContainerHigh = Color(0xFF1D3028),
    surfaceContainerHighest = Color(0xFF223A32),
    outline = Color(0xFF3A5046),
    error = Color(0xFFE57A82),
    onError = Color(0xFF351115),
    errorContainer = Color(0xFF4D262B),
    onErrorContainer = Color(0xFFFFDDE0),
)

internal val SignalLightSemanticColors = SemanticColors(
    sage = Color(0xFF0E3A2F),
    sageSoft = Color(0xFFDDEEDD),
    rose = Color(0xFFC24A52),
    roseSoft = Color(0xFFF6DEE0),
    blue = Color(0xFF1E4C6B),
    blueSoft = Color(0xFFDDEBF5),
    sand = Color(0xFF7A551C),
    sandSoft = Color(0xFFF2E5CD),
    warmGray = Color(0xFF31463F),
    line = Color(0xFFCBD4CC),
    muted = Color(0xFF5C6E66),
    subtle = Color(0xFF8A9992),
    heroStart = Color(0xFF0E3A2F),
    heroEnd = Color(0xFF08271F),
    accentStrong = Color(0xFF0D1F1A),
    onAccentStrong = Color(0xFFEEF1EB),
    trackOff = Color(0xFFE5EAE3),
    statusConnected = Color(0xFF1D6A4D),
    powerIdleStart = Color(0xFF0D1F1A),
    powerIdleEnd = Color(0xFF31463F),
    powerConnectingStart = Color(0xFF1C609B),
    powerConnectingEnd = Color(0xFF0B3152),
    powerConnectedStart = Color(0xFFD9F36A),
    powerConnectedEnd = Color(0xFFB9D24C),
)

internal val SignalDarkSemanticColors = SemanticColors(
    sage = Color(0xFFD9F36A),
    sageSoft = Color(0xFF26331A),
    rose = Color(0xFFE57A82),
    roseSoft = Color(0xFF3B2427),
    blue = Color(0xFF9FCBEA),
    blueSoft = Color(0xFF1D3341),
    sand = Color(0xFFD8AC64),
    sandSoft = Color(0xFF3A3022),
    warmGray = Color(0xFFC7D5CD),
    line = Color(0xFF2A3E36),
    muted = Color(0xFF98ABA2),
    subtle = Color(0xFF6E8379),
    heroStart = Color(0xFF154638),
    heroEnd = Color(0xFF0B2A22),
    accentStrong = Color(0xFFD9F36A),
    onAccentStrong = Color(0xFF16290D),
    trackOff = Color(0xFF223A32),
    statusConnected = Color(0xFFD9F36A),
    powerIdleStart = Color(0xFFD9F36A),
    powerIdleEnd = Color(0xFFC4DE58),
    powerConnectingStart = Color(0xFF6AA0C9),
    powerConnectingEnd = Color(0xFF3C668C),
    powerConnectedStart = Color(0xFFD9F36A),
    powerConnectedEnd = Color(0xFFB9D24C),
)

private val SignalTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 34.sp,
        lineHeight = 39.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Bold,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp,
    ),
)

private val SignalShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
private fun SignalDeskTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val semantic = if (dark) SignalDarkSemanticColors else SignalLightSemanticColors

    CompositionLocalProvider(
        LocalSemanticColors provides semantic,
        LocalIsDarkTheme provides dark,
    ) {
        MaterialTheme(
            colorScheme = if (dark) SignalDarkColors else SignalLightColors,
            typography = SignalTypography,
            shapes = SignalShapes,
        ) {
            ConfigureSignalSystemBars(dark)
            content()
        }
    }
}

@Composable
private fun ConfigureSignalSystemBars(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.context as Activity).window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}
