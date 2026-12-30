package by.schoolbypro.ui.components

import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Scholar motion: small elastic responses for controls; near-critical damping for content.
 */
object AppleSprings {
    val Number: SpringSpec<Float> = spring(dampingRatio = 1f, stiffness = 380f)
    val Capsule: SpringSpec<Float> = spring(
        dampingRatio = 0.84f,
        stiffness = 440f
    )
    val Press: SpringSpec<Float> = spring(
        dampingRatio = 0.82f,
        stiffness = 560f
    )
    val Transition: SpringSpec<Float> = spring(
        dampingRatio = 1f,
        stiffness = 380f
    )
    val DpCapsule: SpringSpec<Dp> = spring(
        dampingRatio = 0.84f,
        stiffness = 440f
    )
    /** IntOffset twin of [Transition] for slideIn/Out animations. */
    val OffsetTransition: SpringSpec<androidx.compose.ui.unit.IntOffset> = spring(
        dampingRatio = 1f,
        stiffness = 380f
    )
}

private const val LIQUID_GLASS_CAPSULE_AGSL = """
    uniform float2 uSize;
    uniform float uRadius;
    uniform float2 uLightOrigin;
    uniform float uPressProgress;
    uniform float uIsDark;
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

        // Smooth normal approximation for optical rim lensing
        float dx = sdRoundedBox(p + float2(1.0, 0.0), halfSize, r) - d;
        float dy = sdRoundedBox(p + float2(0.0, 1.0), halfSize, r) - d;
        float2 grad = normalize(float2(dx, dy) + float2(0.0001));

        float2 lightPos = uLightOrigin * uSize;
        float2 toLight = normalize(lightPos - fragCoord + float2(0.0001));

        // Concentric inner optical lensing gradient
        float rimBand = exp(-abs(d) * 0.42);
        float innerBevel = smoothstep(-min(r * 0.55, 22.0), 0.0, d);

        float specPrimary = pow(max(dot(grad, toLight), 0.0), 2.2);
        float specCounter = pow(max(dot(grad, -toLight), 0.0), 3.0);

        // Top zenith refraction wash
        float topWash = 1.0 - smoothstep(0.0, uSize.y * 0.65, fragCoord.y);

        // Touch-reactive specular sheen
        float distToTouch = distance(fragCoord, lightPos);
        float touchRadius = max(uSize.y * 1.6, 72.0);
        float touchSheen = exp(-distToTouch / touchRadius) * uPressProgress;

        half3 baseRgb = uGlassFill.rgb;
        half tintWeight = (uIsDark > 0.5) ? half(0.09) : half(0.055);
        half3 refractedTint = mix(baseRgb, uTintColor.rgb, innerBevel * tintWeight + touchSheen * half(0.10));

        half zenithIntensity = (uIsDark > 0.5) ? half(0.055) : half(0.18);
        half specIntensity = (uIsDark > 0.5)
            ? half(0.09 + 0.24 * specPrimary + 0.09 * specCounter)
            : half(0.24 + 0.56 * specPrimary + 0.16 * specCounter);

        half3 finalRgb = refractedTint
            + half3(1.0) * (topWash * zenithIntensity)
            + half3(1.0) * (rimBand * specIntensity)
            + mix(half3(1.0), uTintColor.rgb, half(0.35)) * half(touchSheen * 0.18);

        // Inside-edge antialiasing
        half edgeAlpha = half(clamp(0.5 - d, 0.0, 1.0));
        return half4(clamp(finalRgb, 0.0, 1.0), uGlassFill.a) * edgeAlpha;
    }
"""

private const val AMBIENT_SILK_AGSL = """
    uniform float2 uSize;
    uniform float uIsDark;
    layout(color) uniform half4 uPrimaryColor;
    layout(color) uniform half4 uBgColor;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / max(uSize, float2(1.0));
        // Subtle Apple-style top-down radial silk wash without visual clutter
        float2 center = float2(0.5, -0.05);
        float dist = length((uv - center) * float2(1.0, 1.45));
        float halo = exp(-dist * 3.1);
        float topBand = (1.0 - smoothstep(0.0, 0.45, uv.y)) * 0.45;
        float strength = clamp(halo + topBand, 0.0, 1.0);

        half maxBlend = (uIsDark > 0.5) ? half(0.13) : half(0.075);
        half3 rgb = mix(uBgColor.rgb, uPrimaryColor.rgb, half(strength) * maxBlend);
        return half4(rgb, 1.0);
    }
"""

@Composable
fun rememberLiquidGlassShader(): Shader? {
    return remember {
        // AGSL RuntimeShader needs API 33+; below that the surface falls back to a
        // flat fill with rim (see liquidGlassSurface). Never touch the class under 33.
        if (android.os.Build.VERSION.SDK_INT < 33) null
        else runCatching { RuntimeShader(LIQUID_GLASS_CAPSULE_AGSL) }.getOrNull()
    }
}

@Composable
fun rememberAmbientSilkShader(): Shader? {
    return remember {
        if (android.os.Build.VERSION.SDK_INT < 33) null
        else runCatching { RuntimeShader(AMBIENT_SILK_AGSL) }.getOrNull()
    }
}

/**
 * Draws an AGSL-accelerated Liquid Glass optical surface with specular rim & touch lensing
 * directly inside the Draw phase (zero recomposition/layout overhead, 120fps safe).
 */
fun Modifier.liquidGlassSurface(
    cornerRadius: Dp,
    glassFill: Color,
    tintColor: Color,
    isDark: Boolean,
    powerSavingMode: Boolean,
    shader: Shader?,
    lightOriginProvider: () -> Offset = { Offset(0.24f, 0.08f) },
    pressProgressProvider: () -> Float = { 0f },
    outlineColor: Color = Color.Transparent
): Modifier = drawWithCache {
    val radiusPx = cornerRadius.toPx().coerceAtLeast(0f)
    val fallbackBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isDark) 0.16f else 0.90f),
            outlineColor.copy(alpha = if (isDark) 0.50f else 0.65f)
        )
    )
    val shaderBrush = shader?.let { s ->
        object : ShaderBrush() {
            override fun createShader(size: Size): Shader = s
        }
    }

    onDrawBehind {
        if (!powerSavingMode &&
            android.os.Build.VERSION.SDK_INT >= 33 &&
            shader is RuntimeShader &&
            shaderBrush != null &&
            size.width > 1f &&
            size.height > 1f
        ) {
            val origin = lightOriginProvider()
            val press = pressProgressProvider().coerceIn(0f, 1f)
            shader.setFloatUniform("uSize", size.width, size.height)
            shader.setFloatUniform("uRadius", radiusPx)
            shader.setFloatUniform("uLightOrigin", origin.x.coerceIn(0f, 1f), origin.y.coerceIn(0f, 1f))
            shader.setFloatUniform("uPressProgress", press)
            shader.setFloatUniform("uIsDark", if (isDark) 1f else 0f)
            shader.setColorUniform("uGlassFill", glassFill.toArgb())
            shader.setColorUniform("uTintColor", tintColor.toArgb())
            drawRect(brush = shaderBrush)
        } else {
            drawRoundRect(
                color = glassFill,
                cornerRadius = CornerRadius(radiusPx, radiusPx)
            )
            if (outlineColor.alpha > 0f) {
                drawRoundRect(
                    brush = fallbackBrush,
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                    style = Stroke(width = 0.8.dp.toPx())
                )
            }
        }
    }
}
