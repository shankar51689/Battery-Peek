package com.ms.jhaanko

import com.ms.jhaanko.data.PeekSettings
import com.ms.jhaanko.peek.Festival
import com.ms.jhaanko.peek.PeekStyle
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FestivalTest {
    private fun on(date: String) = Festival.on(LocalDate.parse(date))

    @Test
    fun `festivals start and end on time, every year`() {
        assertNull(on("2026-12-17"))
        assertEquals(Festival.CHRISTMAS, on("2026-12-18"))
        assertEquals(Festival.CHRISTMAS, on("2030-12-27"))
        assertNull(on("2026-12-28"))
        assertNull(on("2026-12-29"))
        assertEquals(Festival.NEW_YEAR, on("2026-12-30"))
        assertEquals(Festival.NEW_YEAR, on("2027-01-02"))
        assertNull(on("2027-01-03"))
        assertNull(on("2027-06-15"))
    }

    @Test
    fun `switched off means no festival`() {
        val christmas = LocalDate.parse("2026-12-25")
        assertEquals(Festival.CHRISTMAS, PeekSettings().festival(christmas))
        assertNull(PeekSettings(festivalLooks = false).festival(christmas))
    }

    @Test
    fun `festival gestures only show during their festival`() {
        val settings = PeekSettings()
        assertTrue(PeekStyle.GIFT in settings.stylesOn(Festival.CHRISTMAS))
        assertFalse(PeekStyle.PARTY in settings.stylesOn(Festival.CHRISTMAS))
        assertTrue(settings.stylesOn(null).none { it.festival != null })
    }

    @Test
    fun `something is left to show after the festival`() {
        val onlyGift = PeekSettings(styles = setOf(PeekStyle.GIFT))
        assertEquals(setOf(PeekStyle.GIFT), onlyGift.stylesOn(Festival.CHRISTMAS))
        assertTrue(onlyGift.stylesOn(null).isNotEmpty())
    }

    @Test
    fun `toggling keeps the last gesture and the choice for other festivals`() {
        val settings = PeekSettings(styles = setOf(PeekStyle.WAVE, PeekStyle.PARTY))
        assertEquals(settings, settings.toggle(PeekStyle.WAVE, null))
        assertEquals(setOf(PeekStyle.WAVE, PeekStyle.SIT, PeekStyle.PARTY), settings.toggle(PeekStyle.SIT, null).styles)
    }
}
