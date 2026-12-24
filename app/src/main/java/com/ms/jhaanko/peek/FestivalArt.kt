package com.ms.jhaanko.peek

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.PathParser
import androidx.core.graphics.withSave
import kotlin.math.PI
import kotlin.math.sin

/** Hats and decorations, drawn by [PeekRenderer] in its units. */
internal class FestivalArt {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dashes = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = RED
        strokeWidth = CANDY_WIDTH
        pathEffect = DashPathEffect(floatArrayOf(9f, 9f), 0f)
    }

    private val santaCone = path("M-33 0Q-26 -46 8 -54Q42 -58 58 -22Q34 -34 33 0Z")
    private val santaFold = path("M-10 -20Q4 -40 30 -44")
    private val santa = Path(santaCone).apply {
        addCircle(59f, -18f, 11f, Path.Direction.CW)
        addRoundRect(-41f, -9f, 41f, 10f, 9.5f, 9.5f, Path.Direction.CW)
    }
    private val partyCone = path("M-27 4L0 -58L27 4Q0 14 -27 4Z")
    private val partyStripes = path("M-20 -13L-15 -24L17 -18L21 -8ZM-9 -38L-5 -47L7 -43L10 -36Z")
    private val party = Path(partyCone).apply { addCircle(0f, -60f, 10f, Path.Direction.CW) }

    private val bow = path("M0 -24C-20 -44 -24 -20 0 -24C20 -44 24 -20 0 -24")
    val gift = Path().apply {
        addRoundRect(-21f, -16f, 21f, 18f, 6f, 6f, Path.Direction.CW)
        addRoundRect(-25f, -24f, 25f, -10f, 5f, 5f, Path.Direction.CW)
    }

    /** The outline of the hat, for the sticker edge. */
    fun hat(festival: Festival): Path = if (festival == Festival.CHRISTMAS) santa else party

    fun drawHat(canvas: Canvas, festival: Festival) = when (festival) {
        Festival.CHRISTMAS -> {
            canvas.paint(santaCone, RED)
            canvas.stroke(santaFold, DARK_RED, 4f)
            fill.color = WHITE
            canvas.drawCircle(59f, -18f, 11f, fill)
            canvas.drawRoundRect(-41f, -9f, 41f, 10f, 9.5f, 9.5f, fill)
        }
        Festival.NEW_YEAR -> {
            canvas.paint(partyCone, GOLD)
            canvas.paint(partyStripes, PINK)
            fill.color = SKY
            canvas.drawCircle(0f, -60f, 10f, fill)
        }
    }

    fun drawRopes(canvas: Canvas, ropes: Path, festival: Festival) = when (festival) {
        Festival.CHRISTMAS -> {
            canvas.stroke(ropes, WHITE, CANDY_WIDTH)
            canvas.drawPath(ropes, dashes)
        }
        Festival.NEW_YEAR -> canvas.stroke(ropes, GOLD, 6f)
    }

    fun drawGift(canvas: Canvas) {
        fill.color = 0xFF2FA866.toInt()
        canvas.drawRoundRect(-21f, -16f, 21f, 18f, 6f, 6f, fill)
        fill.color = 0xFF3CC47B.toInt()
        canvas.drawRoundRect(-25f, -24f, 25f, -10f, 5f, 5f, fill)
        fill.color = RIBBON
        canvas.drawRect(-5f, -24f, 5f, 18f, fill)
        canvas.stroke(bow, RIBBON, 6f)
    }

    /** A burning sparkler held at (0, 0). [edge] draws only a dark rim, so it also shows on a white wallpaper. */
    fun drawSparkler(canvas: Canvas, ms: Float, edge: Boolean) = canvas.withSave {
        line.color = if (edge) INK else WHITE
        line.strokeWidth = if (edge) 8f else 4f
        drawLine(0f, 0f, 13f, -25f, line)
        translate(18f, -38f)
        rotate(ms * 0.1f)
        for (i in 0 until 12) {
            val long = i % 2 == 0
            val reach = (if (long) 28f else 20f) + 4f * sin(ms / 90f + i * 2f)
            line.color = if (edge) INK else if (long) GOLD else PALE
            line.strokeWidth = if (edge) 8f else 4.5f
            drawLine(0f, -11f, 0f, -reach, line)
            rotate(30f)
        }
        fill.color = WHITE
        if (!edge) drawCircle(0f, 0f, 7f, fill)
    }

    /** Christmas lights along the lower edge of the icon, which is at y = 0 and reaches [halfIcon] to both sides. */
    fun drawLights(canvas: Canvas, halfIcon: Float, ms: Float, sticker: Boolean) {
        val end = halfIcon * 0.9f
        val wire = Path().apply {
            moveTo(-end, -10f)
            for (i in 1..3) {
                val to = -end + 2f * end * i / 3f
                quadTo(to - end / 3f, 24f, to, if (i == 3) -10f else 6f)
            }
        }
        if (sticker) canvas.stroke(wire, WHITE, 8f)
        canvas.stroke(wire, WIRE, 3f)
        val step = (ms / 450f).toInt()
        for (i in 0 until BULBS) {
            val t = (i + 0.5f) / BULBS
            val inArc = t * 3f % 1f
            val y = 3f + 10f * sin(PI * inArc).toFloat() - if (i == 0 || i == BULBS - 1) 5f else 0f
            val x = -end + 2f * end * t
            if (sticker) {
                fill.color = WHITE
                canvas.drawCircle(x, y, 8.5f, fill)
            }
            fill.color = BULB_COLORS[(i + step) % BULB_COLORS.size]
            canvas.drawCircle(x, y, 6f, fill)
        }
    }

    private fun Canvas.paint(path: Path, color: Int) {
        fill.color = color
        drawPath(path, fill)
    }

    private fun Canvas.stroke(path: Path, color: Int, width: Float) {
        line.color = color
        line.strokeWidth = width
        drawPath(path, line)
    }

    companion object {
        private fun path(data: String): Path = PathParser.createPathFromPathData(data)

        /** From the brim to the tip. */
        fun hatHeight(festival: Festival): Float = if (festival == Festival.CHRISTMAS) 56f else 70f

        const val RED = 0xFFE5262F.toInt()
        const val GOLD = 0xFFFFC93C.toInt()
        const val CANDY_WIDTH = 8f
        private const val DARK_RED = 0x80B3141F.toInt()
        private const val PINK = 0xFFFF4F7B.toInt()
        private const val SKY = 0xFF6BE3FF.toInt()
        private const val PALE = 0xFFFFF3B8.toInt()
        private const val RIBBON = 0xFFFFD84D.toInt()
        private const val WIRE = 0xFF0A3325.toInt()
        private const val BULBS = 9
        private val BULB_COLORS = intArrayOf(
            0xFFFF4F4F.toInt(), 0xFFFFD84D.toInt(), 0xFF5AD8FF.toInt(), 0xFFFF7BD0.toInt(), 0xFF7BE36A.toInt(),
        )
    }
}
