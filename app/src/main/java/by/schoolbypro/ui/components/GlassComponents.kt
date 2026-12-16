package by.schoolbypro.ui.components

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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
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
import by.schoolbypro.ui.theme.GradeAbsent
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.LocalUiDensity
import by.schoolbypro.ui.theme.MarkStyle
import by.schoolbypro.ui.theme.InterFontFamily
import by.schoolbypro.ui.theme.StatusPositive
import by.schoolbypro.ui.theme.concentricRadius
import by.schoolbypro.ui.theme.getGradeColor
import by.schoolbypro.ui.theme.withTabularNumerals
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeChild
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import java.util.Locale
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

    val resolvedContainer = containerColor ?: MaterialTheme.colorScheme.surfaceContainerLow
    val borderStroke = BorderStroke(
        LiquidGlass.Hairline,
        borderColor ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    )

    val interactiveModifier = if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (isPressed && !appearance.reduceMotion) 0.978f else 1f,
            animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
            label = "card_press_scale"
        )
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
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

    CompositionLocalProvider(LocalContentColor provides scheme.onBackground) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(base)
                .drawBehind {
                    if (size.width < 1f || size.height < 1f) return@drawBehind
                    val maxDim = maxOf(size.width, size.height)
                    val twoPi = (PI * 2.0).toFloat()
                    orbs.forEach { orb ->
                        val angle = phase * twoPi + orb.phase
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
        ) {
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
private fun rememberAmbientPhase(enabled: Boolean): Float {
    if (!enabled) return 0.31f
    val transition = rememberInfiniteTransition(label = "ambient_mesh")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 72_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ambient_phase"
    )
    return phase
}

/**
 * Apple iOS 26/27 Liquid Glass full-bleed top navigation bar.
 * - Transparent at rest (scroll == 0) so content breathes without boxed seams.
 * - Transitions smoothly into an optical frosted top bar with specular zenith wash & hairline border when scrolled.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun LiquidGlassTopBar(
    modifier: Modifier = Modifier,
    isScrolled: Boolean = true,
    scrollProgress: Float = if (isScrolled) 1f else 0f,
    isLoading: Boolean = false,
    hazeState: HazeState? = null,
    onHeightMeasured: ((Dp) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val appearance = LocalAppearance.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val primary = MaterialTheme.colorScheme.primary
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val density = LocalDensity.current
    val hazeStyle = rememberGlassHazeStyle(appearance.isDark, primary)

    val clampedProgress = scrollProgress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clampedProgress,
        animationSpec = tween(if (appearance.reduceMotion) 0 else 120),
        label = "tg_topbar_progress"
    )
    val blurActive = hazeState != null && !appearance.reduceMotion && !appearance.increaseContrast
    val bgAlpha = resolveTopBarSurfaceAlpha(
        isDark = appearance.isDark,
        scrollProgress = animatedProgress,
        blurActive = blurActive,
        glassClarity = appearance.glassClarity,
        reduceTransparency = appearance.reduceTransparency,
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    )
    val glassReveal = if (appearance.reduceMotion) 0f else animatedProgress

    val topBarHazeActive = blurActive && animatedProgress > 0.02f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { size ->
                if (onHeightMeasured != null) {
                    onHeightMeasured(with(density) { size.height.toDp() })
                }
            }
            .then(
                if (topBarHazeActive) {
                    Modifier.hazeChild(hazeState!!, hazeStyle) {
                        // Render the blur at half resolution: visually identical, far cheaper.
                        inputScale = HazeInputScale.Fixed(0.5f)
                    }
                } else {
                    Modifier
                }
            )
            .background(surfaceColor.copy(alpha = bgAlpha))
            .drawWithCache {
                val topSheen = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (appearance.isDark) 0.07f else 0.42f),
                        primary.copy(alpha = if (appearance.isDark) 0.045f else 0.02f),
                        Color.Transparent
                    )
                )
                onDrawBehind {
                    if (glassReveal > 0.01f) {
                        drawRect(brush = topSheen, alpha = glassReveal * if (blurActive) 0.7f else 1f)
                    }
                }
            }
            .statusBarsPadding()
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp),
                content = content
            )
        }
        // No hard divider: the scroll-edge blur above is the boundary
        // (Apple: scroll edge effects replace hard dividers with subtle blur).
        AppleLinearLoadingBar(visible = isLoading)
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
        96.dp + navBottom
    }
}

@Composable
fun rememberTopBarFallbackClearance(extraContentHeight: Dp = 56.dp): Dp {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return statusTop + extraContentHeight
}

/**
 * Minimalist Apple-style capsule filter chip with spring press physics & specular highlight.
 */
@Composable
fun TelegramPillChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appearance = LocalAppearance.current
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && !appearance.reduceMotion) 0.95f else 1f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
        label = "chip_press_scale"
    )
    val bg by animateColorAsState(
        targetValue = if (selected) primary else surface.copy(alpha = if (appearance.isDark) 0.88f else 0.94f),
        animationSpec = tween(if (appearance.reduceMotion) 0 else 140),
        label = "tg_chip_bg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(if (appearance.reduceMotion) 0 else 140),
        label = "tg_chip_text"
    )

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(bounded = true),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .heightIn(min = 38.dp)
                .clip(RoundedCornerShape(50))
                .background(bg)
                .drawWithCache {
                    val rim = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (selected) 0.24f else if (appearance.isDark) 0.12f else 0.70f),
                            Color.Transparent
                        )
                    )
                    onDrawBehind {
                        if (!appearance.reduceMotion) {
                            drawRect(brush = rim)
                        }
                    }
                }
                .then(
                    if (!selected) {
                        Modifier.border(
                            0.75.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = if (appearance.increaseContrast) 0.9f else 0.6f
                            ),
                            RoundedCornerShape(50)
                        )
                    } else Modifier
                )
                .padding(horizontal = 14.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

data class LiquidNavItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * Floating iOS 26/27 Liquid Glass tab capsule.
 *
 * The bar is detached from every screen edge, blurs whatever scrolls beneath it through Haze and
 * carries the same diagonal specular rim as the rest of the chrome. The selected item sits in a
 * tinted "lens" that stretches while travelling and settles with a spring, which is the closest
 * Compose equivalent of UIKit's gelling selection.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun LiquidGlassBottomBar(
    items: List<LiquidNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
    backdrop: LayerBackdrop? = null
) {
    val appearance = LocalAppearance.current
    val haptics = LocalHapticFeedback.current
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val isDark = appearance.isDark

    val capsuleShape = remember { RoundedCornerShape(LiquidGlass.FloatingBarRadius) }
    val innerInset = 5.dp
    val innerRadius = remember { concentricRadius(LiquidGlass.FloatingBarRadius, innerInset) }
    val pillShape = remember { RoundedCornerShape(innerRadius) }
    val hazeStyle = rememberGlassHazeStyle(isDark, primary)
    val blurActive = hazeState != null && !appearance.reduceMotion && !appearance.increaseContrast
    // True lensing samples the recorded backdrop layer (API 31+ RenderEffect tier,
    // 33+ lens shader inside the library); below 31 Haze's own fallback takes over.
    val lensActive = backdrop != null && android.os.Build.VERSION.SDK_INT >= 31 &&
        !appearance.reduceMotion && !appearance.powerSavingMode && !appearance.increaseContrast

    val barFill = when {
        lensActive -> Color.Transparent
        appearance.reduceMotion -> surface
        appearance.increaseContrast -> surface.copy(alpha = if (isDark) 0.92f else 0.96f)
        blurActive -> surface.copy(alpha = 0.04f)
        else -> surface.copy(
            alpha = resolveGlassChromeAlpha(
                isDark = isDark,
                glassClarity = appearance.glassClarity,
                reduceTransparency = appearance.reduceTransparency,
                increaseContrast = appearance.increaseContrast,
                reduceMotion = false
            )
        )
    }

    var isBarPressed by remember { mutableStateOf(false) }

    val pressProgress by animateFloatAsState(
        targetValue = if (isBarPressed && !appearance.reduceMotion) 1f else 0f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
        label = "liquid_bar_press"
    )

    // Materialize on first appearance (Apple glass materializes in, modulated
    // by light bending rather than a plain fade): scale + alpha spring.
    var barAppeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { barAppeared = true }
    val materializeProgress by animateFloatAsState(
        targetValue = if (barAppeared) 1f else 0f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Transition,
        label = "liquid_bar_materialize"
    )

    // Minimize-on-scroll morph (Apple tabBarMinimizeBehavior): full capsule with labels
    // <-> compact icon-only pill. Disabled under reduced motion / power saving.
    val minimizeTarget = if (appearance.reduceMotion || appearance.powerSavingMode) {
        0f
    } else {
        LocalTabBarMinimizeState.current?.fraction ?: 0f
    }
    val minimizeFraction by animateFloatAsState(
        targetValue = minimizeTarget,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Capsule,
        label = "liquid_bar_minimize"
    )
    val barHeight = LiquidGlass.BarHeight + (50.dp - LiquidGlass.BarHeight) * minimizeFraction
    val barMaxWidth = 520.dp + (340.dp - 520.dp) * minimizeFraction
    val lensSurfaceAlpha = resolveLensSurfaceAlpha(
        isDark = isDark,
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
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                start = LiquidGlass.BarHorizontalMargin,
                end = LiquidGlass.BarHorizontalMargin,
                top = 6.dp,
                bottom = LiquidGlass.BarBottomMargin
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = barMaxWidth)
                .fillMaxWidth()
                .height(barHeight)
                .graphicsLayer {
                    val pressScale = 1f + (0.010f * pressProgress)
                    val materializeScale = 0.94f + (0.06f * materializeProgress)
                    scaleX = pressScale * materializeScale
                    scaleY = pressScale * materializeScale
                    alpha = materializeProgress
                    translationY = (1f - materializeProgress) * 24f
                }
                .pointerInput(appearance.reduceMotion) {
                    if (appearance.reduceMotion) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            isBarPressed = event.changes.any { it.pressed }
                        }
                    }
                }
                .liquidGlassShadow(capsuleShape, elevation = 24.dp, isDark = isDark)
                .clip(capsuleShape)
                .then(
                    when {
                        lensActive -> Modifier.drawBackdrop(
                            backdrop = backdrop!!,
                            shape = { capsuleShape },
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
                                // Luminosity lift: sampled dark content would otherwise
                                // render the capsule near-black (Apple adapts likewise).
                                drawRect(Color.White.copy(alpha = if (isDark) 0.12f else 0.06f))
                            }
                        )
                        blurActive -> Modifier.hazeChild(hazeState!!, hazeStyle) {
                            inputScale = HazeInputScale.Fixed(0.5f)
                        }
                        else -> Modifier
                    }
                )
                .background(barFill)
                .liquidGlassRim(capsuleShape, isDark, intensity = rimIntensity)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = innerInset, vertical = innerInset)
            ) {
                val count = items.size.coerceAtLeast(1)
                val slotWidth = maxWidth / count
                val clampedIndex = selectedIndex.coerceIn(0, count - 1)
                val indicatorOffset by animateDpAsState(
                    targetValue = slotWidth * clampedIndex,
                    animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.DpCapsule,
                    label = "tg_glass_pill_offset"
                )
                val animatedSlotIndex by animateFloatAsState(
                    targetValue = clampedIndex.toFloat(),
                    animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Capsule,
                    label = "tg_glass_pill_travel"
                )

                val itemHeight = barHeight - innerInset * 2

                // Liquid lens: tinted capsule that stretches while travelling between tabs.
                Box(
                    modifier = Modifier
                        .offset { IntOffset(indicatorOffset.roundToPx(), 0) }
                        .width(slotWidth)
                        .height(itemHeight)
                        .padding(horizontal = 1.dp)
                        .graphicsLayer {
                            if (!appearance.reduceMotion) {
                                val travel = abs(animatedSlotIndex - clampedIndex.toFloat()).coerceIn(0f, 1f)
                                scaleX = 1f + travel * 0.18f
                                scaleY = 1f - travel * 0.04f
                            }
                        }
                        .clip(pillShape)
                        .background(
                            when {
                                appearance.increaseContrast && isDark -> Color(0xFF2C2C2E)
                                appearance.increaseContrast -> Color.White
                                isDark -> Color.White.copy(alpha = 0.15f)
                                else -> Color.White.copy(alpha = 0.80f)
                            }
                        )
                        .background(primary.copy(alpha = if (isDark) 0.18f else 0.11f))
                        .drawWithCache {
                            val lensSheen = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (isDark) 0.22f else 0.62f),
                                    Color.Transparent
                                )
                            )
                            onDrawBehind {
                                if (!appearance.reduceMotion) {
                                    drawRect(brush = lensSheen)
                                }
                            }
                        }
                        .border(
                            width = if (appearance.increaseContrast) 1.dp else 0.7.dp,
                            color = when {
                                appearance.increaseContrast -> primary.copy(alpha = 0.65f)
                                isDark -> Color.White.copy(alpha = 0.22f)
                                else -> Color.White.copy(alpha = 0.94f)
                            },
                            shape = pillShape
                        )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { index, item ->
                        val selected = index == selectedIndex
                        val contentColor = when {
                            selected -> primary
                            appearance.increaseContrast -> MaterialTheme.colorScheme.onSurface
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        val iconScale by animateFloatAsState(
                            targetValue = if (selected && !appearance.reduceMotion) 1.08f else 1f,
                            animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Capsule,
                            label = "nav_icon_scale_$index"
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(itemHeight)
                                .clip(pillShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelect(index)
                                    }
                                )
                                .padding(horizontal = 2.dp, vertical = 4.dp)
                                .testTag(item.testTag),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = contentColor,
                                modifier = Modifier
                                    .size(21.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                            Spacer(modifier = Modifier.height(2.dp * (1f - minimizeFraction)))
                            Text(
                                text = item.label,
                                color = contentColor,
                                fontSize = 10.sp,
                                letterSpacing = (-0.2).sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.graphicsLayer { alpha = 1f - minimizeFraction }
                            )
                        }
                    }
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
        isForecast -> baseColor.copy(alpha = if (appearance.isDark) 0.16f else 0.10f)
        style == MarkStyle.GLASS_SQUIRCLE -> baseColor.copy(alpha = if (appearance.isDark) 0.22f else 0.14f)
        style == MarkStyle.VIVID_PILL -> baseColor
        style == MarkStyle.MINIMAL_RING -> MaterialTheme.colorScheme.surface
        else -> baseColor.copy(alpha = 0.92f)
    }

    val borderColor = when {
        isAddedHighlight -> MaterialTheme.colorScheme.primary
        isForecast -> Color.Transparent
        style == MarkStyle.GLASS_SQUIRCLE -> baseColor.copy(alpha = 0.55f)
        style == MarkStyle.MINIMAL_RING -> baseColor
        else -> Color.Transparent
    }

    val borderWidth = when {
        isAddedHighlight -> 2.dp
        isForecast -> 0.dp
        style == MarkStyle.MINIMAL_RING -> 1.75.dp
        style == MarkStyle.GLASS_SQUIRCLE -> 1.dp
        else -> 0.dp
    }

    val contentColor = when {
        isForecast -> baseColor
        style == MarkStyle.GLASS_SQUIRCLE || style == MarkStyle.MINIMAL_RING -> baseColor
        else -> Color.White
    }

    Box(
        modifier = modifier.alpha(if (isCrossedOut) 0.34f else 1f)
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
                                color = baseColor.copy(alpha = 0.85f),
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
        animationSpec = if (appearance.reduceMotion) tween(0) else tween(420),
        label = "animated_gpa_value"
    )
    Text(
        text = if (value > 0.0 && animated > 0.001f) String.format(Locale.US, "%.2f", animated.toDouble()) else "—",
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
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
                    val deltaColor = if (isUp) StatusPositive else MaterialTheme.colorScheme.error
                    val sign = if (isUp) "+" else ""
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(deltaColor.copy(alpha = if (appearance.isDark) 0.20f else 0.12f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "$sign${String.format(Locale.US, "%.2f", delta)}",
                            style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                            fontWeight = FontWeight.Bold,
                            color = deltaColor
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
                                String.format(Locale.US, "%.2f", activePoint.average),
                                activePoint.lastMark
                            ),
                            style = MaterialTheme.typography.labelSmall.withTabularNumerals(),
                            fontWeight = FontWeight.SemiBold,
                            color = primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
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

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (density.isCompact) 84.dp else compactHeight)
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
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = points.last().dateLabel,
                            fontSize = 10.sp,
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
