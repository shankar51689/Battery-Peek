package com.ms.jhaanko

import com.ms.jhaanko.peek.BatteryState
import com.ms.jhaanko.peek.Mood
import com.ms.jhaanko.peek.PeekTimeline
import com.ms.jhaanko.peek.chargeReminderDue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PeekLogicTest {
    @Test
    fun `character is hidden before and after the animation`() {
        assertEquals(0f, PeekTimeline.poseAt(0f).reveal)
        assertEquals(0f, PeekTimeline.poseAt(PeekTimeline.DURATION_MS.toFloat()).reveal)
    }

    @Test
    fun `reveal stays within the drawing window and never jumps`() {
        var last = 0f
        for (ms in 1..PeekTimeline.DURATION_MS.toInt()) {
            val reveal = PeekTimeline.poseAt(ms.toFloat()).reveal
            assertTrue("reveal $reveal at $ms", reveal in 0f..1.2f)
            assertTrue("jump at $ms", kotlin.math.abs(reveal - last) < 0.05f)
            last = reveal
        }
    }

    @Test
    fun `mood follows the battery`() {
        assertEquals(Mood.CHARGING, Mood.of(BatteryState(3, charging = true)))
        assertEquals(Mood.FAINTED, Mood.of(BatteryState(5, charging = false)))
        assertEquals(Mood.SLEEPY, Mood.of(BatteryState(20, charging = false)))
        assertEquals(Mood.NORMAL, Mood.of(BatteryState(21, charging = false)))
        assertEquals(Mood.HAPPY, Mood.of(BatteryState(95, charging = false)))
    }

    private fun due(before: Int?, now: Int, charging: Boolean = false) =
        chargeReminderDue(before?.let { BatteryState(it, charging = false) }, BatteryState(now, charging))

    @Test
    fun `asks for a charger once at 15, 10 and 5 percent`() {
        assertEquals(listOf(15, 10, 5), (99 downTo 1).filter { due(before = it + 1, now = it) })
        assertTrue("level may skip a step", due(before = 17, now = 13))
        assertTrue("low when the app starts", due(before = null, now = 12))
        assertFalse(due(before = null, now = 16))
        assertFalse("already charging", due(before = 16, now = 15, charging = true))
    }
}
