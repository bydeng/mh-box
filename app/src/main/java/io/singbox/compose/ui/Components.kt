package io.singbox.compose.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.annotation.DrawableRes
import io.singbox.compose.R
import io.singbox.compose.ui.design.AppControlSizes
import io.singbox.compose.ui.design.AppSpacing
import java.util.Locale

/**
 * Keeps the legacy single-row layout while there is room. With a large system font
 * or a genuinely narrow container, stacking action(s) beneath the text avoids
 * squeezing the title/copy into an unusable column.
 */
internal fun shouldStackInlineActions(
    availableWidth: Dp,
    fontScale: Float,
    minInlineWidth: Dp,
): Boolean = fontScale > 1.2f || availableWidth < minInlineWidth

@Composable
fun BrandHeader(
    title: String,
    eyebrow: String,
    modifier: Modifier = Modifier,
    onMore: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(AppDimens.ChipCorner))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            SingBoxPackageMark(Modifier.size(28.dp))
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 11.dp),
        ) {
            val dark = LocalIsDarkTheme.current
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = if (dark) 22.sp else 21.sp,
                    lineHeight = 27.sp,
                    fontWeight = if (dark) FontWeight.Medium else FontWeight.SemiBold,
                    letterSpacing = if (dark) 0.35.sp else (-0.15).sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = eyebrow,
                style = MaterialTheme.typography.labelSmall,
                color = AppSemanticColors.muted,
                letterSpacing = 1.5.sp,
            )
        }
        if (onMore != null) {
            RoundIconButton(onClick = onMore) {
                Icon(painterResource(appIconRes(R.drawable.ic_more)), contentDescription = "更多")
            }
        }
    }
}

@Composable
fun SingBoxPackageMark(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.085f)
        val top = Offset(w * 0.5f, h * 0.10f)
        val left = Offset(w * 0.12f, h * 0.31f)
        val right = Offset(w * 0.88f, h * 0.31f)
        val bottomLeft = Offset(w * 0.12f, h * 0.72f)
        val bottomRight = Offset(w * 0.88f, h * 0.72f)
        val bottom = Offset(w * 0.5f, h * 0.93f)
        val center = Offset(w * 0.5f, h * 0.51f)
        drawLine(color, top, left, stroke.width)
        drawLine(color, top, right, stroke.width)
        drawLine(color, left, bottomLeft, stroke.width)
        drawLine(color, right, bottomRight, stroke.width)
        drawLine(color, bottomLeft, bottom, stroke.width)
        drawLine(color, bottomRight, bottom, stroke.width)
        drawLine(color, left, center, stroke.width)
        drawLine(color, right, center, stroke.width)
        drawLine(color, center, bottom, stroke.width)
    }
}

@Composable
fun RoundIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(42.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        shape = CircleShape,
        tonalElevation = 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(tween(240)),
        shape = RoundedCornerShape(AppDimens.LargeCardCorner),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = AppSpacing.CardHorizontal,
                vertical = AppSpacing.CardVertical,
            ),
            content = content,
        )
    }
}

@Composable
fun SettingsRow(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                leading()
            }
            Spacer(Modifier.size(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppSemanticColors.muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.size(10.dp))
            trailing()
        }
    }
}

@Composable
fun MorandiSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = AppSemanticColors.onAccentStrong,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            uncheckedThumbColor = AppSemanticColors.muted,
            uncheckedTrackColor = if (LocalIsDarkTheme.current) {
                AppSemanticColors.trackOff
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
            uncheckedBorderColor = if (LocalIsDarkTheme.current) {
                MaterialTheme.colorScheme.outline
            } else {
                MaterialTheme.colorScheme.outline
            },
        ),
    )
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    showDot: Boolean = true,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (showDot) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        }
        Text(
            text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun SectionHeading(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val textColor = if (LocalIsDarkTheme.current) {
        accent
    } else {
        lerp(accent, MaterialTheme.colorScheme.onBackground, 0.3f)
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 15.dp)
                .clip(RoundedCornerShape(50))
                .background(accent),
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                letterSpacing = 0.35.sp,
            ),
            color = textColor,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun ScreenHeader(
    title: String,
    @DrawableRes iconRes: Int,
    subtitle: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val semantic = AppSemanticColors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = RoundedCornerShape(AppDimens.ChipCorner),
            color = semantic.sageSoft,
            border = BorderStroke(AppDimens.BorderWidth, semantic.sage.copy(alpha = 0.22f)),
            tonalElevation = 0.dp,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(appIconRes(iconRes)),
                    contentDescription = null,
                    tint = semantic.sage,
                    modifier = Modifier.size(23.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 9.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = AppTextSizes.HeaderTitle,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.1).sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                modifier = Modifier.padding(top = 1.dp),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = AppTextSizes.HeaderSubtitle,
                    lineHeight = AppTextSizes.ItemMetaLine,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.25.sp,
                ),
                color = semantic.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

@Composable
fun HeaderIconButton(
    onClick: () -> Unit,
    @DrawableRes iconRes: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
) {
    val semantic = AppSemanticColors
    val container = when {
        !enabled -> MaterialTheme.colorScheme.surface.copy(alpha = 0.62f)
        destructive -> semantic.roseSoft.copy(alpha = 0.82f)
        primary -> semantic.accentStrong
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
    }
    val content = when {
        !enabled -> semantic.subtle.copy(alpha = 0.6f)
        destructive -> semantic.rose
        primary -> semantic.onAccentStrong
        else -> semantic.muted
    }
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(34.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        shape = CircleShape,
        color = container,
        border = when {
            primary -> null
            destructive -> BorderStroke(AppDimens.BorderWidth, semantic.rose.copy(alpha = 0.22f))
            else -> BorderStroke(AppDimens.BorderWidth, semantic.line.copy(alpha = 0.85f))
        },
        tonalElevation = 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painterResource(appIconRes(iconRes)),
                contentDescription = contentDescription,
                tint = content,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = AppTextSizes.SectionTitle,
            ),
            color = AppSemanticColors.muted,
            fontWeight = FontWeight.SemiBold,
        )
        trailing?.invoke()
    }
}

@Composable
fun MiniBadge(
    tint: Color,
    background: Color,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    label: String? = null,
    size: Dp = 30.dp,
    corner: Dp = AppDimens.BadgeCorner,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (iconRes != null) {
            Icon(
                painterResource(appIconRes(iconRes)),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(size * 0.58f),
            )
        } else if (!label.isNullOrBlank()) {
            Text(
                label,
                color = tint,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun SoftIconButton(
    onClick: () -> Unit,
    @DrawableRes iconRes: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(34.dp)
            .clip(RoundedCornerShape(AppDimens.ChipCorner))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(AppDimens.ChipCorner),
        color = if (!enabled) {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.62f)
        } else if (primary) {
            AppSemanticColors.accentStrong
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = if (primary) null else BorderStroke(1.dp, AppSemanticColors.line.copy(alpha = 0.8f)),
        shadowElevation = 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painterResource(appIconRes(iconRes)),
                contentDescription = contentDescription,
                tint = if (!enabled) {
                    AppSemanticColors.subtle.copy(alpha = 0.6f)
                } else if (primary) {
                    AppSemanticColors.onAccentStrong
                } else {
                    AppSemanticColors.muted
                },
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
fun GroupedCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppDimens.LargeCardCorner),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = AppDimens.CardElevation,
        border = if (LocalIsDarkTheme.current) {
            BorderStroke(AppDimens.BorderWidth, AppSemanticColors.line.copy(alpha = 0.55f))
        } else {
            null
        },
    ) {
        Column(content = content)
    }
}

@Composable
fun CompactSettingRow(
    @DrawableRes iconRes: Int? = null,
    iconTint: Color,
    title: String,
    value: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniBadge(
            tint = iconTint,
            background = iconTint.copy(alpha = 0.13f),
            iconRes = iconRes,
            size = 29.dp,
            corner = AppDimens.BadgeCorner,
        )
        Text(
            title,
            modifier = Modifier
                .weight(1f)
                .padding(start = 9.dp),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!value.isNullOrBlank()) {
            Text(
                value,
                modifier = Modifier.padding(start = 8.dp),
                style = MaterialTheme.typography.labelLarge,
                color = AppSemanticColors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        when {
            trailing != null -> {
                Spacer(Modifier.size(7.dp))
                trailing()
            }
            onClick != null -> {
                Spacer(Modifier.size(4.dp))
                Icon(
                    painterResource(appIconRes(R.drawable.ic_arrow_forward)),
                    contentDescription = null,
                    tint = AppSemanticColors.subtle,
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
fun UnifiedDialog(
    title: String,
    onDismissRequest: () -> Unit,
    confirmText: String = "完成",
    confirmEnabled: Boolean = true,
    contentScrollable: Boolean = false,
    onConfirm: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.DialogHorizontal),
            shape = RoundedCornerShape(AppDimens.DialogCorner),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 18.dp,
        ) {
            Column(modifier = Modifier.padding(AppSpacing.DialogPadding)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SoftIconButton(
                        onClick = onDismissRequest,
                        iconRes = R.drawable.ic_close,
                        contentDescription = "关闭",
                    )
                    Text(
                        title,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            lineHeight = 24.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    HeaderCapsuleButton(
                        text = confirmText,
                        onClick = onConfirm,
                        enabled = confirmEnabled,
                        primary = true,
                    )
                }
                Spacer(Modifier.height(AppSpacing.DialogSectionGap))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (contentScrollable) {
                                Modifier
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState())
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun SecondaryDialogHeader(
    title: String,
    backEnabled: Boolean,
    onBack: () -> Unit,
    infoAvailable: Boolean,
    onShowInfo: () -> Unit,
    confirmText: String?,
    confirmEnabled: Boolean,
    onConfirm: (() -> Unit)?,
) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val stacked = shouldStackInlineActions(
            availableWidth = maxWidth,
            fontScale = fontScale,
            minInlineWidth = 280.dp,
        )
        val titleStyle = MaterialTheme.typography.headlineMedium.copy(
            fontSize = 24.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
        )
        val titleContent: @Composable (Modifier) -> Unit = { textModifier ->
            Text(
                title,
                modifier = textModifier,
                style = titleStyle,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val backButton: @Composable () -> Unit = {
            SoftIconButton(
                onClick = { if (backEnabled) onBack() },
                iconRes = R.drawable.ic_arrow_back,
                contentDescription = "返回",
            )
        }
        val actions: @Composable () -> Unit = {
            if (infoAvailable) {
                HeaderCapsuleButton(
                    text = "说明",
                    onClick = onShowInfo,
                )
            }
            if (confirmText != null && onConfirm != null) {
                Spacer(Modifier.size(AppSpacing.DialogActionGap))
                HeaderCapsuleButton(
                    text = confirmText,
                    onClick = onConfirm,
                    enabled = confirmEnabled,
                    primary = true,
                )
            }
        }
        if (stacked) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppControlSizes.DialogHeaderMinHeight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    backButton()
                    titleContent(
                        Modifier
                            .weight(1f)
                            .padding(start = AppSpacing.DialogTitleStart),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = AppSpacing.DialogStackGap),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    actions()
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppControlSizes.DialogHeaderMinHeight),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                backButton()
                titleContent(
                    Modifier
                        .weight(1f)
                        .padding(start = AppSpacing.DialogTitleStart),
                )
                actions()
            }
        }
    }
}

@Composable
fun SecondaryDialog(
    title: String,
    onDismissRequest: () -> Unit,
    infoText: String? = null,
    confirmText: String? = "完成",
    confirmEnabled: Boolean = true,
    backEnabled: Boolean = true,
    contentScrollable: Boolean = false,
    onConfirm: (() -> Unit)? = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    var showInfo by remember { mutableStateOf(false) }
    Dialog(
        onDismissRequest = {
            if (backEnabled) onDismissRequest()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .imePadding()
                    .padding(horizontal = AppDimens.ScreenHorizontal)
                    .padding(bottom = AppSpacing.DialogBottom),
            ) {
                Spacer(Modifier.height(AppSpacing.DialogHeaderTop))
                SecondaryDialogHeader(
                    title = title,
                    backEnabled = backEnabled,
                    onBack = onDismissRequest,
                    infoAvailable = infoText != null,
                    onShowInfo = { showInfo = true },
                    confirmText = confirmText,
                    confirmEnabled = confirmEnabled,
                    onConfirm = onConfirm,
                )
                Spacer(Modifier.height(AppSpacing.DialogHeaderGap))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .then(
                            if (contentScrollable) {
                                Modifier.verticalScroll(rememberScrollState())
                            } else {
                                Modifier
                            },
                        ),
                    content = content,
                )
            }
        }
    }
    if (showInfo && infoText != null) {
        UnifiedDialog(
            title = "说明",
            onDismissRequest = { showInfo = false },
            confirmText = "知道了",
            onConfirm = { showInfo = false },
        ) {
            Text(
                infoText,
                style = MaterialTheme.typography.bodyMedium,
                color = AppSemanticColors.muted,
            )
        }
    }
}

@Composable
fun HeaderCapsuleButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    primary: Boolean = false,
    destructive: Boolean = false,
    @DrawableRes iconRes: Int? = null,
    modifier: Modifier = Modifier,
) {
    val container = when {
        !enabled -> MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
        destructive -> AppSemanticColors.roseSoft.copy(alpha = 0.82f)
        primary -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val content = when {
        !enabled -> AppSemanticColors.subtle
        destructive -> AppSemanticColors.rose
        primary -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = AppControlSizes.CapsuleMinHeight),
        shape = RoundedCornerShape(50),
        color = container,
        contentColor = content,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = AppSpacing.CapsuleHorizontal,
                vertical = AppSpacing.CapsuleVertical,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconRes != null) {
                Icon(
                    painterResource(appIconRes(iconRes)),
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.size(4.dp))
            }
            Text(
                text,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                ),
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun HeroBackground(modifier: Modifier = Modifier) {
    val semantic = LocalSemanticColors.current
    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                listOf(semantic.heroStart, semantic.heroEnd),
            ),
        ),
    )
}

fun formatRate(value: Long): String {
    if (value < 1024) return "$value B/s"
    val kb = value / 1024.0
    if (kb < 1024) return String.format(Locale.getDefault(), "%.1f KB/s", kb)
    return String.format(Locale.getDefault(), "%.1f MB/s", kb / 1024.0)
}

fun formatTraffic(value: Long): String {
    if (value < 1024) return "$value B"
    val kb = value / 1024.0
    if (kb < 1024) return String.format(Locale.getDefault(), "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format(Locale.getDefault(), "%.1f MB", mb)
    return String.format(Locale.getDefault(), "%.2f GB", mb / 1024.0)
}
