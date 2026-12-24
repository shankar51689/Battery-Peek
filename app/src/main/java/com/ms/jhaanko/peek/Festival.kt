package com.ms.jhaanko.peek

import java.time.LocalDate
import java.time.MonthDay

/** Days on which the characters dress up. They come back every year. */
enum class Festival(private val from: MonthDay, private val to: MonthDay) {
    CHRISTMAS(MonthDay.of(12, 18), MonthDay.of(12, 27)),
    NEW_YEAR(MonthDay.of(12, 30), MonthDay.of(1, 2));

    private operator fun contains(day: MonthDay): Boolean =
        if (from <= to) day in from..to else day >= from || day <= to

    companion object {
        fun on(date: LocalDate): Festival? = MonthDay.from(date).let { day -> entries.find { day in it } }
    }
}

/** Where a hat sits on a head, in figure coordinates. */
class HatSpot(val x: Float, val y: Float, val size: Float = 1f, val tilt: Float = 8f)
