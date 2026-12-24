package com.ms.jhaanko.peek

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** An arm from the shoulder to the hand ([x], [y]), bent towards ([bendX], [bendY]). */
data class Arm(val bendX: Float, val bendY: Float, val x: Float, val y: Float)

data class Foot(val x: Float, val y: Float)

/** Where everything is in one frame, in figure coordinates (see [PeekCharacter]). */
data class BodyPose(
    val leftArm: Arm,
    val rightArm: Arm,
    val leftFoot: Foot = Foot(-17f, 14f),
    val rightFoot: Foot = Foot(17f, 14f),
    val shiftX: Float = 0f,
    val shiftY: Float = 0f,
    val rotation: Float = 0f,
    val mirrored: Boolean = false,
    /** Turns the figure and what it hangs from together, around the point of the icon at [swayX]. */
    val sway: Float = 0f,
    val swayX: Float = 0f,
)

/** Which side of the icon the figure uses, and how big it is compared to full size. */
data class Placement(val above: Boolean, val scale: Float)

/** Pure maths of the whole-body gestures. */
object Gestures {
    /** Smaller than this and nobody can see what the character is doing. */
    private const val SMALLEST_ABOVE = 0.65f
    const val BELOW = 0.85f

    /** From the hips to the soles. */
    const val SOLE = 24f

    /** How far the hips are above the icon while sitting on it, and below its edge while hugging it. */
    const val SIT_HIPS = 5f
    const val HUG_HIPS = 29f

    /**
     * On top of the icon if the figure fits between it and the edge of the screen, otherwise below it.
     * Most phones have no room above, so every gesture also works hanging from the icon.
     * [room] is that space, in figure units at full size. For [PeekStyle.TOP], [figureTop] is that of the visible part.
     */
    fun place(style: PeekStyle, figureTop: Float, halfWidth: Float, room: Float): Placement {
        val height = when (style) {
            PeekStyle.SWING -> return Placement(above = false, scale = BELOW)
            PeekStyle.TOP -> -figureTop
            PeekStyle.SLEEP -> halfWidth * 2
            PeekStyle.HUG -> -figureTop - HUG_HIPS
            PeekStyle.SIT, PeekStyle.GIFT -> -figureTop + SIT_HIPS
            else -> -figureTop + SOLE
        }
        val scale = (room / height).coerceAtMost(1f)
        return if (scale >= SMALLEST_ABOVE) Placement(true, scale) else Placement(false, BELOW)
    }

    fun poseAt(style: PeekStyle, ms: Float, above: Boolean = true): BodyPose = if (above) poseOnIcon(style, ms) else poseBelow(style, ms)

    /** Holding on with a hand, or on something that hangs from the icon. */
    private fun poseBelow(style: PeekStyle, ms: Float): BodyPose {
        val pose = poseOnIcon(style, ms)
        return when (style) {
            PeekStyle.WAVE, PeekStyle.PARTY -> {
                val kick = 8f * swing(ms, 1500f, 0.15f)
                pose.copy(
                    leftArm = Arm(-86f, -84f, -60f, -163f),
                    leftFoot = Foot(-20f + kick, 16f),
                    rightFoot = Foot(20f + kick, 16f),
                    rotation = 0f,
                    sway = 6f * swing(ms, 1500f),
                    swayX = -60f,
                )
            }
            PeekStyle.SIT -> pose.copy(
                leftArm = Arm(-62f, -28f, -66f, -56f),
                rightArm = Arm(62f, -28f, 66f, -56f),
                rotation = 0f,
                sway = 8f * swing(ms, 1800f),
            )
            PeekStyle.GIFT -> pose.copy(
                leftArm = Arm(-62f, -28f, -66f, -56f),
                rotation = 0f,
                sway = 8f * swing(ms, 1800f),
            )
            PeekStyle.SLEEP -> pose.copy(sway = 3f * swing(ms, 2400f))
            PeekStyle.RUN -> pose.copy(shiftX = pose.shiftX * 0.4f)
            else -> pose
        }
    }

    private fun poseOnIcon(style: PeekStyle, ms: Float): BodyPose = when (style) {
        PeekStyle.WAVE -> {
            val wave = swing(ms, 560f)
            BodyPose(Arm(-52f, -24f, -46f, -4f), Arm(66f, -34f, 74f + 9f * wave, -74f + 3f * abs(wave)), rotation = 2f * wave)
        }
        PeekStyle.PARTY -> {
            val wave = swing(ms, 1100f)
            BodyPose(Arm(-52f, -24f, -46f, -4f), Arm(66f, -34f, 82f + 6f * wave, -66f + 4f * abs(wave)), rotation = 2f * wave)
        }
        PeekStyle.GIFT -> poseOnIcon(PeekStyle.SIT, ms).copy(
            leftArm = Arm(-56f, -14f, -4f, 0f),
            rightArm = Arm(60f, -14f, 34f, -4f),
        )
        PeekStyle.DANCE -> {
            val beat = swing(ms, 900f)
            val left = (1f + beat) / 2f
            val right = 1f - left
            BodyPose(
                leftArm = Arm(-64f, -34f, -72f, mix(-6f, -74f, left)),
                rightArm = Arm(64f, -34f, 72f, mix(-6f, -74f, right)),
                leftFoot = Foot(mix(-14f, -40f, right), mix(14f, 2f, right)),
                rightFoot = Foot(mix(14f, 40f, left), mix(14f, 2f, left)),
                rotation = -10f * beat,
                shiftY = -7f * abs(swing(ms, 900f, 0.25f)),
            )
        }
        PeekStyle.SLEEP -> BodyPose(
            Arm(-40f, -40f, -34f, -14f), Arm(40f, -20f, 20f, -2f),
            Foot(-15f, 13f), Foot(15f, 13f),
            shiftY = -1.5f - 1.5f * swing(ms, 1800f),
            rotation = -84f,
        )
        PeekStyle.SWING -> {
            val sway = swing(ms, 1500f)
            val kick = 10f * swing(ms, 1500f, 0.15f)
            BodyPose(
                Arm(-86f, -84f, -60f, -163f), Arm(86f, -84f, 60f, -163f),
                Foot(-20f + kick, 16f), Foot(20f + kick, 16f),
                sway = 11f * sway,
            )
        }
        // The hands depend on the size of the icon, so the renderer places them.
        PeekStyle.HUG -> BodyPose(Arm(0f, 0f, 0f, 0f), Arm(0f, 0f, 0f, 0f), Foot(-20f, 50f), Foot(20f, 50f), rotation = 6f * swing(ms, 1700f))
        PeekStyle.RUN -> {
            val stride = swing(ms, 420f)
            BodyPose(
                leftArm = Arm(-50f, -30f, -58f + 14f * stride, -22f - 12f * stride),
                rightArm = Arm(50f, -26f, 60f + 8f * stride, -22f + 12f * stride),
                leftFoot = Foot(-2f - 34f * stride, 8f - 6f * abs(stride)),
                rightFoot = Foot(2f + 34f * stride, 8f - 6f * abs(stride)),
                shiftX = 42f * swing(ms, 2400f),
                shiftY = -5f * abs(stride),
                rotation = 9f,
                mirrored = cos(2 * PI * ms / 2400f) < 0,
            )
        }
        PeekStyle.SIT -> {
            val kick = swing(ms, 900f)
            BodyPose(
                Arm(-54f, -26f, -60f, -2f), Arm(54f, -26f, 60f, -2f),
                Foot(-42f - 4f * kick, 32f - 4f * kick), Foot(42f - 4f * kick, 32f + 4f * kick),
                rotation = 2f * kick,
            )
        }
        PeekStyle.TOP, PeekStyle.SIDE, PeekStyle.HANG -> error("$style shows only the head")
    }

    /** -1..1, once every [period] ms. */
    private fun swing(ms: Float, period: Float, offset: Float = 0f): Float = sin(2 * PI * (ms / period + offset)).toFloat()

    private fun mix(from: Float, to: Float, t: Float) = from + (to - from) * t
}
