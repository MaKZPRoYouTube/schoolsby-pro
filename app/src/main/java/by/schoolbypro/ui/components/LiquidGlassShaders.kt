package by.schoolbypro.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * Apple-calibrated spring presets for crisp, zero-jank 120fps physics.
 */
object AppleSprings {
    val Capsule: SpringSpec<Float> = spring(
        dampingRatio = 0.76f,
        stiffness = 430f
    )
    val Press: SpringSpec<Float> = spring(
        dampingRatio = 0.70f,
        stiffness = 560f
    )
    val Transition: SpringSpec<Float> = spring(
        dampingRatio = 0.86f,
        stiffness = 380f
    )
    val DpCapsule: SpringSpec<Dp> = spring(
        dampingRatio = 0.76f,
        stiffness = 430f
    )
}

/**
 * Real-time GPU backdrop refraction & chromatic prism dispersion shader for API 33+.
 * Bends and subtly separates RGB wavelengths near rounded glass edges so scrolling cards
 * and text visibly refract like physical curved Apple Liquid Glass.
 */
internal const val LIQUID_GLASS_REFRACTION_AGSL = """
    uniform shader uContent;
    uniform float2 uSize;
    uniform float uRadius;
    uniform float uRefractionPx;
    uniform float uChromaticPx;

    float sdRoundedBox(float2 p, float2 b, float r) {
        float2 q = abs(p) - b + float2(r);
        return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
    }

    half4 main(float2 fragCoord) {
        float2 safeMax = max(uSize - float2(0.5), float2(1.0));
        float2 halfSize = max(uSize * 0.5, float2(1.0));
        float r = min(uRadius, min(halfSize.x, halfSize.y));
        float2 p = fragCoord - halfSize;

        float d = sdRoundedBox(p, halfSize, r);
        if (d > 0.5) {
            return uContent.eval(clamp(fragCoord, float2(0.5), safeMax));
        }

        float dx = sdRoundedBox(p + float2(1.0, 0.0), halfSize, r) - d;
        float dy = sdRoundedBox(p + float2(0.0, 1.0), halfSize, r) - d;
        float2 grad = normalize(float2(dx, dy) + float2(0.0001));

        // Curved bevel lensing band strongest along perimeter (-28px..0px)
        float rimBand = smoothstep(-28.0, -1.0, d);
        float2 centerPull = normalize(-p + float2(0.0001));

        float2 sampleBase = fragCoord
            - grad * (rimBand * uRefractionPx)
            + centerPull * (uRefractionPx * 0.16);

        float disp = rimBand * uChromaticPx;
        float2 posR = clamp(sampleBase + grad * disp, float2(0.5), safeMax);
        float2 posG = clamp(sampleBase, float2(0.5), safeMax);
        float2 posB = clamp(sampleBase - grad * disp, float2(0.5), safeMax);

        half4 colG = uContent.eval(posG);
        if (disp < 0.1) {
            return colG;
        }
        half rCh = uContent.eval(posR).r;
        half bCh = uContent.eval(posB).b;
        return half4(rCh, colG.g, bCh, colG.a);
    }
"""

/**
 * Optical Liquid Glass overlay shader designed to layer OVER real-time backdrop blur & refraction.
 * Renders sharp Fresnel edge bevels, chromatic inner refraction ring, zenith specular sheen,
 * and touch-reactive light caustics without obscuring the refracted backdrop center.
 */
internal const val LIQUID_GLASS_CAPSULE_AGSL = """
    uniform float2 uSize;
    uniform float uRadius;
    uniform float2 uLightOrigin;
    uniform float uPressProgress;
    uniform float uIsDark;
    uniform float uHasBackdropBlur;
    layout(color) uniform half4 uGlassFill;
    layout(color) uniform half4 uTintColor;

    float sdRoundedBox(float2 p, float2 b, float r) {
        float2 q = abs(p) - b + float2(r);
        return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
    }

    half4 main(float2 fragCoord) {
        float2 halfSize = max(uSize * 0.5, float2(1.0));
        float r = min(uRadius, min(halfSize.x, halfSize.y));
        float2 p = fragCoord - halfSize;

        float d = sdRoundedBox(p, halfSize, r);
        if (d > 0.5) {
            return half4(0.0);
        }

        // Edge normal approximation for physical Fresnel glass bevel
        float dx = sdRoundedBox(p + float2(1.0, 0.0), halfSize, r) - d;
        float dy = sdRoundedBox(p + float2(0.0, 1.0), halfSize, r) - d;
        float2 grad = normalize(float2(dx, dy) + float2(0.0001));

        float2 lightPos = uLightOrigin * uSize;
        float2 toLight = normalize(lightPos - fragCoord + float2(0.0001));
        float2 rimLightDir = normalize(float2(-0.55, -0.83));

        // Razor crisp outer specular edge & curved inner refraction ring
        float outerRim = exp(-abs(d) * 0.72);
        float crispSpecular = exp(-abs(d + 0.75) * 1.45);
        float innerRefractionBand = smoothstep(-26.0, -3.5, d) * (1.0 - smoothstep(-3.5, 0.0, d));

        float primaryCatch = pow(max(dot(grad, rimLightDir), 0.0001), 1.65);
        float counterCatch = pow(max(dot(grad, -rimLightDir), 0.0001), 2.2);
        float interactiveCatch = pow(max(dot(grad, toLight), 0.0001), 1.8) * (0.30 + 0.70 * uPressProgress);

        // Top curved zenith highlight wash
        float topWash = smoothstep(uSize.y * 0.48, 0.0, fragCoord.y);

        // Finger caustic bloom on press/drag
        float distToTouch = distance(fragCoord, lightPos);
        float touchRadius = max(uSize.y * 1.5, 84.0);
        float touchSheen = exp(-distToTouch / touchRadius) * (0.14 + 0.86 * uPressProgress);

        half fillA = clamp(uGlassFill.a, half(0.0), half(1.0));
        half3 fillRgb = (fillA > half(0.001)) ? (uGlassFill.rgb / fillA) : half3(0.0);
        half tintA = clamp(uTintColor.a, half(0.0), half(1.0));
        half3 tintRgb = (tintA > half(0.001)) ? (uTintColor.rgb / tintA) : half3(0.0);

        half3 prismShift = mix(half3(1.0), tintRgb, half(0.38));

        half centerFillAlpha = (uHasBackdropBlur > 0.5)
            ? half(0.0)
            : fillA;

        half zenithAlpha = (uIsDark > 0.5) ? half(0.09) : half(0.28);
        half rimAlpha = (uIsDark > 0.5)
            ? half(0.18 + 0.42 * primaryCatch + 0.18 * counterCatch + 0.24 * interactiveCatch)
            : half(0.38 + 0.54 * primaryCatch + 0.28 * counterCatch + 0.28 * interactiveCatch);

        // Subtle outer dark hairline in light mode so crystal glass never blends away on white paper
        half edgeContrastAlpha = (uIsDark > 0.5)
            ? half(0.0)
            : half(exp(-abs(d) * 1.9) * 0.13);

        half edgeAlpha = half(clamp(0.5 - d, 0.0, 1.0));

        half3 lightAdd = half3(1.0) * half(topWash) * zenithAlpha
            + half3(1.0) * half(outerRim) * rimAlpha
            + half3(1.0) * half(crispSpecular) * ((uIsDark > 0.5) ? half(0.24 * primaryCatch + 0.08) : half(0.45 * primaryCatch + 0.14))
            + prismShift * half(innerRefractionBand) * ((uIsDark > 0.5) ? half(0.16) : half(0.18))
            + mix(half3(1.0), tintRgb, half(0.42)) * half(touchSheen * 0.28);

        half opticalAlpha = clamp(
            centerFillAlpha
                + half(topWash) * zenithAlpha
                + half(outerRim) * rimAlpha
                + half(crispSpecular * 0.26)
                + half(innerRefractionBand * 0.14)
                + half(touchSheen * 0.22)
                + edgeContrastAlpha,
            half(0.0),
            half(1.0)
        ) * edgeAlpha;

        half3 baseLayer = fillRgb * centerFillAlpha * edgeAlpha;
        half3 finalPremul = clamp(baseLayer + lightAdd * edgeAlpha, half3(0.0), half3(opticalAlpha));
        return half4(finalPremul, opticalAlpha);
    }
"""

/**
 * Luminous multi-orb Pantone mesh backdrop giving crystal glass cards and floating capsules
 * rich atmospheric color, light gradients, and depth to blur and refract across the whole screen.
 */
internal const val AMBIENT_SILK_AGSL = """
    uniform float2 uSize;
    uniform float uIsDark;
    layout(color) uniform half4 uPrimaryColor;
    layout(color) uniform half4 uBgColor;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(uSize, float2(1.0));

        // 1. Upper-right vibrant Pantone solar bloom
        float2 topOrbCenter = float2(0.84, 0.10);
        float dTop = length((uv - topOrbCenter) * float2(1.0, 1.30));
        float topOrb = exp(-dTop * 2.15);

        // 2. Upper-left cool harmonic sky/cyan wash
        float2 leftOrbCenter = float2(0.10, 0.22);
        float dLeft = length((uv - leftOrbCenter) * float2(1.0, 1.35));
        float leftOrb = exp(-dLeft * 2.35) * 0.88;

        // 3. Mid-screen diagonal silk band so GlassCards visibly refract color behind them
        float diagDist = abs((uv.x * 0.72 + uv.y) - 0.96);
        float midSilk = exp(-diagDist * 3.1) * 0.70;

        // 4. Mid-left secondary prism bloom behind cards
        float2 midOrbCenter = float2(0.22, 0.62);
        float dMid = length((uv - midOrbCenter) * float2(1.1, 1.25));
        float midOrb = exp(-dMid * 2.55) * 0.76;

        // 5. Bottom floating bar refraction pool
        float2 bottomOrbCenter = float2(0.52, 0.93);
        float dBottom = length((uv - bottomOrbCenter) * float2(0.82, 1.65));
        float bottomOrb = exp(-dBottom * 2.25) * 0.96;

        float strength = clamp(topOrb + leftOrb + midSilk + midOrb + bottomOrb, 0.0, 1.25);

        half bgA = clamp(uBgColor.a, half(0.0), half(1.0));
        half3 bgRgb = (bgA > half(0.001)) ? (uBgColor.rgb / bgA) : half3(0.0);
        half primA = clamp(uPrimaryColor.a, half(0.0), half(1.0));
        half3 primRgb = (primA > half(0.001)) ? (uPrimaryColor.rgb / primA) : half3(0.0);

        half3 skyHarmonic = mix(primRgb, half3(0.32, 0.72, 0.98), half(0.46));
        half3 lavenderHarmonic = mix(primRgb, half3(0.62, 0.48, 0.96), half(0.40));

        half3 meshColor = primRgb;
        meshColor = mix(meshColor, skyHarmonic, half(clamp(leftOrb * 0.85 + bottomOrb * 0.45, 0.0, 1.0)));
        meshColor = mix(meshColor, lavenderHarmonic, half(clamp(midOrb * 0.80, 0.0, 1.0)));

        half maxBlend = (uIsDark > 0.5) ? half(0.40) : half(0.32);
        half3 rgb = mix(bgRgb, meshColor, half(clamp(strength * 0.82, 0.0, 1.0)) * maxBlend);
        return half4(clamp(rgb, half3(0.0), half3(1.0)), half(1.0));
    }
"""

/**
 * Opaque wrapper avoiding direct android.graphics.RuntimeShader references in API 26–32 verified bytecode.
 */
@Immutable
class GlassShaderHandle internal constructor(internal val shaderInstance: Any?)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object Api33ShaderSupport {
    fun compile(agsl: String): RuntimeShader? = runCatching { RuntimeShader(agsl) }.getOrNull()

    fun createBrush(shaderAny: Any): ShaderBrush {
        val shader = shaderAny as RuntimeShader
        return object : ShaderBrush() {
            override fun createShader(size: Size): Shader = shader
        }
    }

    fun createRefractionEffect(
        shaderAny: Any,
        widthPx: Float,
        heightPx: Float,
        radiusPx: Float,
        refractionPx: Float,
        chromaticPx: Float
    ): RenderEffect? {
        return runCatching {
            val shader = shaderAny as RuntimeShader
            shader.setFloatUniform("uSize", widthPx, heightPx)
            shader.setFloatUniform("uRadius", radiusPx)
            shader.setFloatUniform("uRefractionPx", refractionPx)
            shader.setFloatUniform("uChromaticPx", chromaticPx)
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "uContent").asComposeRenderEffect()
        }.getOrNull()
    }

    fun drawCapsuleShader(
        drawScope: DrawScope,
        shaderAny: Any,
        brush: ShaderBrush,
        size: Size,
        radiusPx: Float,
        origin: Offset,
        press: Float,
        isDark: Boolean,
        hasBackdropBlur: Boolean,
        glassFill: Color,
        tintColor: Color
    ): Boolean {
        return runCatching {
            val shader = shaderAny as RuntimeShader
            shader.setFloatUniform("uSize", size.width, size.height)
            shader.setFloatUniform("uRadius", radiusPx)
            shader.setFloatUniform("uLightOrigin", origin.x.coerceIn(0f, 1f), origin.y.coerceIn(0f, 1f))
            shader.setFloatUniform("uPressProgress", press.coerceIn(0f, 1f))
            shader.setFloatUniform("uIsDark", if (isDark) 1f else 0f)
            shader.setFloatUniform("uHasBackdropBlur", if (hasBackdropBlur) 1f else 0f)
            shader.setColorUniform("uGlassFill", glassFill.toArgb())
            shader.setColorUniform("uTintColor", tintColor.toArgb())
            drawScope.drawRect(brush = brush)
            true
        }.getOrDefault(false)
    }

    fun drawAmbientSilkShader(
        drawScope: DrawScope,
        shaderAny: Any,
        brush: ShaderBrush,
        size: Size,
        isDark: Boolean,
        primary: Color,
        bg: Color
    ): Boolean {
        return runCatching {
            val shader = shaderAny as RuntimeShader
            shader.setFloatUniform("uSize", size.width, size.height)
            shader.setFloatUniform("uIsDark", if (isDark) 1f else 0f)
            shader.setColorUniform("uPrimaryColor", primary.toArgb())
            shader.setColorUniform("uBgColor", bg.toArgb())
            drawScope.drawRect(brush = brush)
            true
        }.getOrDefault(false)
    }
}

@Composable
fun rememberLiquidGlassShader(): GlassShaderHandle? {
    return remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Api33ShaderSupport.compile(LIQUID_GLASS_CAPSULE_AGSL)?.let { GlassShaderHandle(it) }
        } else {
            null
        }
    }
}

@Composable
fun rememberAmbientSilkShader(): GlassShaderHandle? {
    return remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Api33ShaderSupport.compile(AMBIENT_SILK_AGSL)?.let { GlassShaderHandle(it) }
        } else {
            null
        }
    }
}

@Composable
fun rememberLiquidRefractionShader(): GlassShaderHandle? {
    return remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Api33ShaderSupport.compile(LIQUID_GLASS_REFRACTION_AGSL)?.let { GlassShaderHandle(it) }
        } else {
            null
        }
    }
}

internal fun createPlatformShaderBrush(handle: GlassShaderHandle?): ShaderBrush? {
    val shader = handle?.shaderInstance ?: return null
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Api33ShaderSupport.createBrush(shader)
    } else {
        null
    }
}

internal fun DrawScope.drawAmbientSilkHandle(
    handle: GlassShaderHandle,
    brush: ShaderBrush,
    isDark: Boolean,
    primary: Color,
    bg: Color
): Boolean {
    val shader = handle.shaderInstance ?: return false
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
    if (!drawContext.canvas.nativeCanvas.isHardwareAccelerated) return false
    return Api33ShaderSupport.drawAmbientSilkShader(
        drawScope = this,
        shaderAny = shader,
        brush = brush,
        size = size,
        isDark = isDark,
        primary = primary,
        bg = bg
    )
}

/**
 * Applies physical curved-edge lens refraction & subtle prismatic dispersion to a blurred backdrop layer
 * on Android 13+ (API 33+). Safe no-op below API 33, in software rendering, or in Power Saving mode.
 */
fun Modifier.liquidGlassRefraction(
    cornerRadius: Dp,
    enabled: Boolean = true,
    refractionStrength: Dp = 10.dp,
    chromaticSpread: Dp = 1.8.dp
): Modifier {
    if (!enabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    return composed {
        val shaderHandle = rememberLiquidRefractionShader() ?: return@composed this
        val density = LocalDensity.current
        var measuredSize by remember { mutableStateOf(IntSize.Zero) }

        val radiusPx = with(density) { cornerRadius.toPx().coerceAtLeast(0f) }
        val refractionPx = with(density) { refractionStrength.toPx().coerceAtLeast(0f) }
        val chromaticPx = with(density) { chromaticSpread.toPx().coerceAtLeast(0f) }

        val effect = remember(shaderHandle, measuredSize, radiusPx, refractionPx, chromaticPx) {
            val shaderAny = shaderHandle.shaderInstance
            if (shaderAny != null && measuredSize.width > 4 && measuredSize.height > 4) {
                Api33ShaderSupport.createRefractionEffect(
                    shaderAny = shaderAny,
                    widthPx = measuredSize.width.toFloat(),
                    heightPx = measuredSize.height.toFloat(),
                    radiusPx = radiusPx,
                    refractionPx = refractionPx,
                    chromaticPx = chromaticPx
                )
            } else {
                null
            }
        }

        this
            .onSizeChanged { newSize -> measuredSize = newSize }
            .graphicsLayer {
                if (effect != null) {
                    renderEffect = effect
                }
            }
    }
}

/**
 * Draws the Apple Liquid Glass optical finish (specular bevel catchlights, zenith wash,
 * inner lensing rim, and touch caustics). When [hasBackdropBlur] is true, leaves the
 * center clear so real-time Haze backdrop blur & refraction shine directly through the glass.
 */
fun Modifier.liquidGlassSurface(
    cornerRadius: Dp,
    glassFill: Color,
    tintColor: Color,
    isDark: Boolean,
    powerSavingMode: Boolean,
    shader: GlassShaderHandle?,
    hasBackdropBlur: Boolean = false,
    lightOriginProvider: () -> Offset = { Offset(0.24f, 0.08f) },
    pressProgressProvider: () -> Float = { 0f },
    outlineColor: Color = Color.Transparent
): Modifier = drawWithCache {
    val radiusPx = cornerRadius.toPx().coerceAtLeast(0f)
    val zenithGloss = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to Color.White.copy(alpha = if (isDark) 0.16f else 0.48f),
            0.38f to Color.White.copy(alpha = if (isDark) 0.03f else 0.12f),
            1.0f to Color.Transparent
        )
    )
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isDark) 0.44f else 0.98f),
            outlineColor.copy(alpha = if (isDark) 0.36f else 0.30f),
            Color.White.copy(alpha = if (isDark) 0.24f else 0.78f)
        )
    )
    val shaderBrush = createPlatformShaderBrush(shader)

    onDrawBehind {
        val shaderInstance = shader?.shaderInstance
        val canUseShader = !powerSavingMode &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            shaderInstance != null &&
            shaderBrush != null &&
            size.width > 1f &&
            size.height > 1f &&
            drawContext.canvas.nativeCanvas.isHardwareAccelerated

        val renderedWithShader = if (canUseShader) {
            Api33ShaderSupport.drawCapsuleShader(
                drawScope = this,
                shaderAny = shaderInstance!!,
                brush = shaderBrush!!,
                size = size,
                radiusPx = radiusPx,
                origin = lightOriginProvider(),
                press = pressProgressProvider(),
                isDark = isDark,
                hasBackdropBlur = hasBackdropBlur,
                glassFill = glassFill,
                tintColor = tintColor
            )
        } else {
            false
        }

        if (!renderedWithShader) {
            if (!hasBackdropBlur && glassFill.alpha > 0f) {
                drawRoundRect(
                    color = glassFill,
                    cornerRadius = CornerRadius(radiusPx, radiusPx)
                )
            }
            if (!powerSavingMode) {
                drawRoundRect(
                    brush = zenithGloss,
                    cornerRadius = CornerRadius(radiusPx, radiusPx)
                )
            }
            if (outlineColor.alpha > 0f || !powerSavingMode) {
                drawRoundRect(
                    brush = rimBrush,
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }
    }
}
