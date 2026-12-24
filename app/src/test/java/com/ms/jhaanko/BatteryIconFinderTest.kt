package com.ms.jhaanko

import com.ms.jhaanko.autoadjust.BatteryIconFinder
import com.ms.jhaanko.autoadjust.IconBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Status bars are drawn at density 3 on a 1080 x 108 strip. */
class BatteryIconFinderTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val dim = 0xFF808080.toInt()

    private class Strip(val background: Int) {
        val pixels = IntArray(1080 * 108) { background }
        fun box(left: Int, top: Int, right: Int, bottom: Int, color: Int) = apply {
            for (y in top until bottom) for (x in left until right) pixels[y * 1080 + x] = color
        }
        fun find() = BatteryIconFinder.find(pixels, 1080, 108, 3f)
    }

    /** Clock on the left, wifi and signal left of the battery. */
    private fun statusBar(background: Int, ink: Int) = Strip(background)
        .box(60, 36, 160, 70, ink)
        .box(840, 36, 885, 72, ink)
        .box(898, 36, 935, 72, ink)

    @Test
    fun `pill with a translucent empty part is found as one icon`() {
        val strip = statusBar(black, white).box(947, 34, 985, 74, white).box(985, 34, 1030, 74, dim)
        assertEquals(IconBounds(947, 34, 1030, 74), strip.find())
    }

    @Test
    fun `works with dark icons on a light screen`() {
        val strip = statusBar(white, black).box(947, 34, 985, 74, black).box(985, 34, 1030, 74, dim)
        assertEquals(IconBounds(947, 34, 1030, 74), strip.find())
    }

    @Test
    fun `nub belongs to the battery`() {
        val strip = statusBar(black, white).box(950, 36, 1020, 72, white).box(1023, 46, 1028, 62, white)
        assertEquals(IconBounds(950, 36, 1028, 72), strip.find())
    }

    @Test
    fun `charging bolt on the right is joined with the battery`() {
        val strip = statusBar(black, white).box(947, 36, 1005, 72, white).box(1014, 38, 1026, 70, white)
        assertEquals(IconBounds(947, 36, 1026, 72), strip.find())
    }

    @Test
    fun `nothing is guessed from an empty, busy or battery-less strip`() {
        assertNull(Strip(black).find())
        assertNull(Strip(black).box(60, 36, 160, 70, white).find())
        assertNull(statusBar(black, white).box(300, 0, 1080, 108, dim).find())
    }
}
