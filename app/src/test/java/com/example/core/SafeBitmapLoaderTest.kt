package com.example.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeBitmapLoaderTest {

    @Test
    fun computeInSampleSize_smallImagesReturnOne() {
        assertEquals(1, SafeBitmapLoader.computeInSampleSize(800, 600, 960))
        assertEquals(1, SafeBitmapLoader.computeInSampleSize(960, 960, 960))
    }

    @Test
    fun computeInSampleSize_12mpAnd48mpPhotosDownsampleByPowerOfTwo() {
        // 4000x3000 (12MP) with maxEdge 960 -> sample = 4 (4000/4 = 1000)
        assertEquals(4, SafeBitmapLoader.computeInSampleSize(4000, 3000, 960))
        // 8000x6000 (48MP) with maxEdge 960 -> sample = 8 (8000/8 = 1000)
        assertEquals(8, SafeBitmapLoader.computeInSampleSize(8000, 6000, 960))
    }

    @Test
    fun computeTargetDimensions_preservesAspectRatioAndCapsMaxEdge() {
        val (w1, h1) = SafeBitmapLoader.computeTargetDimensions(4000, 3000, 960)
        assertEquals(960, w1)
        assertEquals(720, h1)

        val (w2, h2) = SafeBitmapLoader.computeTargetDimensions(3000, 4000, 960)
        assertEquals(720, w2)
        assertEquals(960, h2)
    }

    @Test
    fun computeTargetDimensions_handlesInvalidZeroDimensionsSafely() {
        val (w, h) = SafeBitmapLoader.computeTargetDimensions(0, -10, 960)
        assertTrue(w >= 1)
        assertTrue(h >= 1)
        assertEquals(1, SafeBitmapLoader.computeInSampleSize(0, 0, 960))
    }
}
