package com.ms.jhaanko.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.TypedValue
import androidx.core.graphics.withSave
import com.ms.jhaanko.R

/** Two short lines that the character says. Its tail points right or left, to the character next to it. */
class SpeechBubble(context: Context, private val title: String, private val body: String) {
    private val dp = context.resources.displayMetrics.density
    private val font = context.resources.getFont(R.font.baloo2)
    private val titlePaint = text(context, 15f, "'wght' 800", 0xFFC3202B.toInt())
    private val bodyPaint = text(context, 14f, "'wght' 600", 0xFF1D1838.toInt())
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * dp
        color = 0x591D1838
    }
    private val lineHeight = maxOf(titlePaint.textSize, bodyPaint.textSize) * 1.25f
    private val width = maxOf(titlePaint.measureText(title), bodyPaint.measureText(body)) + 28f * dp
    private val height = lineHeight * 2 + 16f * dp
    private val shape = Path()

    /** Without the tail. */
    var box = RectF()
        private set
    private var tipX = 0f
    private var tipY = 0f

    /** Everything that is painted. */
    val bounds: RectF get() = RectF(box).apply { union(tipX, tipY); inset(-2f * dp, -2f * dp) }

    /** Next to a character that covers [left]..[right] and whose face is at [faceY]; never above [top]. */
    fun placeBeside(left: Float, right: Float, faceY: Float, top: Float, screenWidth: Float) {
        val margin = 8f * dp
        val onLeft = left - TAIL * dp - width >= margin || left > screenWidth - right
        val y = maxOf(top, faceY - height / 2f)
        val x = if (onLeft) (left - TAIL * dp - width).coerceAtLeast(margin) else (right + TAIL * dp).coerceAtMost(screenWidth - margin - width)
        box = RectF(x, y, x + width, y + height)
        tipX = if (onLeft) box.right + TAIL * dp else box.left - TAIL * dp
        tipY = faceY.coerceIn(box.top + 14f * dp, box.bottom - 14f * dp)
        buildShape()
    }

    fun offset(dx: Float, dy: Float) {
        box.offset(dx, dy)
        tipX += dx
        tipY += dy
        buildShape()
    }

    private fun buildShape() {
        // On the straight part of the side, between the round corners.
        val rootY = tipY.coerceIn(minOf(box.top + 25f * dp, box.centerY()), maxOf(box.bottom - 25f * dp, box.centerY()))
        val side = if (tipX > box.right) box.right - dp else box.left + dp
        val tail = Path().apply {
            moveTo(side, rootY - 7f * dp)
            lineTo(tipX, tipY)
            lineTo(side, rootY + 7f * dp)
            close()
        }
        shape.rewind()
        shape.addRoundRect(box, 18f * dp, 18f * dp, Path.Direction.CW)
        shape.op(tail, Path.Op.UNION)
    }

    /** Grows out of the mouth of the character while [shown] goes from 0 to 1. */
    fun draw(canvas: Canvas, shown: Float) {
        val t = shown.coerceIn(0f, 1f)
        if (t == 0f) return
        canvas.withSave {
            scale(t, t, tipX, tipY)
            drawPath(shape, edge)
            drawPath(shape, fill)
            val x = box.left + 14f * dp
            val first = box.top + 8f * dp + lineHeight * 0.76f
            drawText(title, x, first, titlePaint)
            drawText(body, x, first + lineHeight, bodyPaint)
        }
    }

    private fun text(context: Context, size: Float, weight: String, textColor: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        val metrics = context.resources.displayMetrics
        // Follows the font size setting, up to what still fits next to the character.
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, metrics).coerceAtMost(size * 1.4f * metrics.density)
        typeface = font
        fontVariationSettings = weight
        color = textColor
    }

    private companion object {
        const val TAIL = 8f
    }
}
