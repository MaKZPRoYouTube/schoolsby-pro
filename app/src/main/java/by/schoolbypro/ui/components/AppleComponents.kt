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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.InterFontFamily
import by.schoolbypro.ui.theme.StatusPositive
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeChild
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import by.schoolbypro.ui.theme.concentricRadius
import kotlin.math.abs
import by.schoolbypro.ui.icons.AppIcons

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
                if (!appearance.reduceMotion) {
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
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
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
 * Circular Liquid Glass navigation/action button with minimum 48.dp touch target.
 */
@Composable
fun LiquidGlassIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    val appearance = LocalAppearance.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !appearance.reduceMotion) 0.91f else 1f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
        label = "glass_icon_btn_scale"
    )
    val fillAlpha = resolveGlassChromeAlpha(
        isDark = appearance.isDark,
        glassClarity = appearance.glassClarity,
        reduceTransparency = appearance.reduceTransparency,
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    )
    val rimIntensity = resolveRimIntensity(
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    )
    val circleFill = MaterialTheme.colorScheme.surface.copy(alpha = fillAlpha)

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
                .size(38.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .liquidGlassShadow(CircleShape, elevation = 6.dp, isDark = appearance.isDark)
                .clip(CircleShape)
                .background(circleFill)
                .liquidGlassRim(CircleShape, isDark = appearance.isDark, intensity = rimIntensity),
            contentAlignment = Alignment.Center
        ) {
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

data class GlassAction(
    val icon: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
    val isLoading: Boolean = false,
    val testTag: String? = null
)

/**
 * Grouped toolbar actions on ONE Liquid Glass surface (Apple toolbar grouping:
 * same-kind actions share a single glass element, separated by a hairline).
 */
@Composable
fun LiquidGlassActionGroup(
    actions: List<GlassAction>,
    modifier: Modifier = Modifier
) {
    val appearance = LocalAppearance.current
    val fillAlpha = resolveGlassChromeAlpha(
        isDark = appearance.isDark,
        glassClarity = appearance.glassClarity,
        reduceTransparency = appearance.reduceTransparency,
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    )
    val rimIntensity = resolveRimIntensity(
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    )
    val pillShape = remember { RoundedCornerShape(50) }
    val fill = MaterialTheme.colorScheme.surface.copy(alpha = fillAlpha)
    Row(
        modifier = modifier
            .liquidGlassShadow(pillShape, elevation = 6.dp, isDark = appearance.isDark)
            .clip(pillShape)
            .background(fill)
            .liquidGlassRim(pillShape, isDark = appearance.isDark, intensity = rimIntensity)
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        actions.forEachIndexed { index, action ->
            if (index > 0) {
                Box(
                    modifier = Modifier
                        .width(0.5.dp)
                        .height(22.dp)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f))
                )
            }
            GlassActionSlot(action)
        }
    }
}

@Composable
private fun GlassActionSlot(action: GlassAction) {
    val appearance = LocalAppearance.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && !appearance.reduceMotion) 0.88f else 1f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
        label = "glass_action_slot_scale"
    )
    val pressGlowAlpha by animateFloatAsState(
        targetValue = if (isPressed) {
            if (appearance.isDark) 0.16f else 0.12f
        } else 0f,
        animationSpec = tween(if (appearance.reduceMotion) 0 else 100),
        label = "glass_action_slot_glow"
    )
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = pressGlowAlpha))
            .clickable(
                enabled = !action.isLoading,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = false, radius = 22.dp),
                role = Role.Button,
                onClick = action.onClick
            )
            .then(if (action.testTag != null) Modifier.testTag(action.testTag) else Modifier)
            .semantics { contentDescription = action.contentDescription },
        contentAlignment = Alignment.Center
    ) {
        if (action.isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(17.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            Icon(
                imageVector = action.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
            )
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
            isPressed && !appearance.reduceMotion -> 0.86f
            checked && !appearance.reduceMotion -> 1.04f
            else -> 1f
        },
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
        label = "apple_check_scale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (checked) primary else Color.Transparent,
        animationSpec = tween(if (appearance.reduceMotion) 0 else 150),
        label = "apple_check_bg"
    )
    val ringColor by animateColorAsState(
        targetValue = if (checked) primary else outline,
        animationSpec = tween(if (appearance.reduceMotion) 0 else 150),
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
                    imageVector = AppIcons.Check,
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
    val haptics = LocalHapticFeedback.current
    val trackWidth = 51.dp
    val trackHeight = 31.dp
    val thumbSize = 27.dp
    val trackPadding = 2.dp

    val activeTrack = if (appearance.isDark) Color(0xFF30D158) else StatusPositive
    val inactiveTrack = if (appearance.isDark) Color(0xFF39393D) else Color(0xFFE5E5EA)

    val trackColor by animateColorAsState(
        targetValue = if (checked) activeTrack else inactiveTrack,
        animationSpec = tween(if (appearance.reduceMotion) 0 else 160),
        label = "ios_switch_track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) trackWidth - thumbSize - trackPadding else trackPadding,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.DpCapsule,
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
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(!checked)
                }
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
                shadowElevation = if (appearance.reduceMotion) 0.dp else 2.dp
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
    val haptics = LocalHapticFeedback.current
    val outerRadius = 16.dp
    val inset = 3.dp
    val innerRadius = remember { concentricRadius(outerRadius, inset) }
    val trackShape = remember { RoundedCornerShape(outerRadius) }
    val thumbShape = remember { RoundedCornerShape(innerRadius) }

    val trackBg = if (appearance.isDark) {
        Color.White.copy(alpha = 0.09f)
    } else {
        // Themed muted track so the white glass thumb separates from it on white cards.
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
    }
    // Glass thumb: translucent fill over the track with a specular rim (Apple segmented style).
    // Clarity slider and Reduce Transparency densify it; Increase Contrast makes it solid
    // (dark thumb in dark theme / white thumb in light theme so selected text stays readable).
    val thumbBg = when {
        appearance.increaseContrast && appearance.isDark -> Color(0xFF2C2C2E).copy(alpha = 0.95f)
        appearance.increaseContrast -> Color.White.copy(alpha = 0.95f)
        appearance.isDark -> Color.White.copy(
            alpha = (0.10f + appearance.glassClarity.coerceIn(0f, 1f) * 0.18f +
                if (appearance.reduceTransparency) 0.25f else 0f).coerceAtMost(0.6f)
        )
        else -> Color.White.copy(
            alpha = (0.75f + appearance.glassClarity.coerceIn(0f, 1f) * 0.15f +
                if (appearance.reduceTransparency) 0.05f else 0f).coerceAtMost(0.97f)
        )
    }

    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    val itemHeight = 42.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(trackBg)
            .border(
                width = 0.6.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (appearance.isDark) 0.45f else 0.6f),
                shape = trackShape
            )
            .padding(inset)
    ) {
        val count = options.size
        val slotWidth = maxWidth / count
        val indicatorOffset by animateDpAsState(
            targetValue = slotWidth * selectedIndex,
            animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.DpCapsule,
            label = "segmented_thumb_offset"
        )
        val animatedIndex by animateFloatAsState(
            targetValue = selectedIndex.toFloat(),
            animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Capsule,
            label = "segmented_thumb_stretch"
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(indicatorOffset.roundToPx(), 0) }
                .width(slotWidth)
                .height(itemHeight)
                .graphicsLayer {
                    if (!appearance.reduceMotion) {
                        // Apple morph: the glass pill stretches toward the target
                        // segment (up to ~1.45x) and settles back to slot width.
                        val travel = abs(animatedIndex - selectedIndex.toFloat()).coerceIn(0f, 1f)
                        scaleX = 1f + travel * 0.45f
                        scaleY = 1f - travel * 0.06f
                    }
                }
                .shadow(
                    elevation = 6.dp,
                    shape = thumbShape,
                    ambientColor = Color.Black.copy(alpha = 0.25f),
                    spotColor = Color.Black.copy(alpha = 0.35f)
                )
                .clip(thumbShape)
                .background(thumbBg)
                .drawWithCache {
                    val topRim = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (appearance.isDark) 0.30f else 0.85f),
                            Color.White.copy(alpha = if (appearance.isDark) 0.10f else 0.30f),
                            Color.Transparent,
                            Color.Black.copy(alpha = if (appearance.isDark) 0.20f else 0.05f)
                        ),
                        startY = 0f,
                        endY = size.height
                    )
                    onDrawBehind {
                        if (!appearance.reduceMotion) {
                            drawRect(brush = topRim)
                        }
                    }
                }
                .border(
                    width = 0.5.dp,
                    color = if (appearance.isDark) {
                        Color.White.copy(alpha = 0.30f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                    },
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
                    animationSpec = tween(if (appearance.reduceMotion) 0 else 130),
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
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(option)
                            }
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
                imageVector = AppIcons.KeyboardArrowRight,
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
    val appearance = LocalAppearance.current
    AnimatedVisibility(
        visible = visible,
        enter = if (appearance.reduceMotion) androidx.compose.animation.EnterTransition.None
            else fadeIn(tween(150)) + expandVertically(tween(150)),
        exit = if (appearance.reduceMotion) androidx.compose.animation.ExitTransition.None
            else fadeOut(tween(150)) + shrinkVertically(tween(150)),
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
 * iOS-style glass slider: thin track, round translucent thumb with specular rim and
 * shadow that swells while dragging. Tap-to-position and drag both supported.
 */
@Composable
fun AppleGlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    enabled: Boolean = true
) {
    val appearance = LocalAppearance.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    var dragging by remember { mutableStateOf(false) }
    val thumbScale by animateFloatAsState(
        targetValue = if (dragging && !appearance.reduceMotion) 1.22f else 1f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
        label = "glass_slider_thumb_scale"
    )
    val thumbAlpha by animateFloatAsState(
        targetValue = if (dragging && !appearance.reduceMotion && !appearance.increaseContrast) 0.62f else {
            if (appearance.isDark) 0.92f else 1f
        },
        animationSpec = if (appearance.reduceMotion) tween(0) else tween(120),
        label = "glass_slider_thumb_alpha"
    )
    val min = valueRange.start
    val max = valueRange.endInclusive
    val fraction = if (max > min) ((value - min) / (max - min)).coerceIn(0f, 1f) else 0f
    // Apple slider thumb is a wide capsule, not a circle.
    val thumbWidth = 40.dp
    val thumbHeight = 26.dp
    val trackHeight = 4.dp

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = false) {
                progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange)
                if (enabled) {
                    setProgress { target ->
                        val clamped = target.coerceIn(min, max)
                        if (clamped != value) {
                            onValueChange(clamped)
                            true
                        } else {
                            false
                        }
                    }
                }
            }
            .then(
                if (enabled) {
                    Modifier.pointerInput(valueRange) {
                        fun valueAt(x: Float): Float {
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val thumbPx = with(density) { thumbWidth.toPx() }
                            val usable = (w - thumbPx).coerceAtLeast(1f)
                            val f = ((x - thumbPx / 2f) / usable).coerceIn(0f, 1f)
                            return min + f * (max - min)
                        }
                        detectTapGestures { offset ->
                            onValueChange(valueAt(offset.x))
                        }
                    }.pointerInput(valueRange) {
                        fun valueAt(x: Float): Float {
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val thumbPx = with(density) { thumbWidth.toPx() }
                            val usable = (w - thumbPx).coerceAtLeast(1f)
                            val f = ((x - thumbPx / 2f) / usable).coerceIn(0f, 1f)
                            return min + f * (max - min)
                        }
                        detectDragGestures(
                            onDragStart = { offset ->
                                dragging = true
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onValueChange(valueAt(offset.x))
                            },
                            onDragEnd = { dragging = false },
                            onDragCancel = { dragging = false }
                        ) { change, _ ->
                            change.consume()
                            onValueChange(valueAt(change.position.x))
                        }
                    }
                } else Modifier
            )
            .alpha(if (enabled) 1f else 0.5f),
        contentAlignment = Alignment.CenterStart
    ) {
        val trackWidth = maxWidth
        // Inactive track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        // Active track (extends to the thumb centre, like iOS)
        Box(
            modifier = Modifier
                .width((trackWidth - thumbWidth) * fraction + thumbWidth / 2)
                .height(trackHeight)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primary)
        )
        // Glass thumb: wide capsule that stretches and reveals glass optics while dragging (Apple WWDC25/26).
        val thumbShape = RoundedCornerShape(50)
        Box(
            modifier = Modifier
                .offset { IntOffset(((trackWidth - thumbWidth) * fraction).toPx().toInt(), 0) }
                .width(thumbWidth)
                .height(thumbHeight)
                .graphicsLayer {
                    scaleX = thumbScale
                    scaleY = 1f + (thumbScale - 1f) * 0.4f
                }
                .liquidGlassShadow(thumbShape, elevation = 6.dp, isDark = appearance.isDark)
                .clip(thumbShape)
                .background(Color.White.copy(alpha = thumbAlpha))
                .liquidGlassRim(
                    shape = thumbShape,
                    isDark = appearance.isDark,
                    intensity = if (dragging) 1.2f else 0.8f
                )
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
        targetValue = if (isPressed && enabled && !appearance.reduceMotion) 0.97f else 1f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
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
      Box {
        // Tinted-glass sheen: zenith light over the tint + faint bottom shade,
        // so the prominent button reads as coloured glass, not flat paint.
        if (!appearance.reduceMotion) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawWithCache {
                        val sheen = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (appearance.isDark) 0.20f else 0.28f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.10f)
                            ),
                            startY = 0f,
                            endY = size.height
                        )
                        onDrawBehind { drawRect(brush = sheen) }
                    }
            )
        }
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
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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
        targetValue = if (isPressed && enabled && !appearance.reduceMotion) 0.97f else 1f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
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
@OptIn(ExperimentalHazeApi::class)
@Composable
fun LiquidGlassNavigationRail(
    items: List<LiquidNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    backdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null
) {
    val appearance = LocalAppearance.current
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val outerRadius = 28.dp
    val innerInset = 6.dp
    val innerRadius = remember { concentricRadius(outerRadius, innerInset) }
    val railShape = remember { RoundedCornerShape(outerRadius) }
    val hazeStyle = rememberGlassHazeStyle(appearance.isDark, primary)
    val blurActive = hazeState != null && !appearance.reduceMotion && !appearance.increaseContrast
    // Same lensing optics as the phone tab bar (continuity across form factors);
    // below API 31 the library/Haze fallbacks take over.
    val lensActive = backdrop != null && android.os.Build.VERSION.SDK_INT >= 31 &&
        !appearance.reduceMotion && !appearance.powerSavingMode && !appearance.increaseContrast
    val glassFill = when {
        lensActive -> Color.Transparent
        appearance.reduceMotion -> surface
        appearance.increaseContrast -> surface.copy(alpha = if (appearance.isDark) 0.92f else 0.96f)
        blurActive -> surface.copy(alpha = 0.04f)
        else -> surface.copy(
            alpha = resolveGlassChromeAlpha(
                isDark = appearance.isDark,
                glassClarity = appearance.glassClarity,
                reduceTransparency = appearance.reduceTransparency,
                increaseContrast = appearance.increaseContrast,
                reduceMotion = false
            )
        )
    }
    val lensSurfaceAlpha = resolveLensSurfaceAlpha(
        isDark = appearance.isDark,
        glassClarity = appearance.glassClarity,
        reduceTransparency = appearance.reduceTransparency,
        increaseContrast = appearance.increaseContrast
    )
    val rimIntensity = resolveRimIntensity(
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    )

    Box(
        modifier = modifier
            .width(96.dp)
            .liquidGlassShadow(railShape, elevation = 18.dp, isDark = appearance.isDark)
            .clip(railShape)
            .then(
                when {
                    lensActive -> Modifier.drawBackdrop(
                        backdrop = backdrop!!,
                        shape = { railShape },
                        effects = {
                            vibrancy()
                            blur(6f.dp.toPx())
                            lens(
                                refractionHeight = 16f.dp.toPx(),
                                refractionAmount = 32f.dp.toPx(),
                                depthEffect = true,
                                chromaticAberration = true
                            )
                        },
                        highlight = { null },
                        shadow = { null },
                        onDrawSurface = {
                            drawRect(surface.copy(alpha = lensSurfaceAlpha))
                            drawRect(Color.White.copy(alpha = if (appearance.isDark) 0.12f else 0.06f))
                        }
                    )
                    blurActive -> Modifier.hazeChild(hazeState!!, hazeStyle) {
                        inputScale = HazeInputScale.Fixed(0.5f)
                    }
                    else -> Modifier
                }
            )
            .background(glassFill)
            .liquidGlassRim(railShape, appearance.isDark, intensity = rimIntensity)
            .padding(horizontal = innerInset, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val contentColor = when {
                    selected -> primary
                    appearance.increaseContrast -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val bgColor by animateColorAsState(
                    targetValue = when {
                        selected && appearance.increaseContrast && appearance.isDark -> Color(0xFF2C2C2E)
                        selected && appearance.increaseContrast -> Color.White
                        selected -> primary.copy(alpha = if (appearance.isDark) 0.24f else 0.13f)
                        else -> Color.Transparent
                    },
                    animationSpec = tween(if (appearance.reduceMotion) 0 else 150),
                    label = "rail_pill_bg_$index"
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (selected && !appearance.reduceMotion) 1.08f else 1f,
                    animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Capsule,
                    label = "rail_icon_scale_$index"
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(innerRadius))
                        .background(bgColor)
                        .then(
                            if (selected && !appearance.reduceMotion) {
                                Modifier.border(
                                    width = if (appearance.increaseContrast) 1.dp else 0.6.dp,
                                    color = when {
                                        appearance.increaseContrast -> primary.copy(alpha = 0.65f)
                                        appearance.isDark -> Color.White.copy(alpha = 0.20f)
                                        else -> Color.White.copy(alpha = 0.85f)
                                    },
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
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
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

