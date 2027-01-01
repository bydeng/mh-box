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
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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

/* ---------- 晴空 / Sky Lavender 色板 ---------- */

internal data class SkyPalette(
    val dark: Boolean,
    val bgTop: Color,
    val bgBottom: Color,
    val glass: Color,
    val glassElevated: Color,
    val iconTile: Color,
    val ink: Color,
    val muted: Color,
    val subtle: Color,
    val border: Color,
    val borderStrong: Color,
    val indigo: Color,
    val indigoStart: Color,
    val indigoEnd: Color,
    val indigoSoft: Color,
    val onIndigo: Color,
    val mint: Color,
    val mintSoft: Color,
    val amber: Color,
    val amberSoft: Color,
    val rose: Color,
    val roseSoft: Color,
    val trackBg: Color,
)

internal val SkyLightPalette = SkyPalette(
    dark = false,
    bgTop = Color(0xFFEEF0F8),
    bgBottom = Color(0xFFE3E6F5),
    glass = Color(0xFFFAFBFD),
    glassElevated = Color(0xFFE8EBF7),
    iconTile = Color(0xFFFFFFFF),
    ink = Color(0xFF1B1F3B),
    muted = Color(0xFF555B7A),
    subtle = Color(0xFF757B99),
    border = Color(0xFFE2E6F5),
    borderStrong = Color(0x244A55E8),
    indigo = Color(0xFF4A55E8),
    indigoStart = Color(0xFF5B63F0),
    indigoEnd = Color(0xFF454FE0),
    indigoSoft = Color(0x1C4A55E8),
    onIndigo = Color(0xFFFFFFFF),
    mint = Color(0xFF117A4A),
    mintSoft = Color(0x20169C5E),
    amber = Color(0xFFB86B0A),
    amberSoft = Color(0x22E5951A),
    rose = Color(0xFFD6284F),
    roseSoft = Color(0x1FD6284F),
    trackBg = Color(0x221B1F3B),
)

internal val SkyDarkPalette = SkyPalette(
    dark = true,
    bgTop = Color(0xFF111326),
    bgBottom = Color(0xFF181C36),
    glass = Color(0xCC1E2242),
    glassElevated = Color(0xCC272C52),
    iconTile = Color(0xFF282E57),
    ink = Color(0xFFF2F4FF),
    muted = Color(0xFFA4ABCC),
    subtle = Color(0xFF7C84A8),
    border = Color(0x29969EFF),
    borderStrong = Color(0x47969EFF),
    indigo = Color(0xFF7C84FF),
    indigoStart = Color(0xFF525BE6),
    indigoEnd = Color(0xFF3A42BA),
    indigoSoft = Color(0x2E7C84FF),
    onIndigo = Color(0xFF0C1030),
    mint = Color(0xFF3CD48F),
    mintSoft = Color(0x263CD48F),
    amber = Color(0xFFF7B94B),
    amberSoft = Color(0x26F7B94B),
    rose = Color(0xFFFB7185),
    roseSoft = Color(0x26FB7185),
    trackBg = Color(0x26FFFFFF),
)

@Composable
internal fun skyPalette(): SkyPalette =
    if (LocalIsDarkTheme.current) SkyDarkPalette else SkyLightPalette

internal val SkyLightColors = lightColorScheme(
    primary = Color(0xFF4A55E8),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE1E4FF),
    onPrimaryContainer = Color(0xFF171E7A),
    secondary = Color(0xFF117A4A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD6F4E5),
    onSecondaryContainer = Color(0xFF063B23),
    tertiary = Color(0xFFB86B0A),
    background = Color(0xFFEEF0F8),
    onBackground = Color(0xFF1B1F3B),
    surface = Color(0xFFF8F9FE),
    onSurface = Color(0xFF1B1F3B),
    surfaceVariant = Color(0xFFE6E9F6),
    onSurfaceVariant = Color(0xFF555B7A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF4F6FC),
    surfaceContainer = Color(0xFFECEFF9),
    surfaceContainerHigh = Color(0xFFE4E8F5),
    surfaceContainerHighest = Color(0xFFDCE1F2),
    outline = Color(0xFF7B82A6),
    error = Color(0xFFD6284F),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE2E8),
    onErrorContainer = Color(0xFF6B0F23),
)

internal val SkyDarkColors = darkColorScheme(
    primary = Color(0xFF7C84FF),
    onPrimary = Color(0xFF0C1030),
    primaryContainer = Color(0xFF282F75),
    onPrimaryContainer = Color(0xFFE4E6FF),
    secondary = Color(0xFF3CD48F),
    onSecondary = Color(0xFF052417),
    secondaryContainer = Color(0xFF133829),
    onSecondaryContainer = Color(0xFFD1FAE5),
    tertiary = Color(0xFFF7B94B),
    background = Color(0xFF111326),
    onBackground = Color(0xFFF2F4FF),
    surface = Color(0xFF1A1E3A),
    onSurface = Color(0xFFF2F4FF),
    surfaceVariant = Color(0xFF252B4F),
    onSurfaceVariant = Color(0xFFA4ABCC),
    surfaceContainerLowest = Color(0xFF0C0E1E),
    surfaceContainerLow = Color(0xFF151933),
    surfaceContainer = Color(0xFF1E2242),
    surfaceContainerHigh = Color(0xFF262B50),
    surfaceContainerHighest = Color(0xFF2F3561),
    outline = Color(0xFF68709E),
    error = Color(0xFFFB7185),
    onError = Color(0xFF3A0812),
    errorContainer = Color(0xFF471924),
    onErrorContainer = Color(0xFFFFDCE2),
)

internal val SkyLightSemanticColors = SemanticColors(
    sage = Color(0xFF117A4A),
    sageSoft = Color(0xFFD6F4E5),
    rose = Color(0xFFD6284F),
    roseSoft = Color(0xFFFDE2E8),
    blue = Color(0xFF4A55E8),
    blueSoft = Color(0xFFE1E4FF),
    sand = Color(0xFFB86B0A),
    sandSoft = Color(0xFFFEF0D4),
    warmGray = Color(0xFF4B5170),
    line = Color(0xFFD2D7EC),
    muted = Color(0xFF555B7A),
    subtle = Color(0xFF5D6485),
    heroStart = Color(0xFF5B63F0),
    heroEnd = Color(0xFF454FE0),
    accentStrong = Color(0xFF4A55E8),
    onAccentStrong = Color(0xFFFFFFFF),
    trackOff = Color(0xFFDFE3F2),
    statusConnected = Color(0xFF117A4A),
    powerIdleStart = Color(0xFF5B6285),
    powerIdleEnd = Color(0xFF434969),
    powerConnectingStart = Color(0xFF6C74F5),
    powerConnectingEnd = Color(0xFF4A55E8),
    powerConnectedStart = Color(0xFF5B63F0),
    powerConnectedEnd = Color(0xFF454FE0),
)

internal val SkyDarkSemanticColors = SemanticColors(
    sage = Color(0xFF3CD48F),
    sageSoft = Color(0xFF14382A),
    rose = Color(0xFFFB7185),
    roseSoft = Color(0xFF3D1A24),
    blue = Color(0xFF7C84FF),
    blueSoft = Color(0xFF232966),
    sand = Color(0xFFF7B94B),
    sandSoft = Color(0xFF3C2F14),
    warmGray = Color(0xFFC8CEE8),
    line = Color(0xFF313863),
    muted = Color(0xFFA4ABCC),
    subtle = Color(0xFF8B93B8),
    heroStart = Color(0xFF525BE6),
    heroEnd = Color(0xFF3A42BA),
    accentStrong = Color(0xFF7C84FF),
    onAccentStrong = Color(0xFF0C1030),
    trackOff = Color(0xFF262C52),
    statusConnected = Color(0xFF3CD48F),
    powerIdleStart = Color(0xFF444B75),
    powerIdleEnd = Color(0xFF2C3257),
    powerConnectingStart = Color(0xFF7C84FF),
    powerConnectingEnd = Color(0xFF525BE6),
    powerConnectedStart = Color(0xFF5B63F0),
    powerConnectedEnd = Color(0xFF3A42BA),
)

private val SkyTypography = Typography(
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

private val SkyShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
internal fun SkyLavenderTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val semantic = if (dark) SkyDarkSemanticColors else SkyLightSemanticColors

    CompositionLocalProvider(
        LocalSemanticColors provides semantic,
        LocalIsDarkTheme provides dark,
    ) {
        MaterialTheme(
            colorScheme = if (dark) SkyDarkColors else SkyLightColors,
            typography = SkyTypography,
            shapes = SkyShapes,
        ) {
            ConfigureSkySystemBars(dark)
            content()
        }
    }
}

@Composable
private fun ConfigureSkySystemBars(dark: Boolean) {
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

/* ---------- 雾紫渐变背景与通用晴空组件 ---------- */

@Composable
internal fun SkyLavenderBackdrop(modifier: Modifier = Modifier) {
    val p = skyPalette()
    Canvas(
        modifier = modifier.background(
            Brush.verticalGradient(listOf(p.bgTop, p.bgBottom)),
        ),
    ) {
        val topGlow = if (p.dark) Color(0x365B63F0) else Color(0x337E86FA)
        val bottomGlow = if (p.dark) Color(0x227C84FF) else Color(0x29A7AEFF)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(topGlow, Color.Transparent),
                center = Offset(size.width * 0.85f, size.height * 0.06f),
                radius = size.width * 0.88f,
            ),
            radius = size.width * 0.88f,
            center = Offset(size.width * 0.85f, size.height * 0.06f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(bottomGlow, Color.Transparent),
                center = Offset(size.width * 0.12f, size.height * 0.78f),
                radius = size.width * 0.85f,
            ),
            radius = size.width * 0.85f,
            center = Offset(size.width * 0.12f, size.height * 0.78f),
        )
    }
}

internal fun skyMonoStyle(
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

internal fun skyBodyStyle(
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
internal fun SkyGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(26.dp),
    borderColor: Color? = null,
    backgroundColor: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = skyPalette()
    val container = backgroundColor ?: p.glass
    val stroke = borderColor ?: p.border
    val cardModifier = modifier.fillMaxWidth()
    val elevation = if (p.dark || container.alpha < 1f) 0.dp else 3.dp
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = cardModifier,
            shape = shape,
            color = container,
            border = BorderStroke(1.dp, stroke),
            shadowElevation = elevation,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content,
            )
        }
    } else {
        Surface(
            modifier = cardModifier,
            shape = shape,
            color = container,
            border = BorderStroke(1.dp, stroke),
            shadowElevation = elevation,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(contentPadding),
                content = content,
            )
        }
    }
}

@Composable
internal fun SkyIndigoHeroCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = skyPalette()
    val gradient = Brush.linearGradient(
        colors = listOf(p.indigoStart, p.indigoEnd),
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(gradient)
            .border(1.dp, Color.White.copy(alpha = if (p.dark) 0.16f else 0.28f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            rotate(degrees = 10f, pivot = Offset(size.width * 0.88f, size.height * 0.62f)) {
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.11f),
                    topLeft = Offset(size.width * 0.70f, size.height * 0.28f),
                    size = Size(size.width * 0.36f, size.height * 0.62f),
                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                )
            }
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = size.width * 0.26f,
                center = Offset(size.width * 0.12f, size.height * 0.12f),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content,
        )
    }
}

@Composable
internal fun SkyBrandMark(
    size: Dp = 38.dp,
    corner: Dp = 13.dp,
    onIndigo: Boolean = false,
) {
    val p = skyPalette()
    val bg = when {
        onIndigo -> Color.White
        else -> p.iconTile
    }
    val tint = if (onIndigo) p.indigoEnd else p.indigo
    Surface(
        modifier = Modifier.size(size),
        shape = RoundedCornerShape(corner),
        color = bg,
        border = BorderStroke(1.dp, if (onIndigo) Color.White.copy(alpha = 0.5f) else p.border),
        shadowElevation = if (p.dark || onIndigo) 0.dp else 4.dp,
        tonalElevation = 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painterResource(R.drawable.ic_settings_brand),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(size * 0.60f),
            )
        }
    }
}

@Composable
internal fun SkyTabHeader(
    title: String,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val p = skyPalette()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = skyBodyStyle(22.sp, FontWeight.ExtraBold, (-0.3).sp),
                color = p.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    style = skyBodyStyle(11.5.sp, FontWeight.Medium),
                    color = p.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

@Composable
internal fun SkySquareIconButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val p = skyPalette()
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(40.dp),
        shape = RoundedCornerShape(14.dp),
        color = p.iconTile,
        border = BorderStroke(1.dp, p.border),
        shadowElevation = if (p.dark) 0.dp else 4.dp,
        tonalElevation = 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painterResource(appIconRes(iconRes)),
                contentDescription = contentDescription,
                tint = if (enabled) p.ink else p.subtle.copy(alpha = 0.45f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun SkyCircleArrowBadge(
    contentDescription: String? = null,
    onIndigo: Boolean = false,
) {
    val p = skyPalette()
    val bg = if (onIndigo) Color.White else p.iconTile
    val tint = if (onIndigo) p.indigoEnd else p.ink
    Surface(
        modifier = Modifier.size(32.dp),
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, if (onIndigo) Color.White else p.border),
        shadowElevation = if (p.dark || onIndigo) 0.dp else 3.dp,
        tonalElevation = 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painterResource(appIconRes(R.drawable.ic_arrow_right)),
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
internal fun SkyPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Boolean = false,
    destructive: Boolean = false,
    onIndigo: Boolean = false,
    @DrawableRes iconRes: Int? = null,
) {
    val p = skyPalette()
    val bg = when {
        !enabled -> p.glassElevated.copy(alpha = 0.55f)
        onIndigo -> Color.White
        destructive -> p.roseSoft
        accent -> p.indigo
        else -> p.iconTile
    }
    val border = when {
        !enabled -> p.border
        onIndigo -> Color.White
        destructive -> p.rose.copy(alpha = 0.35f)
        accent -> p.indigo
        else -> p.border
    }
    val fg = when {
        !enabled -> p.subtle.copy(alpha = 0.65f)
        onIndigo -> p.indigoEnd
        destructive -> p.rose
        accent -> p.onIndigo
        else -> p.ink
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 34.dp),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        shadowElevation = if (!enabled || p.dark || onIndigo || destructive) 0.dp else 3.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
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
                style = skyBodyStyle(12.sp, FontWeight.Bold),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun SkyTag(
    text: String,
    color: Color,
    background: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(99.dp))
            .background(background)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text,
            style = skyMonoStyle(10.5.sp, FontWeight.Bold),
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun SkyDualSparkline(
    downSeries: List<Float>,
    upSeries: List<Float>,
    downColor: Color,
    upColor: Color,
    modifier: Modifier = Modifier,
) {
    val gridColor = Color.White.copy(alpha = 0.16f)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        drawLine(
            color = gridColor,
            start = Offset(0f, h * 0.5f),
            end = Offset(w, h * 0.5f),
            strokeWidth = 1f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f)),
        )

        val peak = maxOf(
            downSeries.maxOrNull() ?: 0f,
            upSeries.maxOrNull() ?: 0f,
            1f,
        )
        fun plot(series: List<Float>, stroke: Color, fill: Boolean, widthPx: Float) {
            if (series.size < 2) return
            val step = w / (series.size - 1).coerceAtLeast(1)
            val padTop = 3f
            val padBottom = 3f
            val usable = (h - padTop - padBottom).coerceAtLeast(1f)
            val path = Path()
            series.forEachIndexed { idx, v ->
                val x = idx * step
                val y = padTop + usable * (1f - (v / peak).coerceIn(0f, 1f))
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            if (fill) {
                val fillPath = Path().apply {
                    addPath(path)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(stroke.copy(alpha = 0.24f), Color.Transparent),
                        startY = 0f,
                        endY = h,
                    ),
                )
            }
            drawPath(
                path = path,
                color = stroke,
                style = Stroke(width = widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        plot(upSeries, upColor, fill = false, widthPx = 1.6.dp.toPx())
        plot(downSeries, downColor, fill = true, widthPx = 2.dp.toPx())
    }
}

@Composable
internal fun SkyToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = skyPalette()
    val track by animateColorAsState(
        if (checked) p.indigo else p.trackBg,
        animationSpec = tween(180),
        label = "skyToggleTrack",
    )
    val thumbOffset by animateDpAsState(
        if (checked) 20.dp else 2.dp,
        animationSpec = tween(180),
        label = "skyToggleThumb",
    )
    Box(
        modifier = modifier
            .size(width = 44.dp, height = 26.dp)
            .clip(CircleShape)
            .background(track)
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(22.dp)
                .clip(CircleShape)
                .background(if (checked && p.dark) p.onIndigo else Color.White),
        )
    }
}

@Composable
internal fun SkyThemeStyleSeg(
    selected: AppThemeStyle,
    onSelected: (AppThemeStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = skyPalette()
    val options = listOf(
        Triple(AppThemeStyle.CLASSIC, "原版", R.drawable.ic_theme_auto),
        Triple(AppThemeStyle.SIGNAL_DESK, "信号台", R.drawable.ic_nav_routing),
        Triple(AppThemeStyle.OBSIDIAN_GLASS, "极夜琉璃", R.drawable.ic_theme_dark),
        Triple(AppThemeStyle.SKY_LAVENDER, "晴空", R.drawable.ic_theme_light),
    )
    SkyGlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            options.forEach { (style, label, _) ->
                val active = style == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) p.indigo else Color.Transparent)
                        .clickable { onSelected(style) }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = skyBodyStyle(11.5.sp, if (active) FontWeight.Bold else FontWeight.SemiBold),
                        color = if (active) p.onIndigo else p.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SkyThemeModeSeg(
    selected: ThemeMode,
    onSelected: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = skyPalette()
    val options = listOf(
        Triple(ThemeMode.SYSTEM, "跟随系统", R.drawable.ic_theme_auto),
        Triple(ThemeMode.LIGHT, "浅色", R.drawable.ic_theme_light),
        Triple(ThemeMode.DARK, "深色", R.drawable.ic_theme_dark),
    )
    SkyGlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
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
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) p.indigo else Color.Transparent)
                        .clickable { onSelected(mode) }
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(
                        painterResource(appIconRes(iconRes)),
                        contentDescription = null,
                        tint = if (active) p.onIndigo else p.muted,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        label,
                        style = skyBodyStyle(11.5.sp, if (active) FontWeight.Bold else FontWeight.SemiBold),
                        color = if (active) p.onIndigo else p.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SkyBottomNavBar(
    labels: List<Pair<String, Int>>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = skyPalette()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp),
            shape = RoundedCornerShape(28.dp),
            color = if (p.dark) Color(0xFF1D2140) else Color(0xFFFCFDFE),
            border = BorderStroke(1.dp, p.border),
            shadowElevation = if (p.dark) 10.dp else 10.dp,
            tonalElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                labels.forEachIndexed { idx, (label, iconRes) ->
                    val active = idx == selectedIndex
                    val tint by animateColorAsState(
                        if (active) p.indigo else p.muted,
                        animationSpec = tween(180),
                        label = "skyNavTint",
                    )
                    val pillBg by animateColorAsState(
                        if (active) p.indigoSoft else Color.Transparent,
                        animationSpec = tween(180),
                        label = "skyNavBg",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(20.dp))
                            .background(pillBg)
                            .clickable { onSelectIndex(idx) }
                            .padding(vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            painterResource(appIconRes(iconRes)),
                            contentDescription = label,
                            tint = tint,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            label,
                            style = skyBodyStyle(10.5.sp, if (active) FontWeight.Bold else FontWeight.Medium),
                            color = tint,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
