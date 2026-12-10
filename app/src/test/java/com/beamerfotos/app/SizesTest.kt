package com.beamerfotos.app

import com.beamerfotos.app.data.Sizes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SizesTest {
    @Test
    fun normalesFotoFuelltDenBildschirm() {
        // 12 MP (4000 × 3000) auf 1920 × 1080: kurze Seite reicht, lange füllt die Breite
        assertEquals(1920 to 1440, Sizes.target(4000, 3000, 1920, 1080))
    }

    @Test
    fun kleineFotosBleibenUnveraendert() {
        assertEquals(1200 to 800, Sizes.target(1200, 800, 1920, 1080))
    }

    @Test
    fun panoramaWirdBegrenzt() {
        val (w, h) = Sizes.target(20000, 2000, 1920, 1080)
        assertEquals(3840, w)
        assertEquals(384, h)
    }

    @Test
    fun riesigesFotoBleibtUnterDerGrenze() {
        val (w, h) = Sizes.target(12000, 9000, 3840, 2160)
        assertTrue(w <= Sizes.MAX_SIDE && h <= Sizes.MAX_SIDE)
    }

    @Test
    fun hochformatUndUngueltigeGroessen() {
        assertEquals(1440 to 1920, Sizes.target(3000, 4000, 1920, 1080))
        assertEquals(0 to 0, Sizes.target(0, 0, 1920, 1080))
    }
}
