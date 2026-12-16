package by.schoolbypro.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import by.schoolbypro.ui.theme.LocalAppearance

/**
 * Liquid Glass pull-to-refresh indicator.
 *
 * A translucent glass disc seated below the status-bar inset (iOS-style) whose
 * scale/alpha follow the pull distance, with a thin accent arc inside. Replaces
 * the stock Material disc, which looked like a stray semicircle under the header.
 *
 * Must be passed as `PullToRefreshBox(indicator = { ... })` together with the same
 * `PullToRefreshState` that is given to the box itself.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoxScope.LiquidGlassPullIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean
) {
    val appearance = LocalAppearance.current
    val isDark = appearance.isDark
    val fraction = if (isRefreshing) 1f else state.distanceFraction.coerceIn(0f, 1f)
    if (fraction <= 0.001f && !isRefreshing) return

    val fill = if (appearance.reduceMotion) {
        MaterialTheme.colorScheme.surface
    } else if (isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.White.copy(alpha = 0.72f)
    }

    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(top = 10.dp)
            .graphicsLayer {
                alpha = fraction
                val s = 0.72f + 0.28f * fraction
                scaleX = s
                scaleY = s
            }
            .shadow(8.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.22f), spotColor = Color.Black.copy(alpha = 0.30f))
            .size(46.dp)
            .clip(CircleShape)
            .background(fill)
            .border(
                BorderStroke(0.75.dp, Color.White.copy(alpha = if (isDark) 0.30f else 0.85f)),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(20.dp),
            strokeWidth = 2.5.dp,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
