package by.schoolbypro.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import by.schoolbypro.ui.theme.LocalAppearance
import com.kyant.backdrop.Backdrop
import dev.chrisbanes.haze.HazeState

/**
 * Liquid Glass pull-to-refresh indicator.
 *
 * A translucent glass disc seated below the status-bar inset (iOS-style) whose
 * scale/alpha follow the pull distance, refracting content behind it via the
 * shared [liquidGlassBackdrop] pipeline.
 *
 * Must be passed as `PullToRefreshBox(indicator = { ... })` together with the same
 * `PullToRefreshState` that is given to the box itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoxScope.LiquidGlassPullIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    backdrop: Backdrop? = LocalGlassContentBackdrop.current ?: LocalAmbientBackdrop.current,
    hazeState: HazeState? = LocalGlassChromeHaze.current
) {
    val appearance = LocalAppearance.current
    val isDark = appearance.isDark
    val fraction = if (isRefreshing) 1f else state.distanceFraction.coerceIn(0f, 1f)
    if (fraction <= 0.001f && !isRefreshing) return

    val rimIntensity = resolveRimIntensity(
        increaseContrast = appearance.increaseContrast,
        reduceMotion = appearance.reduceMotion
    )

    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(top = 10.dp)
            .graphicsLayer {
                alpha = fraction
                val s = if (appearance.reduceMotion) 1f else 0.72f + 0.28f * fraction
                scaleX = s
                scaleY = s
            }
            .liquidGlassShadow(CircleShape, elevation = 10.dp, isDark = isDark)
            .size(46.dp)
            .liquidGlassBackdrop(
                shape = CircleShape,
                backdrop = backdrop,
                hazeState = hazeState,
                blurRadius = 4.dp,
                refractionHeight = 12.dp,
                refractionAmount = 24.dp,
                depthEffect = true,
                chromaticAberration = true
            )
            .liquidGlassRim(CircleShape, isDark = isDark, intensity = rimIntensity),
        contentAlignment = Alignment.Center
    ) {
        // Determinate arc follows the pull distance (iOS-style); the spinner takes over
        // only once the refresh actually starts.
        if (isRefreshing) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.primary
            )
        } else {
            CircularProgressIndicator(
                progress = { fraction },
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
            )
        }
    }
}
