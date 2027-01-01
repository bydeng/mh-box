package io.singbox.compose.ui

import android.app.Activity
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import io.singbox.compose.R
import io.singbox.compose.data.AppThemeStyle
import io.singbox.compose.data.ThemeMode

/* ---------- 极夜琉璃 / Obsidian Glass 色板 ---------- */

internal data class ObsidianPalette(
    val dark: Boolean,
    val bg: Color,
    val glass: Color,
    val glassElevated: Color,
    val ink: Color,
    val muted: Color,
    val subtle: Color,
    val border: Color,
    val borderStrong: Color,
    val cyan: Color,
    val cyanSoft: Color,
    val onCyan: Color,
    val mint: Color,
    val mintSoft: Color,
    val amber: Color,
    val amberSoft: Color,
    val rose: Color,
    val roseSoft: Color,
    val trackBg: Color,
)

private val ObsidianDarkPalette = ObsidianPalette(
    dark = true,
    bg = Color(0xFF080C15),
    glass = Color(0xCC162034),
    glassElevated = Color(0xB322304C),
    ink = Color(0xFFF1F5F9),
    muted = Color(0xFF8B9BB8),
    subtle = Color(0xFF647594),
    border = Color(0x2494B3E0),
    borderStrong = Color(0x4094B3E0),
    cyan = Color(0xFF38BDF8),
    cyanSoft = Color(0x2638BDF8),
    onCyan = Color(0xFF04131E),
    mint = Color(0xFF34D399),
    mintSoft = Color(0x2634D399),
    amber = Color(0xFFFBBF24),
    amberSoft = Color(0x26FBBF24),
    rose = Color(0xFFFB7185),
    roseSoft = Color(0x26FB7185),
    trackBg = Color(0x1FFFFFFF),
)

private val ObsidianLightPalette = ObsidianPalette(
    dark = false,
    bg = Color(0xFFEDF2F8),
    glass = Color(0xEBFFFFFF),
    glassElevated = Color(0xFFE3ECF6),
    ink = Color(0xFF0F172A),
    muted = Color(0xFF5B6B84),
    subtle = Color(0xFF8494AC),
    border = Color(0x180F172A),
    borderStrong = Color(0x2B0F172A),
    cyan = Color(0xFF0284C7),
    cyanSoft = Color(0x1F0284C7),
    onCyan = Color(0xFFFFFFFF),
    mint = Color(0xFF059669),
    mintSoft = Color(0x1F059669),
    amber = Color(0xFFD97706),
    amberSoft = Color(0x1FD97706),
    rose = Color(0xFFE11D48),
    roseSoft = Color(0x1FE11D48),
    trackBg = Color(0x180F172A),
)

@Composable
internal fun obsidianPalette(): ObsidianPalette =
    if (LocalIsDarkTheme.current) ObsidianDarkPalette else ObsidianLightPalette

internal val ObsidianDarkColors = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF04131E),
    primaryContainer = Color(0xFF15344A),
    onPrimaryContainer = Color(0xFFD8F3FF),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF05241A),
    secondaryContainer = Color(0xFF12362C),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = Color(0xFFFBBF24),
    background = Color(0xFF080C15),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF131C2E),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF1C2942),
    onSurfaceVariant = Color(0xFF8B9BB8),
    surfaceContainerLowest = Color(0xFF060910),
    surfaceContainerLow = Color(0xFF0E1524),
    surfaceContainer = Color(0xFF162034),
    surfaceContainerHigh = Color(0xFF1D2A42),
    surfaceContainerHighest = Color(0xFF243452),
    outline = Color(0xFF334666),
    error = Color(0xFFFB7185),
    onError = Color(0xFF3A0812),
    errorContainer = Color(0xFF471924),
    onErrorContainer = Color(0xFFFFDCE2),
)

internal val ObsidianLightColors = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD9F0FC),
    onPrimaryContainer = Color(0xFF06324C),
    secondary = Color(0xFF059669),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD5F5E9),
    onSecondaryContainer = Color(0xFF063A29),
    tertiary = Color(0xFFD97706),
    background = Color(0xFFEDF2F8),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFAFCFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2EBF5),
    onSurfaceVariant = Color(0xFF5B6B84),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F8FC),
    surfaceContainer = Color(0xFFEBF1F8),
    surfaceContainerHigh = Color(0xFFE2EBF5),
    surfaceContainerHighest = Color(0xFFD9E4F0),
    outline = Color(0xFFA9B8CE),
    error = Color(0xFFE11D48),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE2E8),
    onErrorContainer = Color(0xFF6B0F23),
)

internal val ObsidianDarkSemanticColors = SemanticColors(
    sage = Color(0xFF34D399),
    sageSoft = Color(0xFF14352B),
    rose = Color(0xFFFB7185),
    roseSoft = Color(0xFF3D1A24),
    blue = Color(0xFF38BDF8),
    blueSoft = Color(0xFF143248),
    sand = Color(0xFFFBBF24),
    sandSoft = Color(0xFF3C2F14),
    warmGray = Color(0xFFCBD5E1),
    line = Color(0xFF263550),
    muted = Color(0xFF8B9BB8),
    subtle = Color(0xFF647594),
    heroStart = Color(0xFF13243B),
    heroEnd = Color(0xFF0B1424),
    accentStrong = Color(0xFF38BDF8),
    onAccentStrong = Color(0xFF04131E),
    trackOff = Color(0xFF1E2D47),
    statusConnected = Color(0xFF34D399),
    powerIdleStart = Color(0xFF334155),
    powerIdleEnd = Color(0xFF1E293B),
    powerConnectingStart = Color(0xFF38BDF8),
    powerConnectingEnd = Color(0xFF0284C7),
    powerConnectedStart = Color(0xFF38BDF8),
    powerConnectedEnd = Color(0xFF34D399),
)

internal val ObsidianLightSemanticColors = SemanticColors(
    sage = Color(0xFF059669),
    sageSoft = Color(0xFFD5F5E9),
    rose = Color(0xFFE11D48),
    roseSoft = Color(0xFFFDE2E8),
    blue = Color(0xFF0284C7),
    blueSoft = Color(0xFFD9F0FC),
    sand = Color(0xFFD97706),
    sandSoft = Color(0xFFFEF0D4),
    warmGray = Color(0xFF475569),
    line = Color(0xFFCBD6E5),
    muted = Color(0xFF5B6B84),
    subtle = Color(0xFF8494AC),
    heroStart = Color(0xFF0284C7),
    heroEnd = Color(0xFF0369A1),
    accentStrong = Color(0xFF0284C7),
    onAccentStrong = Color(0xFFFFFFFF),
    trackOff = Color(0xFFE2EBF5),
    statusConnected = Color(0xFF059669),
    powerIdleStart = Color(0xFF475569),
    powerIdleEnd = Color(0xFF334155),
    powerConnectingStart = Color(0xFF0EA5E9),
    powerConnectingEnd = Color(0xFF0284C7),
    powerConnectedStart = Color(0xFF0284C7),
    powerConnectedEnd = Color(0xFF059669),
)

private val ObsidianTypography = Typography(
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
        letterSpacing = (-0.4).sp,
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

private val ObsidianShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
internal fun ObsidianGlassTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val semantic = if (dark) ObsidianDarkSemanticColors else ObsidianLightSemanticColors

    CompositionLocalProvider(
        LocalSemanticColors provides semantic,
        LocalIsDarkTheme provides dark,
    ) {
        MaterialTheme(
            colorScheme = if (dark) ObsidianDarkColors else ObsidianLightColors,
            typography = ObsidianTypography,
            shapes = ObsidianShapes,
        ) {
            ConfigureObsidianSystemBars(dark)
            content()
        }
    }
}

@Composable
private fun ConfigureObsidianSystemBars(dark: Boolean) {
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

/* ---------- 背景极光晕染与通用琉璃组件 ---------- */

@Composable
internal fun ObsidianGlassBackdrop(modifier: Modifier = Modifier) {
    val p = obsidianPalette()
    Canvas(modifier = modifier.background(p.bg)) {
        val cyanGlow = if (p.dark) Color(0x3838BDF8) else Color(0x2E38BDF8)
        val mintGlow = if (p.dark) Color(0x1C34D399) else Color(0x1A059669)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(cyanGlow, Color.Transparent),
                center = Offset(size.width * 0.5f, -size.height * 0.04f),
                radius = size.width * 0.95f,
            ),
            radius = size.width * 0.95f,
            center = Offset(size.width * 0.5f, -size.height * 0.04f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(mintGlow, Color.Transparent),
                center = Offset(size.width * 0.92f, size.height * 0.34f),
                radius = size.width * 0.72f,
            ),
            radius = size.width * 0.72f,
            center = Offset(size.width * 0.92f, size.height * 0.34f),
        )
    }
}

internal fun obsidianMonoStyle(
    size: TextUnit,
    weight: FontWeight = FontWeight.SemiBold,
    letterSpacing: TextUnit = 0.sp,
): TextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = size,
    fontWeight = weight,
    letterSpacing = letterSpacing,
    fontFeatureSettings = "tnum",
)

internal fun obsidianBodyStyle(
    size: TextUnit,
    weight: FontWeight = FontWeight.Medium,
    letterSpacing: TextUnit = 0.sp,
): TextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = size,
    fontWeight = weight,
    letterSpacing = letterSpacing,
)

@Composable
internal fun ObsidianGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    borderColor: Color? = null,
    backgroundColor: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = obsidianPalette()
    val container = backgroundColor ?: p.glass
    val stroke = borderColor ?: p.border
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = container,
            border = BorderStroke(1.dp, stroke),
            shadowElevation = if (p.dark) 0.dp else 3.dp,
            tonalElevation = 0.dp,
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = container,
            border = BorderStroke(1.dp, stroke),
            shadowElevation = if (p.dark) 0.dp else 3.dp,
            tonalElevation = 0.dp,
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}

@Composable
internal fun ObsidianBrandMark(
    size: Dp = 36.dp,
    corner: Dp = 12.dp,
) {
    val p = obsidianPalette()
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(
                Brush.linearGradient(
                    colors = listOf(p.cyan, p.mint),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "MX",
            style = obsidianBodyStyle(13.sp, FontWeight.ExtraBold),
            color = p.onCyan,
        )
    }
}

@Composable
internal fun ObsidianIconButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
) {
    val p = obsidianPalette()
    Surface(
        onClick = onClick,
        modifier = modifier.size(38.dp),
        shape = RoundedCornerShape(13.dp),
        color = p.glass,
        border = BorderStroke(1.dp, p.border),
        tonalElevation = 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painterResource(appIconRes(iconRes)),
                contentDescription = contentDescription,
                tint = tint ?: p.ink,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun ObsidianPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    @DrawableRes iconRes: Int? = null,
) {
    val p = obsidianPalette()
    val bg = when {
        !enabled -> p.trackBg
        destructive -> p.roseSoft
        else -> p.cyanSoft
    }
    val fg = when {
        !enabled -> p.subtle
        destructive -> p.rose
        else -> p.cyan
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 32.dp),
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = if (enabled) 0.25f else 0.1f)),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (iconRes != null) {
                Icon(
                    painterResource(appIconRes(iconRes)),
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text,
                style = obsidianBodyStyle(12.sp, FontWeight.Bold),
                color = fg,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun ObsidianTabHeader(
    title: String,
    subtitle: String,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val p = obsidianPalette()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = obsidianBodyStyle(23.sp, FontWeight.ExtraBold, (-0.3).sp),
                color = p.ink,
                maxLines = 1,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    style = obsidianBodyStyle(11.5.sp, FontWeight.Medium),
                    color = p.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = actions,
        )
    }
}

@Composable
internal fun ObsidianDualSparkline(
    downSeries: List<Float>,
    upSeries: List<Float>,
    downColor: Color,
    upColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        fun buildPath(points: List<Float>): Path {
            val safe = if (points.size >= 2) points else listOf(0f, 0f)
            val maxVal = safe.maxOrNull()?.coerceAtLeast(1f) ?: 1f
            val step = w / (safe.size - 1).coerceAtLeast(1)
            return Path().apply {
                safe.forEachIndexed { i, v ->
                    val x = i * step
                    val norm = (v / maxVal).coerceIn(0f, 1f)
                    val y = h - 3.dp.toPx() - norm * (h - 6.dp.toPx())
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
        }

        val dlPath = buildPath(downSeries)
        val dlFill = Path().apply {
            addPath(dlPath)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(
            path = dlFill,
            brush = Brush.verticalGradient(
                colors = listOf(downColor.copy(alpha = 0.28f), Color.Transparent),
            ),
        )
        drawPath(
            path = dlPath,
            color = downColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        val ulPath = buildPath(upSeries)
        drawPath(
            path = ulPath,
            color = upColor,
            style = Stroke(
                width = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
            ),
        )
    }
}

@Composable
internal fun ObsidianToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = obsidianPalette()
    val track by animateColorAsState(
        if (checked) p.cyan else p.trackBg,
        animationSpec = tween(180),
        label = "obsidianToggleTrack",
    )
    val thumbOffset by animateDpAsState(
        if (checked) 20.dp else 2.dp,
        animationSpec = tween(180),
        label = "obsidianToggleThumb",
    )
    Box(
        modifier = modifier
            .size(width = 44.dp, height = 26.dp)
            .clip(CircleShape)
            .background(track)
            .border(1.dp, if (checked) p.cyan else p.border, CircleShape)
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .clip(CircleShape)
                .background(if (checked) p.onCyan else p.ink.copy(alpha = 0.85f)),
        )
    }
}

@Composable
internal fun ObsidianThemeStyleSeg(
    selected: AppThemeStyle,
    onSelected: (AppThemeStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = obsidianPalette()
    val options = listOf(
        Triple(AppThemeStyle.CLASSIC, "原版", R.drawable.ic_theme_auto),
        Triple(AppThemeStyle.SIGNAL_DESK, "信号台", R.drawable.ic_nav_routing),
        Triple(AppThemeStyle.OBSIDIAN_GLASS, "极夜琉璃", R.drawable.ic_theme_dark),
        Triple(AppThemeStyle.SKY_LAVENDER, "晴空", R.drawable.ic_theme_light),
    )
    ObsidianGlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { (style, label, iconRes) ->
                val active = style == selected
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) p.cyan else Color.Transparent)
                        .clickable { onSelected(style) }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(
                        painterResource(appIconRes(iconRes)),
                        contentDescription = null,
                        tint = if (active) p.onCyan else p.muted,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        label,
                        style = obsidianBodyStyle(11.sp, if (active) FontWeight.Bold else FontWeight.SemiBold),
                        color = if (active) p.onCyan else p.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ObsidianThemeModeSeg(
    selected: ThemeMode,
    onSelected: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = obsidianPalette()
    val options = listOf(
        Triple(ThemeMode.SYSTEM, "跟随系统", R.drawable.ic_theme_auto),
        Triple(ThemeMode.LIGHT, "浅色", R.drawable.ic_theme_light),
        Triple(ThemeMode.DARK, "深色", R.drawable.ic_theme_dark),
    )
    ObsidianGlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { (mode, label, iconRes) ->
                val active = mode == selected
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) p.cyanSoft else Color.Transparent)
                        .then(
                            if (active) {
                                Modifier.border(1.dp, p.cyan.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onSelected(mode) }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(
                        painterResource(appIconRes(iconRes)),
                        contentDescription = null,
                        tint = if (active) p.cyan else p.muted,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        label,
                        style = obsidianBodyStyle(11.sp, if (active) FontWeight.Bold else FontWeight.SemiBold),
                        color = if (active) p.cyan else p.muted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun ObsidianBottomNavBar(
    labels: List<Pair<String, Int>>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
) {
    val p = obsidianPalette()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp),
            shape = RoundedCornerShape(999.dp),
            color = p.glass,
            border = BorderStroke(1.dp, p.borderStrong),
            shadowElevation = if (p.dark) 12.dp else 10.dp,
            tonalElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                labels.forEachIndexed { index, (label, iconRes) ->
                    val active = index == selectedIndex
                    val bg by animateColorAsState(
                        if (active) p.cyan else Color.Transparent,
                        animationSpec = tween(220),
                        label = "obsNavBg",
                    )
                    val fg by animateColorAsState(
                        if (active) p.onCyan else p.muted,
                        animationSpec = tween(220),
                        label = "obsNavFg",
                    )
                    Row(
                        modifier = Modifier
                            .weight(if (active) 1.35f else 1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(bg)
                            .clickable { onSelectIndex(index) }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painterResource(appIconRes(iconRes)),
                            contentDescription = label,
                            tint = fg,
                            modifier = Modifier.size(19.dp),
                        )
                        if (active) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                label,
                                style = obsidianBodyStyle(12.sp, FontWeight.Bold),
                                color = fg,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
