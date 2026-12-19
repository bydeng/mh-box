package io.singbox.compose.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import io.singbox.compose.data.ThemeMode
import io.singbox.compose.ui.design.AppRadii
import io.singbox.compose.ui.design.AppSpacing

object MorandiPalette {
    val Sage = Color(0xFF4F6B5C)
    val Rose = Color(0xFF80545A)
    val Blue = Color(0xFF49667F)
    val Sand = Color(0xFF7B6038)
    val WarmGray = Color(0xFF695E52)
}

data class SemanticColors(
    val sage: Color,
    val sageSoft: Color,
    val rose: Color,
    val roseSoft: Color,
    val blue: Color,
    val blueSoft: Color,
    val sand: Color,
    val sandSoft: Color,
    val warmGray: Color,
    val line: Color,
    val muted: Color,
    val subtle: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val accentStrong: Color,
    val onAccentStrong: Color,
    val trackOff: Color,
    val statusConnected: Color,
    val powerIdleStart: Color,
    val powerIdleEnd: Color,
    val powerConnectingStart: Color,
    val powerConnectingEnd: Color,
    val powerConnectedStart: Color,
    val powerConnectedEnd: Color,
)

internal val LightSemanticColors = SemanticColors(
    sage = MorandiPalette.Sage,
    sageSoft = Color(0xFFDCE7DF),
    rose = MorandiPalette.Rose,
    roseSoft = Color(0xFFE9DCDA),
    blue = MorandiPalette.Blue,
    blueSoft = Color(0xFFDCE4E9),
    sand = MorandiPalette.Sand,
    sandSoft = Color(0xFFEEE3D2),
    warmGray = MorandiPalette.WarmGray,
    line = Color(0xFFD1C9BE),
    muted = Color(0xFF56615B),
    subtle = Color(0xFF5F6862),
    heroStart = Color(0xFFE2EBE4),
    heroEnd = Color(0xFFD5E2D9),
    accentStrong = Color(0xFF416B58),
    onAccentStrong = Color.White,
    trackOff = Color(0xFFEEE9E1),
    statusConnected = Color(0xFF315443),
    powerIdleStart = Color(0xFF695E52),
    powerIdleEnd = Color(0xFF56615B),
    powerConnectingStart = Color(0xFF6288A3),
    powerConnectingEnd = Color(0xFF365E79),
    powerConnectedStart = Color(0xFF628D78),
    powerConnectedEnd = Color(0xFF345F4E),
)

internal val DarkSemanticColors = SemanticColors(
    sage = Color(0xFFA7C1D7),
    sageSoft = Color(0xFF294357),
    rose = Color(0xFFD0A9B0),
    roseSoft = Color(0xFF3F3037),
    blue = Color(0xFF9FC4E2),
    blueSoft = Color(0xFF273F54),
    sand = Color(0xFFD2BD9F),
    sandSoft = Color(0xFF42392E),
    warmGray = Color(0xFFB9C1CA),
    line = Color(0xFF3B4D5F),
    muted = Color(0xFFABB9C8),
    subtle = Color(0xFF8B9CAE),
    heroStart = Color(0xFF21394D),
    heroEnd = Color(0xFF172735),
    accentStrong = Color(0xFF9DBBD3),
    onAccentStrong = Color(0xFF132331),
    trackOff = Color(0xFF2A3A49),
    statusConnected = Color(0xFFA7C1D7),
    powerIdleStart = Color(0xFF667788),
    powerIdleEnd = Color(0xFF4B5E73),
    powerConnectingStart = Color(0xFF6AA0C9),
    powerConnectingEnd = Color(0xFF3C668C),
    powerConnectedStart = Color(0xFF6288A3),
    powerConnectedEnd = Color(0xFF365E79),
)

val LocalSemanticColors = staticCompositionLocalOf { LightSemanticColors }

val LocalIsDarkTheme = staticCompositionLocalOf { false }

val AppSemanticColors: SemanticColors
    @Composable get() = LocalSemanticColors.current

object AppDimens {
    // Compatibility layer: legacy names stay callable, values come from AppSpacing/AppRadii.
    val ScreenHorizontal = AppSpacing.ScreenHorizontal
    val SectionSpacing = AppSpacing.Md
    val ListSpacing = AppSpacing.Xs
    val CardCorner = AppRadii.Card
    val LargeCardCorner = AppRadii.CardLarge
    val ChipCorner = AppRadii.Chip
    val BadgeCorner = AppRadii.Badge
    val BorderWidth = 1.dp
    val CardElevation = 2.dp
    val DialogCorner = AppRadii.Dialog
    val DialogPadding = AppSpacing.DialogPadding
    val DialogHorizontalPadding = AppSpacing.DialogHorizontal
    val BottomBarCorner = AppRadii.BottomBar
    val BottomBarItemCorner = AppRadii.BottomBarItem
}

object AppTextSizes {
    val SectionTitle = 13.sp
    val ItemTitle = 13.5.sp
    val ItemTitleLine = 17.sp
    val ItemMeta = 10.5.sp
    val ItemMetaLine = 13.sp
    val Badge = 10.sp
    val HeaderTitle = 18.sp
    val HeaderSubtitle = 10.5.sp
}

fun SemanticColors.cardBorder(dark: Boolean): Color =
    line.copy(alpha = if (dark) 0.68f else 0.58f)

internal val LightColors = lightColorScheme(
    primary = MorandiPalette.Sage,
    onPrimary = Color(0xFFF8FBF8),
    primaryContainer = Color(0xFFDCE7DF),
    onPrimaryContainer = Color(0xFF29352E),
    secondary = MorandiPalette.Blue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE4E9),
    tertiary = MorandiPalette.Rose,
    background = Color(0xFFEBE6DE),
    onBackground = Color(0xFF373C38),
    surface = Color(0xFFF8F5F0),
    onSurface = Color(0xFF373C38),
    surfaceVariant = Color(0xFFEEE9E1),
    onSurfaceVariant = Color(0xFF56615B),
    surfaceContainerLowest = Color(0xFFFCFAF7),
    surfaceContainerLow = Color(0xFFF5F1EB),
    surfaceContainer = Color(0xFFF1ECE5),
    surfaceContainerHigh = Color(0xFFEDE7DF),
    surfaceContainerHighest = Color(0xFFEAE3DA),
    outline = Color(0xFF858078),
    error = MorandiPalette.Rose,
    onError = Color.White,
    errorContainer = Color(0xFFF5DDE0),
    onErrorContainer = Color(0xFF4A1E27),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFF9DBBD3),
    onPrimary = Color(0xFF132331),
    primaryContainer = Color(0xFF29465B),
    onPrimaryContainer = Color(0xFFDCEBF6),
    secondary = Color(0xFF9DB1C3),
    onSecondary = Color(0xFF13212D),
    secondaryContainer = Color(0xFF2D4051),
    onSecondaryContainer = Color(0xFFDCE8F1),
    tertiary = Color(0xFFC7A9B1),
    background = Color(0xFF111821),
    onBackground = Color(0xFFE7EDF3),
    surface = Color(0xFF1A2430),
    onSurface = Color(0xFFE7EDF3),
    surfaceVariant = Color(0xFF263442),
    onSurfaceVariant = Color(0xFFADBCCB),
    surfaceContainerLowest = Color(0xFF0C1118),
    surfaceContainerLow = Color(0xFF151E28),
    surfaceContainer = Color(0xFF1B2733),
    surfaceContainerHigh = Color(0xFF222F3D),
    surfaceContainerHighest = Color(0xFF243240),
    outline = Color(0xFF587087),
    error = Color(0xFFD6A8B0),
    errorContainer = Color(0xFF4D3038),
    onError = Color(0xFF2B161B),
    onErrorContainer = Color(0xFFFFE0E5),
)

private val AppTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 34.sp,
        lineHeight = 39.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.7).sp,
    ),
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.SemiBold,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.5.sp,
    ),
)

private val AppShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(AppDimens.BadgeCorner),
    small = androidx.compose.foundation.shape.RoundedCornerShape(AppRadii.Chip),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(AppRadii.CardLarge),
    large = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp),
)

@Composable
fun MorandiTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val semantic = if (dark) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(
        LocalSemanticColors provides semantic,
        LocalIsDarkTheme provides dark,
    ) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = AppTypography,
            shapes = AppShapes,
        ) {
            ConfigureSystemBars(dark)
            content()
        }
    }
}

@Composable
private fun ConfigureSystemBars(dark: Boolean) {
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
