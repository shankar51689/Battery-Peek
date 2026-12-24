package com.ms.jhaanko.photo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.ms.jhaanko.peek.EyeLayout
import com.ms.jhaanko.peek.PictureCharacter

/** A sticker made from a photo. The outline and border are already part of [bitmap]. */
class PhotoCharacter(
    val bitmap: Bitmap,
    override val top: Float,
    override val color: Int,
    eyes: EyeLayout,
) : PictureCharacter {

    /** Kept inside the part that can come out from behind the icon. */
    override val eyes: EyeLayout = eyes.copy(
        leftX = eyes.leftX.coerceIn(EDGE, 100f - EDGE),
        rightX = eyes.rightX.coerceIn(EDGE, 100f - EDGE),
        leftY = eyes.leftY.coerceIn(top + EDGE, top + MAX_REVEAL - EYE_RADIUS * eyes.size),
        rightY = eyes.rightY.coerceIn(top + EDGE, top + MAX_REVEAL - EYE_RADIUS * eyes.size),
    )

    override val reveal: Float =
        (maxOf(this.eyes.leftY, this.eyes.rightY) + EYE_RADIUS * this.eyes.size - top).coerceIn(MIN_REVEAL, MAX_REVEAL)

    override fun draw(canvas: Canvas) {
        canvas.drawBitmap(bitmap, null, GRID, PAINT)
    }

    fun withEyes(eyes: EyeLayout) = PhotoCharacter(bitmap, top, color, eyes)

    companion object {
        val EYE_SIZES = 0.6f..1.8f

        private const val EDGE = 8f
        private const val EYE_RADIUS = 9f
        private const val MIN_REVEAL = 35f
        private const val MAX_REVEAL = 70f
        private val GRID = RectF(0f, 0f, 100f, 100f)
        private val PAINT = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    }
}

/** A saved [PhotoCharacter]. */
class SavedCharacter(val id: String, val name: String, val character: PhotoCharacter) {
    val key: String get() = KEY_PREFIX + id

    companion object {
        const val KEY_PREFIX = "photo:"
    }
}
