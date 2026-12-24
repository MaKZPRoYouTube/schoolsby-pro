package by.schoolbypro.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import by.schoolbypro.R
import by.schoolbypro.ui.theme.LocalAppearance
import by.schoolbypro.ui.theme.LocalUiDensity
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** True during the winter holiday window (Dec 20 – Jan 10 inclusive). */
internal fun isNewYearSeason(today: LocalDate = LocalDate.now()): Boolean {
    return (today.monthValue == 12 && today.dayOfMonth >= 20) ||
        (today.monthValue == 1 && today.dayOfMonth <= 10)
}

/** True on January 1–10 when the greeting switches to "Happy New Year!". */
internal fun isNewYearArrived(today: LocalDate = LocalDate.now()): Boolean =
    today.monthValue == 1 && today.dayOfMonth <= 10

private data class SnowflakeParticle(
    val xSeed: Float,
    val yOffset: Float,
    val speed: Float,
    val radiusDp: Float,
    val driftAmp: Float,
    val driftPhase: Float,
    val alpha: Float
)

/**
 * Subtle, Apple-style drifting winter snowfall overlay.
 * Automatically active only during Dec 20 – Jan 10 and completely disabled
 * when Reduce Motion or Power Saving Mode is enabled.
 */
@Composable
fun SeasonalSnowOverlay(
    modifier: Modifier = Modifier,
    today: LocalDate = remember { LocalDate.now() }
) {
    val appearance = LocalAppearance.current
    if (!isNewYearSeason(today) || appearance.reduceMotion || appearance.powerSavingMode) {
        return
    }

    val particles = remember {
        val rng = Random(2027)
        List(28) {
            SnowflakeParticle(
                xSeed = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                speed = 0.55f + rng.nextFloat() * 0.75f,
                radiusDp = 1.4f + rng.nextFloat() * 2.2f,
                driftAmp = 0.012f + rng.nextFloat() * 0.022f,
                driftPhase = rng.nextFloat() * (2f * PI.toFloat()),
                alpha = 0.25f + rng.nextFloat() * 0.35f
            )
        }
    }

    val transition = rememberInfiniteTransition(label = "seasonal_snow")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snow_phase"
    )

    val snowColor = if (appearance.isDark) {
        Color.White
    } else {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height
        val angleBase = phase * 2f * PI.toFloat()

        particles.forEach { p ->
            val yNorm = (p.yOffset + phase * p.speed) % 1f
            val xNorm = (p.xSeed + sin(angleBase + p.driftPhase) * p.driftAmp).coerceIn(0f, 1f)
            val flakeAlpha = if (appearance.isDark) p.alpha * 0.58f else p.alpha * 0.52f
            drawCircle(
                color = snowColor.copy(alpha = flakeAlpha),
                radius = p.radiusDp.dp.toPx(),
                center = Offset(xNorm * width, yNorm * height)
            )
        }
    }
}

/** Minimal geometric snowflake icon drawn directly via Canvas for crisp scaling. */
@Composable
private fun CrispSnowflakeGlyph(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = size.minDimension * 0.42f
        val stroke = (size.minDimension * 0.085f).coerceAtLeast(1.4f)
        for (i in 0 until 6) {
            val a = (i * 60.0) * (PI / 180.0)
            val end = Offset(
                x = c.x + (cos(a) * r).toFloat(),
                y = c.y + (sin(a) * r).toFloat()
            )
            drawLine(
                color = tint,
                start = c,
                end = end,
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            val branchOrigin = Offset(
                x = c.x + (cos(a) * r * 0.62f).toFloat(),
                y = c.y + (sin(a) * r * 0.62f).toFloat()
            )
            val branchLen = r * 0.28f
            for (delta in listOf(-0.65, 0.65)) {
                val ba = a + delta
                drawLine(
                    color = tint,
                    start = branchOrigin,
                    end = Offset(
                        x = branchOrigin.x + (cos(ba) * branchLen).toFloat(),
                        y = branchOrigin.y + (sin(ba) * branchLen).toFloat()
                    ),
                    strokeWidth = stroke * 0.85f,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

/**
 * Refined, Apple-HIG-compliant New Year greeting card shown on Home
 * only during Dec 20 – Jan 10.
 */
@Composable
fun NewYearGreetingCard(
    modifier: Modifier = Modifier,
    today: LocalDate = remember { LocalDate.now() }
) {
    if (!isNewYearSeason(today)) return

    val density = LocalUiDensity.current
    val arrived = isNewYearArrived(today)

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = density.rowHorizontalPadding, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                CrispSnowflakeGlyph(
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(
                        if (arrived) R.string.new_year_title_arrived else R.string.new_year_title_upcoming
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = stringResource(R.string.new_year_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }
        }
    }
}
