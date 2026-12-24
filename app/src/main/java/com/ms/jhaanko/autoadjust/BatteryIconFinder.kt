package com.ms.jhaanko.autoadjust

import kotlin.math.abs

/** Pixel bounds inside the status bar strip. [right] and [bottom] are exclusive. */
data class IconBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
}

/**
 * Finds the battery icon in a picture of the status bar taken over a plain background:
 * it is the right-most group of pixels that differ from that background.
 */
object BatteryIconFinder {
    private const val COLOR_THRESHOLD = 36
    private const val MIN_BACKGROUND_SHARE = 0.6f

    /** Parts of one icon (nub, digits) sit closer than this; separate icons sit further apart. */
    private const val JOIN_GAP_DP = 1.8f

    /** A group narrower than this is a detail such as a charging bolt, so its neighbour belongs to it. */
    private const val MIN_WIDTH_DP = 6f
    private const val DETAIL_GAP_DP = 4f
    private val WIDTH_DP = 6f..60f
    private val HEIGHT_DP = 6f..28f

    /** @param pixels ARGB, row by row. Returns null when there is no believable icon. */
    fun find(pixels: IntArray, width: Int, height: Int, density: Float): IconBounds? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return null
        val background = mostCommonColor(pixels, width * height)
        fun isInk(x: Int, y: Int) = differs(pixels[y * width + x], background)

        val inkInColumn = IntArray(width)
        var ink = 0
        for (y in 0 until height) for (x in 0 until width) {
            if (isInk(x, y)) {
                inkInColumn[x]++
                ink++
            }
        }
        // A busy strip means something else is still on screen, e.g. the permission dialog.
        if (ink > width * height * (1f - MIN_BACKGROUND_SHARE)) return null

        val last = inkInColumn.indexOfLast { it > 0 }
        if (last < width / 2) return null
        var first = groupStart(inkInColumn, last, (JOIN_GAP_DP * density).toInt().coerceAtLeast(1))
        if (last + 1 - first < MIN_WIDTH_DP * density) {
            val neighbour = (first - 1 downTo 0).firstOrNull { inkInColumn[it] > 0 }
            if (neighbour != null && first - neighbour - 1 <= DETAIL_GAP_DP * density) {
                first = groupStart(inkInColumn, neighbour, (JOIN_GAP_DP * density).toInt().coerceAtLeast(1))
            }
        }

        val rows = (0 until height).filter { y -> (first..last).any { x -> isInk(x, y) } }
        val bounds = IconBounds(first, rows.first(), last + 1, rows.last() + 1)
        return bounds.takeIf { it.width / density in WIDTH_DP && it.height / density in HEIGHT_DP }
    }

    /** Walks left from [end] until a gap wider than [maxGap] empty columns. */
    private fun groupStart(inkInColumn: IntArray, end: Int, maxGap: Int): Int {
        var start = end
        var x = end - 1
        while (x >= 0 && start - x <= maxGap + 1) {
            if (inkInColumn[x] > 0) start = x
            x--
        }
        return start
    }

    private fun mostCommonColor(pixels: IntArray, count: Int): Int {
        val votes = IntArray(1 shl 15)
        for (i in 0 until count) votes[bucket(pixels[i])]++
        val winner = votes.indices.maxBy { votes[it] }
        return pixels.first { bucket(it) == winner }
    }

    private fun bucket(c: Int) = (c shr 19 and 31 shl 10) or (c shr 11 and 31 shl 5) or (c shr 3 and 31)

    private fun differs(a: Int, b: Int) =
        abs((a shr 16 and 255) - (b shr 16 and 255)) > COLOR_THRESHOLD ||
            abs((a shr 8 and 255) - (b shr 8 and 255)) > COLOR_THRESHOLD ||
            abs((a and 255) - (b and 255)) > COLOR_THRESHOLD
}
