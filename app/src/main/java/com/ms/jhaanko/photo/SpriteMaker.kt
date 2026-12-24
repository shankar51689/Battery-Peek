package com.ms.jhaanko.photo

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A finished sticker on the 100 x 100 character grid.
 * [toGridX] and [toGridY] turn a pixel of the input picture into a grid position.
 */
class Sprite(
    val pixels: IntArray,
    val top: Float,
    private val scale: Float,
    private val offsetX: Float,
    private val offsetY: Float,
) {
    fun toGridX(x: Float) = (x * scale + offsetX) / SpriteMaker.PX
    fun toGridY(y: Float) = (y * scale + offsetY) / SpriteMaker.PX

    /** Average colour around a grid point, or of the whole sticker when nothing is painted there. */
    fun colorAround(gridX: Float, gridY: Float, radius: Float): Int =
        average { x, y -> abs(x / SpriteMaker.PX - gridX) <= radius && abs(y / SpriteMaker.PX - gridY) <= radius }
            ?: average { _, _ -> true }
            ?: 0xFF8E9BFF.toInt()

    private inline fun average(accept: (Int, Int) -> Boolean): Int? {
        var r = 0L; var g = 0L; var b = 0L; var n = 0
        for (i in pixels.indices) {
            val c = pixels[i]
            if (c ushr 24 != 255 || c == SpriteMaker.INK || c == SpriteMaker.WHITE) continue
            if (!accept(i % SpriteMaker.SIZE, i / SpriteMaker.SIZE)) continue
            r += c shr 16 and 255; g += c shr 8 and 255; b += c and 255; n++
        }
        if (n == 0) return null
        return (255 shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }
}

/**
 * Turns a cut-out into a sticker that still reads at about 19 dp: flat painted colours,
 * a thick dark outline and a white border. Plain Kotlin, so it runs in unit tests.
 */
object SpriteMaker {
    const val SIZE = 384

    /** Sprite pixels per grid unit. */
    const val PX = SIZE / 100f
    const val INK = 0xFF1B1F3B.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()

    private const val OUTLINE = 2.6f * PX
    private const val BORDER = 2f * PX
    private const val MARGIN = OUTLINE + BORDER + 2f
    private const val SMOOTHING_RADIUS = 4

    /** @param mask 0..1 per pixel, 1 = keep. Returns null when there is nothing useful to keep. */
    fun make(colors: IntArray, mask: FloatArray, width: Int, height: Int): Sprite? {
        val kept = keepLargestPart(mask, width, height)
        var left = width; var top = height; var right = -1; var bottom = -1
        for (y in 0 until height) for (x in 0 until width) if (kept[y * width + x] > 0.5f) {
            left = min(left, x); right = max(right, x); top = min(top, y); bottom = max(bottom, y)
        }
        val boxWidth = right - left + 1
        val boxHeight = bottom - top + 1
        if (boxWidth < 16 || boxHeight < 16) return null

        val scale = (SIZE - 2 * MARGIN) / max(boxWidth, boxHeight)
        val offsetX = (SIZE - boxWidth * scale) / 2f - left * scale
        val offsetY = MARGIN - top * scale

        val alpha = FloatArray(SIZE * SIZE)
        val scaled = resample(colors, kept, width, height, scale, offsetX, offsetY, alpha)
        val painted = paint(scaled, alpha)
        val pixels = addOutline(painted, alpha)
        val firstRow = pixels.indexOfFirst { it ushr 24 > 127 } / SIZE
        return Sprite(pixels, firstRow / PX, scale, offsetX, offsetY)
    }

    /** Removes islands such as a bit of another person at the edge. */
    private fun keepLargestPart(mask: FloatArray, width: Int, height: Int): FloatArray {
        val label = IntArray(width * height)
        val queue = IntArray(width * height)
        var best = 0; var bestSize = 0; var current = 0
        for (start in label.indices) {
            if (label[start] != 0 || mask[start] <= 0.5f) continue
            current++
            var head = 0; var tail = 0
            queue[tail++] = start; label[start] = current
            while (head < tail) {
                val i = queue[head++]
                val x = i % width
                fun visit(n: Int) {
                    if (label[n] == 0 && mask[n] > 0.5f) { label[n] = current; queue[tail++] = n }
                }
                if (x > 0) visit(i - 1)
                if (x < width - 1) visit(i + 1)
                if (i >= width) visit(i - width)
                if (i < width * (height - 1)) visit(i + width)
            }
            if (tail > bestSize) { bestSize = tail; best = current }
        }
        // Soft edge pixels have no label of their own; they matter only next to the kept part.
        return FloatArray(mask.size) { i -> if (label[i] == best && best != 0 || label[i] == 0) mask[i] else 0f }
    }

    /** Scales into the sprite, averaging when shrinking so the result is not jagged. */
    private fun resample(
        colors: IntArray, mask: FloatArray, width: Int, height: Int,
        scale: Float, offsetX: Float, offsetY: Float, alphaOut: FloatArray,
    ): IntArray {
        val samples = ceil(1f / scale).toInt().coerceIn(1, 6)
        val out = IntArray(SIZE * SIZE)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            var r = 0f; var g = 0f; var b = 0f; var a = 0f
            for (sy in 0 until samples) for (sx in 0 until samples) {
                val u = (x + (sx + 0.5f) / samples - offsetX) / scale
                val v = (y + (sy + 0.5f) / samples - offsetY) / scale
                if (u < 0 || v < 0 || u >= width || v >= height) continue
                val i = v.toInt() * width + u.toInt()
                val m = mask[i]
                val c = colors[i]
                r += m * (c shr 16 and 255); g += m * (c shr 8 and 255); b += m * (c and 255); a += m
            }
            if (a > 0f) out[y * SIZE + x] = argb(r / a, g / a, b / a)
            val coverage = a / (samples * samples)
            val t = ((coverage - 0.3f) / 0.4f).coerceIn(0f, 1f)
            alphaOut[y * SIZE + x] = t * t * (3f - 2f * t)
        }
        return out
    }

    /**
     * Kuwahara filter: every pixel takes the average of its calmest neighbouring square, which turns
     * skin and fur into flat patches with crisp edges. Then colours and contrast are pushed.
     */
    private fun paint(colors: IntArray, alpha: FloatArray): IntArray {
        val radius = SMOOTHING_RADIUS
        val out = IntArray(colors.size)
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val i = y * SIZE + x
            if (alpha[i] <= 0f) continue
            var bestVariance = Float.MAX_VALUE
            var bestR = (colors[i] shr 16 and 255).toFloat()
            var bestG = (colors[i] shr 8 and 255).toFloat()
            var bestB = (colors[i] and 255).toFloat()
            for (quadrant in 0..3) {
                val x0 = if (quadrant and 1 == 0) x - radius else x
                val y0 = if (quadrant and 2 == 0) y - radius else y
                var r = 0f; var g = 0f; var b = 0f; var l = 0f; var l2 = 0f; var n = 0
                for (py in max(0, y0)..min(SIZE - 1, y0 + radius)) for (px in max(0, x0)..min(SIZE - 1, x0 + radius)) {
                    val j = py * SIZE + px
                    if (alpha[j] < 0.5f) continue
                    val c = colors[j]
                    val cr = c shr 16 and 255; val cg = c shr 8 and 255; val cb = c and 255
                    val lum = luminance(cr.toFloat(), cg.toFloat(), cb.toFloat())
                    r += cr; g += cg; b += cb; l += lum; l2 += lum * lum; n++
                }
                // A tiny patch at the rim is always "calm", so it must not win.
                if (n < 8) continue
                val variance = l2 / n - (l / n) * (l / n)
                if (variance < bestVariance) {
                    bestVariance = variance; bestR = r / n; bestG = g / n; bestB = b / n
                }
            }
            val lum = luminance(bestR, bestG, bestB)
            fun push(c: Float) = (lum + (c - lum) * SATURATION - 128f) * CONTRAST + 128f + BRIGHTEN
            out[i] = argb(push(bestR), push(bestG), push(bestB))
        }
        return out
    }

    private fun addOutline(colors: IntArray, alpha: FloatArray): IntArray {
        val distance = distanceToContent(alpha)
        return IntArray(SIZE * SIZE) { i ->
            // Half a pixel of fade on every edge keeps them smooth.
            val ink = (OUTLINE - distance[i] + 0.5f).coerceIn(0f, 1f)
            val edge = (OUTLINE + BORDER - distance[i] + 0.5f).coerceIn(0f, 1f)
            if (edge <= 0f) {
                0
            } else {
                val base = mix(WHITE, INK, ink)
                (mix(base, colors[i], alpha[i]) and 0xFFFFFF) or ((edge * 255f).toInt() shl 24)
            }
        }
    }

    /** Two-pass chamfer distance, in pixels, to the nearest kept pixel. */
    private fun distanceToContent(alpha: FloatArray): FloatArray {
        val far = SIZE * 2f
        val diagonal = sqrt(2f)
        val d = FloatArray(alpha.size) { if (alpha[it] >= 0.5f) 0f else far }
        fun relax(i: Int, x: Int, y: Int, dx: Int, dy: Int) {
            val nx = x + dx; val ny = y + dy
            if (nx !in 0 until SIZE || ny !in 0 until SIZE) return
            d[i] = min(d[i], d[ny * SIZE + nx] + if (dx != 0 && dy != 0) diagonal else 1f)
        }
        for (y in 0 until SIZE) for (x in 0 until SIZE) {
            val i = y * SIZE + x
            relax(i, x, y, -1, 0); relax(i, x, y, 0, -1); relax(i, x, y, -1, -1); relax(i, x, y, 1, -1)
        }
        for (y in SIZE - 1 downTo 0) for (x in SIZE - 1 downTo 0) {
            val i = y * SIZE + x
            relax(i, x, y, 1, 0); relax(i, x, y, 0, 1); relax(i, x, y, 1, 1); relax(i, x, y, -1, 1)
        }
        return d
    }

    private fun luminance(r: Float, g: Float, b: Float) = 0.299f * r + 0.587f * g + 0.114f * b

    private fun mix(from: Int, to: Int, t: Float): Int {
        fun channel(shift: Int): Float {
            val a = from shr shift and 255
            return a + ((to shr shift and 255) - a) * t
        }
        return argb(channel(16), channel(8), channel(0))
    }

    private fun argb(r: Float, g: Float, b: Float) = (255 shl 24) or
        (r.toInt().coerceIn(0, 255) shl 16) or (g.toInt().coerceIn(0, 255) shl 8) or b.toInt().coerceIn(0, 255)

    private const val SATURATION = 1.35f
    private const val CONTRAST = 1.12f
    private const val BRIGHTEN = 10f
}

/** Variance of the Laplacian: low for blurry pictures. */
fun sharpness(colors: IntArray, width: Int, height: Int): Float {
    fun lum(x: Int, y: Int): Int {
        val c = colors[y * width + x]
        return ((c shr 16 and 255) * 77 + (c shr 8 and 255) * 150 + (c and 255) * 29) shr 8
    }
    var sum = 0.0; var squares = 0.0; var n = 0
    for (y in 1 until height - 1) for (x in 1 until width - 1) {
        val v = 4 * lum(x, y) - lum(x - 1, y) - lum(x + 1, y) - lum(x, y - 1) - lum(x, y + 1)
        sum += v; squares += v.toDouble() * v; n++
    }
    if (n == 0) return 0f
    val mean = sum / n
    return (squares / n - mean * mean).toFloat()
}
