package com.ms.jhaanko.data

import com.ms.jhaanko.peek.CharacterId
import com.ms.jhaanko.peek.Festival
import com.ms.jhaanko.peek.PeekStyle
import java.time.LocalDate

/** Everything the user can change. Sizes are in dp so they survive density changes. */
data class PeekSettings(
    val enabled: Boolean = false,
    /** A [CharacterId] name, or the key of a character made from a photo. */
    val characterKey: String = CharacterId.BILLU.name,
    val styles: Set<PeekStyle> = setOf(PeekStyle.WAVE, PeekStyle.DANCE, PeekStyle.SWING, PeekStyle.TOP) + FESTIVAL_STYLES,
    val intervalSeconds: Int = 20,
    val onCharge: Boolean = true,
    val onLow: Boolean = true,
    val onUnlock: Boolean = true,
    val position: IconPosition = IconPosition(),
    val characterScale: Float = 1f,
    val speed: Float = 1f,
    /** Hats, colours and extra gestures around Christmas and New Year. */
    val festivalLooks: Boolean = true,
) {
    fun festival(today: LocalDate = LocalDate.now()): Festival? = if (festivalLooks) Festival.on(today) else null

    /** The choice that counts right now. Never empty, also when only a gesture of a past festival was chosen. */
    fun stylesOn(festival: Festival?): Set<PeekStyle> {
        fun Set<PeekStyle>.now() = filterTo(mutableSetOf()) { it.festival == null || it.festival == festival }
        return styles.now().ifEmpty { PeekSettings().styles.now() }
    }

    /** Switches [style] on or off, but never the last one. */
    fun toggle(style: PeekStyle, festival: Festival?): PeekSettings {
        val now = stylesOn(festival)
        val next = if (style in now) now - style else now + style
        val others = styles.filter { it.festival != null && it.festival != festival }
        return if (next.isEmpty()) this else copy(styles = next + others)
    }

    companion object {
        val FESTIVAL_STYLES = PeekStyle.entries.filter { it.festival != null }.toSet()
    }
}

/** Where the system battery icon sits. Android has no API for this, so the user matches it once. */
data class IconPosition(
    val rightMarginDp: Float = 20f,
    val verticalOffsetDp: Float = 0f,
    val widthDp: Float = 26f,
    val heightDp: Float = 13f,
)
