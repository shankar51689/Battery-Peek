package com.ms.jhaanko.peek

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.PathParser

enum class CharacterId(val displayName: String) {
    BILLU("Billu"),
    PANDA("Panda"),
    MENDU("Mendu"),
    MIRCHI("Mirchi"),
    BHOOTU("Bhootu"),
    CHAI("Chai"),
    SAMOSA("Samosa"),
    ROBO("Robo"),
}

/** Where the eyes sit on the grid. [size] 1 is the size used by the first built-in characters. */
data class EyeLayout(
    val leftX: Float,
    val leftY: Float,
    val rightX: Float,
    val rightY: Float,
    val size: Float = 1f,
) {
    constructor(y: Float) : this(37f, y, 63f, y)
}

/**
 * Anything that can peek. There are two coordinate systems:
 * - the grid: 100 x 100, holds just the head. Photos are drawn on it.
 * - the figure: a whole body whose hips are at (0, 0) and whose head is above, around (0, -85).
 *
 * [PeekRenderer] converts between them and adds arms and legs, so every character can do every gesture.
 */
sealed interface PeekCharacter {
    /** Highest painted point on the grid. */
    val top: Float

    /** Grid units that must stick out for the eyes to be visible. */
    val reveal: Float

    /** Arms, legs and paws. */
    val limbColor: Int

    val hat: HatSpot
}

/** A picture of a head. Real eyes underneath must be covered when the character closes its own. */
interface PictureCharacter : PeekCharacter {
    val eyes: EyeLayout

    /** Eyelids. */
    val color: Int
    override val limbColor: Int get() = color
    override val hat: HatSpot get() = HatSpot(0f, Figure.fromGridY(top) + 14f, size = 1.15f, tilt = 6f)

    fun draw(canvas: Canvas)
}

/** One painted shape of a [DrawnCharacter]. */
class Shape(val path: Path, val paint: Paint)

/** Part of the figure that fills a round button. */
class PortraitBox(val left: Float, val top: Float, val size: Float)

/** A character painted from shapes, in figure coordinates. */
class DrawnCharacter internal constructor(
    look: Look,
    /** What the sticker edge follows. */
    val silhouette: Path,
    val head: List<Shape>,
    /** Empty when head and body are one piece. */
    val torso: List<Shape>,
    val steam: Shape?,
) : PeekCharacter {
    override val limbColor: Int = look.limb
    val face: FaceLayout = look.face
    val hasLegs: Boolean = look.hasLegs
    val hasTail: Boolean = look.hasTail
    val portrait: PortraitBox = look.portrait
    val figureTop: Float = look.top
    val halfWidth: Float = look.halfWidth
    override val hat: HatSpot = look.hat

    override val top: Float = Figure.toGridY(figureTop)
    override val reveal: Float = Figure.toGridY(PEEK_LINE) - top

    private companion object {
        /** Just below the eyes, through the mouth. */
        const val PEEK_LINE = -53f
    }
}

/** How the head on the grid and the head of the figure relate. */
internal object Figure {
    const val HEAD_SCALE = 0.86f
    private const val CHIN = -36f
    private const val CHIN_ON_GRID = 92f
    const val GRID_ORIGIN_X = 50f
    const val GRID_ORIGIN_Y = CHIN_ON_GRID - CHIN * HEAD_SCALE

    fun toGridY(y: Float): Float = GRID_ORIGIN_Y + y * HEAD_SCALE
    fun fromGridY(y: Float): Float = (y - GRID_ORIGIN_Y) / HEAD_SCALE
}

class FaceLayout(
    val eyeX: Float,
    val eyeY: Float,
    val mouthY: Float = eyeY + 17f,
    val blushY: Float? = eyeY + 15f,
    val ink: Int = INK,
    /** Closed eyes need a light line on dark patches. */
    val closedInk: Int = ink,
    val nose: Int? = null,
    /** Glowing eyes have no highlights, and a screen shows a line for a mouth. */
    val screen: Boolean = false,
)

internal class Look(
    val limb: Int,
    val face: FaceLayout,
    val top: Float,
    val halfWidth: Float,
    val portrait: PortraitBox = PortraitBox(-74f, -160f, 148f),
    val hasLegs: Boolean = true,
    val hasTail: Boolean = false,
    val hat: HatSpot = HatSpot(2f, -126f),
)

internal const val INK = 0xFF1D1838.toInt()
internal const val WHITE = 0xFFFFFFFF.toInt()

private val characters = mutableMapOf<CharacterId, PeekCharacter>()

/** Call from the main thread only. */
fun builtInCharacter(id: CharacterId): PeekCharacter = characters.getOrPut(id) {
    when (id) {
        CharacterId.BILLU -> billu()
        CharacterId.PANDA -> panda()
        CharacterId.MENDU -> mendu()
        CharacterId.MIRCHI -> mirchi()
        CharacterId.BHOOTU -> bhootu()
        CharacterId.CHAI -> chai()
        CharacterId.SAMOSA -> samosa()
        CharacterId.ROBO -> robo()
    }
}

/** Collects shapes back to front. [light], [base] and [dark] shade everything drawn with [body]. */
private class Sketch(private val light: Int, private val base: Int, private val dark: Int) {
    private val shapes = mutableListOf<Shape>()
    private val silhouette = Path()
    private var steam: Shape? = null

    fun path(data: String): Path = PathParser.createPathFromPathData(data)

    fun oval(cx: Float, cy: Float, rx: Float, ry: Float, tilt: Float = 0f) = Path().apply {
        addOval(cx - rx, cy - ry, cx + rx, cy + ry, Path.Direction.CW)
        if (tilt != 0f) transform(Matrix().apply { setRotate(tilt, cx, cy) })
    }

    fun box(l: Float, t: Float, r: Float, b: Float, radius: Float) =
        Path().apply { addRoundRect(l, t, r, b, radius, radius, Path.Direction.CW) }

    fun body(path: Path) = add(path, shaded(path), outer = true)
    fun part(path: Path, color: Int) = add(path, filled(color), outer = true)
    fun detail(path: Path, color: Int) = add(path, filled(color), outer = false)
    fun line(data: String, color: Int, width: Float) = add(path(data), stroked(color, width), outer = false)
    fun shine(cx: Float, cy: Float, tilt: Float) = detail(oval(cx, cy, 15f, 7f, tilt), 0x80FFFFFF.toInt())
    fun steam(data: String) {
        steam = Shape(path(data), stroked(0xBFFFFFFF.toInt(), 6f))
    }

    private fun add(path: Path, paint: Paint, outer: Boolean) {
        shapes += Shape(path, paint)
        if (outer) silhouette.addPath(path)
    }

    fun build(look: Look, separateBody: Boolean = true): DrawnCharacter {
        val torso = if (separateBody) {
            val belly = oval(0f, -20f, 33f, 29f)
            listOf(Shape(belly, shaded(belly)), Shape(oval(0f, -14f, 19f, 18f), filled(0x59FFFFFF)))
        } else {
            emptyList()
        }
        return DrawnCharacter(look, silhouette, shapes, torso, steam)
    }

    private fun filled(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun stroked(color: Int, width: Float) = filled(color).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        strokeWidth = width
    }

    /** Lit from the top left. */
    private fun shaded(path: Path): Paint {
        val box = RectF()
        @Suppress("DEPRECATION") // The replacement without the flag needs API 35.
        path.computeBounds(box, true)
        val gradient = RadialGradient(
            0.35f, 0.25f, 0.85f, intArrayOf(light, base, dark), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
        )
        gradient.setLocalMatrix(
            Matrix().apply {
                setScale(box.width(), box.height())
                postTranslate(box.left, box.top)
            },
        )
        return filled(base).apply { shader = gradient }
    }
}

private fun color(rgb: Long): Int = (0xFF000000 or rgb).toInt()

private fun billu() = Sketch(color(0xC3C8FF), color(0x8F98FF), color(0x6468E0)).run {
    part(path("M-50 -92L-46 -139Q-44 -146 -37 -141L-12 -121ZM50 -92L46 -139Q44 -146 37 -141L12 -121Z"), color(0x8F98FF))
    detail(path("M-41 -110L-39 -130L-23 -119ZM41 -110L39 -130L23 -119Z"), color(0xFFA9C4))
    body(oval(0f, -84f, 56f, 45f))
    line("M-7 -128L-7 -113M7 -128L7 -113M-18 -124L-18 -115M18 -124L18 -115", color(0x6468E0), 5f)
    line("M-50 -70L-67 -74M-50 -61L-66 -57M50 -70L67 -74M50 -61L66 -57", INK, 2.6f)
    shine(-33f, -111f, -28f)
    build(
        Look(
            limb = color(0x7A81F4), top = -143f, halfWidth = 57f, hasTail = true, hat = HatSpot(4f, -124f),
            face = FaceLayout(23f, -80f, nose = color(0xFF7FA6)),
        ),
    )
}

private fun panda() = Sketch(WHITE, color(0xF4F3FA), color(0xC9C6DE)).run {
    val black = color(0x2B2745)
    part(oval(-40f, -122f, 18f, 18f), black)
    part(oval(40f, -122f, 18f, 18f), black)
    body(oval(0f, -84f, 57f, 47f))
    detail(oval(-25f, -81f, 17f, 21f, 24f), black)
    detail(oval(25f, -81f, 17f, 21f, -24f), black)
    build(
        Look(
            limb = black, top = -140f, halfWidth = 57f,
            face = FaceLayout(23f, -82f, closedInk = WHITE, nose = INK),
        ),
    )
}

private fun mendu() = Sketch(color(0xB9F27C), color(0x6FD04A), color(0x36A03A)).run {
    body(oval(-29f, -116f, 21f, 21f))
    body(oval(29f, -116f, 21f, 21f))
    body(oval(0f, -80f, 58f, 40f))
    detail(oval(-29f, -117f, 16f, 16f), WHITE)
    detail(oval(29f, -117f, 16f, 16f), WHITE)
    build(
        Look(
            limb = color(0x54BE42), top = -137f, halfWidth = 58f, hat = HatSpot(2f, -133f, size = 0.72f, tilt = 6f),
            face = FaceLayout(29f, -117f, mouthY = -80f, blushY = -84f),
        ),
    )
}

private fun mirchi() = Sketch(color(0xFF8A6B), color(0xF0352F), color(0xB8142B)).run {
    body(path("M-50 -92Q-50 -136 0 -136Q50 -136 50 -92Q50 -40 26 -10Q14 6 -8 8Q-30 -10 -42 -48Q-50 -70 -50 -92Z"))
    line("M0 -138Q-2 -156 14 -160", color(0x2E8A3A), 10f)
    part(
        path("M-46 -112Q-34 -142 0 -140Q34 -142 46 -112Q34 -122 24 -110Q12 -124 0 -110Q-12 -124 -24 -110Q-34 -122 -46 -112Z"),
        color(0x3FA845),
    )
    shine(-38f, -94f, -70f)
    build(
        Look(
            limb = color(0xB8142B), top = -165f, halfWidth = 50f, face = FaceLayout(23f, -84f),
            portrait = PortraitBox(-90f, -166f, 180f), hat = HatSpot(2f, -134f),
        ),
        separateBody = false,
    )
}

private fun bhootu() = Sketch(WHITE, color(0xEDE9FF), color(0xB9ADF0)).run {
    body(path("M-50 -88C-50 -155 50 -155 50 -88L54 4Q41 20 27 6Q14 22 0 8Q-14 22 -27 6Q-41 20 -54 4Z"))
    build(
        Look(
            limb = color(0xB9ADF0), top = -138f, halfWidth = 50f, hasLegs = false, face = FaceLayout(23f, -84f),
            portrait = PortraitBox(-88f, -150f, 176f), hat = HatSpot(4f, -130f),
        ),
        separateBody = false,
    )
}

private fun chai() = Sketch(color(0xF0A878), color(0xD27545), color(0x9C4A25)).run {
    steam("M-16 -146Q-25 -155 -16 -164Q-7 -173 -16 -181M14 -146Q5 -155 14 -164Q23 -173 14 -181")
    body(path("M-56 -124L-44 -48Q-40 -34 0 -34Q40 -34 44 -48L56 -124Z"))
    part(oval(0f, -125f, 57f, 15f), color(0xF0A878))
    detail(oval(0f, -124f, 47f, 10f), color(0x8A4A22))
    detail(oval(-12f, -126f, 18f, 3.5f), color(0xC98A55))
    line("M-51 -103Q0 -88 51 -103", 0x999C4A25.toInt(), 4f)
    build(
        Look(
            limb = color(0x9C4A25), top = -140f, halfWidth = 57f, face = FaceLayout(23f, -80f),
            portrait = PortraitBox(-82f, -186f, 164f), hat = HatSpot(20f, -134f, size = 0.95f, tilt = 14f),
        ),
    )
}

private fun samosa() = Sketch(color(0xFFD88A), color(0xF5AB3C), color(0xCC7718)).run {
    body(path("M0 -150Q13 -150 21 -134L62 -58Q70 -38 48 -35Q0 -28 -48 -35Q-70 -38 -62 -58L-21 -134Q-13 -150 0 -150Z"))
    line("M3 -140Q12 -122 -3 -106", color(0xCC7718), 5f)
    line("M-50 -44L-45 -37M-34 -42L-30 -35M34 -42L30 -35M50 -44L45 -37", color(0xCC7718), 4f)
    shine(-27f, -108f, -62f)
    build(
        Look(limb = color(0xCC7718), top = -150f, halfWidth = 64f, face = FaceLayout(20f, -74f), hat = HatSpot(2f, -134f, size = 0.82f, tilt = 6f)),
    )
}

private fun robo() = Sketch(color(0xA5F5E8), color(0x3DD6C0), color(0x159A8C)).run {
    val dark = color(0x159A8C)
    line("M0 -128L0 -144", dark, 6f)
    part(oval(0f, -149f, 9f, 9f), color(0xFF6A4D))
    part(box(-66f, -98f, -50f, -66f, 7f), dark)
    part(box(50f, -98f, 66f, -66f, 7f), dark)
    body(box(-56f, -129f, 56f, -39f, 30f))
    detail(box(-43f, -113f, 43f, -51f, 21f), color(0x13274F))
    shine(-35f, -121f, -12f)
    build(
        Look(
            limb = dark, top = -158f, halfWidth = 66f,
            face = FaceLayout(23f, -82f, blushY = null, ink = color(0x7DFFF0), screen = true),
        ),
    )
}
