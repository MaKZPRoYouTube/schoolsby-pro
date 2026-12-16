package by.schoolbypro.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint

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
    if (reduceMotion) return surface
    return surface.copy(alpha = opacity ?: if (isDark) 0.52f else 0.62f)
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
 *  - a faint inner shade along the bottom edge for depth.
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
            0.00f to tint.copy(alpha = (if (isDark) 0.40f else 0.98f) * intensity),
            0.28f to tint.copy(alpha = (if (isDark) 0.12f else 0.32f) * intensity),
            0.55f to tint.copy(alpha = (if (isDark) 0.04f else 0.10f) * intensity),
            1.00f to tint.copy(alpha = (if (isDark) 0.28f else 0.62f) * intensity)
        ),
        start = Offset(0f, 0f),
        end = Offset(size.width, size.height)
    )
    val sheen = Brush.verticalGradient(
        colorStops = arrayOf(
            0.00f to Color.White.copy(alpha = (if (isDark) 0.10f else 0.26f) * intensity),
            0.18f to Color.White.copy(alpha = (if (isDark) 0.03f else 0.10f) * intensity),
            0.42f to Color.Transparent
        )
    )
    val innerShade = Brush.verticalGradient(
        colorStops = arrayOf(
            0.58f to Color.Transparent,
            1.00f to Color.Black.copy(alpha = (if (isDark) 0.20f else 0.05f) * intensity)
        )
    )
    // A hair of dark on the outer boundary gives the panel a physical edge even when the fill
    // and the rim highlight are both near-white.
    val edge = Color.Black.copy(alpha = (if (isDark) 0.28f else 0.07f) * intensity)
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
        var surfaceAlpha = (if (isDark) 0.30f else 0.36f) * (0.55f + clarity * 0.8f)
        if (reduceTransparency) surfaceAlpha *= 1.6f
        if (increaseContrast) surfaceAlpha = maxOf(surfaceAlpha, 0.78f)
        surfaceAlpha = surfaceAlpha.coerceIn(0f, 0.85f)
        var blurDp = (if (strong) 24f else 18f) * (0.7f + clarity * 0.55f)
        if (reduceTransparency) blurDp *= 1.4f
        HazeStyle(
            backgroundColor = surface,
            tints = listOf(
                HazeTint(surface.copy(alpha = surfaceAlpha)),
                HazeTint(tint.copy(alpha = if (isDark) 0.12f else 0.07f)),
                HazeTint(Color.White.copy(alpha = if (isDark) 0.04f else 0.10f))
            ),
            // Apple's regular glass is mostly lensing with light diffusion (kit frost ~6),
            // not heavy blur; 18dp keeps legibility over busy lists without the milky wash.
            blurRadius = blurDp.dp,
            noiseFactor = 0.03f
        )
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
