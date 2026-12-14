package by.schoolbypro.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import by.schoolbypro.ui.theme.PlusJakartaFontFamily
import by.schoolbypro.ui.theme.StatusPositive
import by.schoolbypro.ui.theme.concentricRadius
import by.schoolbypro.ui.theme.getGradeColor
import by.schoolbypro.ui.theme.withTabularNumerals
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

val LocalRootHazeState = compositionLocalOf<HazeState?> { null }
val LocalScreenHazeState = compositionLocalOf<HazeState?> { null }
val LocalBackdropHazeState = compositionLocalOf<HazeState?> { null }
val LocalFloatingIconHazeState = compositionLocalOf<HazeState?> { null }

internal fun Modifier.appleBackdropBlur(
    hazeState: HazeState?,
    backgroundColor: Color,
    tintColor: Color,
    fallbackTintColor: Color,
    accentTintColor: Color = Color.Transparent,
    blurRadius: Dp = 22.dp,
    noiseFactor: Float = 0.045f,
    alpha: Float = 1f,
    blurEnabled: Boolean = true,
    progressive: HazeProgressive? = null
): Modifier {
    val clampedAlpha = alpha.coerceIn(0f, 1f)
    if (hazeState == null || clampedAlpha <= 0.01f) return this
    val safeBackgroundColor = backgroundColor.takeOrElse { Color.Black }
    val effectiveBlur = blurEnabled && HazeDefaults.blurEnabled()
    return this.hazeChild(state = hazeState) {
        this.backgroundColor = safeBackgroundColor
        this.blurEnabled = effectiveBlur
        this.blurRadius = blurRadius
        this.noiseFactor = noiseFactor
        this.alpha = clampedAlpha
        this.inputScale = HazeInputScale.Auto
        this.tints = buildList {
            add(HazeTint(tintColor))
            if (accentTintColor.alpha > 0f) {
                add(HazeTint(accentTintColor))
            }
        }
        this.fallbackTint = HazeTint(fallbackTintColor)
        this.progressive = progressive
    }
}

/**
 * Crystal-clear Apple iOS 27 Liquid Glass grouped content card:
 * - Translucent glass surface blurring the atmospheric Pantone backdrop underneath (via LocalBackdropHazeState)
 * - Crisp multi-angle Fresnel rim highlight + subtle outer contrast hairline so clear glass pops on light themes
 * - Top zenith specular wash for depth without sacrificing 120fps scrolling
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    shapeOverride: Shape? = null,
    containerColor: Color? = null,
    borderColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val appearance = LocalAppearance.current
    val backdropHaze = LocalBackdropHazeState.current
    val backgroundColor = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val shape = shapeOverride ?: remember(cornerRadius) { RoundedCornerShape(cornerRadius) }

    val hasRealBackdropBlur = backdropHaze != null && !appearance.powerSavingMode && HazeDefaults.blurEnabled()

    val resolvedGlassTint = if (appearance.powerSavingMode) {
        containerColor ?: MaterialTheme.colorScheme.surface
    } else if (containerColor != null) {
        containerColor.copy(alpha = (containerColor.alpha * if (hasRealBackdropBlur) 0.78f else 0.92f).coerceIn(0.28f, 0.88f))
    } else if (appearance.isDark) {
        Color(0xFF1A1B22).copy(alpha = if (hasRealBackdropBlur) 0.44f else 0.56f)
    } else {
        Color.White.copy(alpha = if (hasRealBackdropBlur) 0.42f else 0.56f)
    }

    val fallbackFill = if (appearance.powerSavingMode) {
        resolvedGlassTint
    } else if (containerColor != null) {
        containerColor
    } else if (appearance.isDark) {
        Color(0xFF1D1D24).copy(alpha = 0.72f)
    } else {
        Color.White.copy(alpha = 0.74f)
    }

    val outline = MaterialTheme.colorScheme.outlineVariant
    val borderStroke = remember(borderColor, outline, appearance.isDark, appearance.powerSavingMode) {
        if (borderColor != null) {
            BorderStroke(0.9.dp, borderColor)
        } else if (appearance.powerSavingMode) {
            BorderStroke(0.75.dp, outline.copy(alpha = 0.5f))
        } else {
            val specularBrush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (appearance.isDark) 0.34f else 0.98f),
                    outline.copy(alpha = if (appearance.isDark) 0.30f else 0.24f),
                    Color.White.copy(alpha = if (appearance.isDark) 0.18f else 0.80f)
                )
            )
            BorderStroke(1.dp, specularBrush)
        }
    }

    val elevatedModifier = if (!appearance.powerSavingMode) {
        modifier.shadow(
            elevation = if (appearance.isDark) 6.dp else 10.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = if (appearance.isDark) 0.28f else 0.10f),
            spotColor = Color.Black.copy(alpha = if (appearance.isDark) 0.24f else 0.08f)
        )
    } else {
        modifier
    }

    val interactiveModifier = if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val isPressed by interactionSource.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (isPressed && !appearance.powerSavingMode) 0.984f else 1f,
            animationSpec = if (appearance.powerSavingMode) tween(0) else AppleSprings.Press,
            label = "card_press_scale"
        )
        elevatedModifier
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
        elevatedModifier.clip(shape)
    }

    val glassModifier = if (hasRealBackdropBlur) {
        interactiveModifier.appleBackdropBlur(
            hazeState = backdropHaze,
            backgroundColor = backgroundColor,
            tintColor = resolvedGlassTint,
            fallbackTintColor = fallbackFill,
            accentTintColor = primary.copy(alpha = if (appearance.isDark) 0.05f else 0.03f),
            blurRadius = 18.dp,
            noiseFactor = 0.03f,
            blurEnabled = true
        )
    } else {
        interactiveModifier
    }

    Surface(
        modifier = glassModifier,
        shape = shape,
        color = if (hasRealBackdropBlur) Color.Transparent else resolvedGlassTint,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = borderStroke
    ) {
        Column(
            modifier = Modifier.drawWithCache {
                val topSheen = Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.White.copy(alpha = if (appearance.isDark) 0.11f else 0.44f),
                        0.26f to Color.White.copy(alpha = if (appearance.isDark) 0.02f else 0.12f),
                        1.0f to Color.Transparent
                    )
                )
                onDrawBehind {
                    if (!appearance.powerSavingMode) {
                        drawRect(brush = topSheen)
                    }
                }
            },
            content = content
        )
    }
}

/**
 * Full-bleed Apple-minimalist luminous Pantone mesh backdrop spanning edge-to-edge behind status bar and navigation bar.
 * Uses an AGSL 5-bloom silk mesh shader on Android 13+ and rich radial gradients below API 33,
 * giving translucent glass cards and floating Liquid Glass capsules real chromatic depth to refract.
 */
@Composable
fun AmbientBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val appearance = LocalAppearance.current
    val bg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val silkShader = rememberAmbientSilkShader()

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(bg)
                .drawWithCache {
                    val orbRadiusTop = size.maxDimension * 0.72f
                    val orbRadiusBottom = size.maxDimension * 0.66f
                    val topOrbBrush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = if (appearance.isDark) 0.38f else 0.28f),
                            primary.copy(alpha = if (appearance.isDark) 0.14f else 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.84f, size.height * 0.10f),
                        radius = orbRadiusTop.coerceAtLeast(1f)
                    )
                    val leftOrbBrush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF52B8FA).copy(alpha = if (appearance.isDark) 0.26f else 0.22f),
                            primary.copy(alpha = if (appearance.isDark) 0.10f else 0.06f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.10f, size.height * 0.24f),
                        radius = (size.maxDimension * 0.56f).coerceAtLeast(1f)
                    )
                    val midOrbBrush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF9F7AEA).copy(alpha = if (appearance.isDark) 0.22f else 0.16f),
                            primary.copy(alpha = if (appearance.isDark) 0.08f else 0.05f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.35f, size.height * 0.56f),
                        radius = (size.maxDimension * 0.58f).coerceAtLeast(1f)
                    )
                    val bottomOrbBrush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = if (appearance.isDark) 0.30f else 0.22f),
                            Color(0xFF60A5FA).copy(alpha = if (appearance.isDark) 0.14f else 0.12f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.52f, size.height * 0.93f),
                        radius = orbRadiusBottom.coerceAtLeast(1f)
                    )
                    val shaderBrush = createPlatformShaderBrush(silkShader)
                    onDrawBehind {
                        if (appearance.powerSavingMode) return@onDrawBehind
                        val drawn = if (silkShader != null && shaderBrush != null && size.width > 1f && size.height > 1f) {
                            drawAmbientSilkHandle(
                                handle = silkShader,
                                brush = shaderBrush,
                                isDark = appearance.isDark,
                                primary = primary,
                                bg = bg
                            )
                        } else {
                            false
                        }
                        if (!drawn) {
                            drawRect(brush = topOrbBrush)
                            drawRect(brush = leftOrbBrush)
                            drawRect(brush = midOrbBrush)
                            drawRect(brush = bottomOrbBrush)
                        }
                    }
                }
        ) {
            content()
        }
    }
}

/**
 * Floating iOS 27 Liquid Glass Pill container with real-time Haze backdrop blur,
 * GPU edge refraction/dispersion, and crisp specular Fresnel rim.
 */
@Composable
fun LiquidGlassFloatingPill(
    modifier: Modifier = Modifier,
    hazeState: HazeState? = LocalScreenHazeState.current,
    cornerRadius: Dp = 24.dp,
    refractionStrength: Dp = 8.dp,
    content: @Composable RowScope.() -> Unit
) {
    val appearance = LocalAppearance.current
    val backgroundColor = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val outline = MaterialTheme.colorScheme.outlineVariant
    val pillShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val glassShader = rememberLiquidGlassShader()

    val hasRealBlur = hazeState != null && !appearance.powerSavingMode && HazeDefaults.blurEnabled()
    val glassFill = if (appearance.powerSavingMode) {
        surface
    } else if (hasRealBlur) {
        if (appearance.isDark) Color(0xFF1A1B22).copy(alpha = 0.24f) else Color.White.copy(alpha = 0.18f)
    } else {
        surface.copy(alpha = if (appearance.isDark) 0.78f else 0.78f)
    }
    val fallbackTint = surface.copy(alpha = if (appearance.isDark) 0.88f else 0.88f)

    Box(
        modifier = modifier
            .then(
                if (!appearance.powerSavingMode) {
                    Modifier.shadow(
                        elevation = if (appearance.isDark) 14.dp else 12.dp,
                        shape = pillShape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = if (appearance.isDark) 0.42f else 0.14f),
                        spotColor = Color.Black.copy(alpha = if (appearance.isDark) 0.36f else 0.10f)
                    )
                } else Modifier
            )
            .clip(pillShape)
    ) {
        // Layer A: Real-time blurred & edge-refracted backdrop (leaves foreground text/icons razor sharp)
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(pillShape)
                .appleBackdropBlur(
                    hazeState = hazeState,
                    backgroundColor = backgroundColor,
                    tintColor = glassFill,
                    fallbackTintColor = fallbackTint,
                    accentTintColor = primary.copy(alpha = if (appearance.isDark) 0.06f else 0.03f),
                    blurRadius = 22.dp,
                    noiseFactor = 0.04f,
                    blurEnabled = !appearance.powerSavingMode
                )
                .liquidGlassRefraction(
                    cornerRadius = cornerRadius,
                    enabled = hasRealBlur && !appearance.powerSavingMode,
                    refractionStrength = refractionStrength,
                    chromaticSpread = 1.6.dp
                )
        )

        // Layer B: Optical Fresnel glass rim & zenith catchlight
        Box(
            modifier = Modifier
                .matchParentSize()
                .liquidGlassSurface(
                    cornerRadius = cornerRadius,
                    glassFill = glassFill,
                    tintColor = primary,
                    isDark = appearance.isDark,
                    powerSavingMode = appearance.powerSavingMode,
                    shader = glassShader,
                    hasBackdropBlur = hasRealBlur,
                    outlineColor = outline
                )
        )

        // Layer C: Crisp foreground actions / labels
        Row(
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

/**
 * True iOS 27 Floating Glass Top Toolbar — zero full-width bar strip, zero horizontal divider line.
 * Renders a soft edge-feather scrim behind the status bar plus separated floating Liquid Glass pills
 * (an inline title capsule that materializes on scroll, and floating action buttons/capsules on the right).
 */
@Composable
fun LiquidGlassFloatingTopBar(
    scrollProgress: Float = 0f,
    isLoading: Boolean = false,
    modifier: Modifier = Modifier,
    alwaysShowLeading: Boolean = false,
    onHeightMeasured: ((Dp) -> Unit)? = null,
    leadingContent: (@Composable RowScope.() -> Unit)? = null,
    trailingContent: (@Composable RowScope.() -> Unit)? = null
) {
    val appearance = LocalAppearance.current
    val screenHazeState = LocalScreenHazeState.current
    val backgroundColor = MaterialTheme.colorScheme.background
    val density = LocalDensity.current

    val clampedProgress = scrollProgress.coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clampedProgress,
        animationSpec = tween(if (appearance.powerSavingMode) 0 else 140),
        label = "floating_topbar_progress"
    )
    val leadingVisibility = if (alwaysShowLeading) 1f else ((animatedProgress - 0.12f) / 0.68f).coerceIn(0f, 1f)

    CompositionLocalProvider(LocalFloatingIconHazeState provides screenHazeState) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .drawWithCache {
                    val featherBrush = Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to backgroundColor.copy(alpha = 0.56f * animatedProgress),
                            0.65f to backgroundColor.copy(alpha = 0.24f * animatedProgress),
                            1.0f to Color.Transparent
                        )
                    )
                    onDrawBehind {
                        if (animatedProgress > 0.02f) {
                            drawRect(brush = featherBrush)
                        }
                    }
                }
                .onSizeChanged { size ->
                    if (onHeightMeasured != null) {
                        onHeightMeasured(with(density) { size.height.toDp() })
                    }
                }
                .statusBarsPadding()
                .padding(top = 6.dp, bottom = 6.dp)
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (leadingContent != null && leadingVisibility > 0.02f) {
                        Row(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .padding(end = 10.dp)
                                .graphicsLayer {
                                    alpha = leadingVisibility
                                    if (!appearance.powerSavingMode) {
                                        val s = 0.92f + (0.08f * leadingVisibility)
                                        scaleX = s
                                        scaleY = s
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            content = leadingContent
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    if (trailingContent != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            content = trailingContent
                        )
                    }
                }

                if (isLoading) {
                    Spacer(modifier = Modifier.height(6.dp))
                    AppleLinearLoadingBar(
                        visible = true,
                        modifier = Modifier.clip(RoundedCornerShape(50))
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
        targetValue = if (isPressed && !appearance.powerSavingMode) 0.95f else 1f,
        animationSpec = if (appearance.powerSavingMode) tween(0) else AppleSprings.Press,
        label = "chip_press_scale"
    )
    val bg by animateColorAsState(
        targetValue = if (selected) primary else surface.copy(alpha = if (appearance.isDark) 0.88f else 0.94f),
        animationSpec = tween(if (appearance.powerSavingMode) 0 else 140),
        label = "tg_chip_bg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(if (appearance.powerSavingMode) 0 else 140),
        label = "tg_chip_text"
    )

    Box(
        modifier = modifier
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
                    if (!appearance.powerSavingMode) {
                        drawRect(brush = rim)
                    }
                }
            }
            .then(
                if (!selected) {
                    Modifier.border(
                        0.75.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        RoundedCornerShape(50)
                    )
                } else Modifier
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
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

data class LiquidNavItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * Floating iOS 27 Liquid Glass bottom navigation capsule:
 * - Real-time Haze RenderEffect backdrop blur + GPU curved-edge optical refraction & chromatic dispersion
 * - AGSL SDF Fresnel rim, zenith catchlight, and interactive finger caustics (draw phase, 120fps)
 * - Live draggable Liquid Glass droplet lens that tracks finger scrubbing smoothly across tabs with elastic stretch
 */
@Composable
fun LiquidGlassBottomBar(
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
    val outline = MaterialTheme.colorScheme.outlineVariant
    val glassShader = rememberLiquidGlassShader()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    val outerRadius = 32.dp
    val innerInset = 4.dp
    val innerRadius = remember { concentricRadius(outerRadius, innerInset) }
    val barShape = remember { RoundedCornerShape(outerRadius) }
    val pillShape = remember { RoundedCornerShape(innerRadius) }

    val hasRealBlur = rootHazeState != null && !appearance.powerSavingMode && HazeDefaults.blurEnabled()
    val glassFill = if (appearance.powerSavingMode) {
        surface
    } else if (hasRealBlur) {
        if (appearance.isDark) Color(0xFF16171E).copy(alpha = 0.24f) else Color.White.copy(alpha = 0.16f)
    } else {
        surface.copy(alpha = if (appearance.isDark) 0.78f else 0.76f)
    }
    val fallbackTint = surface.copy(alpha = if (appearance.isDark) 0.88f else 0.88f)

    var isBarPressed by remember { mutableStateOf(false) }
    var lightOrigin by remember { mutableStateOf(Offset(0.24f, 0.10f)) }
    var dragSlotFloat by remember { mutableStateOf<Float?>(null) }
    var dragStretch by remember { mutableFloatStateOf(0f) }
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentOnSelect by rememberUpdatedState(onSelect)

    val pressProgress by animateFloatAsState(
        targetValue = if (isBarPressed && !appearance.powerSavingMode) 1f else 0f,
        animationSpec = if (appearance.powerSavingMode) tween(0) else AppleSprings.Press,
        label = "liquid_bar_press"
    )

    val count = items.size.coerceAtLeast(1)
    val clampedIndex = selectedIndex.coerceIn(0, count - 1)
    val targetSlot = dragSlotFloat ?: clampedIndex.toFloat()

    val animatedSlotIndex by animateFloatAsState(
        targetValue = targetSlot,
        animationSpec = when {
            appearance.powerSavingMode -> tween(0)
            dragSlotFloat != null -> snap()
            else -> AppleSprings.Capsule
        },
        label = "tg_glass_pill_travel"
    )
    val visualSelectedIndex = if (dragSlotFloat != null) {
        animatedSlotIndex.roundToInt().coerceIn(0, count - 1)
    } else {
        clampedIndex
    }

    // Keep outer wrapper transparent so scrolling cards pass directly underneath the floating glass capsule
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val s = 1f + (0.018f * pressProgress)
                    scaleX = s
                    scaleY = s
                }
                .then(
                    if (!appearance.powerSavingMode) {
                        Modifier.shadow(
                            elevation = if (appearance.isDark) 22.dp else 18.dp,
                            shape = barShape,
                            clip = false,
                            ambientColor = Color.Black.copy(alpha = if (appearance.isDark) 0.48f else 0.16f),
                            spotColor = Color.Black.copy(alpha = if (appearance.isDark) 0.42f else 0.12f)
                        )
                    } else Modifier
                )
                .pointerInput(appearance.powerSavingMode) {
                    if (appearance.powerSavingMode) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val active = event.changes.firstOrNull()
                            if (active != null && size.width > 0 && size.height > 0) {
                                val nx = (active.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                val ny = (active.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                                lightOrigin = Offset(nx, ny)
                            }
                            isBarPressed = event.changes.any { it.pressed }
                        }
                    }
                }
                .clip(barShape)
        ) {
            // Layer A: Real-time blurred & edge-refracted backdrop behind the glass capsule (foreground stays sharp!)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(barShape)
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
                        refractionStrength = 12.dp,
                        chromaticSpread = 2.1.dp
                    )
            )

            // Layer B: Optical Fresnel glass rim, chromatic bevel & touch caustics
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
                        lightOriginProvider = { lightOrigin },
                        pressProgressProvider = { pressProgress },
                        outlineColor = outline
                    )
            )

            // Layer C: Draggable droplet lens + foreground tab items
            val innerInsetPx = with(density) { innerInset.toPx() }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("liquid_glass_bottom_bar")
                    .pointerInput(count, innerInsetPx, appearance.powerSavingMode) {
                        if (count <= 1) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var lastHapticSlot = currentSelectedIndex
                            val horizontalDrag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                                change.consume()
                            }
                            if (horizontalDrag != null) {
                                val usableW = (size.width - innerInsetPx * 2f).coerceAtLeast(1f)
                                val slotW = usableW / count.toFloat()
                                fun posToSlot(x: Float): Float =
                                    (((x - innerInsetPx) / slotW) - 0.5f).coerceIn(0f, (count - 1).toFloat())

                                val startSlot = posToSlot(horizontalDrag.position.x)
                                dragSlotFloat = startSlot
                                isBarPressed = true
                                val startIdx = startSlot.roundToInt().coerceIn(0, count - 1)
                                if (startIdx != lastHapticSlot) {
                                    lastHapticSlot = startIdx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentOnSelect(startIdx)
                                }

                                drag(horizontalDrag.id) { change ->
                                    val deltaX = change.positionChange().x
                                    change.consume()
                                    val slot = posToSlot(change.position.x)
                                    dragSlotFloat = slot
                                    dragStretch = (abs(deltaX) / 28f).coerceIn(0f, 0.24f)
                                    if (size.width > 0 && size.height > 0) {
                                        lightOrigin = Offset(
                                            (change.position.x / size.width.toFloat()).coerceIn(0f, 1f),
                                            (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                                        )
                                    }
                                    val hoveredIdx = slot.roundToInt().coerceIn(0, count - 1)
                                    if (hoveredIdx != lastHapticSlot) {
                                        lastHapticSlot = hoveredIdx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        currentOnSelect(hoveredIdx)
                                    }
                                }

                                val finalIdx = (dragSlotFloat ?: lastHapticSlot.toFloat())
                                    .roundToInt()
                                    .coerceIn(0, count - 1)
                                if (finalIdx != currentSelectedIndex) {
                                    currentOnSelect(finalIdx)
                                }
                                dragSlotFloat = null
                                dragStretch = 0f
                                isBarPressed = false
                            }
                        }
                    }
                    .padding(horizontal = innerInset, vertical = innerInset)
            ) {
                val slotWidth = maxWidth / count
                val itemHeight = 54.dp

                // Sliding Apple iOS 27 Liquid Glass Lens Droplet Pill (follows finger 1:1 or springs on tap)
                Box(
                    modifier = Modifier
                        .offset {
                            val pxOffset = with(density) { (slotWidth * animatedSlotIndex).roundToPx() }
                            IntOffset(pxOffset, 0)
                        }
                        .width(slotWidth)
                        .height(itemHeight)
                        .padding(horizontal = 2.dp)
                        .graphicsLayer {
                            if (!appearance.powerSavingMode) {
                                val travel = if (dragSlotFloat != null) {
                                    dragStretch
                                } else {
                                    abs(animatedSlotIndex - clampedIndex.toFloat()).coerceIn(0f, 1f)
                                }
                                scaleX = 1f + travel * 0.18f + pressProgress * 0.04f
                                scaleY = 1f - travel * 0.05f + pressProgress * 0.025f
                            }
                        }
                        .then(
                            if (!appearance.powerSavingMode) {
                                Modifier.shadow(
                                    elevation = 5.dp,
                                    shape = pillShape,
                                    clip = false,
                                    ambientColor = Color.Black.copy(alpha = if (appearance.isDark) 0.34f else 0.12f),
                                    spotColor = Color.Black.copy(alpha = if (appearance.isDark) 0.28f else 0.08f)
                                )
                            } else Modifier
                        )
                        .clip(pillShape)
                        .background(
                            Brush.verticalGradient(
                                colors = if (appearance.isDark) {
                                    listOf(
                                        Color.White.copy(alpha = 0.28f),
                                        Color.White.copy(alpha = 0.11f),
                                        Color.White.copy(alpha = 0.16f)
                                    )
                                } else {
                                    listOf(
                                        Color.White.copy(alpha = 0.78f),
                                        Color.White.copy(alpha = 0.36f),
                                        Color.White.copy(alpha = 0.54f)
                                    )
                                }
                            )
                        )
                        .background(
                            primary.copy(alpha = if (appearance.isDark) 0.19f else 0.11f)
                        )
                        .border(
                            width = 0.95.dp,
                            brush = Brush.linearGradient(
                                colors = if (appearance.isDark) {
                                    listOf(
                                        Color.White.copy(alpha = 0.44f),
                                        Color.White.copy(alpha = 0.10f),
                                        Color.White.copy(alpha = 0.28f)
                                    )
                                } else {
                                    listOf(
                                        Color.White.copy(alpha = 1.0f),
                                        Color.White.copy(alpha = 0.40f),
                                        Color.White.copy(alpha = 0.90f)
                                    )
                                }
                            ),
                            shape = pillShape
                        )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { index, item ->
                        val selected = index == visualSelectedIndex
                        val contentColor = if (selected) {
                            primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }

                        val iconScale by animateFloatAsState(
                            targetValue = if (selected && !appearance.powerSavingMode) 1.09f else 1f,
                            animationSpec = if (appearance.powerSavingMode) tween(0) else AppleSprings.Capsule,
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
                                    onClick = { onSelect(index) }
                                )
                                .padding(horizontal = 2.dp, vertical = 5.dp)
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
                            Spacer(modifier = Modifier.height(2.dp))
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
                fontFamily = PlusJakartaFontFamily,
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
        animationSpec = if (appearance.powerSavingMode) tween(0) else tween(420),
        label = "animated_gpa_value"
    )
    Text(
        text = if (value > 0.0) String.format(Locale.US, "%.2f", animated.toDouble()) else "—",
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
        animationSpec = if (appearance.powerSavingMode) tween(0) else tween(520),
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
        androidx.compose.animation.core.MutableTransitionState(appearance.powerSavingMode).apply {
            targetState = true
        }
    }

    AnimatedVisibility(
        visibleState = visibleState,
        enter = if (appearance.powerSavingMode) {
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
                    fontFamily = PlusJakartaFontFamily,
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
