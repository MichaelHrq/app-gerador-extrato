package com.michaelhrq.geradorextrato.frontend

import com.michaelhrq.geradorextrato.ui.screens.profile.LogoResizeSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LogoResizeSpecTest {

    @Test
    fun fullHdLandscape_scalesProportionallyWithinBoundingBox() {
        val result = LogoResizeSpec.calculateTargetSize(1920, 1080)
        assertEquals(300, result.width)
        assertEquals(169, result.height)
    }

    @Test
    fun portraitPhoto_scalesProportionallyByHeight() {
        val result = LogoResizeSpec.calculateTargetSize(1080, 1920)
        assertEquals(101, result.width)
        assertEquals(180, result.height)
    }

    @Test
    fun squareHighRes_scalesProportionallyToMaxHeight() {
        val result = LogoResizeSpec.calculateTargetSize(2000, 2000)
        assertEquals(180, result.width)
        assertEquals(180, result.height)
    }

    @Test
    fun imageSmallerThanLimit_isNotUpscaledOrDistorted() {
        val result = LogoResizeSpec.calculateTargetSize(200, 100)
        assertEquals(200, result.width)
        assertEquals(100, result.height)
    }

    @Test
    fun imageEqualToLimit_remainsUnchanged() {
        val result = LogoResizeSpec.calculateTargetSize(LogoResizeSpec.MAX_WIDTH_PX, LogoResizeSpec.MAX_HEIGHT_PX)
        assertEquals(300, result.width)
        assertEquals(180, result.height)
    }

    @Test
    fun inSampleSize_returnsPowerOfTwoWithoutUndersampling() {
        val sample = LogoResizeSpec.calculateInSampleSize(1920, 1080, 300, 169)
        assertEquals(4, sample)
        assertTrue(1920 / sample >= 300)
        assertTrue(1080 / sample >= 169)

        assertEquals(1, LogoResizeSpec.calculateInSampleSize(200, 100, 200, 100))
    }
}
