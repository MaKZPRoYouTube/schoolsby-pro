package by.schoolbypro.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.PlusJakartaFontFamily
import by.schoolbypro.ui.theme.StatusPositive
import by.schoolbypro.ui.theme.concentricRadius
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import kotlin.math.abs

/**
 * Smooth 0f..1f collapse fraction for Apple Large Title -> Inline Glass Top Bar transitions.
 */
@Composable
fun rememberHeaderCollapseFraction(
    listState: LazyListState,
    thresholdDp: Dp = 44.dp
): Float {
    val thresholdPx = with(LocalDensity.current) { thresholdDp.toPx().coerceAtLeast(1f) }
    val fraction by remember(listState, thresholdPx) {
        derivedStateOf {
            when {
                listState.firstVisibleItemIndex > 0 -> 1f
                else -> (listState.firstVisibleItemScrollOffset / thresholdPx).coerceIn(0f, 1f)
            }
        }
    }
    return fraction
}

/**
 * Scrollable Apple iOS Large Title block placed as the first LazyColumn item.
 */
@Composable
fun AppleLargeTitleHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badgeText: String? = null,
    collapseFraction: Float = 0f
) {
    val appearance = LocalAppearance.current
    val alpha = (1f - collapseFraction * 1.15f).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                if (!appearance.powerSavingMode) {
                    this.alpha = alpha
                    val scale = 1f - collapseFraction * 0.03f
                    scaleX = scale
                    scaleY = scale
                }
            }
            .padding(top = 4.dp, bottom = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (!badgeText.isNullOrBlank()) {
                AppleStatusPill(
                    text = badgeText,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
                    contentColor = MaterialTheme.colorScheme.primary
                )
            }
        }
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Circular iOS 27 Liquid Glass navigation/action droplet button with minimum 48.dp touch target,
 * real-time Haze backdrop blur, GPU curved-edge refraction, and crisp Fresnel specular rim.
 */
@Composable
fun LiquidGlassIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.primary,
    hazeState: HazeState? = null
) {
    val appearance = LocalAppearance.current
    val effectiveHaze = hazeState ?: LocalFloatingIconHazeState.current ?: LocalBackdropHazeState.current
    val backgroundColor = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val outline = MaterialTheme.colorScheme.outlineVariant
    val glassShader = rememberLiquidGlassShader()

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed && !appearance.powerSavingMode -> 0.90f
            else -> 1f
        },
        animationSpec = if (appearance.powerSavingMode) tween(0) else AppleSprings.Press,
        label = "glass_icon_btn_scale"
    )

    val hasRealBlur = effectiveHaze != null && !appearance.powerSavingMode && HazeDefaults.blurEnabled()
    val glassFill = if (appearance.powerSavingMode) {
        surface
    } else if (hasRealBlur) {
        if (appearance.isDark) Color(0xFF1A1B22).copy(alpha = 0.24f) else Color.White.copy(alpha = 0.18f)
    } else {
        surface.copy(alpha = if (appearance.isDark) 0.76f else 0.78f)
    }
    val fallbackTint = surface.copy(alpha = if (appearance.isDark) 0.88f else 0.88f)
    val pressProgress = if (isPressed && !appearance.powerSavingMode) 1f else 0f

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                enabled = enabled && !isLoading,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = false, radius = 22.dp),
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .then(
                    if (!appearance.powerSavingMode) {
                        Modifier.shadow(
                            elevation = if (appearance.isDark) 12.dp else 10.dp,
                            shape = CircleShape,
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = if (appearance.isDark) 0.42f else 0.14f),
                            spotColor = Color.Black.copy(alpha = if (appearance.isDark) 0.34f else 0.10f)
                        )
                    } else Modifier
                )
                .clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            // Layer A: Real-time blurred & edge-refracted backdrop
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(CircleShape)
                    .appleBackdropBlur(
                        hazeState = effectiveHaze,
                        backgroundColor = backgroundColor,
                        tintColor = glassFill,
                        fallbackTintColor = fallbackTint,
                        accentTintColor = primary.copy(alpha = if (appearance.isDark) 0.06f else 0.03f),
                        blurRadius = 20.dp,
                        noiseFactor = 0.035f,
                        blurEnabled = !appearance.powerSavingMode
                    )
                    .liquidGlassRefraction(
                        cornerRadius = 21.dp,
                        enabled = hasRealBlur && !appearance.powerSavingMode,
                        refractionStrength = 7.dp,
                        chromaticSpread = 1.4.dp
                    )
            )

            // Layer B: Optical Fresnel glass rim & specular catchlight
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .liquidGlassSurface(
                        cornerRadius = 21.dp,
                        glassFill = glassFill,
                        tintColor = primary,
                        isDark = appearance.isDark,
                        powerSavingMode = appearance.powerSavingMode,
                        shader = glassShader,
                        hasBackdropBlur = hasRealBlur,
                        pressProgressProvider = { pressProgress },
                        outlineColor = outline
                    )
            )

            // Layer C: Razor-sharp foreground glyph / spinner
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = tint
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) tint else tint.copy(alpha = 0.42f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/**
 * Native Apple Reminders-style circular completion toggle inside a 48.dp touch target.
 */
@Composable
fun AppleChecklistButton(
    checked: Boolean,
    onToggle: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val appearance = LocalAppearance.current
    val primary = MaterialTheme.colorScheme.primary
    val outline = MaterialTheme.colorScheme.outlineVariant
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            isPressed && !appearance.powerSavingMode -> 0.86f
            checked && !appearance.powerSavingMode -> 1.04f
            else -> 1f
        },
        animationSpec = if (appearance.powerSavingMode) tween(0) else AppleSprings.Press,
        label = "apple_check_scale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (checked) primary else Color.Transparent,
        animationSpec = tween(if (appearance.powerSavingMode) 0 else 150),
        label = "apple_check_bg"
    )
    val ringColor by animateColorAsState(
        targetValue = if (checked) primary else outline,
        animationSpec = tween(if (appearance.powerSavingMode) 0 else 150),
        label = "apple_check_ring"
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = false, radius = 22.dp),
                role = Role.Checkbox,
                onClick = onToggle
            )
            .semantics {
                this.contentDescription = contentDescription
                this.stateDescription = if (checked) "checked" else "unchecked"
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(bgColor)
                .border(width = 1.75.dp, color = ringColor, shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

/**
 * Native iOS-style capsule switch (51.dp x 31.dp visual track centered inside 48.dp touch height).
 */
@Composable
fun AppleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val appearance = LocalAppearance.current
    val trackWidth = 51.dp
    val trackHeight = 31.dp
    val thumbSize = 27.dp
    val trackPadding = 2.dp

    val activeTrack = if (appearance.isDark) Color(0xFF30D158) else StatusPositive
    val inactiveTrack = if (appearance.isDark) Color(0xFF39393D) else Color(0xFFE5E5EA)

    val trackColor by animateColorAsState(
        targetValue = if (checked) activeTrack else inactiveTrack,
        animationSpec = tween(if (appearance.powerSavingMode) 0 else 160),
        label = "ios_switch_track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) trackWidth - thumbSize - trackPadding else trackPadding,
        animationSpec = if (appearance.powerSavingMode) tween(0) else AppleSprings.DpCapsule,
        label = "ios_switch_thumb"
    )

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) }
            )
            .alpha(if (enabled) 1f else 0.5f),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = trackWidth, height = trackHeight)
                .clip(CircleShape)
                .background(trackColor),
            contentAlignment = Alignment.CenterStart
        ) {
            Surface(
                modifier = Modifier
                    .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                    .size(thumbSize),
                shape = CircleShape,
                color = Color.White,
                shadowElevation = if (appearance.powerSavingMode) 0.dp else 2.dp
            ) {}
        }
    }
}

/**
 * Apple iOS 27 sliding segmented capsule control with spring thumb physics.
 */
@Composable
fun <T> AppleSegmentedControl(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    labelProvider: (T) -> String,
    modifier: Modifier = Modifier,
    optionTagProvider: ((T) -> String)? = null
) {
    if (options.isEmpty()) return
    val appearance = LocalAppearance.current
    val backdropHaze = LocalBackdropHazeState.current
    val backgroundColor = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val outerRadius = 18.dp
    val inset = 3.dp
    val innerRadius = remember { concentricRadius(outerRadius, inset) }
    val trackShape = remember { RoundedCornerShape(outerRadius) }
    val thumbShape = remember { RoundedCornerShape(innerRadius) }

    val hasRealBackdropBlur = backdropHaze != null && !appearance.powerSavingMode && HazeDefaults.blurEnabled()
    val trackBg = if (appearance.powerSavingMode) {
        MaterialTheme.colorScheme.surfaceVariant
    } else if (appearance.isDark) {
        Color(0xFF1A1B22).copy(alpha = if (hasRealBackdropBlur) 0.36f else 0.56f)
    } else {
        Color.White.copy(alpha = if (hasRealBackdropBlur) 0.30f else 0.48f)
    }
    val fallbackTrackBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.70f)

    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    val itemHeight = 42.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(trackShape)
            .then(
                if (hasRealBackdropBlur) {
                    Modifier.appleBackdropBlur(
                        hazeState = backdropHaze,
                        backgroundColor = backgroundColor,
                        tintColor = trackBg,
                        fallbackTintColor = fallbackTrackBg,
                        accentTintColor = primary.copy(alpha = if (appearance.isDark) 0.04f else 0.02f),
                        blurRadius = 16.dp,
                        noiseFactor = 0.03f,
                        blurEnabled = true
                    )
                } else {
                    Modifier.background(trackBg)
                }
            )
            .border(
                width = 0.85.dp,
                brush = Brush.linearGradient(
                    colors = if (appearance.isDark) {
                        listOf(
                            Color.White.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.08f)
                        )
                    } else {
                        listOf(
                            Color.White.copy(alpha = 0.92f),
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.26f)
                        )
                    }
                ),
                shape = trackShape
            )
            .padding(inset)
    ) {
        val count = options.size
        val slotWidth = maxWidth / count
        val indicatorOffset by animateDpAsState(
            targetValue = slotWidth * selectedIndex,
            animationSpec = if (appearance.powerSavingMode) tween(0) else AppleSprings.DpCapsule,
            label = "segmented_thumb_offset"
        )
        val animatedIndex by animateFloatAsState(
            targetValue = selectedIndex.toFloat(),
            animationSpec = if (appearance.powerSavingMode) tween(0) else AppleSprings.Capsule,
            label = "segmented_thumb_stretch"
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(indicatorOffset.roundToPx(), 0) }
                .width(slotWidth)
                .height(itemHeight)
                .graphicsLayer {
                    if (!appearance.powerSavingMode) {
                        val travel = abs(animatedIndex - selectedIndex.toFloat()).coerceIn(0f, 1f)
                        scaleX = 1f + travel * 0.10f
                        scaleY = 1f - travel * 0.03f
                    }
                }
                .then(
                    if (!appearance.powerSavingMode) {
                        Modifier.shadow(
                            elevation = 5.dp,
                            shape = thumbShape,
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = if (appearance.isDark) 0.34f else 0.12f),
                            spotColor = Color.Black.copy(alpha = if (appearance.isDark) 0.28f else 0.08f)
                        )
                    } else Modifier
                )
                .clip(thumbShape)
                .background(
                    Brush.verticalGradient(
                        colors = if (appearance.isDark) {
                            listOf(
                                Color.White.copy(alpha = 0.28f),
                                Color.White.copy(alpha = 0.12f),
                                Color.White.copy(alpha = 0.18f)
                            )
                        } else {
                            listOf(
                                Color.White.copy(alpha = 0.84f),
                                Color.White.copy(alpha = 0.44f),
                                Color.White.copy(alpha = 0.62f)
                            )
                        }
                    )
                )
                .border(
                    width = 0.9.dp,
                    brush = Brush.linearGradient(
                        colors = if (appearance.isDark) {
                            listOf(
                                Color.White.copy(alpha = 0.38f),
                                Color.White.copy(alpha = 0.10f),
                                Color.White.copy(alpha = 0.24f)
                            )
                        } else {
                            listOf(
                                Color.White.copy(alpha = 1.0f),
                                Color.White.copy(alpha = 0.42f),
                                Color.White.copy(alpha = 0.90f)
                            )
                        }
                    ),
                    shape = thumbShape
                )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(if (appearance.powerSavingMode) 0 else 130),
                    label = "segmented_text"
                )

                val itemTag = optionTagProvider?.invoke(option)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(itemHeight)
                        .clip(thumbShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(option) }
                        )
                        .then(if (itemTag != null) Modifier.testTag(itemTag) else Modifier)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelProvider(option),
                        fontSize = 12.sp,
                        letterSpacing = (-0.15).sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Apple Inset Grouped Section with tracked uppercase header, frosted card body, and optional footer.
 */
@Composable
fun AppleInsetSection(
    title: String,
    modifier: Modifier = Modifier,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            letterSpacing = 0.6.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
        )
        GlassCard(
            cornerRadius = 22.dp,
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
        if (!footer.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

/**
 * Native iOS Settings / Grouped List row with rounded-square tinted icon tile and disclosure chevron.
 */
@Composable
fun AppleGroupedRow(
    title: String,
    icon: ImageVector,
    iconBgColor: Color,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailingText: String? = null,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null
) {
    val rowModifier = modifier
        .fillMaxWidth()
        .heightIn(min = 52.dp)
        .then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        )
        .padding(horizontal = 16.dp, vertical = 10.dp)

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(iconBgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(17.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!trailingText.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailingText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(8.dp))
            trailingContent()
        }
        if (showChevron) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun AppleGroupedDivider(
    insetStart: Dp = 58.dp,
    insetEnd: Dp = 16.dp
) {
    HorizontalDivider(
        modifier = Modifier.padding(start = insetStart, end = insetEnd),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    )
}

/**
 * Thin iOS top progress bar shown cleanly beneath the Liquid Glass header during loads/syncs.
 */
@Composable
fun AppleLinearLoadingBar(
    visible: Boolean,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)) + expandVertically(tween(150)),
        exit = fadeOut(tween(150)) + shrinkVertically(tween(150)),
        modifier = modifier
    ) {
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            strokeCap = StrokeCap.Round
        )
    }
}

/**
 * Compact rounded iOS capsule badge for live background states ("Демо-режим", "Догрузка недель…").
 */
@Composable
fun AppleStatusPill(
    text: String,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.13f),
    contentColor: Color = MaterialTheme.colorScheme.primary
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(12.dp),
                strokeWidth = 1.75.dp,
                color = contentColor
            )
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun AppleSheetGrabber(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 36.dp, height = 5.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f))
        )
    }
}

/**
 * Primary filled Apple capsule CTA with press spring physics and inline loading state.
 */
@Composable
fun ApplePrimaryCapsuleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    val appearance = LocalAppearance.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !appearance.powerSavingMode) 0.97f else 1f,
        animationSpec = if (appearance.powerSavingMode) tween(0) else AppleSprings.Press,
        label = "primary_capsule_scale"
    )

    Surface(
        modifier = modifier
            .heightIn(min = 50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(50))
            .clickable(
                enabled = enabled && !isLoading,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.Button,
                onClick = onClick
            )
            .alpha(if (enabled || isLoading) 1f else 0.52f),
        shape = RoundedCornerShape(50),
        color = containerColor,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = contentColor
                )
                Spacer(modifier = Modifier.width(8.dp))
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = contentColor
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = PlusJakartaFontFamily,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Tinted Liquid Glass secondary capsule CTA (replaces boxy Material OutlinedButtons).
 */
@Composable
fun AppleTintedCapsuleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null,
    tintColor: Color = MaterialTheme.colorScheme.primary
) {
    val appearance = LocalAppearance.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && !appearance.powerSavingMode) 0.97f else 1f,
        animationSpec = if (appearance.powerSavingMode) tween(0) else AppleSprings.Press,
        label = "tinted_capsule_scale"
    )
    val bgColor = tintColor.copy(alpha = if (appearance.isDark) 0.18f else 0.11f)

    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(50))
            .clickable(
                enabled = enabled && !isLoading,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.Button,
                onClick = onClick
            )
            .alpha(if (enabled || isLoading) 1f else 0.48f),
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = BorderStroke(0.8.dp, tintColor.copy(alpha = 0.28f)),
        contentColor = tintColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = tintColor
                )
                Spacer(modifier = Modifier.width(8.dp))
            } else if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                    tint = tintColor
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = tintColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Floating vertical iOS 27 Liquid Glass navigation rail for tablets and wide windows.
 */
@Composable
fun LiquidGlassNavigationRail(
    items: List<LiquidNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val appearance = LocalAppearance.current
    val rootHazeState = LocalRootHazeState.current
    val backgroundColor = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val outerRadius = 28.dp
    val innerInset = 6.dp
    val innerRadius = remember { concentricRadius(outerRadius, innerInset) }
    val railShape = remember { RoundedCornerShape(outerRadius) }
    val glassShader = rememberLiquidGlassShader()
    val hasRealBlur = rootHazeState != null && !appearance.powerSavingMode && HazeDefaults.blurEnabled()
    val glassFill = if (appearance.powerSavingMode) {
        surface
    } else if (hasRealBlur) {
        if (appearance.isDark) Color(0xFF16171E).copy(alpha = 0.24f) else Color.White.copy(alpha = 0.16f)
    } else {
        surface.copy(alpha = if (appearance.isDark) 0.78f else 0.76f)
    }
    val fallbackTint = surface.copy(alpha = if (appearance.isDark) 0.88f else 0.88f)

    Box(
        modifier = modifier
            .width(96.dp)
            .then(
                if (!appearance.powerSavingMode) {
                    Modifier.shadow(
                        elevation = if (appearance.isDark) 20.dp else 16.dp,
                        shape = railShape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = if (appearance.isDark) 0.44f else 0.16f),
                        spotColor = Color.Black.copy(alpha = if (appearance.isDark) 0.36f else 0.12f)
                    )
                } else Modifier
            )
            .clip(railShape),
        contentAlignment = Alignment.Center
    ) {
        // Layer A: Real-time blurred & edge-refracted backdrop
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(railShape)
                .appleBackdropBlur(
                    hazeState = rootHazeState,
                    backgroundColor = backgroundColor,
                    tintColor = glassFill,
                    fallbackTintColor = fallbackTint,
                    accentTintColor = primary.copy(alpha = if (appearance.isDark) 0.08f else 0.05f),
                    blurRadius = 22.dp,
                    noiseFactor = 0.04f,
                    blurEnabled = !appearance.powerSavingMode
                )
                .liquidGlassRefraction(
                    cornerRadius = outerRadius,
                    enabled = hasRealBlur && !appearance.powerSavingMode,
                    refractionStrength = 10.dp,
                    chromaticSpread = 1.8.dp
                )
        )

        // Layer B: Optical Fresnel glass rim
        Box(
            modifier = Modifier
                .matchParentSize()
                .liquidGlassSurface(
                    cornerRadius = outerRadius,
                    glassFill = glassFill,
                    tintColor = primary,
                    isDark = appearance.isDark,
                    powerSavingMode = appearance.powerSavingMode,
                    shader = glassShader,
                    hasBackdropBlur = hasRealBlur,
                    outlineColor = MaterialTheme.colorScheme.outlineVariant
                )
        )

        // Layer C: Crisp navigation rail items
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = innerInset, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val contentColor = if (selected) {
                    primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                val bgColor by animateColorAsState(
                    targetValue = if (selected) {
                        primary.copy(alpha = if (appearance.isDark) 0.24f else 0.13f)
                    } else {
                        Color.Transparent
                    },
                    animationSpec = tween(if (appearance.powerSavingMode) 0 else 150),
                    label = "rail_pill_bg_$index"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(innerRadius))
                        .background(bgColor)
                        .then(
                            if (selected && !appearance.powerSavingMode) {
                                Modifier.border(
                                    width = 0.6.dp,
                                    color = Color.White.copy(alpha = if (appearance.isDark) 0.16f else 0.72f),
                                    shape = RoundedCornerShape(innerRadius)
                                )
                            } else Modifier
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = androidx.compose.material3.ripple(),
                            onClick = { onSelect(index) }
                        )
                        .padding(horizontal = 4.dp, vertical = 8.dp)
                        .testTag(item.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.label,
                        tint = contentColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = item.label,
                        color = contentColor,
                        fontSize = 10.sp,
                        letterSpacing = (-0.2).sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

