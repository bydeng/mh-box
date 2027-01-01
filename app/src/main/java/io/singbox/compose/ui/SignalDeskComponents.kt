package io.singbox.compose.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.singbox.compose.R
import io.singbox.compose.data.AppThemeStyle
import io.singbox.compose.data.ThemeMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

/* ---------- 信号台设计令牌（对应效果图 CSS 变量） ---------- */

internal data class SignalPalette(
    val dark: Boolean,
    val paper: Color,
    val surface: Color,
    val surface2: Color,
    val surface3: Color,
    val ink: Color,
    val ink2: Color,
    val muted: Color,
    val subtle: Color,
    val line: Color,
    val lineSoft: Color,
    val forest: Color,
    val forest2: Color,
    val forest3: Color,
    val lime: Color,
    val limeInk: Color,
    val limeSoft: Color,
    val limeLine: Color,
    val sky: Color,
    val skyInk: Color,
    val skySoft: Color,
    val skyLine: Color,
    val orange: Color,
    val orangeSoft: Color,
    val orangeInk: Color,
    val rose: Color,
    val roseSoft: Color,
    val roseInk: Color,
    val sand: Color,
    val sandSoft: Color,
    val sandInk: Color,
    val ok: Color,
    val okSoft: Color,
    val heroText: Color,
    val heroMuted: Color,
    val heroLine: Color,
    val toggleOn: Color,
    val toggleKnob: Color,
)

private val SignalLightTokens = SignalPalette(
    dark = false,
    paper = Color(0xFFEEF1EB),
    surface = Color(0xFFFAFBF7),
    surface2 = Color(0xFFE5EAE3),
    surface3 = Color(0xFFD8E0D8),
    ink = Color(0xFF0D1F1A),
    ink2 = Color(0xFF31463F),
    muted = Color(0xFF5C6E66),
    subtle = Color(0xFF8A9992),
    line = Color(0xFFC9D3CB),
    lineSoft = Color(0xFFDFE6DF),
    forest = Color(0xFF0E3A2F),
    forest2 = Color(0xFF08271F),
    forest3 = Color(0xFF1B5545),
    lime = Color(0xFFD9F36A),
    limeInk = Color(0xFF182D0B),
    limeSoft = Color(0xFFEAF5C6),
    limeLine = Color(0xFFC5DF58),
    sky = Color(0xFFB7D8F0),
    skyInk = Color(0xFF1E4C6B),
    skySoft = Color(0xFFDDEBF5),
    skyLine = Color(0xFFA9CCE6),
    orange = Color(0xFFFF6A3D),
    orangeSoft = Color(0xFFFFE3D8),
    orangeInk = Color(0xFF8C3118),
    rose = Color(0xFFC24A52),
    roseSoft = Color(0xFFF6DEE0),
    roseInk = Color(0xFF7F2830),
    sand = Color(0xFFB68536),
    sandSoft = Color(0xFFF2E5CD),
    sandInk = Color(0xFF6A4B1B),
    ok = Color(0xFF1D6A4D),
    okSoft = Color(0xFFD8EDE1),
    heroText = Color(0xFFF2F7F0),
    heroMuted = Color(0xFFF2F7F0).copy(alpha = 0.62f),
    heroLine = Color(0xFFF2F7F0).copy(alpha = 0.13f),
    toggleOn = Color(0xFF0E3A2F),
    toggleKnob = Color(0xFFD9F36A),
)

private val SignalDarkTokens = SignalPalette(
    dark = true,
    paper = Color(0xFF0B1512),
    surface = Color(0xFF13211C),
    surface2 = Color(0xFF1A2C26),
    surface3 = Color(0xFF223A32),
    ink = Color(0xFFECF3EE),
    ink2 = Color(0xFFC5D3CC),
    muted = Color(0xFF98ABA2),
    subtle = Color(0xFF6E8379),
    line = Color(0xFF2A3E36),
    lineSoft = Color(0xFF1F312A),
    forest = Color(0xFF154638),
    forest2 = Color(0xFF0B2A22),
    forest3 = Color(0xFF1F5C4A),
    lime = Color(0xFFD9F36A),
    limeInk = Color(0xFF16290D),
    limeSoft = Color(0x1FD9F36A),
    limeLine = Color(0x5CD9F36A),
    sky = Color(0xFF9FCBEA),
    skyInk = Color(0xFFB9DEF7),
    skySoft = Color(0x219FCBEA),
    skyLine = Color(0x4C9FCBEA),
    orange = Color(0xFFFF7E56),
    orangeSoft = Color(0x24FF7E56),
    orangeInk = Color(0xFFFFB69D),
    rose = Color(0xFFE57A82),
    roseSoft = Color(0x26E57A82),
    roseInk = Color(0xFFF4ADB2),
    sand = Color(0xFFD8AC64),
    sandSoft = Color(0x24D8AC64),
    sandInk = Color(0xFFE9C994),
    ok = Color(0xFF7ED4A9),
    okSoft = Color(0x217ED4A9),
    heroText = Color(0xFFF2F7F0),
    heroMuted = Color(0xFFF2F7F0).copy(alpha = 0.60f),
    heroLine = Color(0xFFF2F7F0).copy(alpha = 0.14f),
    toggleOn = Color(0xFFD9F36A),
    toggleKnob = Color(0xFF13260F),
)

@Composable
internal fun signalPalette(): SignalPalette =
    if (LocalIsDarkTheme.current) SignalDarkTokens else SignalLightTokens

internal fun signalDisplayStyle(
    fontSize: TextUnit,
    fontWeight: FontWeight = FontWeight.Bold,
    letterSpacing: TextUnit = 0.sp,
    lineHeight: TextUnit = TextUnit.Unspecified,
): TextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = fontSize,
    fontWeight = fontWeight,
    letterSpacing = letterSpacing,
    lineHeight = lineHeight,
)

internal fun signalMonoStyle(
    fontSize: TextUnit,
    fontWeight: FontWeight = FontWeight.SemiBold,
    letterSpacing: TextUnit = 0.sp,
): TextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = fontSize,
    fontWeight = fontWeight,
    letterSpacing = letterSpacing,
)

internal fun signalBodyStyle(
    fontSize: TextUnit,
    fontWeight: FontWeight = FontWeight.Normal,
    lineHeight: TextUnit = TextUnit.Unspecified,
): TextStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = fontSize,
    fontWeight = fontWeight,
    lineHeight = lineHeight,
)

internal enum class SignalTone {
    SAND,
    SKY,
    OK,
    ROSE,
    ORANGE,
    LIME,
    GRAY,
}

internal fun signalToneColors(p: SignalPalette, tone: SignalTone): Pair<Color, Color> = when (tone) {
    SignalTone.SAND -> p.sandSoft to p.sandInk
    SignalTone.SKY -> p.skySoft to p.skyInk
    SignalTone.OK -> p.okSoft to p.ok
    SignalTone.ROSE -> p.roseSoft to p.roseInk
    SignalTone.ORANGE -> p.orangeSoft to p.orangeInk
    SignalTone.LIME -> p.limeSoft to p.limeInk
    SignalTone.GRAY -> p.surface2 to p.muted
}

/* ---------- 基础容器 ---------- */

@Composable
internal fun SignalCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(22.dp),
    color: Color = signalPalette().surface,
    borderColor: Color = signalPalette().lineSoft,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val base = modifier.fillMaxWidth()
    if (onClick != null) {
        Surface(
            onClick = onClick,
            modifier = base,
            shape = shape,
            color = color,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 0.dp,
            shadowElevation = 1.dp,
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = base,
            shape = shape,
            color = color,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 0.dp,
            shadowElevation = 1.dp,
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}

@Composable
internal fun SignalTile(
    iconRes: Int,
    tone: SignalTone,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    corner: Dp = 13.dp,
) {
    val p = signalPalette()
    val (background, foreground) = signalToneColors(p, tone)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(appIconRes(iconRes)),
            contentDescription = null,
            tint = foreground,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

@Composable
internal fun SignalBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    corner: Dp = 12.dp,
    iconSize: Dp = 21.dp,
) {
    val p = signalPalette()
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(p.forest),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(appIconRes(R.drawable.ic_nav_routing)),
            contentDescription = null,
            tint = p.lime,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
internal fun SignalIconButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    container: Color? = null,
    contentTint: Color? = null,
) {
    val p = signalPalette()
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(size),
        shape = CircleShape,
        color = container ?: p.surface,
        border = BorderStroke(1.dp, p.lineSoft),
        shadowElevation = 1.dp,
        tonalElevation = 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painterResource(appIconRes(iconRes)),
                contentDescription = contentDescription,
                tint = if (enabled) {
                    contentTint ?: p.ink
                } else {
                    (contentTint ?: p.ink).copy(alpha = 0.35f)
                },
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
internal fun SignalPill(
    text: String,
    foreground: Color,
    background: Color,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 10.sp,
    fontFamily: FontFamily = FontFamily.SansSerif,
    fontWeight: FontWeight = FontWeight.Bold,
    corner: Dp = 6.dp,
    minHeight: Dp = 19.dp,
    paddingHorizontal: Dp = 6.dp,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(corner),
        color = background,
        tonalElevation = 0.dp,
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = minHeight)
                .padding(horizontal = paddingHorizontal),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = fontSize,
                    fontWeight = fontWeight,
                    lineHeight = fontSize * 1.25f,
                ),
                color = foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun SignalSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    val p = signalPalette()
    Text(
        text,
        modifier = modifier.padding(start = 4.dp, end = 4.dp, top = 11.dp, bottom = 5.dp),
        style = signalBodyStyle(12.sp, FontWeight.Bold),
        color = p.muted,
    )
}

@Composable
internal fun SignalTabHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val p = signalPalette()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = signalDisplayStyle(27.sp, FontWeight.ExtraBold, (-0.5).sp, 29.sp),
                color = p.ink,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    modifier = Modifier.padding(top = 4.dp),
                    style = signalBodyStyle(11.5.sp, FontWeight.Medium),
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
internal fun SignalSubHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val p = signalPalette()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SignalIconButton(
            iconRes = R.drawable.ic_arrow_back,
            contentDescription = "返回首页",
            onClick = onBack,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 9.dp, end = 6.dp),
        ) {
            Text(
                title,
                style = signalDisplayStyle(22.sp, FontWeight.ExtraBold, (-0.2).sp, 25.sp),
                color = p.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    modifier = Modifier.padding(top = 3.dp),
                    style = signalBodyStyle(10.5.sp, FontWeight.Medium),
                    color = p.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            content = actions,
        )
    }
}

internal enum class SignalButtonTone {
    INK,
    SOFT,
    DANGER,
    LIME,
    ROSE,
    GHOST,
}

@Composable
internal fun SignalCapsuleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tone: SignalButtonTone = SignalButtonTone.SOFT,
    iconRes: Int? = null,
    iconSize: Dp = 14.dp,
    height: Dp = 34.dp,
    corner: Dp = 99.dp,
    contentPadding: Dp = 12.dp,
) {
    val p = signalPalette()
    val (background, foreground, borderColor) = when (tone) {
        SignalButtonTone.INK -> Triple(p.ink, p.paper, Color.Transparent)
        SignalButtonTone.SOFT -> Triple(p.surface2, p.ink, p.lineSoft)
        SignalButtonTone.DANGER -> Triple(p.roseSoft, p.roseInk, p.rose.copy(alpha = 0.22f))
        SignalButtonTone.LIME -> Triple(p.lime, p.limeInk, Color.Transparent)
        SignalButtonTone.ROSE -> Triple(
            Color(0x21FF6A3D),
            Color(0xFFFFB8A2),
            Color(0x40FF825A),
        )
        SignalButtonTone.GHOST -> Triple(Color.White.copy(alpha = 0.08f), p.heroText, p.heroLine)
    }
    val alpha = if (enabled) 1f else 0.42f
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = height),
        shape = RoundedCornerShape(corner),
        color = background.copy(alpha = background.alpha * alpha),
        border = if (borderColor == Color.Transparent) {
            null
        } else {
            BorderStroke(1.dp, borderColor.copy(alpha = borderColor.alpha * alpha))
        },
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = height)
                .padding(horizontal = contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        ) {
            if (iconRes != null) {
                Icon(
                    painterResource(appIconRes(iconRes)),
                    contentDescription = null,
                    tint = foreground.copy(alpha = alpha),
                    modifier = Modifier.size(iconSize),
                )
            }
            Text(
                text,
                style = signalBodyStyle(11.5.sp, FontWeight.Bold),
                color = foreground.copy(alpha = alpha),
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun SignalToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val p = signalPalette()
    val container by animateColorAsState(
        if (checked) p.toggleOn else p.surface3,
        animationSpec = tween(180),
        label = "signalToggleContainer",
    )
    val knobOffset by animateDpAsState(
        if (checked) 18.dp else 2.dp,
        animationSpec = tween(180),
        label = "signalToggleKnob",
    )
    Box(
        modifier = modifier
            .size(width = 40.dp, height = 24.dp)
            .clip(RoundedCornerShape(99.dp))
            .background(container)
            .border(1.dp, if (checked) Color.Transparent else p.line, RoundedCornerShape(99.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(1.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .padding(start = knobOffset - 1.dp)
                .size(18.dp)
                .clip(CircleShape)
                .background(if (checked) p.toggleKnob else p.surface),
        )
    }
}

@Composable
internal fun SignalThemeSeg(
    selected: ThemeMode,
    onSelected: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = signalPalette()
    val options = listOf(
        Triple(ThemeMode.SYSTEM, "跟随系统", R.drawable.ic_theme_auto),
        Triple(ThemeMode.LIGHT, "浅色", R.drawable.ic_theme_light),
        Triple(ThemeMode.DARK, "深色", R.drawable.ic_theme_dark),
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.lineSoft),
        shadowElevation = 1.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            options.forEach { (mode, label, iconRes) ->
                val active = mode == selected
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) p.ink else Color.Transparent)
                        .clickable { onSelected(mode) }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(
                        painterResource(appIconRes(iconRes)),
                        contentDescription = null,
                        tint = if (active) p.paper else p.muted,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        label,
                        style = signalBodyStyle(11.5.sp, if (active) FontWeight.Bold else FontWeight.SemiBold),
                        color = if (active) p.paper else p.muted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SignalThemeStyleSeg(
    selected: AppThemeStyle,
    onSelected: (AppThemeStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = signalPalette()
    val options = listOf(
        Triple(AppThemeStyle.CLASSIC, "原版", R.drawable.ic_theme_auto),
        Triple(AppThemeStyle.SIGNAL_DESK, "信号台", R.drawable.ic_nav_routing),
        Triple(AppThemeStyle.OBSIDIAN_GLASS, "极夜琉璃", R.drawable.ic_theme_dark),
        Triple(AppThemeStyle.SKY_LAVENDER, "晴空", R.drawable.ic_theme_light),
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.lineSoft),
        shadowElevation = 1.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            options.forEach { (style, label, iconRes) ->
                val active = style == selected
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) p.ink else Color.Transparent)
                        .clickable { onSelected(style) }
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                ) {
                    Icon(
                        painterResource(appIconRes(iconRes)),
                        contentDescription = null,
                        tint = if (active) p.paper else p.muted,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        label,
                        style = signalBodyStyle(11.sp, if (active) FontWeight.Bold else FontWeight.SemiBold),
                        color = if (active) p.paper else p.muted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SignalFlag(
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    RegionBadge(
        name = name,
        size = size,
        corner = size * 0.28f,
        fontSize = (size.value * 0.5f).sp,
        modifier = modifier,
    )
}

@Composable
internal fun SignalSparkline(
    points: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        if (points.size < 2) return@Canvas
        val maxValue = points.maxOrNull()?.takeIf { it > 0f } ?: 1f
        val stepX = size.width / (points.size - 1).toFloat()
        val path = Path()
        points.forEachIndexed { index, value ->
            val x = index * stepX
            val normalized = (value / maxValue).coerceIn(0f, 1f)
            val y = size.height - normalized * (size.height - 2.dp.toPx()) - 1.dp.toPx()
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = 1.6.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
internal fun rememberSignalTrafficSeries(
    rate: Long,
    active: Boolean,
): List<Float> {
    val sample = rate.toFloat().coerceAtLeast(if (active) 1f else 0f)
    val series = remember { mutableStateListOf<Float>().apply { repeat(16) { add(0f) } } }
    LaunchedEffect(sample) {
        series.removeAt(0)
        series.add(sample)
    }
    return series.mapIndexed { index, value ->
        if (value <= 0f) {
            0f
        } else {
            val wave = 0.78f + 0.30f * abs(sin(index * 1.37f + 0.4f))
            value * wave
        }
    }
}

internal fun splitRate(rate: Long): Pair<String, String> {
    if (rate < 1024) return rate.toString() to "B/s"
    val kb = rate / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.1f", kb) to "KB/s"
    return String.format(Locale.US, "%.1f", kb / 1024.0) to "MB/s"
}

internal fun formatKernelVersion(raw: String): String {
    val trimmed = raw.trim().ifBlank { return "-" }
    return if (trimmed.startsWith("v", ignoreCase = true)) trimmed else "v$trimmed"
}

internal fun formatNumber(value: Int): String =
    String.format(Locale.US, "%,d", value)

internal fun formatNumber(value: Long): String =
    String.format(Locale.US, "%,d", value)

internal fun Modifier.signalDashedBorder(
    color: Color,
    width: Dp = 1.5.dp,
    radius: Dp = 22.dp,
): Modifier = drawBehind {
    val strokeWidth = width.toPx()
    val inset = strokeWidth / 2f
    val rect = Rect(inset, inset, size.width - inset, size.height - inset)
    val path = Path().apply {
        addRoundRect(RoundRect(rect, CornerRadius(radius.toPx(), radius.toPx())))
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokeWidth,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
        ),
    )
}

/** 列表首尾项拼成一张“账单”卡片时使用的圆角形状。 */
internal fun sheetItemShape(radius: Dp, first: Boolean, last: Boolean): RoundedCornerShape =
    RoundedCornerShape(
        topStart = if (first) radius else 0.dp,
        topEnd = if (first) radius else 0.dp,
        bottomStart = if (last) radius else 0.dp,
        bottomEnd = if (last) radius else 0.dp,
    )

/** 信号台纸面背景上的 26dp 细网格，只铺在屏幕上半部。 */
@Composable
internal fun SignalGridBackdrop(modifier: Modifier = Modifier) {
    val dark = LocalIsDarkTheme.current
    val lineColor = if (dark) {
        Color(0xFFECF3EE).copy(alpha = 0.035f)
    } else {
        Color(0xFF0D1F1A).copy(alpha = 0.045f)
    }
    Canvas(modifier) {
        val step = 26.dp.toPx()
        val fadeHeight = size.height * 0.58f
        var x = 0f
        while (x <= size.width) {
            drawLine(
                color = lineColor,
                start = Offset(x, 0f),
                end = Offset(x, fadeHeight),
                strokeWidth = 1f,
            )
            x += step
        }
        var y = 0f
        while (y <= fadeHeight) {
            drawLine(
                color = lineColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 1f,
            )
            y += step
        }
    }
}
