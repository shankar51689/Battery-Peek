package com.ms.jhaanko

import com.ms.jhaanko.peek.Gestures
import com.ms.jhaanko.peek.PeekStyle
import com.ms.jhaanko.peek.PeekTimeline
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GesturesTest {
    private val gestures = PeekStyle.entries.filter { it.isGesture }

    @Test
    fun `gestures start and end hidden`() {
        for (style in PeekStyle.entries) {
            val duration = PeekTimeline.durationMs(style)
            assertEquals(0f, PeekTimeline.poseAt(0f, duration).reveal)
            assertEquals(1f, PeekTimeline.poseAt(duration / 2f, duration).reveal)
            assertEquals(0f, PeekTimeline.poseAt(duration.toFloat(), duration).reveal)
        }
    }

    @Test
    fun `hands and body move without jumps`() {
        for (style in gestures) for (above in listOf(true, false)) {
            var last = Gestures.poseAt(style, 0f, above)
            for (ms in 1..PeekTimeline.GESTURE_MS.toInt()) {
                val now = Gestures.poseAt(style, ms.toFloat(), above)
                val hand = hypot(now.rightArm.x - last.rightArm.x, now.rightArm.y - last.rightArm.y)
                assertTrue("$style hand jumps $hand at $ms", hand < 2f)
                assertTrue("$style shifts at $ms", hypot(now.shiftX - last.shiftX, now.shiftY - last.shiftY) < 2f)
                assertTrue("$style turns at $ms", kotlin.math.abs(now.rotation + now.sway - last.rotation - last.sway) < 2f)
                last = now
            }
        }
    }

    @Test
    fun `figure stands on the icon only when it fits below the screen edge`() {
        val roomy = Gestures.place(PeekStyle.WAVE, figureTop = -140f, halfWidth = 57f, room = 500f)
        assertTrue(roomy.above)
        assertEquals(1f, roomy.scale)

        val tight = Gestures.place(PeekStyle.WAVE, figureTop = -140f, halfWidth = 57f, room = 130f)
        assertTrue(tight.above)
        assertTrue(tight.scale * (140f + Gestures.SOLE) <= 130.01f)

        assertFalse(Gestures.place(PeekStyle.WAVE, figureTop = -140f, halfWidth = 57f, room = 40f).above)
    }

    @Test
    fun `swinging always hangs below`() {
        assertFalse(Gestures.place(PeekStyle.SWING, figureTop = -140f, halfWidth = 57f, room = 9999f).above)
    }

    @Test
    fun `a head shrinks a little to fit on top, then moves below`() {
        assertEquals(1f, Gestures.place(PeekStyle.TOP, figureTop = -60f, halfWidth = 57f, room = 70f).scale)
        assertTrue(Gestures.place(PeekStyle.TOP, figureTop = -60f, halfWidth = 57f, room = 45f).above)
        assertFalse(Gestures.place(PeekStyle.TOP, figureTop = -60f, halfWidth = 57f, room = 20f).above)
    }
}
