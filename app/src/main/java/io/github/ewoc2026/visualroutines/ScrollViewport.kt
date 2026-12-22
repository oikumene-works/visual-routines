package io.github.ewoc2026.visualroutines

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.unit.DpSize

/**
 * Clip accessibility hit areas at the same edge as the scrolling content.
 * Compose otherwise allows a partly visible child's minimum touch area to
 * extend past the clip and take space from controls outside the viewport.
 * Only the non-interactive clip uses zero expansion. All actual controls
 * keep the platform configuration, including their minimum touch size.
 */
@Composable
internal fun ScrollViewport(modifier: Modifier, content: @Composable BoxWithConstraintsScope.() -> Unit) {
    val platform = LocalViewConfiguration.current
    val viewport = remember(platform) {
        object : ViewConfiguration by platform {
            override val minimumTouchTargetSize = DpSize.Zero
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides viewport) {
        BoxWithConstraints(modifier.clipToBounds()) {
            CompositionLocalProvider(LocalViewConfiguration provides platform) { content() }
        }
    }
}
