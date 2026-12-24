package com.ms.jhaanko

import com.ms.jhaanko.photo.HeadFrame
import com.ms.jhaanko.photo.SpriteMaker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSpriteTest {
    private val skin = 0xFFC08060.toInt()
    private val colors = IntArray(200 * 200) { skin }

    private fun mask(keep: (Int, Int) -> Boolean) = FloatArray(200 * 200) { if (keep(it % 200, it / 200)) 1f else 0f }
    private fun disc(cx: Int, cy: Int, r: Int) = { x: Int, y: Int -> (x - cx) * (x - cx) + (y - cy) * (y - cy) <= r * r }

    @Test
    fun `cut-out is centred, starts at the top and has a white edge`() {
        val sprite = SpriteMaker.make(colors, mask(disc(60, 130, 40)), 200, 200)
        assertNotNull(sprite)
        sprite!!
        assertEquals(50f, sprite.toGridX(60.5f), 0.5f)
        assertEquals(50f, sprite.toGridY(130.5f), 0.5f)
        assertTrue("top ${sprite.top}", sprite.top in 0f..2f)
        assertEquals(0, sprite.pixels[0] ushr 24)
        val middleRow = sprite.pixels.copyOfRange(192 * SpriteMaker.SIZE, 193 * SpriteMaker.SIZE)
        val firstSolid = middleRow.indexOfFirst { it ushr 24 == 255 }
        assertEquals(SpriteMaker.WHITE, middleRow[firstSolid])
        assertTrue(SpriteMaker.INK in middleRow.toList())
    }

    @Test
    fun `small islands do not shrink the main part`() {
        val main = disc(60, 130, 40)
        val alone = SpriteMaker.make(colors, mask(main), 200, 200)!!
        val withIsland = SpriteMaker.make(colors, mask { x, y -> main(x, y) || (x > 185 && y < 12) }, 200, 200)!!
        assertEquals(alone.toGridX(0f), withIsland.toGridX(0f), 0.01f)
        assertEquals(alone.toGridY(0f), withIsland.toGridY(0f), 0.01f)
    }

    @Test
    fun `an empty or tiny cut-out is refused`() {
        assertNull(SpriteMaker.make(colors, mask { _, _ -> false }, 200, 200))
        assertNull(SpriteMaker.make(colors, mask(disc(50, 50, 4)), 200, 200))
    }

    @Test
    fun `a tilted head is turned upright and its shoulders are dropped`() {
        val frame = HeadFrame(200f, 480f, 250f, 300f, 340f, 390f)
        assertEquals(-45f, frame.rotation, 0.01f)
        assertEquals(HeadFrame.CENTER, (frame.eyeLeftX + frame.eyeRightX) / 2f, 0.01f)
        assertTrue(frame.mayBeHead(384, 384))
        assertTrue("hair", frame.mayBeHead(384, 40))
        assertFalse("shoulder", frame.mayBeHead(90, 700))
    }
}
