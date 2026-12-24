package com.ms.jhaanko.photo

import kotlin.math.atan2
import kotlin.math.hypot

/**
 * How to bring a detected face into a [SIZE] x [SIZE] picture: upright, centred, with room for hair.
 * All inputs are pixels of the photo.
 */
class HeadFrame(
    private val faceWidth: Float,
    faceBottom: Float,
    leftX: Float, leftY: Float,
    rightX: Float, rightY: Float,
) {
    val pivotX = (leftX + rightX) / 2f
    val pivotY = (leftY + rightY) / 2f

    /** Degrees to turn the photo so the eyes are level. */
    val rotation = -Math.toDegrees(atan2((rightY - leftY).toDouble(), (rightX - leftX).toDouble())).toFloat()
    val scale = SIZE / (WIDTH_IN_FACES * faceWidth)

    private val eyeGap = hypot(rightX - leftX, rightY - leftY) * scale
    private val chin = (faceBottom - pivotY).coerceAtLeast(faceWidth * 0.5f) * scale

    /** The eyes inside the new picture. */
    val eyeLeftX = CENTER - eyeGap / 2f
    val eyeRightX = CENTER + eyeGap / 2f
    val eyeY = CENTER

    /** Generous area around the head: drops neck, shoulders and neighbours, keeps hair. */
    fun mayBeHead(x: Int, y: Int) = inOval(x, y, 0.95f, 1.12f, 1.05f)

    /** Plain oval, for when the background could not be removed. */
    fun isInFaceOval(x: Int, y: Int) = inOval(x, y, 0.62f, 0.85f, 1.02f)

    private fun inOval(x: Int, y: Int, halfWidth: Float, above: Float, below: Float): Boolean {
        val dx = (x - CENTER) / (halfWidth * faceWidth * scale)
        val dy = (y - CENTER) / if (y < CENTER) above * faceWidth * scale else below * chin
        return dx * dx + dy * dy <= 1f
    }

    companion object {
        const val SIZE = 768
        const val CENTER = SIZE / 2f
        private const val WIDTH_IN_FACES = 2.2f
    }
}
