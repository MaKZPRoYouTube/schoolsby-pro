package by.schoolbypro.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import by.schoolbypro.ui.theme.AppearanceConfig
import kotlin.math.abs
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

/**
 * Shared geometry and optics for the Liquid Glass language.
 *
 * The radii follow Apple's concentric-inset rule: a nested element's corner radius is
 * the parent radius minus the inset, so curves stay visually parallel.
 */
object LiquidGlass {
    val CardRadius: Dp = 28.dp
    val InsetRadius: Dp = 20.dp
    val CapsuleRadius: Dp = 34.dp
    val FloatingBarRadius: Dp = 34.dp

    /** Height of the floating tab capsule, excluding its outer margin. */
    val BarHeight: Dp = 64.dp
    val BarHorizontalMargin: Dp = 18.dp
    val BarBottomMargin: Dp = 10.dp

    /** Hairline used for specular edges. */
    val Hairline: Dp = 0.9.dp
}

// A thumb can only fade out if the backdrop can actually replace its opaque fill.
internal fun AppearanceConfig.allowsLens(sdk: Int = android.os.Build.VERSION.SDK_INT): Boolean =
    sdk >= 31 && !reduceTransparency && !reduceMotion && !powerSavingMode && !increaseContrast

/**
 * Pure iOS 27 Liquid Glass surface-alpha, blur, refraction, and rim resolvers calibrated to [AppearanceConfig].
 * Keeping these pure lets phone/tablet chrome, pull indicators, buttons, switches, and unit tests
 * share one continuous clarity + accessibility curve.
 */
internal fun resolveLensSurfaceAlpha(
    isDark: Boolean,
    glassClarity: Float,
    reduceTransparency: Boolean,
    increaseContrast: Boolean
): Float {
    val clarity = glassClarity.coerceIn(0f, 1f)
    if (increaseContrast) return if (isDark) 0.86f else 0.90f
    // Non-linear curve: clarity = 0 stays optically pure (near-zero milky veil),
    // while mid/high clarity smoothly builds frosted iOS tint.
    val tintCurve = clarity * (0.45f + 0.55f * clarity)
    var alpha = if (isDark) {
        0.025f + tintCurve * 0.39f
    } else {
        0.015f + tintCurve * 0.44f
    }
    if (reduceTransparency) alpha += 0.24f
    return alpha.coerceIn(0.01f, 0.78f)
}

internal fun resolveLensBlurRadius(
    baseBlur: Dp,
    glassClarity: Float,
    reduceTransparency: Boolean,
    increaseContrast: Boolean
): Dp {
    val clarity = glassClarity.coerceIn(0f, 1f)
    if (increaseContrast) return baseBlur
    // At clarity = 0 (ultra-clear), blur drops near zero so background details refract sharply
    // through a true optical lens; increasing clarity smoothly introduces frosted diffusion.
    val frostCurve = clarity * clarity
    var blurFactor = 0.04f + frostCurve * 1.36f
    if (reduceTransparency) blurFactor += 0.65f
    return (baseBlur.value * blurFactor).coerceAtLeast(0f).dp
}

internal fun resolveLensRefractionScale(
    glassClarity: Float,
    reduceTransparency: Boolean
): Float {
    val clarity = glassClarity.coerceIn(0f, 1f)
    val base = 1.24f - clarity * 0.34f
    return (if (reduceTransparency) base * 0.78f else base).coerceIn(0.65f, 1.35f)
}

internal fun resolveGlassChromeAlpha(
    isDark: Boolean,
    glassClarity: Float,
    reduceTransparency: Boolean,
    increaseContrast: Boolean,
    reduceMotion: Boolean
): Float {
    val clarity = glassClarity.coerceIn(0f, 1f)
    if (increaseContrast) return if (isDark) 0.88f else 0.94f
    if (reduceMotion) return if (isDark) 0.78f else 0.86f
    return if (isDark) {
        (0.06f + clarity * 0.28f + if (reduceTransparency) 0.28f else 0f).coerceIn(0.05f, 0.80f)
    } else {
        (0.28f + clarity * 0.48f + if (reduceTransparency) 0.18f else 0f).coerceIn(0.24f, 0.92f)
    }
}

internal fun resolveTopBarSurfaceAlpha(
    isDark: Boolean,
    scrollProgress: Float,
    blurActive: Boolean,
    glassClarity: Float,
    reduceTransparency: Boolean,
    increaseContrast: Boolean,
    reduceMotion: Boolean
): Float {
    val progress = scrollProgress.coerceIn(0f, 1f)
    if (progress <= 0.01f) return 0f
    if (reduceMotion) return if (progress > 0.05f) 1f else 0f
    if (increaseContrast) return (if (isDark) 0.90f else 0.94f) * progress
    val clarity = glassClarity.coerceIn(0f, 1f)
    val baseAlpha = if (blurActive) {
        ((if (isDark) 0.04f else 0.03f) + clarity * 0.26f + if (reduceTransparency) 0.28f else 0f)
            .coerceIn(0.02f, 0.78f)
    } else {
        ((if (isDark) 0.74f else 0.78f) + clarity * 0.16f + if (reduceTransparency) 0.10f else 0f)
            .coerceIn(0.70f, 0.96f)
    }
    return baseAlpha * progress
}

internal fun resolveDialogSurfaceAlpha(
    isDark: Boolean,
    reduceTransparency: Boolean,
    increaseContrast: Boolean
): Float = when {
    increaseContrast -> if (isDark) 0.97f else 0.99f
    reduceTransparency -> if (isDark) 0.94f else 0.97f
    else -> if (isDark) 0.88f else 0.94f
}

internal fun resolveRimIntensity(
    increaseContrast: Boolean,
    reduceMotion: Boolean
): Float = when {
    increaseContrast -> 1.25f
    reduceMotion -> 0.45f
    else -> 1f
}

/**
 * Translucent fill for glass surfaces.
 *
 * Cards are intentionally see-through: the colour behind them (the animated mesh backdrop or a
 * photograph-like content block) is what makes the material read as glass instead of flat grey.
 */
@Composable
fun glassSurfaceColor(
    isDark: Boolean,
    reduceMotion: Boolean,
    opacity: Float? = null
): Color {
    val surface = MaterialTheme.colorScheme.surface
    val appearance = by.schoolbypro.ui.theme.LocalAppearance.current
    if (reduceMotion) return surface
    val resolved = opacity ?: resolveGlassChromeAlpha(
        isDark = isDark,
        glassClarity = appearance.glassClarity,
        reduceTransparency = appearance.reduceTransparency,
        increaseContrast = appearance.increaseContrast,
        reduceMotion = false
    )
    return surface.copy(alpha = resolved)
}

/**
 * Soft ambient + key shadow used by floating glass. Dark mode relies on a black halo rather than
 * a light drop shadow, which would look like grime.
 */
fun Modifier.liquidGlassShadow(
    shape: Shape,
    elevation: Dp = 16.dp,
    isDark: Boolean = false,
    clip: Boolean = false
): Modifier = shadow(
    elevation = if (isDark) 10.dp else elevation,
    shape = shape,
    clip = clip,
    ambientColor = Color.Black.copy(alpha = if (isDark) 0.32f else 0.10f),
    spotColor = Color.Black.copy(alpha = if (isDark) 0.38f else 0.18f)
)

/**
 * Draws the optical skin of a glass panel on top of its content:
 *
 *  - a diagonal specular rim (bright top-left, faint middle, bright bottom-right),
 *  - a zenith sheen that fades out by the middle of the panel,
 *  - a faint inner shade along the bottom edge for depth,
 *  - an outer contrast hairline so edges remain crisp on bright or dark backgrounds (iOS 27).
 *
 * Everything is drawn in the draw phase, so there is no recomposition cost.
 */
fun Modifier.liquidGlassRim(
    shape: Shape,
    isDark: Boolean,
    intensity: Float = 1f,
    tint: Color = Color.White
): Modifier = drawWithCache {
    if (intensity <= 0.01f) {
        return@drawWithCache onDrawWithContent { drawContent() }
    }
    val outline = shape.createOutline(size, layoutDirection, this)
    val panelPath = outline.toPanelPath()
    val hairline = LiquidGlass.Hairline.toPx()

    val rim = Brush.linearGradient(
        colorStops = arrayOf(
            0.00f to tint.copy(alpha = ((if (isDark) 0.46f else 0.98f) * intensity).coerceIn(0f, 1f)),
            0.28f to tint.copy(alpha = ((if (isDark) 0.15f else 0.34f) * intensity).coerceIn(0f, 1f)),
            0.55f to tint.copy(alpha = ((if (isDark) 0.05f else 0.12f) * intensity).coerceIn(0f, 1f)),
            1.00f to tint.copy(alpha = ((if (isDark) 0.32f else 0.64f) * intensity).coerceIn(0f, 1f))
        ),
        start = Offset(0f, 0f),
        end = Offset(size.width, size.height)
    )
    val sheen = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to Color.White.copy(alpha = ((if (isDark) 0.08f else 0.16f) * intensity).coerceIn(0f, 1f)),
            0.08f to Color.White.copy(alpha = ((if (isDark) 0.02f else 0.05f) * intensity).coerceIn(0f, 1f)),
            0.18f to Color.Transparent
        )
    )
    val innerShade = Brush.verticalGradient(
        colorStops = arrayOf(
            0.78f to Color.Transparent,
            1.00f to Color.Black.copy(alpha = ((if (isDark) 0.14f else 0.03f) * intensity).coerceIn(0f, 1f))
        )
    )
    // A hair of dark on the outer boundary gives the panel a physical edge even when the fill
    // and the rim highlight are both near-white (iOS 27 contrast definition).
    val edge = Color.Black.copy(alpha = ((if (isDark) 0.34f else 0.09f) * intensity).coerceIn(0f, 1f))
    val edgeWidth = 1.6.dp.toPx()

    onDrawWithContent {
        drawContent()
        drawPath(panelPath, edge, style = Stroke(width = edgeWidth))
        drawPath(panelPath, sheen)
        drawPath(panelPath, innerShade)
        drawPath(
            path = panelPath,
            brush = rim,
            style = Stroke(width = hairline)
        )
    }
}

/**
 * Backdrop-blur preset for floating chrome (tab capsule, navigation bar, sheets).
 *
 * The tint list is applied by Haze inside its render-effect shader, so the blur stays a single
 * GPU pass: heavy blur, milky body, a whisper of the accent colour and a touch of grain.
 */
@Composable
fun rememberGlassHazeStyle(
    isDark: Boolean,
    tint: Color,
    strong: Boolean = false
): HazeStyle {
    val surface = MaterialTheme.colorScheme.surface
    val appearance = by.schoolbypro.ui.theme.LocalAppearance.current
    val clarity = appearance.glassClarity.coerceIn(0f, 1f)
    val reduceTransparency = appearance.reduceTransparency
    val increaseContrast = appearance.increaseContrast
    return remember(isDark, tint, surface, strong, clarity, reduceTransparency, increaseContrast) {
        var surfaceAlpha = (if (isDark) 0.32f else 0.38f) * (0.14f + clarity * 1.15f)
        if (reduceTransparency) surfaceAlpha = (surfaceAlpha + 0.24f) * 1.35f
        if (increaseContrast) surfaceAlpha = maxOf(surfaceAlpha, 0.78f)
        surfaceAlpha = surfaceAlpha.coerceIn(0.02f, 0.85f)
        var blurDp = (if (strong) 24f else 18f) * (0.20f + clarity * 1.05f)
        if (reduceTransparency) blurDp *= 1.4f
        HazeStyle(
            backgroundColor = surface,
            tints = listOf(
                HazeTint(surface.copy(alpha = surfaceAlpha)),
                HazeTint(tint.copy(alpha = (if (isDark) 0.13f else 0.08f) * (0.3f + clarity * 0.7f))),
                HazeTint(Color.White.copy(alpha = (if (isDark) 0.06f else 0.11f) * (0.2f + clarity * 0.8f)))
            ),
            blurRadius = blurDp.dp,
            noiseFactor = if (clarity > 0.25f) 0.025f else 0.008f
        )
    }
}

/**
 * Shared Liquid Glass surface modifier using the same 3-tier optical pipeline as [LiquidGlassBottomBar]:
 *
 * 1. API 31+ (`io.github.kyant0:backdrop`): live `drawBackdrop` with `vibrancy()`, clarity-calibrated
 *    `blur()`, and `lens()` refraction (AGSL shader on API 33+, RenderEffect blur/vibrancy on API 31–32).
 * 2. Fallback (`dev.chrisbanes.haze`): live `hazeEffect` blur when [hazeState] is provided.
 * 3. Reduced motion / contrast / legacy fallback: calibrated translucent or solid surface fill.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun Modifier.liquidGlassBackdrop(
    shape: Shape,
    backdrop: Backdrop? = LocalGlassContentBackdrop.current ?: LocalAmbientBackdrop.current,
    hazeState: HazeState? = LocalGlassChromeHaze.current,
    blurRadius: Dp = 6.dp,
    refractionHeight: Dp = 14.dp,
    refractionAmount: Dp = 28.dp,
    depthEffect: Boolean = true,
    chromaticAberration: Boolean = true,
    hazeStrong: Boolean = false,
    surfaceAlphaOverride: Float? = null,
    blurOverride: Dp? = null,
    luminosityLift: Boolean = true
): Modifier {
    val appearance = by.schoolbypro.ui.theme.LocalAppearance.current
    val isDark = appearance.isDark
    val clarity = appearance.glassClarity.coerceIn(0f, 1f)
    val surface = MaterialTheme.colorScheme.surface
    val primary = MaterialTheme.colorScheme.primary
    val hazeStyle = rememberGlassHazeStyle(isDark = isDark, tint = primary, strong = hazeStrong)

    val lensActive = backdrop != null && appearance.allowsLens()
    val blurActive = !lensActive &&
        hazeState != null &&
        !appearance.reduceTransparency &&
        !appearance.reduceMotion &&
        !appearance.increaseContrast

    val lensSurfaceAlpha = surfaceAlphaOverride ?: resolveLensSurfaceAlpha(
        isDark = isDark,
        glassClarity = clarity,
        reduceTransparency = appearance.reduceTransparency,
        increaseContrast = appearance.increaseContrast
    )
    val resolvedBlurRadius = blurOverride ?: resolveLensBlurRadius(
        baseBlur = blurRadius,
        glassClarity = clarity,
        reduceTransparency = appearance.reduceTransparency,
        increaseContrast = appearance.increaseContrast
    )
    val refractionScale = resolveLensRefractionScale(
        glassClarity = clarity,
        reduceTransparency = appearance.reduceTransparency
    )
    val liftAlpha = if (isDark) 0.015f + clarity * 0.105f else 0.005f + clarity * 0.055f

    val fallbackFill = when {
        lensActive -> Color.Transparent
        appearance.reduceMotion || appearance.reduceTransparency || appearance.increaseContrast -> surface
        blurActive -> surface.copy(alpha = 0.02f)
        else -> surface.copy(
            alpha = surfaceAlphaOverride ?: resolveGlassChromeAlpha(
                isDark = isDark,
                glassClarity = clarity,
                reduceTransparency = appearance.reduceTransparency,
                increaseContrast = appearance.increaseContrast,
                reduceMotion = false
            )
        )
    }

    // lensActive/blurActive imply non-null sources, but smart-cast cannot prove it
    // through the `when` below — capture null-checked locals instead of asserting (!!).
    val lensBackdrop = if (lensActive) backdrop else null
    val blurHazeState = if (blurActive) hazeState else null

    return this
        .clip(shape)
        .then(
            when {
                lensBackdrop != null -> Modifier.drawBackdrop(
                    backdrop = lensBackdrop,
                    shape = { shape },
                    effects = {
                        vibrancy()
                        if (resolvedBlurRadius >= 0.45.dp) {
                            blur(resolvedBlurRadius.toPx())
                        }
                        if (shape is CornerBasedShape &&
                            refractionHeight > 0.dp &&
                            refractionAmount > 0.dp
                        ) {
                            lens(
                                refractionHeight = (refractionHeight * refractionScale).toPx(),
                                refractionAmount = (refractionAmount * refractionScale).toPx(),
                                depthEffect = depthEffect,
                                chromaticAberration = chromaticAberration
                            )
                        }
                    },
                    highlight = { null },
                    shadow = { null },
                    onDrawSurface = {
                        if (lensSurfaceAlpha > 0.002f) {
                            drawRect(surface.copy(alpha = lensSurfaceAlpha))
                        }
                        if (luminosityLift && liftAlpha > 0.002f) {
                            drawRect(Color.White.copy(alpha = liftAlpha))
                        }
                    }
                )
                blurHazeState != null -> Modifier.hazeEffect(blurHazeState, hazeStyle) {
                    inputScale = HazeInputScale.Fixed(0.5f)
                }
                else -> Modifier
            }
        )
        .background(fallbackFill)
}

/**
 * Combines the ambient mesh-orb backdrop with a screen's scrolling list backdrop so floating
 * top bars, action buttons, and pull indicators refract both colour orbs and list cards.
 */
@Composable
fun rememberCombinedScreenBackdrop(listBackdrop: LayerBackdrop): Backdrop {
    val ambient = LocalAmbientBackdrop.current
    return if (ambient != null) {
        rememberCombinedBackdrop(ambient, listBackdrop)
    } else {
        listBackdrop
    }
}

/**
 * Layer backdrop pre-filled with a theme-driven base color: an opaque body under the
 * recorded content, so glass sampling this backdrop never refracts a transparent hole.
 *
 * The fill must NOT be captured by the `onDraw` lambda directly. `rememberLayerBackdrop`
 * uses that lambda as a `remember` key, so a capture would recreate the wrapper — dropping
 * the recorded layer coordinates — on every theme/accent change; global-position callbacks
 * do not refire without layout movement, so `drawBackdrop` would then silently stop
 * sampling this backdrop until the next scroll. Routing the color through
 * `rememberUpdatedState` keeps the memoized lambda (and the wrapper) stable forever while
 * the draw phase always reads the current color — and state reads in draw scope
 * invalidate the recording when the theme changes.
 */
@Composable
fun rememberFilledLayerBackdrop(fillColor: Color): LayerBackdrop {
    val currentFillColor by rememberUpdatedState(fillColor)
    return rememberLayerBackdrop {
        drawRect(currentFillColor)
        drawContent()
    }
}

private fun Outline.toPanelPath(): Path = when (this) {
    is Outline.Rectangle -> Path().apply { addRect(rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(roundRect) }
    is Outline.Generic -> Path().apply { addPath(path) }
}

/**
 * Shared tab-bar minimize state (Apple's `tabBarMinimizeBehavior(.onScrollDown)`):
 * screens report scroll deltas through [connection]; the bottom bar morphs from the
 * full capsule (labels visible) to a compact icon-only pill while scrolling down
 * through content, and expands again when scrolling back up.
 */
class TabBarMinimizeState {
    var fraction: Float by mutableFloatStateOf(0f)
        private set

    private fun addScrollDelta(dyPx: Float) {
        // dy < 0: content scrolling up (reading further) -> minimize.
        // dy > 0: pulling back toward the top -> expand.
        fraction = (fraction - dyPx / COLLAPSE_DISTANCE_PX).coerceIn(0f, 1f)
    }

    val connection = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            addScrollDelta(consumed.y + available.y)
            return Offset.Zero
        }
    }

    fun reset() {
        fraction = 0f
    }

    private companion object {
        const val COLLAPSE_DISTANCE_PX = 180f
    }
}

val LocalTabBarMinimizeState = staticCompositionLocalOf<TabBarMinimizeState?> { null }

/**
 * Single blur source shared by every piece of floating chrome.
 *
 * The selected screen's scrollable list is recorded once; the top bar and the tab capsule both
 * sample that one layer. Using one state (instead of one per screen) avoids nested graphics
 * layers, which roughly halves the GPU cost of the blur and keeps low-end devices smooth.
 */
val LocalGlassChromeHaze = staticCompositionLocalOf<HazeState?> { null }

/**
 * Lowest-layer backdrop recording the drifting [AmbientBackdrop] mesh orbs.
 * Safe for any nested component (including items inside a LazyColumn) to sample via [drawBackdrop].
 */
val LocalAmbientBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Screen-level scrollable content backdrop (ambient orbs + scrolling LazyColumn) sampled by
 * floating chrome above the list ([LiquidGlassTopBar], [LiquidGlassPullIndicator], top buttons).
 */
val LocalGlassContentBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Instantaneous iOS 27 press-and-hold visual state.
 *
 * Unlike `MutableInteractionSource.collectIsPressedAsState()` (which waits 100ms inside
 * scrollables before emitting press), [trackLiquidPress] engages at 0ms on finger-down,
 * tracks fingertip coordinates for specular illumination, yields immediately to vertical
 * list scrolls, and gives quick taps a brief pulse floor so every touch feels cushioned.
 */
@Stable
class LiquidPressState {
    var isPressed: Boolean by mutableStateOf(false)
        internal set
    var touchNorm: Offset by mutableStateOf(Offset(0.5f, 0.35f))
        internal set
}

@Composable
fun rememberLiquidPressState(): LiquidPressState = remember { LiquidPressState() }

@Composable
fun rememberLiquidPressProgress(
    pressState: LiquidPressState,
    enabled: Boolean = true,
    label: String = "liquid_press"
): Float {
    val appearance = by.schoolbypro.ui.theme.LocalAppearance.current
    val progress by animateFloatAsState(
        targetValue = if (pressState.isPressed && enabled && !appearance.reduceMotion) 1f else 0f,
        animationSpec = if (appearance.reduceMotion) tween(0) else AppleSprings.Press,
        label = label
    )
    return progress
}

fun Modifier.trackLiquidPress(
    state: LiquidPressState,
    enabled: Boolean = true,
    insideScrollable: Boolean = true,
    minPulseMs: Long = 75L
): Modifier {
    if (!enabled) {
        state.isPressed = false
        return this
    }
    return pointerInput(state, enabled, insideScrollable) {
        val touchSlop = viewConfiguration.touchSlop
        val outsideMarginPx = 22.dp.toPx()
        while (currentCoroutineContext().isActive) {
            var downUptime = 0L
            var cancelledByScrollOrExit = false
            awaitPointerEventScope {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val downPos = down.position
                downUptime = down.uptimeMillis
                if (size.width > 0 && size.height > 0) {
                    state.touchNorm = Offset(
                        x = (downPos.x / size.width).coerceIn(0f, 1f),
                        y = (downPos.y / size.height).coerceIn(0f, 1f)
                    )
                }
                state.isPressed = true

                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val active = event.changes.firstOrNull { it.id == down.id }
                        ?: event.changes.firstOrNull()
                    if (active == null || !active.pressed) break

                    val pos = active.position
                    val dx = abs(pos.x - downPos.x)
                    val dy = abs(pos.y - downPos.y)
                    if (insideScrollable && dy > touchSlop && dy > dx * 1.15f) {
                        cancelledByScrollOrExit = true
                        state.isPressed = false
                        break
                    }
                    val outside = pos.x < -outsideMarginPx ||
                        pos.x > size.width + outsideMarginPx ||
                        pos.y < -outsideMarginPx ||
                        pos.y > size.height + outsideMarginPx
                    if (outside) {
                        cancelledByScrollOrExit = true
                        state.isPressed = false
                        break
                    }
                    if (size.width > 0 && size.height > 0) {
                        state.touchNorm = Offset(
                            x = (pos.x / size.width).coerceIn(0f, 1f),
                            y = (pos.y / size.height).coerceIn(0f, 1f)
                        )
                    }
                }
            }

            if (!cancelledByScrollOrExit && minPulseMs > 0L) {
                val elapsed = (android.os.SystemClock.uptimeMillis() - downUptime).coerceAtLeast(0L)
                val remaining = minPulseMs - elapsed
                if (remaining > 0L) {
                    delay(remaining)
                }
            }
            state.isPressed = false
        }
    }
}
