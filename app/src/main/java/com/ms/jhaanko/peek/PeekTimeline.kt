package com.ms.jhaanko.peek

/**
 * What the character does. Those with a [festival] exist only while it lasts. The last three only show the head, coming out of one side of the battery
 * icon; [angle] rotates "up" to that side. The names are saved in the settings.
 */
enum class PeekStyle(val angle: Float = 0f, val isGesture: Boolean = true, val festival: Festival? = null) {
    GIFT(festival = Festival.CHRISTMAS),
    PARTY(festival = Festival.NEW_YEAR),
    WAVE,
    DANCE,
    SLEEP,
    SWING,
    HUG,
    RUN,
    SIT,
    TOP(0f, isGesture = false),
    SIDE(90f, isGesture = false),
    HANG(180f, isGesture = false),
}

/** One frame: [reveal] 0 = hidden, 1 = fully out (it overshoots a little). [gaze] -1 = left, 1 = right. */
data class PeekPose(val reveal: Float, val gaze: Float, val blink: Boolean)

/** Pure animation maths, shared by the overlay and the in-app preview. */
object PeekTimeline {
    const val DURATION_MS = 2600L

    /** Whole-body gestures repeat a movement a few times, so they stay longer. */
    const val GESTURE_MS = 3800L

    /** Long enough to read a message. */
    const val REMINDER_MS = 6500L

    private const val POP_MS = 350f
    private const val HIDE_MS = 250f

    fun durationMs(style: PeekStyle): Long = if (style.isGesture) GESTURE_MS else DURATION_MS

    /** [elapsedMs] is in normalised time, i.e. already multiplied by the speed. */
    fun poseAt(elapsedMs: Float, durationMs: Long = DURATION_MS): PeekPose {
        val hideStart = durationMs - HIDE_MS
        return PeekPose(
            reveal = when {
                elapsedMs <= 0f || elapsedMs >= durationMs -> 0f
                elapsedMs < POP_MS -> easeOutBack(elapsedMs / POP_MS)
                elapsedMs < hideStart -> 1f
                else -> {
                    val x = (elapsedMs - hideStart) / HIDE_MS
                    1f - x * x
                }
            },
            gaze = when (elapsedMs) {
                in 700f..1200f -> -1f
                in 1200f..1800f -> 1f
                else -> 0f
            },
            blink = elapsedMs in 480f..590f || elapsedMs in 2000f..2110f,
        )
    }

    private fun easeOutBack(x: Float): Float {
        val t = x - 1f
        return 1f + 2.2f * t * t * t + 1.2f * t * t
    }
}
