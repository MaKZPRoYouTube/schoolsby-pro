package by.schoolbypro.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import by.schoolbypro.ui.theme.LocalAppearance

/**
 * Liquid Glass spinner slot for PullToRefreshBox.
 *
 * The stock Material3 indicator renders at the absolute top of the window and collides with
 * edge-to-edge status bar content. This replacement keeps the platform pull physics and the
 * arrow arc, but:
 *  - seats the disc below the status bar inset, the way iOS does,
 *  - swaps the flat container for a translucent glass body with the accent arc on top.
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

    PullToRefreshDefaults.Indicator(
        state = state,
        isRefreshing = isRefreshing,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding(),
        containerColor = if (appearance.reduceMotion) {
            MaterialTheme.colorScheme.surface
        } else if (isDark) {
            Color.White.copy(alpha = 0.12f)
        } else {
            Color.White.copy(alpha = 0.78f)
        },
        color = MaterialTheme.colorScheme.primary
    )
}
