package by.schoolbypro.ui.components

import androidx.compose.ui.text.style.TextAlign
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
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import by.schoolbypro.ui.theme.DarkSurfaceVariant
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.InterFontFamily
import dev.chrisbanes.haze.HazeState
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import by.schoolbypro.ui.theme.concentricRadius
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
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
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() }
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
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Circular iOS 27 Liquid Glass navigation/action button with `.interactive()` gel-swell,
 * instant 0ms press-and-hold lens magnification, internal radial illumination, and 48.dp touch target.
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
    backdrop: Backdrop? = LocalGlassContentBackdrop.current ?: LocalAmbientBackdrop.current,
    hazeState: HazeState? = LocalGlassChromeHaze.current
) {
    val appearance = LocalAppearance.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressState = rememberLiquidPressState()
    val pressProgress = rememberLiquidPressProgress(
        pressState = pressState,
        enabled = enabled && !isLoading,
        label = "glass_icon_btn_press"
    )
    val scale = 1f + 0.16f * pressProgress
    val baseRim = resolveRimIntensity(
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    )
    val rimIntensity = baseRim * (1f + 0.65f * pressProgress)
    val isHeld = pressProgress > 0.18f

    Box(
        modifier = modifier
            .size(48.dp)
            .trackLiquidPress(
                state = pressState,
                enabled = enabled && !isLoading,
                insideScrollable = false
            )
            .clickable(
                enabled = enabled && !isLoading,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = false, radius = 24.dp),
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .liquidGlassShadow(CircleShape, elevation = if (isHeld) 14.dp else 6.dp, isDark = appearance.isDark)
                .liquidGlassBackdrop(
                    shape = CircleShape,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    blurRadius = 4.dp,
                    blurOverride = if (isHeld) 0.dp else null,
                    refractionHeight = 10.dp + 5.dp * pressProgress,
                    refractionAmount = 20.dp + 12.dp * pressProgress,
                    depthEffect = true,
                    chromaticAberration = true
                )
                .drawBehind {
                    if (pressProgress > 0.01f) {
                        val glowCenter = Offset(
                            x = size.width * pressState.touchNorm.x,
                            y = size.height * pressState.touchNorm.y
                        )
                        val bloom = Color.White.copy(
                            alpha = (if (appearance.isDark) 0.28f else 0.44f) * pressProgress
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    bloom,
                                    tint.copy(alpha = (if (appearance.isDark) 0.18f else 0.12f) * pressProgress),
                                    Color.Transparent
                                ),
                                center = glowCenter,
                                radius = size.minDimension * 0.85f
                            )
                        )
                    }
                }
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
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer {
                            val iconScale = 1f + 0.08f * pressProgress
                            scaleX = iconScale
                            scaleY = iconScale
                        }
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
 * Grouped toolbar actions on ONE iOS 27 Liquid Glass surface (Apple toolbar grouping:
 * same-kind actions share a single glass capsule that swells and illuminates interactively on touch).
 */
@Composable
fun LiquidGlassActionGroup(
    actions: List<GlassAction>,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalGlassContentBackdrop.current ?: LocalAmbientBackdrop.current,
    hazeState: HazeState? = LocalGlassChromeHaze.current
) {
    val appearance = LocalAppearance.current
    val groupPress = rememberLiquidPressState()
    val groupPressProgress = rememberLiquidPressProgress(
        pressState = groupPress,
        label = "glass_group_press"
    )
    val baseRim = resolveRimIntensity(
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    )
    val rimIntensity = baseRim * (1f + 0.50f * groupPressProgress)
    val pillShape = remember { RoundedCornerShape(50) }
    val isHeld = groupPressProgress > 0.18f
    Row(
        modifier = modifier
            .graphicsLayer {
                val groupScale = 1f + 0.045f * groupPressProgress
                scaleX = groupScale
                scaleY = groupScale
            }
            .trackLiquidPress(
                state = groupPress,
                insideScrollable = false
            )
            .liquidGlassShadow(pillShape, elevation = if (isHeld) 14.dp else 6.dp, isDark = appearance.isDark)
            .liquidGlassBackdrop(
                shape = pillShape,
                backdrop = backdrop,
                hazeState = hazeState,
                blurRadius = 4.dp,
                blurOverride = if (isHeld) 0.dp else null,
                refractionHeight = 12.dp + 5.dp * groupPressProgress,
                refractionAmount = 22.dp + 10.dp * groupPressProgress,
                depthEffect = true,
                chromaticAberration = true
            )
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
    val slotPress = rememberLiquidPressState()
    val pressProgress = rememberLiquidPressProgress(
        pressState = slotPress,
        enabled = !action.isLoading,
        label = "glass_action_slot_press"
    )
    val scale = 1f + 0.14f * pressProgress
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(48.dp)
            .trackLiquidPress(
                state = slotPress,
                enabled = !action.isLoading,
                insideScrollable = false
            )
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
        if (pressProgress > 0.01f) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .graphicsLayer {
                        val bubbleScale = 0.88f + 0.24f * pressProgress
                        scaleX = bubbleScale
                        scaleY = bubbleScale
                        alpha = pressProgress.coerceIn(0f, 1f)
                    }
                    .clip(CircleShape)
                    .background(
                        Color.White.copy(alpha = if (appearance.isDark) 0.14f else 0.34f)
                    )
                    .background(
                        primary.copy(alpha = if (appearance.isDark) 0.14f else 0.08f)
                    )
                    .liquidGlassRim(
                        shape = CircleShape,
                        isDark = appearance.isDark,
                        intensity = 0.95f * pressProgress
                    )
            )
        }
        if (action.isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(17.dp),
                strokeWidth = 2.dp,
                color = primary
            )
        } else {
            Icon(
                imageVector = action.icon,
                contentDescription = null,
                tint = primary,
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
 * Native Apple Reminders-style circular completion toggle inside a 48.dp touch target,
 * enhanced with iOS 27 spring icon pop and specular highlight.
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
    val outline = MaterialTheme.colorScheme.outline
    val interactionSource = remember { MutableInteractionSource() }
    val pressState = rememberLiquidPressState()
    val pressProgress = rememberLiquidPressProgress(
        pressState = pressState,
        label = "apple_check_press"
    )

    val restScale by animateFloatAsState(
        targetValue = if (checked && !appearance.reduceMotion) 1.05f else 1f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
        label = "apple_check_rest_scale"
    )
    val scale = restScale + 0.16f * pressProgress
    val checkPop by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
        label = "apple_check_icon_pop"
    )
    val bgColor by animateColorAsState(
        targetValue = if (checked) primary else Color.Transparent,
        animationSpec = tween(if (appearance.reduceMotion) 0 else 150),
        label = "apple_check_bg"
    )
    val ringColor by animateColorAsState(
        targetValue = if (checked || pressProgress > 0.25f) primary else outline,
        animationSpec = tween(if (appearance.reduceMotion) 0 else 140),
        label = "apple_check_ring"
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .trackLiquidPress(
                state = pressState,
                insideScrollable = true
            )
            .drawBehind {
                if (pressProgress > 0.01f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                primary.copy(alpha = (if (appearance.isDark) 0.26f else 0.18f) * pressProgress),
                                Color.Transparent
                            ),
                            center = center,
                            radius = size.minDimension * 0.48f
                        )
                    )
                }
            }
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = false, radius = 22.dp),
                role = Role.Checkbox,
                onValueChange = { onToggle() }
            )
            .semantics {
                this.contentDescription = contentDescription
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
                .drawBehind {
                    if (checked && !appearance.reduceMotion) {
                        drawCircle(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.28f),
                                    Color.Transparent
                                )
                            )
                        )
                    }
                }
                .border(width = 1.75.dp, color = ringColor, shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (checkPop > 0.05f) {
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .size(15.dp)
                        .graphicsLayer {
                            alpha = checkPop.coerceIn(0f, 1f)
                            val s = 0.45f + 0.55f * checkPop
                            scaleX = s
                            scaleY = s
                        }
                )
            }
        }
    }
}

/**
 * Native iOS 27 Liquid Glass morphing switch:
 * - Wide oval droplet thumb (`31.dp x 24.dp` inside `56.dp x 30.dp` track)
 * - During press or state transition, the thumb swells and transforms into a refracting
 *   Liquid Glass droplet (`liquidGlassBackdrop` over `trackBackdrop`) with specular rim physics.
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
    val trackWidth = 56.dp
    val trackHeight = 30.dp
    val thumbWidth = 31.dp
    val thumbHeight = 24.dp
    val trackPadding = 3.dp

    val activeTrack = if (appearance.isDark) Color(0xFF15803D) else Color(0xFF187339)
    val inactiveTrack = if (appearance.isDark) Color(0xFF74747C) else Color(0xFF77777D)

    var isPressed by remember { mutableStateOf(false) }
    var isSwitching by remember { mutableStateOf(false) }
    var lastChecked by remember { mutableStateOf(checked) }
    LaunchedEffect(checked) {
        if (checked != lastChecked) {
            lastChecked = checked
            if (!appearance.reduceMotion) {
                isSwitching = true
                delay(280)
                isSwitching = false
            }
        }
    }

    val morphTarget = (isPressed || isSwitching) && enabled && !appearance.reduceMotion
    val morphProgress by animateFloatAsState(
        targetValue = if (morphTarget) 1f else 0f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
        label = "ios27_switch_morph"
    )

    val trackColor by animateColorAsState(
        targetValue = if (checked) activeTrack else inactiveTrack,
        animationSpec = tween(if (appearance.reduceMotion) 0 else 180),
        label = "ios_switch_track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) trackWidth - thumbWidth - trackPadding else trackPadding,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.DpCapsule,
        label = "ios_switch_thumb"
    )
    val thumbOpacity by animateFloatAsState(
        targetValue = if (morphTarget &&
            android.os.Build.VERSION.SDK_INT >= 31 &&
            !appearance.powerSavingMode &&
            !appearance.increaseContrast
        ) 0.14f else 1f,
        animationSpec = tween(if (appearance.reduceMotion) 0 else 110),
        label = "ios27_switch_thumb_opacity"
    )

    val trackBackdrop =
        rememberFilledLayerBackdrop(MaterialTheme.colorScheme.surfaceContainerLow)
    val thumbShape = remember { RoundedCornerShape(50) }
    val dropletGlassActive = morphProgress > 0.08f &&
        android.os.Build.VERSION.SDK_INT >= 31 &&
        !appearance.reduceMotion &&
        !appearance.powerSavingMode &&
        !appearance.increaseContrast

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .focusRing(RoundedCornerShape(16.dp))
            .pointerInput(enabled, appearance.reduceMotion) {
                if (!enabled || appearance.reduceMotion) {
                    isPressed = false
                    return@pointerInput
                }
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        isPressed = event.changes.any { it.pressed }
                    }
                }
            }
            .toggleable(
                value = checked,
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onValueChange = { next ->
                    haptics.performHapticFeedback(
                        if (next) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff
                    )
                    onCheckedChange(next)
                }
            )
            .alpha(if (enabled) 1f else 0.5f),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = trackWidth, height = trackHeight),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .layerBackdrop(trackBackdrop)
                    .clip(CircleShape)
                    .background(trackColor)
                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    .drawBehind {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = if (appearance.isDark) 0.16f else 0.07f),
                                    Color.Transparent,
                                    Color.White.copy(alpha = if (appearance.isDark) 0.05f else 0.14f)
                                )
                            )
                        )
                    }
            )
            Box(
                modifier = Modifier
                    .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                    .size(width = thumbWidth, height = thumbHeight)
                    .graphicsLayer {
                        scaleX = 1f + 0.18f * morphProgress
                        scaleY = 1f + 0.14f * morphProgress
                    }
                    .liquidGlassShadow(
                        shape = thumbShape,
                        elevation = if (morphTarget) 6.dp else 2.5.dp,
                        isDark = appearance.isDark
                    )
                    .then(
                        if (dropletGlassActive) {
                            Modifier.liquidGlassBackdrop(
                                shape = thumbShape,
                                backdrop = trackBackdrop,
                                hazeState = null,
                                blurOverride = 0.dp,
                                refractionHeight = 7.dp,
                                refractionAmount = 16.dp,
                                depthEffect = true,
                                chromaticAberration = true,
                                surfaceAlphaOverride = 0.08f,
                                luminosityLift = false
                            )
                        } else {
                            Modifier.clip(thumbShape)
                        }
                    )
                    .background(Color.White.copy(alpha = thumbOpacity))
                    .liquidGlassRim(
                        shape = thumbShape,
                        isDark = appearance.isDark,
                        intensity = if (dropletGlassActive) 1.35f else 0.35f
                    )
            )
        }
    }
}

/**
 * Apple iOS 27 sliding segmented capsule control:
 * - Stadium capsule track & concentric pill thumb (`RoundedCornerShape(50)`)
 * - Tap OR press-and-hold + drag horizontally across options: the floating crystal-clear
 *   Liquid Glass droplet swells, magnifies & refracts the underlying labels in real time,
 *   clicks haptically across slots, and commits on finger release.
 */
@Composable
internal fun <T> SlidingSegments(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    labelProvider: (T) -> String,
    modifier: Modifier = Modifier,
    optionTagProvider: ((T) -> String)? = null,
    accessibleLabel: ((T) -> String)? = null
) {
    if (options.isEmpty()) return
    val appearance = LocalAppearance.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val inset = 3.dp
    val capsuleShape = remember { RoundedCornerShape(50) }
    val itemHeight = 48.dp

    val trackBg = if (appearance.isDark) {
        Color.White.copy(alpha = 0.08f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }

    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    var isInteracting by remember { mutableStateOf(false) }
    var isCancelledOut by remember { mutableStateOf(false) }
    var hoveredIndex by remember { mutableIntStateOf(selectedIndex) }
    var scrubFraction by remember { mutableFloatStateOf(selectedIndex.toFloat()) }

    LaunchedEffect(selectedIndex) {
        if (!isInteracting) {
            hoveredIndex = selectedIndex
            scrubFraction = selectedIndex.toFloat()
        }
    }

    val activeTouch = isInteracting && !isCancelledOut
    val pressProgress by animateFloatAsState(
        targetValue = if (activeTouch && !appearance.reduceMotion) 1f else 0f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
        label = "segmented_press"
    )

    val clarity = appearance.glassClarity.coerceIn(0f, 1f)
    val restThumbSurfaceAlpha = when {
        appearance.isDark -> (0.04f + clarity * 0.28f +
            if (appearance.reduceTransparency) 0.24f else 0f).coerceAtMost(0.68f)
        else -> (0.14f + clarity * 0.62f +
            if (appearance.reduceTransparency) 0.16f else 0f).coerceAtMost(0.92f)
    }
    val thumbBg = when {
        appearance.increaseContrast && appearance.isDark -> DarkSurfaceVariant.copy(alpha = 0.95f)
        appearance.increaseContrast -> Color.White.copy(alpha = 0.95f)
        else -> Color.White.copy(alpha = restThumbSurfaceAlpha)
    }

    val trackCompositeBackdrop =
        rememberFilledLayerBackdrop(MaterialTheme.colorScheme.surfaceContainerLow)

    val currentOptions by rememberUpdatedState(options)
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentOnSelect by rememberUpdatedState(onSelect)

    val targetFraction = if (activeTouch) scrubFraction else selectedIndex.toFloat()
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = when {
            appearance.reduceMotion -> tween(0)
            activeTouch -> spring(dampingRatio = 0.80f, stiffness = 920f)
            else -> AppleSprings.Capsule
        },
        label = "segmented_thumb_fraction"
    )
    val travel = abs(animatedFraction - targetFraction).coerceIn(0f, 1f)
    val liveGel = maxOf(pressProgress, (travel * 1.4f).coerceIn(0f, 1f))
    val visualIndex = if (activeTouch) hoveredIndex else selectedIndex

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlassShadow(capsuleShape, elevation = if (activeTouch) 8.dp else 2.dp, isDark = appearance.isDark)
            .clip(capsuleShape)
            .pointerInput(options.size, appearance.reduceMotion) {
                val count = currentOptions.size.coerceAtLeast(1)
                val slop = viewConfiguration.touchSlop
                val verticalTolerancePx = with(density) { 40.dp.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    val widthPx = size.width.toFloat().coerceAtLeast(1f)
                    val heightPx = size.height.toFloat().coerceAtLeast(1f)
                    val insetPx = with(density) { inset.toPx() }
                    val usableWidth = (widthPx - insetPx * 2f).coerceAtLeast(1f)
                    val slotPx = usableWidth / count

                    fun fractionAt(x: Float): Float =
                        (((x - insetPx) - slotPx * 0.5f) / slotPx).coerceIn(0f, (count - 1).toFloat())

                    isInteracting = true
                    isCancelledOut = false
                    scrubFraction = fractionAt(downPos.x)
                    hoveredIndex = scrubFraction.roundToInt().coerceIn(0, count - 1)
                    var lastHaptic = hoveredIndex
                    var didLockHorizontal = false

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val active = event.changes.firstOrNull { it.id == down.id }
                            ?: event.changes.firstOrNull()
                        if (active == null || !active.pressed) break
                        if (active.isConsumed && !didLockHorizontal) {
                            isCancelledOut = true
                            break
                        }

                        val pos = active.position
                        val dx = abs(pos.x - downPos.x)
                        val dy = abs(pos.y - downPos.y)
                        if (!didLockHorizontal && dy > slop && dy > dx) {
                            // Yield immediately to parent vertical LazyColumn scroll
                            isCancelledOut = true
                            break
                        }
                        if (dx > slop) {
                            didLockHorizontal = true
                            active.consume()
                        }

                        val outside = pos.y < -verticalTolerancePx || pos.y > heightPx + verticalTolerancePx
                        isCancelledOut = outside

                        if (!outside) {
                            val newFraction = fractionAt(pos.x)
                            val newIndex = newFraction.roundToInt().coerceIn(0, count - 1)
                            scrubFraction = newFraction
                            hoveredIndex = newIndex
                            if (newIndex != lastHaptic) {
                                lastHaptic = newIndex
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                        }
                    }

                    val commitIdx = hoveredIndex.coerceIn(0, count - 1)
                    val cancelled = isCancelledOut
                    isInteracting = false
                    isCancelledOut = false

                    // Items expose only a semantics onClick (TalkBack path); physical taps
                    // commit here on release, so this must also run for tap-ups.
                    if (!cancelled && commitIdx != currentSelectedIndex) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOptions.getOrNull(commitIdx)?.let { currentOnSelect(it) }
                    }
                }
            }
            .border(
                width = 0.6.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (appearance.isDark) 0.42f else 0.55f),
                shape = capsuleShape
            )
    ) {
        val count = options.size.coerceAtLeast(1)
        val contentWidth = (maxWidth - inset * 2).coerceAtLeast(0.dp)
        val slotWidth = contentWidth / count

        // Layer 1: Track + resting glass pill + crisp text labels recorded into trackCompositeBackdrop
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .layerBackdrop(trackCompositeBackdrop)
                .background(trackBg)
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = if (appearance.isDark) 0.14f else 0.05f),
                                Color.Transparent,
                                Color.White.copy(alpha = if (appearance.isDark) 0.04f else 0.10f)
                            )
                        )
                    )
                }
                .padding(inset)
        ) {
            // Resting pill behind labels (fades softly as the lifted magnifying lens takes over)
            val restFade = if (!appearance.increaseContrast && !appearance.reduceMotion) {
                (1f - liveGel * 0.72f).coerceIn(0.28f, 1f)
            } else 1f
            Box(
                modifier = Modifier
                    .offset { IntOffset((slotWidth * animatedFraction).roundToPx(), 0) }
                    .width(slotWidth)
                    .height(itemHeight)
                    .graphicsLayer { alpha = restFade }
                    .liquidGlassShadow(capsuleShape, elevation = 4.dp, isDark = appearance.isDark)
                    .clip(capsuleShape)
                    .background(thumbBg)
                    .liquidGlassRim(
                        shape = capsuleShape,
                        isDark = appearance.isDark,
                        intensity = if (appearance.increaseContrast) 0.9f else 0.70f
                    )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                options.forEachIndexed { index, option ->
                    val isHighlighted = index == visualIndex
                    val isActuallySelected = index == selectedIndex
                    val textColor by animateColorAsState(
                        targetValue = when {
                            isHighlighted -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(if (appearance.reduceMotion) 0 else 120),
                        label = "segmented_text_$index"
                    )
                    val labelScale by animateFloatAsState(
                        targetValue = if (isHighlighted && !appearance.reduceMotion) 1.04f else 1f,
                        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
                        label = "segmented_text_scale_$index"
                    )
                    val itemTag = optionTagProvider?.invoke(option)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(itemHeight)
                            .clip(capsuleShape)
                            .keyboardButton(capsuleShape) { if (!isActuallySelected) onSelect(option) }
                            .semantics(mergeDescendants = true) {
                                accessibleLabel?.let { contentDescription = it(option) }
                                this.role = Role.Tab
                                this.selected = isActuallySelected
                                this.onClick {
                                    // Haptic marks selection change only: re-tapping stays silent.
                                    if (!isActuallySelected) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelect(option)
                                    }
                                    true
                                }
                            }
                            .then(if (itemTag != null) Modifier.testTag(itemTag) else Modifier)
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = labelProvider(option),
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 12.sp,
                            letterSpacing = (-0.15).sp,
                            fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.graphicsLayer {
                                scaleX = labelScale
                                scaleY = labelScale
                            }
                        )
                    }
                }
            }
        }

        // Layer 2: Lifted iOS 27 magnifying crystal-clear droplet lens during hold/drag/travel
        if (liveGel > 0.03f && !appearance.reduceTransparency && !appearance.increaseContrast && !appearance.reduceMotion) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(inset)
            ) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset((slotWidth * animatedFraction).roundToPx(), 0) }
                        .width(slotWidth)
                        .height(itemHeight)
                        .graphicsLayer {
                            scaleX = 1f + 0.06f * pressProgress + travel * 0.36f
                            scaleY = 1f + 0.14f * pressProgress - travel * 0.05f
                            alpha = liveGel.coerceIn(0f, 1f)
                        }
                        .liquidGlassShadow(capsuleShape, elevation = 10.dp, isDark = appearance.isDark)
                        .liquidGlassBackdrop(
                            shape = capsuleShape,
                            backdrop = trackCompositeBackdrop,
                            hazeState = null,
                            blurRadius = 0.dp,
                            blurOverride = 0.dp,
                            refractionHeight = 11.dp,
                            refractionAmount = 22.dp,
                            depthEffect = true,
                            chromaticAberration = true,
                            surfaceAlphaOverride = if (appearance.isDark) 0.04f else 0.05f,
                            luminosityLift = false
                        )
                        .liquidGlassRim(
                            shape = capsuleShape,
                            isDark = appearance.isDark,
                            intensity = 1.35f * liveGel
                        )
                )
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
    val appearance = LocalAppearance.current
    val pressState = rememberLiquidPressState()
    val pressProgress = rememberLiquidPressProgress(
        pressState = pressState,
        enabled = onClick != null,
        label = "grouped_row_press"
    )
    val pressHighlightColor = MaterialTheme.colorScheme.onSurface.copy(
        alpha = (if (appearance.isDark) 0.10f else 0.06f) * pressProgress
    )
    val rowModifier = modifier
        .fillMaxWidth()
        .heightIn(min = 52.dp)
        .then(
            if (onClick != null) {
                Modifier
                    .trackLiquidPress(pressState, insideScrollable = true)
                    .background(pressHighlightColor)
                    .clickable(onClick = onClick, role = Role.Button)
                    .graphicsLayer {
                        val rowScale = 1f - 0.012f * pressProgress
                        scaleX = rowScale
                        scaleY = rowScale
                    }
            } else {
                Modifier
            }
        )
        .padding(horizontal = 16.dp, vertical = 10.dp)

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .graphicsLayer {
                    val tileScale = 1f + 0.08f * pressProgress
                    scaleX = tileScale
                    scaleY = tileScale
                }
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
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        translationX = 3.dp.toPx() * pressProgress
                    }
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
            .clip(RoundedCornerShape(16.dp))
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
            color = contentColor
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
    val update by rememberUpdatedState(onValueChange)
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
                    Modifier.adjustableKeys { step ->
                        update((value + step * ((max - min) / 20f)).coerceIn(min, max))
                    }.pointerInput(valueRange, enabled) {
                        fun valueAt(x: Float): Float {
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val thumbPx = with(density) { thumbWidth.toPx() }
                            val usable = (w - thumbPx).coerceAtLeast(1f)
                            val f = ((x - thumbPx / 2f) / usable).coerceIn(0f, 1f)
                            return min + f * (max - min)
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val slop = viewConfiguration.touchSlop
                            try {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Main)
                                    val active = event.changes.singleOrNull { it.id == down.id } ?: break
                                    if (active.isConsumed || event.changes.size != 1) break
                                    val delta = active.position - down.position
                                    if (!dragging) {
                                        if (abs(delta.y) > slop && abs(delta.y) >= abs(delta.x)) break
                                        if (active.pressed && abs(delta.x) <= slop) continue
                                        dragging = true
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    active.consume()
                                    update(valueAt(active.position.x))
                                    if (!active.pressed) break
                                }
                            } finally {
                                dragging = false
                            }
                        }
                    }
                } else Modifier
            )
            .alpha(if (enabled) 1f else 0.5f),
        contentAlignment = Alignment.CenterStart
    ) {
        val trackWidth = maxWidth
        val trackBackdrop =
            rememberFilledLayerBackdrop(MaterialTheme.colorScheme.surfaceContainerLow)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(thumbHeight)
                .layerBackdrop(trackBackdrop),
            contentAlignment = Alignment.CenterStart
        ) {
            // Inactive track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.outline)
            )
            // Active track (extends to the thumb centre, like iOS)
            Box(
                modifier = Modifier
                    .width((trackWidth - thumbWidth) * fraction + thumbWidth / 2)
                    .height(trackHeight)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
        // Glass thumb: wide capsule that turns into a refracting Backdrop lens while dragging (Apple WWDC25/26).
        val thumbShape = RoundedCornerShape(50)
        val thumbLensActive = dragging &&
            android.os.Build.VERSION.SDK_INT >= 31 &&
            !appearance.reduceMotion &&
            !appearance.powerSavingMode &&
            !appearance.increaseContrast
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
                .then(
                    if (thumbLensActive) {
                        Modifier.liquidGlassBackdrop(
                            shape = thumbShape,
                            backdrop = trackBackdrop,
                            hazeState = null,
                            blurRadius = 0.dp,
                            blurOverride = 0.dp,
                            refractionHeight = 9.dp,
                            refractionAmount = 20.dp,
                            depthEffect = true,
                            chromaticAberration = true,
                            surfaceAlphaOverride = if (appearance.isDark) 0.08f else 0.14f,
                            luminosityLift = false
                        )
                    } else {
                        Modifier
                            .clip(thumbShape)
                            .background(Color.White.copy(alpha = thumbAlpha))
                    }
                )
                .liquidGlassRim(
                    shape = thumbShape,
                    isDark = appearance.isDark,
                    intensity = if (dragging) 1.2f else 0.8f
                )
        )
    }
}

/**
 * Primary filled iOS 27 Liquid Glass capsule CTA with live fingertip radial specular highlight,
 * spring bounce, specular rim, and inline loading state.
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
    val pressState = rememberLiquidPressState()
    val pressProgress = rememberLiquidPressProgress(
        pressState = pressState,
        enabled = enabled && !isLoading,
        label = "primary_capsule_press"
    )
    val scale = 1f + 0.042f * pressProgress
    val pillShape = remember { RoundedCornerShape(50) }
    val rimIntensity = resolveRimIntensity(
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    ) * (0.90f + 0.65f * pressProgress)
    val isHeld = pressProgress > 0.18f

    Box(
        modifier = modifier
            .heightIn(min = 50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (isHeld) 16.dp else 8.dp,
                shape = pillShape,
                ambientColor = containerColor.copy(alpha = 0.28f),
                spotColor = containerColor.copy(alpha = if (appearance.isDark) 0.48f else 0.38f)
            )
            .clip(pillShape)
            .background(containerColor)
            .trackLiquidPress(
                state = pressState,
                enabled = enabled && !isLoading,
                insideScrollable = true
            )
            .drawBehind {
                if (!appearance.reduceMotion) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (if (appearance.isDark) 0.22f else 0.30f) + 0.12f * pressProgress),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.12f)
                            )
                        )
                    )
                    if (pressProgress > 0.01f) {
                        val glowCenter = Offset(
                            x = size.width * pressState.touchNorm.x,
                            y = size.height * pressState.touchNorm.y
                        )
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.44f * pressProgress),
                                    Color.White.copy(alpha = 0.14f * pressProgress),
                                    Color.Transparent
                                ),
                                center = glowCenter,
                                radius = size.maxDimension * 0.65f
                            )
                        )
                    }
                }
            }
            .liquidGlassRim(pillShape, isDark = true, intensity = rimIntensity)
            .clickable(
                enabled = enabled && !isLoading,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = contentColor),
                role = Role.Button,
                onClick = onClick
            )
            .alpha(if (enabled || isLoading) 1f else 0.52f),
        contentAlignment = Alignment.Center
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
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer {
                            val iconScale = 1f + 0.07f * pressProgress
                            scaleX = iconScale
                            scaleY = iconScale
                            translationX = 1.5.dp.toPx() * pressProgress
                        },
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
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Tinted iOS 27 Liquid Glass secondary capsule CTA with live Backdrop refraction when available,
 * instant 0ms `.interactive()` gel-swell on press-and-hold, fingertip illumination, and specular rim.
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
    val pressState = rememberLiquidPressState()
    val pressProgress = rememberLiquidPressProgress(
        pressState = pressState,
        enabled = enabled && !isLoading,
        label = "tinted_capsule_press"
    )
    val scale = 1f + 0.048f * pressProgress
    val pillShape = remember { RoundedCornerShape(50) }
    val clarity = appearance.glassClarity.coerceIn(0f, 1f)
    val backdrop = LocalGlassContentBackdrop.current ?: LocalAmbientBackdrop.current
    val tintWashAlpha = if (appearance.isDark) {
        0.10f + clarity * 0.14f + 0.12f * pressProgress
    } else {
        0.05f + clarity * 0.10f + 0.09f * pressProgress
    }
    val rimIntensity = resolveRimIntensity(
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    ) * (0.90f + 0.65f * pressProgress)
    val isHeld = pressProgress > 0.18f

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .liquidGlassShadow(
                shape = pillShape,
                elevation = if (isHeld) 12.dp else 4.dp,
                isDark = appearance.isDark
            )
            .then(
                if (backdrop != null) {
                    Modifier.liquidGlassBackdrop(
                        shape = pillShape,
                        backdrop = backdrop,
                        hazeState = null,
                        blurRadius = 3.dp,
                        blurOverride = if (isHeld) 0.dp else null,
                        refractionHeight = 9.dp + 5.dp * pressProgress,
                        refractionAmount = 16.dp + 12.dp * pressProgress,
                        depthEffect = true,
                        chromaticAberration = true,
                        luminosityLift = false
                    )
                } else {
                    Modifier.clip(pillShape)
                }
            )
            .background(tintColor.copy(alpha = tintWashAlpha))
            .trackLiquidPress(
                state = pressState,
                enabled = enabled && !isLoading,
                insideScrollable = true
            )
            .drawBehind {
                if (pressProgress > 0.01f) {
                    val glowCenter = Offset(
                        x = size.width * pressState.touchNorm.x,
                        y = size.height * pressState.touchNorm.y
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = (if (appearance.isDark) 0.20f else 0.36f) * pressProgress),
                                tintColor.copy(alpha = (if (appearance.isDark) 0.24f else 0.16f) * pressProgress),
                                Color.Transparent
                            ),
                            center = glowCenter,
                            radius = size.maxDimension * 0.65f
                        )
                    )
                }
            }
            .liquidGlassRim(
                shape = pillShape,
                isDark = appearance.isDark,
                intensity = rimIntensity,
                tint = if (appearance.isDark) tintColor.copy(alpha = 0.85f) else Color.White
            )
            .clickable(
                enabled = enabled && !isLoading,
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = tintColor),
                role = Role.Button,
                onClick = onClick
            )
            .alpha(if (enabled || isLoading) 1f else 0.48f),
        contentAlignment = Alignment.Center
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
                    modifier = Modifier
                        .size(17.dp)
                        .graphicsLayer {
                            val iconScale = 1f + 0.08f * pressProgress
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                    tint = tintColor
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = tintColor,
                textAlign = TextAlign.Center
            )
        }
    }
}

/**
 * Floating vertical iOS 27 Liquid Glass navigation rail for tablets and wide windows.
 * Supports tap as well as press-and-hold vertical scrubbing with deferred tab commit on release.
 */
@Composable
fun LiquidGlassNavigationRail(
    items: List<LiquidNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    backdrop: Backdrop? = null
) {
    val appearance = LocalAppearance.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val primary = MaterialTheme.colorScheme.primary
    val outerRadius = 28.dp
    val innerInset = 6.dp
    val innerRadius = remember { concentricRadius(outerRadius, innerInset) }
    val railShape = remember { RoundedCornerShape(outerRadius) }
    val itemShape = remember(innerRadius) { RoundedCornerShape(innerRadius) }
    val clarity = appearance.glassClarity.coerceIn(0f, 1f)
    val rimIntensity = resolveRimIntensity(
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    )

    val count = items.size.coerceAtLeast(1)
    val clampedSelected = selectedIndex.coerceIn(0, count - 1)
    var isInteracting by remember { mutableStateOf(false) }
    var isCancelledOut by remember { mutableStateOf(false) }
    var hoveredIndex by remember { mutableIntStateOf(clampedSelected) }
    var scrubFraction by remember { mutableFloatStateOf(clampedSelected.toFloat()) }

    LaunchedEffect(clampedSelected) {
        if (!isInteracting) {
            hoveredIndex = clampedSelected
            scrubFraction = clampedSelected.toFloat()
        }
    }

    val activeTouch = isInteracting && !isCancelledOut
    val pressProgress by animateFloatAsState(
        targetValue = if (activeTouch && !appearance.reduceMotion) 1f else 0f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
        label = "rail_press_progress"
    )
    val targetFraction = if (activeTouch) scrubFraction else clampedSelected.toFloat()
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = when {
            appearance.reduceMotion -> tween(0)
            activeTouch -> spring(dampingRatio = 0.80f, stiffness = 900f)
            else -> AppleSprings.Capsule
        },
        label = "rail_pill_fraction"
    )
    val travel = abs(animatedFraction - targetFraction).coerceIn(0f, 1f)
    val liveGel = maxOf(pressProgress, (travel * 1.4f).coerceIn(0f, 1f))
    val visualIndex = if (activeTouch) hoveredIndex else clampedSelected

    val railCompositeBackdrop =
        rememberFilledLayerBackdrop(MaterialTheme.colorScheme.surface)
    val currentSelectedIndex by rememberUpdatedState(clampedSelected)
    val currentOnSelect by rememberUpdatedState(onSelect)

    val itemHeight = with(density) { (40.dp + 14.sp.toDp()).coerceAtLeast(56.dp) }
    val itemSpacing = 6.dp
    val stepDp = itemHeight + itemSpacing

    Box(
        modifier = modifier
            .width(with(density) { (24.dp + 72.sp.toDp()).coerceAtLeast(96.dp) })
            .graphicsLayer {
                val railScale = 1f + 0.014f * pressProgress
                scaleX = railScale
                scaleY = railScale
            }
            .liquidGlassShadow(railShape, elevation = 18.dp, isDark = appearance.isDark)
    ) {
        // Layer 1: Outer glass rail + resting selected pill + item icons/labels
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .layerBackdrop(railCompositeBackdrop)
                .liquidGlassBackdrop(
                    shape = railShape,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    blurRadius = 6.dp,
                    refractionHeight = 16.dp,
                    refractionAmount = 32.dp,
                    depthEffect = true,
                    chromaticAberration = true
                )
                .liquidGlassRim(railShape, appearance.isDark, intensity = rimIntensity)
                .padding(horizontal = innerInset, vertical = 10.dp)
        ) {
            val selectedPillAlpha = if (appearance.isDark) {
                0.08f + clarity * 0.16f
            } else {
                0.06f + clarity * 0.12f
            }
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, (stepDp * animatedFraction).roundToPx()) }
                    .fillMaxWidth()
                    .height(itemHeight)
                    .graphicsLayer {
                        if (!appearance.increaseContrast && !appearance.reduceMotion) {
                            alpha = (1f - liveGel * 0.65f).coerceIn(0.35f, 1f)
                        }
                    }
                    .clip(itemShape)
                    .background(
                        when {
                            appearance.increaseContrast && appearance.isDark -> DarkSurfaceVariant
                            appearance.increaseContrast -> Color.White
                            else -> primary.copy(alpha = selectedPillAlpha)
                        }
                    )
                    .then(
                        if (!appearance.reduceMotion) {
                            Modifier.liquidGlassRim(
                                shape = itemShape,
                                isDark = appearance.isDark,
                                intensity = if (appearance.increaseContrast) 1f else 0.72f
                            )
                        } else Modifier
                    )
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(itemSpacing),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items.forEachIndexed { index, item ->
                    val highlighted = index == visualIndex
                    val selected = index == clampedSelected
                    val contentColor = when {
                        highlighted -> primary
                        appearance.increaseContrast -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val iconScale by animateFloatAsState(
                        targetValue = if (highlighted && !appearance.reduceMotion) 1.09f else 1f,
                        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
                        label = "rail_icon_scale_$index"
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(itemHeight)
                            .clip(itemShape)
                            .keyboardButton(itemShape) { if (!selected) onSelect(index) }
                            .semantics(mergeDescendants = true) {
                                this.role = Role.Tab
                                this.selected = selected
                                this.onClick {
                                    // Haptic marks selection change only: re-tapping stays silent.
                                    if (index != clampedSelected) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelect(index)
                                    }
                                    true
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag(item.testTag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (highlighted) item.selectedIcon else item.unselectedIcon,
                            // The visible label below carries the name; keep it announced once.
                            contentDescription = null,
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
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            letterSpacing = (-0.2).sp,
                            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Layer 2: Gesture track + crystal-clear magnifying Liquid Glass droplet during hold/drag
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = innerInset, vertical = 10.dp)
                .pointerInput(count, appearance.reduceMotion) {
                    val slop = viewConfiguration.touchSlop
                    val horizontalTolerancePx = with(density) { 42.dp.toPx() }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downPos = down.position
                        val widthPx = size.width.toFloat().coerceAtLeast(1f)
                        val heightPx = size.height.toFloat().coerceAtLeast(1f)
                        val stepPx = with(density) { stepDp.toPx() }
                        val itemH = with(density) { itemHeight.toPx() }

                        fun fractionAt(y: Float): Float =
                            ((y - itemH * 0.5f) / stepPx.coerceAtLeast(1f)).coerceIn(0f, (count - 1).toFloat())

                        isInteracting = true
                        isCancelledOut = false
                        scrubFraction = fractionAt(downPos.y)
                        hoveredIndex = scrubFraction.roundToInt().coerceIn(0, count - 1)
                        var lastHaptic = hoveredIndex

                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val active = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                            if (active == null || !active.pressed) break

                            val pos = active.position
                            val outside = pos.x < -horizontalTolerancePx || pos.x > widthPx + horizontalTolerancePx
                            isCancelledOut = outside

                            if (abs(pos.y - downPos.y) > slop || abs(pos.x - downPos.x) > slop) {
                                active.consume()
                            }
                            if (!outside) {
                                val newFraction = fractionAt(pos.y)
                                val newIndex = newFraction.roundToInt().coerceIn(0, count - 1)
                                scrubFraction = newFraction
                                hoveredIndex = newIndex
                                if (newIndex != lastHaptic) {
                                    lastHaptic = newIndex
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                }
                            }
                        }

                        val commitIndex = hoveredIndex.coerceIn(0, count - 1)
                        val cancelled = isCancelledOut
                        isInteracting = false
                        isCancelledOut = false

                        // Items expose only a semantics onClick (TalkBack path); physical taps
                        // commit here on release, so this must also run for tap-ups.
                        if (!cancelled && commitIndex != currentSelectedIndex) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnSelect(commitIndex)
                        }
                    }
                }
        ) {
            if (liveGel > 0.03f && !appearance.reduceTransparency && !appearance.increaseContrast && !appearance.reduceMotion) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(0, (stepDp * animatedFraction).roundToPx()) }
                        .fillMaxWidth()
                        .height(itemHeight)
                        .graphicsLayer {
                            scaleX = 1f + 0.12f * pressProgress - travel * 0.04f
                            scaleY = 1f + 0.08f * pressProgress + travel * 0.22f
                            alpha = liveGel.coerceIn(0f, 1f)
                        }
                        .liquidGlassShadow(itemShape, elevation = 10.dp, isDark = appearance.isDark)
                        .liquidGlassBackdrop(
                            shape = itemShape,
                            backdrop = railCompositeBackdrop,
                            hazeState = null,
                            blurRadius = 0.dp,
                            blurOverride = 0.dp,
                            refractionHeight = 11.dp,
                            refractionAmount = 22.dp,
                            depthEffect = true,
                            chromaticAberration = true,
                            surfaceAlphaOverride = if (appearance.isDark) 0.03f else 0.04f,
                            luminosityLift = false
                        )
                        .liquidGlassRim(
                            shape = itemShape,
                            isDark = appearance.isDark,
                            intensity = 1.35f * liveGel
                        )
                )
            }
        }
    }
}

