package com.ms.jhaanko.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import com.ms.jhaanko.peek.Festival
import com.ms.jhaanko.peek.Mood
import com.ms.jhaanko.peek.PeekCharacter
import com.ms.jhaanko.peek.PeekRenderer
import com.ms.jhaanko.peek.PeekStyle
import com.ms.jhaanko.peek.PeekTimeline

/**
 * A plain View on purpose: it lives in a Service window for about two seconds at a time,
 * where a ComposeView would need its own lifecycle, saved-state owner and recomposer.
 */
@SuppressLint("ViewConstructor")
class PeekOverlayView(context: Context, private val onFinished: () -> Unit) : View(context) {

    data class Scene(
        val icon: RectF,
        val unit: Float,
        /** Pixels between the icon and the top of the screen. */
        val roomAbove: Float,
        val character: PeekCharacter,
        val style: PeekStyle,
        val mood: Mood,
        val speed: Float,
        /** Keep the character out and outline the icon, so the user can line it up. */
        val guide: Boolean,
        val festival: Festival?,
        val durationMs: Long = PeekTimeline.durationMs(style),
        /** What the character says, already in place. */
        val bubble: SpeechBubble? = null,
    )

    private val renderer = PeekRenderer()
    private val cutMargin = 0.75f * resources.displayMetrics.density
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * resources.displayMetrics.density
        color = 0xFFFF2D2D.toInt()
    }
    private var scene: Scene? = null
    private var startedAt = 0L

    val isSpeaking: Boolean get() = scene?.bubble != null

    fun show(newScene: Scene) {
        scene = newScene
        startedAt = SystemClock.uptimeMillis()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val s = scene ?: return
        if (s.guide) {
            draw(canvas, s, RESTING_MS)
            // Same capsule shape that is cut out of the character.
            val radius = s.icon.height() / 2f
            canvas.drawRoundRect(s.icon, radius, radius, guidePaint)
            return
        }
        val elapsed = (SystemClock.uptimeMillis() - startedAt) * s.speed
        if (elapsed >= s.durationMs) {
            scene = null
            // Removing the window from inside a draw pass is not allowed.
            post(onFinished)
            return
        }
        draw(canvas, s, elapsed)
        // Speaks up once it is out.
        s.bubble?.draw(canvas, PeekTimeline.poseAt(elapsed - BUBBLE_DELAY_MS, s.durationMs - BUBBLE_DELAY_MS.toLong()).reveal)
        postInvalidateOnAnimation()
    }

    private fun draw(canvas: Canvas, s: Scene, elapsed: Float) = renderer.draw(
        canvas = canvas,
        icon = s.icon,
        unit = s.unit,
        character = s.character,
        style = s.style,
        elapsedMs = elapsed,
        pose = PeekTimeline.poseAt(elapsed, s.durationMs),
        mood = s.mood,
        roomAbove = s.roomAbove,
        sticker = true,
        cutMargin = cutMargin,
        festival = s.festival,
    )

    private companion object {
        /** Fully out, looking straight ahead. */
        const val RESTING_MS = 400f
        const val BUBBLE_DELAY_MS = 300f
    }
}
