package io.github.ewoc2026.visualroutines

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RunnerLayoutPolicyTest {
    @Test
    fun tallerWindowsKeepTheUsualSplitWidth() {
        assertEquals(
            RunnerLayoutMode.STACKED,
            runnerLayoutPolicy(DpSize(719.9.dp, 500.dp)).mode,
        )
        assertEquals(
            RunnerLayoutMode.SIDE_BY_SIDE,
            runnerLayoutPolicy(DpSize(720.dp, 500.dp)).mode,
        )
        assertEquals(
            RunnerLayoutMode.SIDE_BY_SIDE,
            runnerLayoutPolicy(DpSize(720.1.dp, 500.dp)).mode,
        )
    }

    @Test
    fun aFittedPictureIsLimitedToShortWindowsJustBelowTheUsualSplitWidth() {
        fun layout(width: Float, height: Float) = runnerLayoutPolicy(DpSize(width.dp, height.dp))
        assertEquals(RunnerLayoutMode.STACKED, layout(699.9f, 123f).mode)
        assertEquals(RunnerLayoutMode.STACKED, layout(713f, 95.9f).mode)
        assertTrue(layout(700f, 96f).fitImageToHeight)
        assertTrue(layout(719.9f, 359.9f).fitImageToHeight)
        assertEquals(RunnerLayoutMode.STACKED, layout(713f, 360f).mode)
        val wide = layout(720f, 123f)
        assertEquals(RunnerLayoutMode.SIDE_BY_SIDE, wide.mode)
        assertFalse(wide.fitImageToHeight)
        assertEquals(12.dp, wide.contentVerticalPadding)
    }

    @Test
    fun thePictureFitsBetweenTheInsetsAndKeepsTheCompactHeightLimit() {
        val size = DpSize(713.dp, 123.dp)
        val pair = runnerLayoutPolicy(size)
        assertEquals(RunnerLayoutMode.SIDE_BY_SIDE, pair.mode)
        assertEquals(115.dp, pair.maximumImageHeight)
        assertEquals(172.5.dp, pair.maximumImageWidth)
        assertEquals(size.height, pair.maximumImageHeight + pair.contentVerticalPadding * 2)
        assertEquals(180.dp, runnerLayoutPolicy(DpSize(713.dp, 300.dp)).maximumImageHeight)
        val textOnly = runnerLayoutPolicy(size, hasImage = false)
        assertEquals(RunnerLayoutMode.STACKED, textOnly.mode)
        assertFalse(textOnly.fitImageToHeight)
        assertEquals(12.dp, textOnly.contentVerticalPadding)
    }

    @Test
    fun fittedImageAndRoundedInsetsStayWithinTheViewport() {
        for (dpi in listOf(160, 320, 420, 425, 429, 430, 431, 432, 475, 560)) {
            val density = Density(dpi / 160f)
            with(density) {
                for (pixels in 96.dp.roundToPx() + 1..200.dp.roundToPx()) {
                    val pair = runnerLayoutPolicy(DpSize(713.dp, pixels.toDp()), density = density)
                    val insets = 2 * pair.contentVerticalPadding.roundToPx()
                    assertEquals(minOf(180.dp.roundToPx(), pixels - insets), pair.maximumImageHeight.roundToPx())
                }
            }
        }
    }

    @Test
    fun heightBoundaryKeepsSideBySideAtTheAcceptedMaximum() {
        assertEquals(
            RunnerLayoutMode.SIDE_BY_SIDE,
            runnerLayoutPolicy(DpSize(900.dp, 599.9.dp)).mode,
        )
        assertEquals(
            RunnerLayoutMode.SIDE_BY_SIDE,
            runnerLayoutPolicy(DpSize(900.dp, 600.dp)).mode,
        )
        assertEquals(
            RunnerLayoutMode.STACKED,
            runnerLayoutPolicy(DpSize(900.dp, 600.1.dp)).mode,
        )
    }

    @Test
    fun sideBySideRequiresBothWidthAndHeightConditions() {
        assertEquals(
            RunnerLayoutMode.STACKED,
            runnerLayoutPolicy(DpSize(719.dp, 601.dp)).mode,
        )
        assertEquals(
            RunnerLayoutMode.STACKED,
            runnerLayoutPolicy(DpSize(900.dp, 601.dp)).mode,
        )
        assertEquals(
            RunnerLayoutMode.STACKED,
            runnerLayoutPolicy(DpSize(719.dp, 500.dp)).mode,
        )
    }

    @Test
    fun compactHeightBoundaryChangesSpacingAndImageBoundWithoutChangingContent() {
        val immediatelyBelow = runnerLayoutPolicy(DpSize(600.dp, 359.9.dp))
        val atBoundary = runnerLayoutPolicy(DpSize(600.dp, 360.dp))
        val immediatelyAbove = runnerLayoutPolicy(DpSize(600.dp, 360.1.dp))

        assertEquals(12.dp, immediatelyBelow.contentSpacing)
        assertEquals(12.dp, immediatelyBelow.contentVerticalPadding)
        assertEquals(180.dp, immediatelyBelow.maximumImageHeight)
        assertEquals(24.dp, atBoundary.contentSpacing)
        assertEquals(28.dp, atBoundary.contentVerticalPadding)
        assertEquals(390.dp, atBoundary.maximumImageHeight)
        assertEquals(atBoundary, immediatelyAbove)
    }
}
