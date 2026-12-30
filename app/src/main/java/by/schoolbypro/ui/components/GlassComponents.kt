package by.schoolbypro.ui.components

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import by.schoolbypro.R
import by.schoolbypro.domain.model.GpaTrendPoint
import by.schoolbypro.forecast.GradeForecastCalculator
import by.schoolbypro.ui.theme.DarkSurfaceVariant
import by.schoolbypro.ui.theme.GradeAbsent
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.LocalUiDensity
import by.schoolbypro.ui.theme.MarkStyle
import by.schoolbypro.ui.theme.InterFontFamily
import by.schoolbypro.ui.theme.concentricRadius
import by.schoolbypro.ui.theme.getGradeColor
import by.schoolbypro.ui.theme.getGradeTextColor
import by.schoolbypro.ui.theme.withTabularNumerals
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeState
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import by.schoolbypro.ui.util.formatGradeAverage
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Grouped content card in the standard material (Apple HIG: Liquid Glass belongs to the
 * floating navigation/control layer, not to content). Solid fill with a hairline border;
 * glass optics (blur/lens/rim) are reserved for floating chrome — tab bar, top bars,
 * segmented controls, sheets — which sample the recorded backdrop via Backdrop/Haze.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = LiquidGlass.CardRadius,
    shapeOverride: Shape? = null,
    containerColor: Color? = null,
    borderColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val appearance = LocalAppearance.current
    val shape = shapeOverride ?: remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

    val resolvedContainer = containerColor ?: MaterialTheme.colorScheme.surface
    val borderStroke = BorderStroke(
        LiquidGlass.Hairline,
        if (appearance.increaseContrast) MaterialTheme.colorScheme.outline
        else borderColor ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    )

    val interactiveModifier = if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val pressState = rememberLiquidPressState()
        val pressProgress = rememberLiquidPressProgress(
            pressState = pressState,
            label = "card_press"
        )
        val scale = 1f - 0.022f * pressProgress
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .trackLiquidPress(
                state = pressState,
                insideScrollable = true
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                role = Role.Button,
                onClick = onClick
            )
    } else {
        modifier
    }

    Surface(
        modifier = interactiveModifier,
        shape = shape,
        color = resolvedContainer,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = borderStroke
    ) {
        Column(content = content)
    }
}

/**
 * Full-bleed, slowly drifting mesh-gradient wallpaper spanning edge-to-edge behind the status
 * and navigation bars.
 *
 * Liquid Glass only reads as glass when there is colour and structure behind it. A flat grey
 * canvas makes every panel look like painted cardboard, so the backdrop carries five large,
 * soft colour orbs derived from the active accent palette. The motion is extremely slow (72 s
 * per cycle) and is fully frozen by Reduce Motion / power saving.
 */
@Composable
fun AmbientBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val appearance = LocalAppearance.current
    val scheme = MaterialTheme.colorScheme
    val base = scheme.background
    val phase = rememberAmbientPhase(enabled = !appearance.reduceMotion)
    val orbs = remember(appearance.isDark, scheme.primary) {
        if (appearance.isDark) {
            listOf(
                AmbientOrb(scheme.primary.copy(alpha = 0.18f), 0.10f, 0.04f, 0.05f, 0.03f, 0.64f, 0f),
                AmbientOrb(Color(0xFF7C4DFF).copy(alpha = 0.16f), 0.92f, 0.12f, 0.04f, 0.05f, 0.60f, 1.7f),
                AmbientOrb(Color(0xFF0A84FF).copy(alpha = 0.12f), 0.86f, 0.66f, 0.05f, 0.04f, 0.56f, 3.1f),
                AmbientOrb(Color(0xFFFF2D95).copy(alpha = 0.10f), 0.08f, 0.84f, 0.04f, 0.04f, 0.52f, 4.4f),
                AmbientOrb(Color(0xFF30D158).copy(alpha = 0.06f), 0.52f, 0.46f, 0.08f, 0.06f, 0.46f, 5.6f)
            )
        } else {
            listOf(
                AmbientOrb(Color(0xFF2F6BFF).copy(alpha = 0.13f), 0.06f, 0.00f, 0.05f, 0.03f, 0.60f, 0f),
                AmbientOrb(Color(0xFFFF9F0A).copy(alpha = 0.12f), 0.96f, 0.10f, 0.04f, 0.05f, 0.54f, 1.7f),
                AmbientOrb(Color(0xFF8B5CF6).copy(alpha = 0.12f), 0.94f, 0.66f, 0.05f, 0.04f, 0.56f, 3.1f),
                AmbientOrb(Color(0xFF10B981).copy(alpha = 0.09f), 0.04f, 0.90f, 0.04f, 0.04f, 0.48f, 4.4f),
                AmbientOrb(Color(0xFFFF375F).copy(alpha = 0.07f), 0.48f, 0.38f, 0.08f, 0.06f, 0.44f, 5.6f)
            )
        }
    }

    val ambientLayerBackdrop = rememberLayerBackdrop()

    CompositionLocalProvider(
        LocalContentColor provides scheme.onBackground,
        LocalAmbientBackdrop provides ambientLayerBackdrop
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .layerBackdrop(ambientLayerBackdrop)
                    .background(base)
                    .drawBehind {
                        if (size.width < 1f || size.height < 1f) return@drawBehind
                        val maxDim = maxOf(size.width, size.height)
                        val twoPi = (PI * 2.0).toFloat()
                        orbs.forEach { orb ->
                            val angle = phase.value * twoPi + orb.phase
                            val center = Offset(
                                x = (orb.baseX + orb.amplitudeX * cos(angle)) * size.width,
                                y = (orb.baseY + orb.amplitudeY * sin(angle)) * size.height
                            )
                            val radius = maxDim * orb.radiusFactor
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colorStops = arrayOf(
                                        0.0f to orb.color,
                                        0.55f to orb.color.copy(alpha = orb.color.alpha * 0.45f),
                                        1.0f to Color.Transparent
                                    ),
                                    center = center,
                                    radius = radius
                                ),
                                radius = radius,
                                center = center
                            )
                        }
                        // Gentle top light: iOS glass chrome picks up a soft zenith wash.
                        drawRect(
                            brush = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.White.copy(alpha = if (appearance.isDark) 0.05f else 0.18f),
                                    0.28f to Color.Transparent
                                )
                            )
                        )
                    }
            )
            content()
        }
    }
}

private data class AmbientOrb(
    val color: Color,
    val baseX: Float,
    val baseY: Float,
    val amplitudeX: Float,
    val amplitudeY: Float,
    val radiusFactor: Float,
    val phase: Float
)

@Composable
private fun rememberAmbientPhase(enabled: Boolean): androidx.compose.runtime.State<Float> {
    if (!enabled) return remember { androidx.compose.runtime.mutableFloatStateOf(0.31f) }
    val transition = rememberInfiniteTransition(label = "ambient_mesh")
    return transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 72_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ambient_phase"
    )
}

/**
 * Apple iOS 26/27 Liquid Glass scroll-edge top chrome.
 *
 * Instead of a full-width boxy sheet with a hard bottom edge, iOS 26/27 floats pill controls
 * directly above a soft gradient scroll-edge scrim so scrolling cards dissolve smoothly under the
 * status bar without glass-on-glass stacking or harsh horizontal seams.
 */
@Composable
fun LiquidGlassTopBar(
    modifier: Modifier = Modifier,
    isScrolled: Boolean = true,
    scrollProgress: Float = if (isScrolled) 1f else 0f,
    isLoading: Boolean = false,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null,
    @Suppress("UNUSED_PARAMETER") backdrop: Backdrop? = LocalGlassContentBackdrop.current,
    onHeightMeasured: ((Dp) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val appearance = LocalAppearance.current
    val density = LocalDensity.current
    val bgColor = MaterialTheme.colorScheme.background

    val clampedProgress = scrollProgress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clampedProgress,
        animationSpec = tween(if (appearance.reduceMotion) 0 else 140),
        label = "ios27_topbar_edge_progress"
    )
    val maxScrolledAlpha = resolveTopBarSurfaceAlpha(
        isDark = appearance.isDark,
        scrollProgress = 1f,
        blurActive = true,
        glassClarity = appearance.glassClarity,
        reduceTransparency = appearance.reduceTransparency,
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    )
    val restStatusAlpha = when {
        appearance.increaseContrast -> 0.76f
        appearance.isDark -> 0.50f
        else -> 0.58f
    }
    val scrimPeakAlpha = restStatusAlpha + (maxScrolledAlpha.coerceAtLeast(0.76f) - restStatusAlpha) * animatedProgress

    Box(modifier = modifier.fillMaxWidth()) {
        // Seamless vertical Scroll Edge Effect extending slightly past the bar row so there is
        // never a sharp rectangular bottom edge cutting off cards.
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    val featherExtra = 18.dp.toPx()
                    val gradientEndY = size.height + featherExtra
                    drawRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to bgColor.copy(alpha = scrimPeakAlpha.coerceIn(0f, 0.96f)),
                                // Mid-band opacity rises faster with scroll progress so
                                // card text never ghosts through the floating pill row
                                // while the header is collapsing.
                                0.42f to bgColor.copy(alpha = (scrimPeakAlpha * (0.45f + 0.51f * animatedProgress)).coerceIn(0f, 0.94f)),
                                0.74f to bgColor.copy(alpha = (scrimPeakAlpha * (0.12f + 0.58f * animatedProgress)).coerceIn(0f, 0.88f)),
                                0.90f to bgColor.copy(alpha = (scrimPeakAlpha * 0.12f * animatedProgress).coerceIn(0f, 0.6f)),
                                1.00f to Color.Transparent
                            ),
                            startY = 0f,
                            endY = gradientEndY
                        ),
                        size = size.copy(height = gradientEndY)
                    )
                }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .onSizeChanged { size ->
                    if (onHeightMeasured != null) {
                        onHeightMeasured(with(density) { size.height.toDp() })
                    }
                }
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth(),
                    content = content
                )
            }
            AppleLinearLoadingBar(
                visible = isLoading,
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 24.dp, vertical = 2.dp)
                    .clip(RoundedCornerShape(50))
            )
        }
    }
}

/**
 * Floating iOS 27 Liquid Glass inline title capsule shown when the large title scrolls off-screen.
 * Uses the exact same Backdrop optical pipeline (`vibrancy` + `blur` + `lens`) and specular rim
 * as [LiquidGlassBottomBar], [LiquidGlassIconButton], and [LiquidGlassActionGroup].
 */
@Composable
fun LiquidGlassTopTitlePill(
    title: String,
    collapseFraction: Float,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    badgeText: String? = null,
    backdrop: Backdrop? = LocalGlassContentBackdrop.current ?: LocalAmbientBackdrop.current,
    hazeState: HazeState? = LocalGlassChromeHaze.current
) {
    val appearance = LocalAppearance.current
    val clamped = collapseFraction.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = clamped,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Transition,
        label = "ios27_title_pill_progress"
    )
    if (animated <= 0.02f) return

    val pillShape = remember { RoundedCornerShape(50) }
    val rimIntensity = resolveRimIntensity(
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    ) * 0.9f
    val hasSubtitle = !subtitle.isNullOrBlank()

    Box(
        modifier = modifier
            .heightIn(min = if (hasSubtitle) 42.dp else 40.dp)
            .graphicsLayer {
                alpha = animated
                if (!appearance.reduceMotion) {
                    val scale = 0.90f + 0.10f * animated
                    scaleX = scale
                    scaleY = scale
                    translationY = -(1f - animated) * 4.dp.toPx()
                }
            }
            .liquidGlassShadow(pillShape, elevation = 8.dp, isDark = appearance.isDark)
            .liquidGlassBackdrop(
                shape = pillShape,
                backdrop = backdrop,
                hazeState = hazeState,
                blurRadius = 5.dp,
                refractionHeight = 10.dp,
                refractionAmount = 22.dp,
                depthEffect = true,
                chromaticAberration = true
            )
            .liquidGlassRim(pillShape, isDark = appearance.isDark, intensity = rimIntensity)
            .padding(
                horizontal = if (hasSubtitle) 14.dp else 15.dp,
                vertical = if (hasSubtitle) 4.dp else 7.dp
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                // Smart-cast through `hasSubtitle` is impossible; re-check locally instead of `!!`.
                val subtitleText = subtitle?.takeIf { it.isNotBlank() }
                if (subtitleText != null) {
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!badgeText.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (appearance.isDark) 0.22f else 0.13f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

val LocalUseNavigationRail = compositionLocalOf { false }

/**
 * Helper to compute consistent edge-to-edge bottom clearance above the floating bar + nav bar.
 */
@Composable
fun rememberBottomBarClearance(): Dp {
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return if (LocalUseNavigationRail.current) {
        16.dp + navBottom
    } else {
        96.dp + navBottom + with(LocalDensity.current) { 14.sp.toDp() }
    }
}

@Composable
fun rememberTopBarFallbackClearance(extraContentHeight: Dp = 56.dp): Dp {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return statusTop + extraContentHeight
}

data class LiquidNavItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * Collapses measured height toward zero around the vertical center as [fraction]
 * goes 0→1. Pair with [clipToBounds] so overflowing content clips symmetrically.
 */
private fun Modifier.collapseHeightAroundCenter(fraction: Float): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val collapsedH = (placeable.height * (1f - fraction)).roundToInt().coerceAtLeast(0)
        layout(placeable.width, collapsedH) {
            placeable.placeRelative(0, (collapsedH - placeable.height) / 2)
        }
    }

/**
 * Floating iOS 26/27 Liquid Glass tab capsule.
 *
 * Supports both quick tap and iOS-style press-and-hold finger scrubbing:
 * while holding or dragging across tabs, the crystal-clear Liquid Glass droplet swells,
 * refracts & magnifies the icons/labels beneath it and highlights the hovered tab,
 * while committing [onSelect] strictly after the finger lifts.
 */
@Composable
fun LiquidGlassBottomBar(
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
    val isDark = appearance.isDark

    val capsuleShape = remember { RoundedCornerShape(LiquidGlass.FloatingBarRadius) }
    val innerInset = 5.dp
    val innerRadius = remember { concentricRadius(LiquidGlass.FloatingBarRadius, innerInset) }
    val pillShape = remember { RoundedCornerShape(innerRadius) }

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
        label = "liquid_bar_press"
    )

    // Materialize on first appearance
    var barAppeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { barAppeared = true }
    val materializeProgress by animateFloatAsState(
        targetValue = if (barAppeared) 1f else 0f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Transition,
        label = "liquid_bar_materialize"
    )

    // Minimize-on-scroll morph (Apple tabBarMinimizeBehavior)
    // reduceMotion already folds in powerSavingMode (see SchoolByTheme), so one check covers both.
    val minimizeTarget = if (appearance.reduceMotion || density.fontScale > 1.1f) {
        0f
    } else {
        LocalTabBarMinimizeState.current?.fraction ?: 0f
    }
    val minimizeFraction by animateFloatAsState(
        targetValue = minimizeTarget,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Capsule,
        label = "liquid_bar_minimize"
    )
    val barHeight = LiquidGlass.BarHeight + (58.dp - LiquidGlass.BarHeight) * minimizeFraction
    val barMaxWidth = 520.dp + (340.dp - 520.dp) * minimizeFraction
    val rimIntensity = resolveRimIntensity(
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    )

    val targetFraction = if (activeTouch) scrubFraction else clampedSelected.toFloat()
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = when {
            appearance.reduceMotion -> tween(0)
            activeTouch -> spring(dampingRatio = 0.80f, stiffness = 880f)
            else -> AppleSprings.Capsule
        },
        label = "tg_glass_pill_fraction"
    )
    val travel = abs(animatedFraction - targetFraction).coerceIn(0f, 1f)
    val liveGel = maxOf(pressProgress, (travel * 1.4f).coerceIn(0f, 1f))
    val visualIndex = if (activeTouch) hoveredIndex else clampedSelected

    val barCompositeBackdrop =
        rememberFilledLayerBackdrop(MaterialTheme.colorScheme.surface)
    val currentSelectedIndex by rememberUpdatedState(clampedSelected)
    val currentOnSelect by rememberUpdatedState(onSelect)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(top = 6.dp, bottom = LiquidGlass.BarBottomMargin),
        contentAlignment = Alignment.Center
    ) {
        val margin = if (maxWidth < 360.dp) 8.dp else LiquidGlass.BarHorizontalMargin
        val slot = (minOf(maxWidth - margin * 2, barMaxWidth) - innerInset * 2) / count
        val measurer = rememberTextMeasurer()
        val navStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp)
        val showLabels = with(density) {
            14.sp.toDp() <= LiquidGlass.BarHeight - 42.dp && items.all {
                measurer.measure(it.label, navStyle, softWrap = false).size.width.toDp() <= slot - 4.dp
            }
        }
        val caption = if (showLabels) 0.dp else with(density) { 14.sp.toDp() + 2.dp }
        Box(
            modifier = Modifier
                .padding(horizontal = margin)
                .widthIn(max = barMaxWidth)
                .fillMaxWidth()
                .height(barHeight + caption)
                .graphicsLayer {
                    val pressScale = 1f + (0.012f * pressProgress)
                    val materializeScale = 0.94f + (0.06f * materializeProgress)
                    scaleX = pressScale * materializeScale
                    scaleY = pressScale * materializeScale
                    alpha = materializeProgress
                    translationY = (1f - materializeProgress) * 24f
                }
                .liquidGlassShadow(capsuleShape, elevation = 24.dp, isDark = isDark)
        ) {
            val itemHeight = barHeight - innerInset * 2
            val clarity = appearance.glassClarity.coerceIn(0f, 1f)
            val selectedWhiteAlpha = when {
                isDark -> 0.04f + clarity * 0.14f
                else -> 0.16f + clarity * 0.58f
            }
            val selectedTintAlpha = if (isDark) 0.14f + clarity * 0.08f else 0.08f + clarity * 0.06f

            // Layer 1: Outer Liquid Glass bar + resting selection capsule + tab icons/labels
            BoxWithConstraints(
                modifier = Modifier
                    .matchParentSize()
                    .layerBackdrop(barCompositeBackdrop)
                    .liquidGlassBackdrop(
                        shape = capsuleShape,
                        backdrop = backdrop,
                        hazeState = hazeState,
                        blurRadius = 6.dp,
                        refractionHeight = 16.dp,
                        refractionAmount = 32.dp,
                        depthEffect = true,
                        chromaticAberration = true
                    )
                    .liquidGlassRim(capsuleShape, isDark, intensity = rimIntensity)
                    .padding(horizontal = innerInset, vertical = innerInset)
            ) {
            val slotWidth = maxWidth / count
            if (!showLabels && items.isNotEmpty()) {
                Text(items[visualIndex.coerceIn(items.indices)].label, style = navStyle, color = primary,
                    modifier = Modifier.align(Alignment.BottomCenter).clearAndSetSemantics { })
            }
                val restFade = if (!appearance.increaseContrast && !appearance.reduceMotion) {
                    (1f - liveGel * 0.72f).coerceIn(0.28f, 1f)
                } else 1f

                // Resting highlight pill behind tab icon/label
                Box(
                    modifier = Modifier
                        .offset { IntOffset((slotWidth * animatedFraction).roundToPx(), 0) }
                        .width(slotWidth)
                        .height(itemHeight)
                        .padding(horizontal = 1.dp)
                        .graphicsLayer { alpha = restFade }
                        .clip(pillShape)
                        .background(
                            when {
                                appearance.increaseContrast && isDark -> DarkSurfaceVariant
                                appearance.increaseContrast -> Color.White
                                else -> Color.White.copy(alpha = selectedWhiteAlpha)
                            }
                        )
                        .background(primary.copy(alpha = selectedTintAlpha))
                        .drawWithCache {
                            val lensSheen = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = (if (isDark) 0.14f else 0.34f) * (0.35f + clarity * 0.65f)),
                                    Color.Transparent
                                )
                            )
                            onDrawBehind {
                                if (!appearance.reduceMotion) {
                                    drawRect(brush = lensSheen)
                                }
                            }
                        }
                        .liquidGlassRim(
                            shape = pillShape,
                            isDark = isDark,
                            intensity = if (appearance.increaseContrast) 1.0f else 0.70f
                        )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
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
                            targetValue = if (highlighted && !appearance.reduceMotion) 1.10f else 1f,
                            animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
                            label = "nav_icon_scale_$index"
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(itemHeight)
                                .clip(pillShape)
                                .keyboardButton(pillShape) { if (!selected) onSelect(index) }
                                .semantics(mergeDescendants = true) {
                                    if (!showLabels) contentDescription = item.label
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
                                .padding(horizontal = 2.dp, vertical = 4.dp)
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
                                    .size(21.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                            if (showLabels) Spacer(modifier = Modifier.height(2.dp * (1f - minimizeFraction)))
                            if (showLabels) Text(
                                text = item.label,
                                color = contentColor,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                letterSpacing = (-0.2).sp,
                                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .collapseHeightAroundCenter(minimizeFraction)
                                    .clipToBounds()
                                    .graphicsLayer { alpha = 1f - minimizeFraction }
                            )
                        }
                    }
                }
            }

            // Layer 2: Gesture track + floating iOS 27 magnifying crystal droplet during hold/scrub;
            // tab switch commits strictly on finger release.
            BoxWithConstraints(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = innerInset, vertical = innerInset)
                    .pointerInput(count, appearance.reduceMotion) {
                        val slop = viewConfiguration.touchSlop
                        val verticalTolerancePx = with(density) { 44.dp.toPx() }
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downPos = down.position
                            val widthPx = size.width.toFloat().coerceAtLeast(1f)
                            val heightPx = size.height.toFloat().coerceAtLeast(1f)
                            val slotPx = widthPx / count

                            fun fractionAt(x: Float): Float =
                                ((x - slotPx * 0.5f) / slotPx).coerceIn(0f, (count - 1).toFloat())

                            isInteracting = true
                            isCancelledOut = false
                            scrubFraction = fractionAt(downPos.x)
                            hoveredIndex = scrubFraction.roundToInt().coerceIn(0, count - 1)
                            var lastHaptic = hoveredIndex

                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val active = event.changes.firstOrNull { it.id == down.id }
                                    ?: event.changes.firstOrNull()
                                if (active == null || !active.pressed) break

                                val pos = active.position
                                val outside = pos.y < -verticalTolerancePx || pos.y > heightPx + verticalTolerancePx
                                isCancelledOut = outside

                                if (abs(pos.x - downPos.x) > slop || abs(pos.y - downPos.y) > slop) {
                                    active.consume()
                                }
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
                val slotWidth = maxWidth / count
                if (liveGel > 0.03f && !appearance.reduceTransparency && !appearance.increaseContrast && !appearance.reduceMotion) {
                    Box(
                        modifier = Modifier
                            .offset { IntOffset((slotWidth * animatedFraction).roundToPx(), 0) }
                            .width(slotWidth)
                            .height(itemHeight)
                            .padding(horizontal = 1.dp)
                            .graphicsLayer {
                                scaleX = 1f + 0.08f * pressProgress + travel * 0.24f
                                scaleY = 1f + 0.14f * pressProgress - travel * 0.04f
                                alpha = liveGel.coerceIn(0f, 1f)
                            }
                            .liquidGlassShadow(pillShape, elevation = 12.dp, isDark = isDark)
                            .liquidGlassBackdrop(
                                shape = pillShape,
                                backdrop = barCompositeBackdrop,
                                hazeState = null,
                                blurRadius = 0.dp,
                                blurOverride = 0.dp,
                                refractionHeight = 12.dp,
                                refractionAmount = 24.dp,
                                depthEffect = true,
                                chromaticAberration = true,
                                surfaceAlphaOverride = if (isDark) 0.03f else 0.04f,
                                luminosityLift = false
                            )
                            .liquidGlassRim(
                                shape = pillShape,
                                isDark = isDark,
                                intensity = 1.38f * liveGel
                            )
                    )
                }
            }
        }
    }
}

/**
 * Renders single marks ("10"), double marks ("9/7"), forecast marks ("9" with dashed indicator),
 * simulated additions ("+10"), absence ("Н"), or pass ("з") in the user's selected MarkStyle.
 * Optimized with zero per-badge animation coroutines for 120fps scrolling.
 */
@Composable
fun MarkBadge(
    markText: String,
    modifier: Modifier = Modifier,
    styleOverride: MarkStyle? = null,
    isNew: Boolean = false,
    isForecast: Boolean = false,
    isCrossedOut: Boolean = false,
    isAddedHighlight: Boolean = false,
    sizeDp: Dp = 36.dp
) {
    val appearance = LocalAppearance.current
    val style = styleOverride ?: appearance.markStyle
    val trimmed = markText.trim()
    val numericSource = trimmed.removePrefix("~").removePrefix("+")
    val parsed = GradeForecastCalculator.parseMarkString(numericSource)
    val isAbsent = numericSource.equals("н", ignoreCase = true) ||
        numericSource.equals("n", ignoreCase = true)

    val baseColor = when {
        isAbsent -> GradeAbsent
        parsed.isNotEmpty() -> getGradeColor(parsed.average().roundToInt())
        else -> MaterialTheme.colorScheme.tertiary
    }
    // Glyph color on tinted fills: vivid mid hues fail contrast, use calibrated text hues.
    // NB: average() of an empty list is NaN and roundToInt() throws on NaN, so the
    // emptiness guard must come first (absence markers like "н" parse to empty).
    val gradeOrNull = if (parsed.isNotEmpty()) parsed.average().roundToInt() else null
    val textBase = if (appearance.increaseContrast) MaterialTheme.colorScheme.onSurface
    else if (isAbsent || gradeOrNull != null) {
        getGradeTextColor(gradeOrNull, isAbsent, appearance.isDark)
    } else {
        MaterialTheme.colorScheme.tertiary
    }

    val shape = remember(style) {
        when (style) {
            MarkStyle.GLASS_SQUIRCLE -> RoundedCornerShape(11.dp)
            MarkStyle.VIVID_PILL -> RoundedCornerShape(50)
            MarkStyle.MINIMAL_RING -> CircleShape
            MarkStyle.CLASSIC_TILE -> RoundedCornerShape(7.dp)
        }
    }

    val cornerPxRadiusDp = when (style) {
        MarkStyle.GLASS_SQUIRCLE -> 11.dp
        MarkStyle.VIVID_PILL -> 18.dp
        MarkStyle.MINIMAL_RING -> 18.dp
        MarkStyle.CLASSIC_TILE -> 7.dp
    }

    val isWide = numericSource.length > 2 || trimmed.length > 2
    val fontSize = when {
        trimmed.length >= 4 -> 12.sp
        trimmed.length == 3 -> 13.sp
        else -> 15.sp
    }

    val bgColor = when {
        appearance.increaseContrast -> MaterialTheme.colorScheme.surface
        isForecast -> baseColor.copy(alpha = if (appearance.isDark) 0.16f else 0.10f)
        style == MarkStyle.GLASS_SQUIRCLE -> baseColor.copy(alpha = if (appearance.isDark) 0.22f else 0.14f)
        style == MarkStyle.VIVID_PILL -> textBase
        style == MarkStyle.MINIMAL_RING -> MaterialTheme.colorScheme.surface
        else -> textBase
    }

    val borderColor = when {
        isAddedHighlight -> MaterialTheme.colorScheme.primary
        isForecast -> Color.Transparent
        appearance.increaseContrast -> textBase
        style == MarkStyle.GLASS_SQUIRCLE -> baseColor.copy(alpha = 0.55f)
        style == MarkStyle.MINIMAL_RING -> baseColor
        else -> Color.Transparent
    }

    val borderWidth = when {
        isAddedHighlight -> 2.dp
        isForecast -> 0.dp
        appearance.increaseContrast -> 2.dp
        style == MarkStyle.MINIMAL_RING -> 1.75.dp
        style == MarkStyle.GLASS_SQUIRCLE -> 1.dp
        else -> 0.dp
    }

    val contentColor = when {
        isForecast || appearance.increaseContrast -> textBase
        style == MarkStyle.GLASS_SQUIRCLE || style == MarkStyle.MINIMAL_RING -> textBase
        else -> if (appearance.isDark) Color.Black else Color.White
    }

    Box(
        modifier = modifier.then(if (isForecast) {
            val prediction = stringResource(R.string.report_forecast_hint)
            Modifier.semantics(mergeDescendants = true) { stateDescription = prediction }
        } else Modifier)
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = sizeDp)
                .widthIn(min = if (isWide) sizeDp + 12.dp else sizeDp)
                .clip(shape)
                .background(bgColor)
                .then(
                    if (isForecast) {
                        Modifier.drawBehind {
                            val strokePx = 1.5.dp.toPx()
                            val inset = strokePx / 2f
                            val radiusPx = cornerPxRadiusDp.toPx()
                            drawRoundRect(
                                color = textBase,
                                topLeft = Offset(inset, inset),
                                size = size.copy(
                                    width = (size.width - strokePx).coerceAtLeast(0f),
                                    height = (size.height - strokePx).coerceAtLeast(0f)
                                ),
                                cornerRadius = CornerRadius(radiusPx, radiusPx),
                                style = Stroke(
                                    width = strokePx,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 6f), 0f)
                                )
                            )
                        }
                    } else if (borderWidth > 0.dp) {
                        Modifier.border(borderWidth, borderColor, shape)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = if (isWide) 8.dp else 4.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isAbsent) stringResource(R.string.mark_absent_short) else trimmed.removePrefix("~"),
                color = contentColor,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = fontSize,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
                textDecoration = if (isCrossedOut) TextDecoration.LineThrough else TextDecoration.None
            )
        }

        if (isNew) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 2.dp, y = (-2).dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
            )
        }
    }
}

/**
 * Smooth animated GPA counter using tabular formatting, instant in Power Saving Mode.
 */
@Composable
fun AnimatedGpaValue(
    value: Double,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val appearance = LocalAppearance.current
    val animated by animateFloatAsState(
        targetValue = value.toFloat(),
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Number,
        label = "animated_gpa_value"
    )
    Text(
        text = when {
            value <= 0.0 -> "—"
            appearance.reduceMotion || animated == value.toFloat() -> formatGradeAverage(value)
            else -> formatGradeAverage(animated.toDouble())
        },
        maxLines = 1,
        softWrap = false,
        style = style.withTabularNumerals(),
        color = color,
        modifier = modifier
    )
}

/**
 * Lightweight, 120fps Liquid Glass quarter GPA progress sparkline with interactive tap inspection.
 */
@Composable
fun QuarterProgressChart(
    points: List<GpaTrendPoint>,
    modifier: Modifier = Modifier,
    compactHeight: Dp = 104.dp
) {
    val appearance = LocalAppearance.current
    val density = LocalUiDensity.current
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val outline = MaterialTheme.colorScheme.outlineVariant

    var selectedIndex by remember(points) {
        mutableIntStateOf((points.size - 1).coerceAtLeast(0))
    }

    val revealProgress by animateFloatAsState(
        targetValue = if (points.size >= 2) 1f else 0f,
        animationSpec = if (appearance.reduceMotion) tween(0) else tween(520),
        label = "chart_reveal"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.chart_quarter_trend),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (points.size >= 2) {
                val delta = points.last().average - points[points.size - 2].average
                if (abs(delta) >= 0.005) {
                    val isUp = delta > 0
                    val deltaColor = if (isUp) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                    val deltaTextColor = if (appearance.increaseContrast) MaterialTheme.colorScheme.onSurface else deltaColor
                    val sign = if (isUp) "+" else ""
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(deltaColor.copy(alpha = if (appearance.isDark) 0.20f else 0.12f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "$sign${formatGradeAverage(delta)}",
                            style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                            fontWeight = FontWeight.Bold,
                            color = deltaTextColor
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(if (density.isCompact) 6.dp else 8.dp))

        if (points.size < 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.chart_need_more_points),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            val activeIdx = selectedIndex.coerceIn(0, points.lastIndex)
            val activePoint = points[activeIdx]

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (appearance.isDark) 0.30f else 0.36f))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                R.string.chart_point_tooltip,
                                activePoint.dateLabel,
                                formatGradeAverage(activePoint.average),
                                activePoint.lastMark
                            ),
                            style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                            fontWeight = FontWeight.SemiBold,
                            color = primary,
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    val minAvg = remember(points) {
                        (points.minOf { it.average } - 0.35).coerceAtLeast(1.0)
                    }
                    val maxAvg = remember(points) {
                        (points.maxOf { it.average } + 0.35).coerceAtMost(10.0)
                    }
                    val span = (maxAvg - minAvg).coerceAtLeast(0.5)

                    val chartName = stringResource(R.string.chart_quarter_trend)
                    val pointLabel = stringResource(R.string.chart_point_tooltip, activePoint.dateLabel,
                        formatGradeAverage(activePoint.average), activePoint.lastMark)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (density.isCompact) 84.dp else compactHeight)
                            .semantics {
                                contentDescription = chartName
                                stateDescription = pointLabel
                                progressBarRangeInfo = ProgressBarRangeInfo(
                                    activeIdx.toFloat(), 0f..points.lastIndex.toFloat(), points.size - 2
                                )
                                setProgress { target ->
                                    val next = target.roundToInt().coerceIn(0, points.lastIndex)
                                    selectedIndex = next
                                    next != activeIdx
                                }
                            }
                            .adjustableKeys { step ->
                                selectedIndex = (activeIdx.toLong() + step).coerceIn(0L, points.lastIndex.toLong()).toInt()
                            }
                            .pointerInput(points) {
                                detectTapGestures { offset ->
                                    if (points.size > 1 && size.width > 0) {
                                        val padX = 10.dp.toPx()
                                        val usableW = (size.width - padX * 2).coerceAtLeast(1f)
                                        val ratio = ((offset.x - padX) / usableW).coerceIn(0f, 1f)
                                        selectedIndex = (ratio * (points.size - 1)).roundToInt()
                                    }
                                }
                            }
                    ) {
                        val padX = 10.dp.toPx()
                        val padY = 8.dp.toPx()
                        val w = (size.width - padX * 2).coerceAtLeast(1f)
                        val h = (size.height - padY * 2).coerceAtLeast(1f)

                        // Subtle horizontal dashed grid lines
                        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                            val y = padY + h * frac
                            drawLine(
                                color = outline.copy(alpha = 0.45f),
                                start = Offset(padX, y),
                                end = Offset(padX + w, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dash
                            )
                        }

                        val coords = points.mapIndexed { idx, pt ->
                            val x = padX + (idx.toFloat() / (points.size - 1).coerceAtLeast(1)) * w
                            val normY = ((pt.average - minAvg) / span).toFloat().coerceIn(0f, 1f)
                            val y = padY + h * (1f - normY)
                            Offset(x, y)
                        }

                        val linePath = Path().apply {
                            moveTo(coords.first().x, coords.first().y)
                            for (i in 0 until coords.lastIndex) {
                                val p0 = coords[i]
                                val p1 = coords[i + 1]
                                val cx = (p0.x + p1.x) / 2f
                                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                            }
                        }

                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(coords.last().x, padY + h)
                            lineTo(coords.first().x, padY + h)
                            close()
                        }

                        clipRect(right = padX + w * revealProgress + padX) {
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        primary.copy(alpha = if (appearance.isDark) 0.30f else 0.22f),
                                        Color.Transparent
                                    ),
                                    startY = padY,
                                    endY = padY + h
                                )
                            )
                            drawPath(
                                path = linePath,
                                color = primary,
                                style = Stroke(
                                    width = 2.5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        coords.forEachIndexed { idx, pt ->
                            val isSel = idx == activeIdx
                            if (isSel) {
                                drawCircle(
                                    color = primary.copy(alpha = 0.24f),
                                    radius = 8.dp.toPx(),
                                    center = pt
                                )
                                drawCircle(
                                    color = surface,
                                    radius = 4.5.dp.toPx(),
                                    center = pt
                                )
                                drawCircle(
                                    color = primary,
                                    radius = 3.dp.toPx(),
                                    center = pt
                                )
                            } else if (points.size <= 14) {
                                drawCircle(
                                    color = primary.copy(alpha = 0.7f),
                                    radius = 2.2.dp.toPx(),
                                    center = pt
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = points.first().dateLabel,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = points.last().dateLabel,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

/**
 * Polished Liquid Glass empty-state card featuring a bespoke 3D illustration,
 * framed cleanly in both Light and Dark themes, with optional action pill.
 */
@Composable
fun EmptyStateIllustrationCard(
    @DrawableRes imageRes: Int,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val appearance = LocalAppearance.current
    val density = LocalUiDensity.current
    val visibleState = remember(imageRes) {
        androidx.compose.animation.core.MutableTransitionState(appearance.reduceMotion).apply {
            targetState = true
        }
    }

    AnimatedVisibility(
        visibleState = visibleState,
        enter = if (appearance.reduceMotion) {
            androidx.compose.animation.EnterTransition.None
        } else {
            fadeIn(tween(240)) + scaleIn(initialScale = 0.96f, animationSpec = tween(240))
        },
        modifier = modifier
    ) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = density.cardPadding + 4.dp, vertical = density.cardPadding + 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(width = if (density.isCompact) 148.dp else 172.dp, height = if (density.isCompact) 111.dp else 129.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(
                            0.85.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (appearance.isDark) 0.45f else 0.7f),
                            RoundedCornerShape(20.dp)
                        )
                ) {
                    Image(
                        painter = painterResource(id = imageRes),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(if (appearance.isDark) 0.86f else 1f)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isLoading) {
                    androidx.compose.material3.CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.25.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (!isLoading && !actionLabel.isNullOrBlank() && onAction != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    AppleTintedCapsuleButton(
                        text = actionLabel,
                        onClick = onAction
                    )
                }
            }
        }
    }
}
