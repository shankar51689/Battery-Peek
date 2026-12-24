package com.ms.jhaanko.photo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceLandmark
import com.ms.jhaanko.peek.EyeLayout
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the app thinks the photo shows. The user never has to choose this up front. */
enum class PhotoKind { FACE, THING, STICKER, MANUAL }

enum class PhotoProblem { UNREADABLE, FACE_TOO_SMALL, NOTHING_FOUND, NO_CUTOUT }

sealed interface MakeResult {
    class Made(val character: PhotoCharacter, val kind: PhotoKind, val blurry: Boolean) : MakeResult
    class Failed(val problem: PhotoProblem) : MakeResult
}

/** How the user placed the photo under the oval. Pans are fractions of the oval's square. */
data class ManualCrop(val zoom: Float = 1f, val panX: Float = 0f, val panY: Float = 0f)

/** Photo in, character out: works out the kind of photo, cuts it out and places the eyes. */
class CharacterMaker(private val vision: PhotoVision = PhotoVision()) {

    /** @param wholeThing skip the face route, for when the user wants more than just the head. */
    suspend fun make(photo: Bitmap, wholeThing: Boolean, onDownloading: () -> Unit): MakeResult =
        withContext(Dispatchers.Default) {
            val pixels = photo.pixels()
            if (isCutOut(pixels)) return@withContext fromCutOut(photo, pixels)

            val face = if (wholeThing) null else vision.findFace(photo)
            when {
                face == null -> fromThing(photo, onDownloading)
                face.boundingBox.width() < MIN_FACE_PX -> MakeResult.Failed(PhotoProblem.FACE_TOO_SMALL)
                else -> fromFace(photo, face.toHeadFrame(), onDownloading)
            }
        }

    suspend fun makeManually(photo: Bitmap, crop: ManualCrop): MakeResult = withContext(Dispatchers.Default) {
        val size = HeadFrame.SIZE
        val picture = draw(photo, cropMatrix(photo.width, photo.height, crop, size), size)
        val pixels = picture.pixels()
        val center = size / 2f
        val mask = FloatArray(size * size) { i ->
            val dx = (i % size - center) / (OVAL_HALF_WIDTH * size)
            val dy = (i / size - center) / (OVAL_HALF_HEIGHT * size)
            if (dx * dx + dy * dy <= 1f && pixels[i] ushr 24 > 127) 1f else 0f
        }
        val eyes = vision.findFace(picture)?.eyePoints()
        finish(pixels, mask, size, size, PhotoKind.MANUAL) { sprite ->
            if (eyes == null) defaultEyes(sprite) else eyesOf(sprite, eyes)
        }
    }

    private suspend fun fromFace(photo: Bitmap, frame: HeadFrame, onDownloading: () -> Unit): MakeResult {
        val size = HeadFrame.SIZE
        val matrix = Matrix().apply {
            postTranslate(-frame.pivotX, -frame.pivotY)
            postRotate(frame.rotation)
            postScale(frame.scale, frame.scale)
            postTranslate(HeadFrame.CENTER, HeadFrame.CENTER)
        }
        val head = draw(photo, matrix, size)
        val pixels = head.pixels()
        val foreground = vision.foregroundMask(head.onWhite(), onDownloading)
        val mask = FloatArray(size * size) { i ->
            val x = i % size
            val y = i / size
            when {
                // Outside the photo.
                pixels[i] ushr 24 < 128 -> 0f
                foreground == null -> if (frame.isInFaceOval(x, y)) 1f else 0f
                frame.mayBeHead(x, y) -> foreground[i]
                else -> 0f
            }
        }
        return finish(pixels, mask, size, size, PhotoKind.FACE) { sprite ->
            eyesOf(sprite, floatArrayOf(frame.eyeLeftX, frame.eyeY, frame.eyeRightX, frame.eyeY))
        }
    }

    private suspend fun fromThing(photo: Bitmap, onDownloading: () -> Unit): MakeResult {
        val picture = photo.shrunkTo(THING_SIDE)
        val mask = vision.foregroundMask(picture.onWhite(), onDownloading)
            ?: return MakeResult.Failed(PhotoProblem.NO_CUTOUT)
        val share = mask.count { it > 0.5f } / mask.size.toFloat()
        if (share !in 0.02f..0.97f) return MakeResult.Failed(PhotoProblem.NOTHING_FOUND)
        return finish(picture.pixels(), mask, picture.width, picture.height, PhotoKind.THING, ::defaultEyes)
    }

    private fun fromCutOut(photo: Bitmap, pixels: IntArray): MakeResult {
        val mask = FloatArray(pixels.size) { (pixels[it] ushr 24) / 255f }
        return finish(pixels, mask, photo.width, photo.height, PhotoKind.STICKER, ::defaultEyes)
    }

    private fun finish(
        pixels: IntArray, mask: FloatArray, width: Int, height: Int, kind: PhotoKind, eyes: (Sprite) -> EyeLayout,
    ): MakeResult {
        val sprite = SpriteMaker.make(pixels, mask, width, height)
            ?: return MakeResult.Failed(PhotoProblem.NOTHING_FOUND)
        val layout = eyes(sprite)
        // Just below and between the eyes: skin or fur, not hair.
        val color = sprite.colorAround(
            (layout.leftX + layout.rightX) / 2f,
            max(layout.leftY, layout.rightY) + 8f,
            radius = 7f,
        )
        val bitmap = Bitmap.createBitmap(sprite.pixels, SpriteMaker.SIZE, SpriteMaker.SIZE, Bitmap.Config.ARGB_8888)
        // It is shown about six times smaller; mipmaps keep that from shimmering.
        bitmap.setHasMipMap(true)
        val blurry = kind != PhotoKind.STICKER && sharpness(pixels, width, height) < BLUR_LIMIT
        return MakeResult.Made(PhotoCharacter(bitmap, sprite.top, color, layout), kind, blurry)
    }

    private fun eyesOf(sprite: Sprite, e: FloatArray): EyeLayout {
        val leftX = sprite.toGridX(e[0])
        val rightX = sprite.toGridX(e[2])
        return EyeLayout(
            leftX, sprite.toGridY(e[1]), rightX, sprite.toGridY(e[3]),
            size = ((rightX - leftX) / GAP_PER_EYE_SIZE).coerceIn(PhotoCharacter.EYE_SIZES),
        )
    }

    private fun defaultEyes(sprite: Sprite) = EyeLayout(sprite.top + 38f)

    /** x, y of the left eye in the picture, then of the right one. [PhotoVision.findFace] guarantees both. */
    private fun Face.eyePoints(): FloatArray {
        val (left, right) = listOf(FaceLandmark.LEFT_EYE, FaceLandmark.RIGHT_EYE)
            .map { getLandmark(it)!!.position }
            .sortedBy { it.x }
        return floatArrayOf(left.x, left.y, right.x, right.y)
    }

    private fun Face.toHeadFrame(): HeadFrame {
        val (leftX, leftY, rightX, rightY) = eyePoints()
        return HeadFrame(boundingBox.width().toFloat(), boundingBox.bottom.toFloat(), leftX, leftY, rightX, rightY)
    }

    /** At least a twentieth of the picture is see-through: it was cut out already. */
    private fun isCutOut(pixels: IntArray) = pixels.count { it ushr 24 < 128 } > pixels.size / 20

    private fun draw(photo: Bitmap, matrix: Matrix, size: Int): Bitmap =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(photo, matrix, SMOOTH) }

    private fun Bitmap.onWhite(): Bitmap {
        val source = this
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            it.eraseColor(Color.WHITE)
            Canvas(it).drawBitmap(source, 0f, 0f, null)
        }
    }

    private fun Bitmap.shrunkTo(side: Int): Bitmap {
        val longest = max(width, height)
        if (longest <= side) return this
        return Bitmap.createScaledBitmap(this, max(1, width * side / longest), max(1, height * side / longest), true)
    }

    private fun Bitmap.pixels() = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

    companion object {
        /** The oval of the manual crop, as a share of its square. */
        const val OVAL_HALF_WIDTH = 0.38f
        const val OVAL_HALF_HEIGHT = 0.46f

        private const val MIN_FACE_PX = 100
        private const val THING_SIDE = 1024
        private const val BLUR_LIMIT = 12f
        
        /** Bigger than life: at 19 dp small eyes disappear. At this gap the two almost touch. */
        private const val GAP_PER_EYE_SIZE = 20f
        private val SMOOTH = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        /** Shared with the crop screen, so the result is exactly what was on screen. */
        fun cropMatrix(width: Int, height: Int, crop: ManualCrop, size: Int): Matrix {
            val scale = size / min(width, height).toFloat() * crop.zoom
            return Matrix().apply {
                postTranslate(-width / 2f, -height / 2f)
                postScale(scale, scale)
                postTranslate(size * (0.5f + crop.panX), size * (0.5f + crop.panY))
            }
        }
    }
}
