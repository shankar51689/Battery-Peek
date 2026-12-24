package com.ms.jhaanko.peek

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.PathParser
import androidx.core.graphics.withSave

/**
 * Draws a character playing around [draw]'s `icon` rectangle.
 * Used by both the status bar overlay and the Compose preview, so they always look the same.
 * The system draws the battery icon on top of the overlay, so nothing may ever be in front of it.
 *
 * Holds Paint objects, so use one instance per view and only on the main thread.
 */
class PeekRenderer {
    private enum class Expression { OPEN, BLINK, JOY, WINK, ASLEEP, DROWSY, FAINTED, AMAZED }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val facePath = Path()
    private val limbPath = Path()
    private val iconPath = Path()
    private val art = FestivalArt()
    private val note = PathParser.createPathFromPathData("M6 0L6 -24Q16 -20 16 -10")
    private val heart = PathParser.createPathFromPathData("M0 12C-24 -6 -14 -22 0 -10C14 -22 24 -6 0 12Z")
    private val star = PathParser.createPathFromPathData("M0 -17Q2.5 -2.5 17 0Q2.5 2.5 0 17Q-2.5 2.5 -17 0Q-2.5 -2.5 0 -17Z")
    private val zed = PathParser.createPathFromPathData("M-6 -7L6 -7L-6 7L6 7")

    /**
     * @param unit pixels per unit, i.e. a head is about `100 * unit` pixels wide.
     * @param elapsedMs normalised time since the character started to come out.
     * @param roomAbove pixels between the icon and the top of the screen.
     * @param sticker adds an edge that keeps the character visible on any wallpaper.
     * @param festival puts on a hat and hangs up decorations.
     * @param cutMargin extra pixels hidden around the icon, so nothing tints its soft edges.
     */
    fun draw(
        canvas: Canvas,
        icon: RectF,
        unit: Float,
        character: PeekCharacter,
        style: PeekStyle,
        elapsedMs: Float,
        pose: PeekPose,
        mood: Mood,
        roomAbove: Float = Float.POSITIVE_INFINITY,
        sticker: Boolean = false,
        cutMargin: Float = 0f,
        festival: Festival? = null,
    ) {
        if (pose.reveal <= 0f || unit <= 0f) return
        canvas.withSave {
            // Battery icons are often see-through: an outline, plain text, or a pill whose empty part
            // is translucent. Cutting the whole capsule out keeps the hidden part really hidden.
            val radius = icon.height() / 2f + cutMargin
            iconPath.rewind()
            iconPath.addRoundRect(
                icon.left - cutMargin,
                icon.top - cutMargin,
                icon.right + cutMargin,
                icon.bottom + cutMargin,
                radius,
                radius,
                Path.Direction.CW,
            )
            clipOutPath(iconPath)
            val place = place(style, character, roomAbove / unit, festival)
            if (style.isGesture) {
                drawGesture(this, icon, unit, character, style, elapsedMs, pose, mood, place, sticker, festival)
            } else {
                // A head without room on top looks out below instead.
                val shown = if (style == PeekStyle.TOP && !place.above) PeekStyle.HANG else style
                val size = if (shown == PeekStyle.TOP) unit * place.scale else unit
                drawPeek(this, icon, size, character, shown, pose, mood, sticker, festival)
            }
        }
    }

    /** The whole character, not peeking. Used for the picker. */
    fun drawPortrait(canvas: Canvas, sizePx: Float, character: PeekCharacter, festival: Festival? = null) {
        canvas.withSave {
            when (character) {
                is PictureCharacter -> {
                    val space = if (festival == null) 0f else character.hatOnGrid(festival)
                    scale(sizePx / (100f + space), sizePx / (100f + space))
                    translate(space / 2f, space)
                    drawHeadOnGrid(this, character, Expression.OPEN, 0f, sticker = false, festival)
                }
                is DrawnCharacter -> {
                    val box = character.portrait
                    val bottom = box.top + box.size
                    val top = if (festival == null) box.top else minOf(box.top, character.figureTop - character.hatExtra(festival) - 6f)
                    val size = bottom - top
                    scale(sizePx / size, sizePx / size)
                    translate(size / 2f - (box.left + box.size / 2f), -top)
                    drawHead(this, character, Expression.OPEN, 0f, sticker = false, festival)
                }
            }
        }
    }

    // ---- Only the head -------------------------------------------------------------------------

    private fun drawPeek(
        canvas: Canvas, icon: RectF, unit: Float, character: PeekCharacter, style: PeekStyle,
        pose: PeekPose, mood: Mood, sticker: Boolean, festival: Festival?,
    ) {
        canvas.translate(icon.centerX(), icon.centerY())
        canvas.rotate(style.angle)
        val sideways = style == PeekStyle.SIDE
        val edge = (if (sideways) icon.width() else icon.height()) / 2f
        val halfIcon = (if (sideways) icon.height() else icon.width()) / 2f
        val far = REACH * 2 * unit + icon.width()
        // Sideways, only the space around the rounded end may be painted, not above and below the icon.
        canvas.clipRect(-far, -far, far, if (sideways) -(edge - halfIcon).coerceAtLeast(0f) else 0f)

        // The head is taller than the icon, so from the side its ears would stick out before the face.
        // Start small enough to fit behind the icon and grow to full size on the way out.
        val scale = if (sideways) sidewaysUnit(unit, icon.height(), pose.reveal) else unit
        // A hat sticks out further than the head, and must be hidden at first too.
        val hat = character.hatOnGrid(festival)
        val visible = (character.reveal + hat + if (sideways) SIDE_EXTRA else 0f) * pose.reveal
        canvas.withSave {
            translate(-50f * scale, -edge - visible * scale - (character.top - hat) * scale)
            scale(scale, scale)
            drawHeadOnGrid(this, character, expression(style, pose, mood), pose.gaze, sticker, festival)
        }
        // Paws need an edge to hold, so skip them when the icon is narrower than the grip.
        if (halfIcon >= PAW_OUTER * unit) {
            canvas.translate(0f, -edge)
            canvas.scale(unit, unit)
            val out = pose.reveal.coerceAtMost(1f)
            for (side in SIDES) {
                limbPath.rewind()
                limbPath.moveTo(side * PAW_X, 6f)
                limbPath.lineTo(side * PAW_X, 6f - 9f * out)
                if (sticker) drawEdge(canvas, limbPath, PAW_WIDTH)
                drawLimb(canvas, character.limbColor, PAW_WIDTH)
            }
        }
    }

    private fun sidewaysUnit(full: Float, iconHeight: Float, reveal: Float): Float {
        val hidden = minOf(full, iconHeight / HEAD_WIDTH)
        val t = reveal.coerceIn(0f, 1f)
        return hidden + (full - hidden) * t * t
    }

    // ---- Whole body ----------------------------------------------------------------------------

    private fun drawGesture(
        canvas: Canvas, icon: RectF, unit: Float, character: PeekCharacter, style: PeekStyle, elapsedMs: Float,
        pose: PeekPose, mood: Mood, place: Placement, sticker: Boolean,
        festival: Festival?,
    ) {
        val scale = unit * place.scale
        val halfIcon = icon.width() / 2f / scale
        var body = Gestures.poseAt(style, elapsedMs, place.above)
        // Leave room for the hat between the icon and the head.
        val drop = if (festival != null && !place.above && style != PeekStyle.SLEEP) HAT_DROP else 0f
        if (style == PeekStyle.HUG) body = body.hugging(halfIcon, icon.height() / scale, place.above, drop)
        if (!place.above && style in HANDS_ON_ICON) {
            body = body.copy(
                leftArm = body.leftArm.reachUp(drop),
                rightArm = if (style == PeekStyle.SWING) body.rightArm.reachUp(drop) else body.rightArm,
            )
        }
        val face = expression(style, pose, mood)

        canvas.translate(icon.centerX(), if (place.above) icon.top else icon.bottom)
        canvas.scale(scale, scale)

        val half = character.halfWidth()
        val sleeping = style == PeekStyle.SLEEP
        val baseX = if (sleeping) SLEEP_X else 0f
        val baseY = when {
            sleeping && place.above -> -(half - SLEEP_LIFT)
            sleeping -> half + SLEEP_LIFT + 6f
            !place.above -> HANG_HIPS + drop
            style.sits -> -Gestures.SIT_HIPS
            style == PeekStyle.HUG -> Gestures.HUG_HIPS
            else -> -Gestures.SOLE
        }
        val hidden = (1f - pose.reveal) * if (sleeping) 2.4f * half else FIGURE_HEIGHT + if (festival != null) HAT_DROP else 0f
        val baseline = baseY + if (place.above) hidden else -hidden

        fun Canvas.toFigure() {
            translate(baseX + body.shiftX, baseline + body.shiftY)
            if (style != PeekStyle.HUG) rotate(body.rotation)
            if (body.mirrored) scale(-1f, 1f)
        }

        canvas.withSave {
            // Come out from behind the icon, not from thin air next to it.
            // Once out, hands and ropes also show next to the rounded ends.
            val from = if (pose.reveal > 0.8f) -icon.height() / 2f / scale else 0f
            if (place.above) clipRect(-FAR, -FAR, FAR, 0f) else clipRect(-FAR, from, FAR, FAR)
            rotate(body.sway, body.swayX, -12f)
            val prop = if (place.above) null else Prop.of(style)
            if (prop != null) drawProp(this, prop, baseline, halfIcon, sticker, festival)
            withSave {
                toFigure()
                val raised = style == PeekStyle.GIFT || !place.above && style in HANDS_ON_ICON
                drawFigure(this, character, body, style, face, pose.gaze, raised, sticker, festival)
                drawHeld(this, style, body, elapsedMs, sticker)
            }
            if (prop == Prop.HAMMOCK) drawCloth(this, baseline, sticker, festival)
        }
        if (style == PeekStyle.HUG && pose.reveal > 0.8f) {
            // Arms around the ends of the icon, and feet below it when the head is above.
            canvas.withSave {
                if (place.above) clipRect(-FAR, 0f, FAR, FAR) else clipRect(-FAR, -FAR, FAR, 1f)
                toFigure()
                for (edge in if (sticker) EDGE_THEN_FILL else FILL_ONLY) {
                    if (place.above) drawLegs(this, character, body, sitting = false, edge)
                    drawArms(this, character, body, edge)
                }
            }
        }
        if (festival == Festival.CHRISTMAS) {
            canvas.withSave {
                val edge = if (place.above) icon.height() / scale else 0f
                translate(0f, edge - 34f * (1f - pose.reveal.coerceAtMost(1f)))
                art.drawLights(this, halfIcon, elapsedMs, sticker)
            }
        }
        if (pose.reveal >= 1f) drawExtras(canvas, style, place.above, baseY, elapsedMs, sticker)
    }

    private val PeekStyle.sits get() = this == PeekStyle.SIT || this == PeekStyle.GIFT

    private fun Arm.reachUp(by: Float) = copy(bendY = bendY - by / 2f, y = y - by)

    /** What a figure has in its hand. */
    private fun drawHeld(canvas: Canvas, style: PeekStyle, body: BodyPose, ms: Float, sticker: Boolean) = canvas.withSave {
        when (style) {
            PeekStyle.GIFT -> {
                translate(16f, -8f)
                if (sticker) drawEdge(this, art.gift, 0f)
                art.drawGift(this)
            }
            PeekStyle.PARTY -> {
                translate(body.rightArm.x, body.rightArm.y)
                if (sticker) art.drawSparkler(this, ms, edge = true)
                art.drawSparkler(this, ms, edge = false)
            }
            else -> Unit
        }
    }

    /** What a figure without room on top of the icon stands, sits or lies on. It hangs from the icon. */
    private enum class Prop(val boardY: Float) {
        STAGE(Gestures.SOLE + 7f), SEAT(16f), HAMMOCK(0f);

        companion object {
            fun of(style: PeekStyle) = when (style) {
                PeekStyle.DANCE, PeekStyle.RUN -> STAGE
                PeekStyle.SIT, PeekStyle.GIFT -> SEAT
                PeekStyle.SLEEP -> HAMMOCK
                else -> null
            }
        }
    }

    /** The part behind the figure, whose hips are [hipsY] below the icon. */
    private fun drawProp(canvas: Canvas, prop: Prop, hipsY: Float, halfIcon: Float, sticker: Boolean, festival: Festival?) {
        // The ends of the icon are round, so tie the ropes a little further in.
        val top = (halfIcon - 14f).coerceIn(18f, ROPE_X)
        val hammock = prop == Prop.HAMMOCK
        val endX = if (hammock) CLOTH_X else ROPE_X
        val endY = hipsY + if (hammock) CLOTH_Y else prop.boardY
        for (edge in if (sticker) EDGE_THEN_FILL else FILL_ONLY) {
            limbPath.rewind()
            for (side in SIDES) {
                limbPath.moveTo(side * endX, endY)
                limbPath.lineTo(side * top, 0f)
                limbPath.lineTo(side * top, -30f)
            }
            when {
                edge -> drawEdge(canvas, limbPath, ROPE_WIDTH)
                festival != null -> art.drawRopes(canvas, limbPath, festival)
                else -> drawLimb(canvas, ROPE, ROPE_WIDTH)
            }
            if (hammock) continue
            limbPath.rewind()
            limbPath.moveTo(-BOARD_X, endY)
            limbPath.lineTo(BOARD_X, endY)
            if (edge) drawEdge(canvas, limbPath, BOARD_WIDTH) else drawLimb(canvas, WOOD, BOARD_WIDTH)
        }
    }

    /** The front of the hammock, which the figure lies in. */
    private fun drawCloth(canvas: Canvas, hipsY: Float, sticker: Boolean, festival: Festival?) {
        val christmas = festival == Festival.CHRISTMAS
        val y = hipsY + CLOTH_Y
        facePath.rewind()
        facePath.moveTo(-CLOTH_X, y)
        facePath.quadTo(0f, y + 64f, CLOTH_X, y)
        facePath.quadTo(0f, y + 136f, -CLOTH_X, y)
        facePath.close()
        if (sticker) drawEdge(canvas, facePath, 0f)
        fill.color = if (christmas) FestivalArt.RED else CLOTH
        canvas.drawPath(facePath, fill)
        limbPath.rewind()
        limbPath.moveTo(-CLOTH_X, y)
        limbPath.quadTo(0f, y + 64f, CLOTH_X, y)
        drawLimb(canvas, if (christmas) WHITE else if (festival != null) FestivalArt.GOLD else WOOD, if (christmas) 9f else ROPE_WIDTH)
    }

    private fun BodyPose.hugging(halfIcon: Float, iconHeight: Float, above: Boolean, drop: Float): BodyPose {
        // The bend of a curve is further out than the curve itself.
        val out = halfIcon + 62f
        // Above, the hands meet on the front of the icon. Below, they reach up around its ends.
        val y = if (above) iconHeight / 2f - Gestures.HUG_HIPS + 4f else -HANG_HIPS - drop - iconHeight / 2f
        val bend = if (above) y - 32f else y / 2f
        return copy(
            leftArm = Arm(-out, bend, -(halfIcon - 26f), y),
            rightArm = Arm(out, bend, halfIcon - 26f, y),
            leftFoot = if (above) leftFoot else Foot(-17f, 14f),
            rightFoot = if (above) rightFoot else Foot(17f, 14f),
        )
    }

    private fun drawFigure(
        canvas: Canvas, character: PeekCharacter, body: BodyPose, style: PeekStyle, face: Expression, gaze: Float,
        raisedArms: Boolean, sticker: Boolean, festival: Festival?,
    ) {
        val drawn = character as? DrawnCharacter
        val sitting = style.sits
        // Raised arms stay in front of the body but behind the face.
        for (edge in if (sticker) EDGE_THEN_FILL else FILL_ONLY) {
            drawLegs(canvas, character, body, sitting, edge)
            if (drawn?.hasTail == true) {
                limbPath.rewind()
                limbPath.moveTo(18f, -8f)
                limbPath.quadTo(58f, 6f, 52f, -30f)
                if (edge) drawEdge(canvas, limbPath, TAIL_WIDTH) else drawLimb(canvas, character.limbColor, TAIL_WIDTH)
            }
            if (!raisedArms) drawArms(canvas, character, body, edge)
            if (drawn == null) {
                facePath.rewind()
                facePath.addOval(-30f, -48f, 30f, 9f, Path.Direction.CW)
                if (edge) drawEdge(canvas, facePath, 0f) else drawShirt(canvas)
            } else if (drawn.torso.isNotEmpty()) {
                if (edge) drawEdge(canvas, drawn.torso[0].path, 0f) else drawn.torso.forEach { canvas.drawPath(it.path, it.paint) }
            }
            if (raisedArms) drawArms(canvas, character, body, edge)
        }
        canvas.withSave {
            if (style == PeekStyle.HUG) rotate(body.rotation, 0f, -40f)
            drawHead(this, character, face, gaze, sticker, festival)
        }
    }

    /** Photos are often of people, so their body is always dressed. */
    private fun drawShirt(canvas: Canvas) {
        fill.color = SHIRT
        canvas.drawPath(facePath, fill)
    }

    private val PeekCharacter.armColor get() = if (this is PictureCharacter) SHIRT else limbColor
    private val PeekCharacter.legColor get() = if (this is PictureCharacter) TROUSERS else limbColor

    private fun drawArms(canvas: Canvas, character: PeekCharacter, body: BodyPose, edge: Boolean) {
        for (side in SIDES) {
            val arm = if (side < 0) body.leftArm else body.rightArm
            limbPath.rewind()
            limbPath.moveTo(side * 24f, -34f)
            limbPath.quadTo(arm.bendX, arm.bendY, arm.x, arm.y)
            if (edge) drawEdge(canvas, limbPath, ARM_WIDTH) else drawLimb(canvas, character.armColor, ARM_WIDTH)
        }
    }

    private fun drawLegs(canvas: Canvas, character: PeekCharacter, body: BodyPose, sitting: Boolean, edge: Boolean) {
        if (character is DrawnCharacter && !character.hasLegs) return
        for (side in SIDES) {
            val foot = if (side < 0) body.leftFoot else body.rightFoot
            limbPath.rewind()
            if (sitting) limbPath.moveTo(side * 34f, 4f) else limbPath.moveTo(side * 14f, -8f)
            limbPath.lineTo(foot.x, foot.y)
            if (edge) drawEdge(canvas, limbPath, LEG_WIDTH) else drawLimb(canvas, character.legColor, LEG_WIDTH)
        }
    }

    private fun drawLimb(canvas: Canvas, color: Int, width: Float) {
        stroke.color = color
        stroke.strokeWidth = width
        canvas.drawPath(limbPath, stroke)
    }

    /** White for dark wallpapers, with a thin shadow around it for white ones. */
    private fun drawEdge(canvas: Canvas, path: Path, width: Float) {
        stroke.color = EDGE_SHADOW
        stroke.strokeWidth = width + 13f
        canvas.drawPath(path, stroke)
        stroke.color = WHITE
        stroke.strokeWidth = width + 8f
        canvas.drawPath(path, stroke)
    }

    /** Notes, hearts and so on. They stay in place while the character moves. */
    private fun drawExtras(canvas: Canvas, style: PeekStyle, above: Boolean, hipsY: Float, ms: Float, sticker: Boolean) {
        val bob = 4f * kotlin.math.sin(ms / 220f)
        fun Canvas.shape(path: Path, x: Float, y: Float, tilt: Float, size: Float, color: Int?, line: Float) = withSave {
            translate(x, y)
            rotate(tilt)
            scale(size, size)
            if (sticker) {
                stroke.color = INK
                stroke.strokeWidth = line + 6f
                drawPath(path, stroke)
            }
            if (color != null) {
                fill.color = color
                drawPath(path, fill)
            }
            stroke.color = WHITE
            stroke.strokeWidth = line
            if (line > 0f) drawPath(path, stroke)
        }
        when (style) {
            PeekStyle.DANCE -> for (side in SIDES) {
                val x = side * 92f
                val y = hipsY - 100f + side * bob
                canvas.shape(note, x, y, side * 13f, 1f, null, 4.5f)
                fill.color = WHITE
                canvas.withSave {
                    translate(x, y)
                    rotate(side * 13f)
                    drawOval(-8f, -6f, 8f, 6f, fill)
                }
            }
            PeekStyle.SLEEP -> for (i in 0..2) {
                val size = 1f + 0.45f * i
                if (above) {
                    canvas.shape(zed, -14f + 26f * i, -118f - 21f * i + bob, 0f, size, null, 4.5f)
                } else {
                    canvas.shape(zed, -84f - 14f * i, 40f - 22f * i + bob, 0f, size * 0.8f, null, 4.5f)
                }
            }
            PeekStyle.HUG -> canvas.shape(heart, 82f, hipsY - 112f + bob, 14f, 1f + bob / 40f, HEART, 2.5f)
            PeekStyle.SIT -> {
                canvas.shape(star, 86f, hipsY - 108f, 0f, 1f + bob / 20f, STAR, 0f)
                canvas.shape(star, -88f, hipsY - 82f, 0f, 0.65f - bob / 20f, STAR, 0f)
            }
            else -> Unit
        }
    }

    // ---- Heads and faces -----------------------------------------------------------------------

    private fun expression(style: PeekStyle, pose: PeekPose, mood: Mood): Expression = when {
        mood == Mood.FAINTED -> Expression.FAINTED
        style == PeekStyle.SLEEP -> Expression.ASLEEP
        mood == Mood.SLEEPY -> Expression.DROWSY
        mood == Mood.CHARGING && !pose.blink -> Expression.AMAZED
        mood == Mood.HAPPY || style in JOYFUL -> Expression.JOY
        style == PeekStyle.SIT -> Expression.WINK
        pose.blink -> Expression.BLINK
        else -> Expression.OPEN
    }

    private fun drawHeadOnGrid(
        canvas: Canvas, character: PeekCharacter, face: Expression, gaze: Float, sticker: Boolean, festival: Festival?,
    ) = canvas.withSave {
        translate(Figure.GRID_ORIGIN_X, Figure.GRID_ORIGIN_Y)
        scale(Figure.HEAD_SCALE, Figure.HEAD_SCALE)
        drawHead(this, character, face, gaze, sticker, festival)
    }

    /** In figure coordinates. */
    private fun drawHead(
        canvas: Canvas, character: PeekCharacter, face: Expression, gaze: Float, sticker: Boolean, festival: Festival?,
    ) {
        if (festival != null && sticker) canvas.onHat(character) { drawEdge(this, art.hat(festival), 0f) }
        when (character) {
            is DrawnCharacter -> drawDrawnHead(canvas, character, face, gaze, sticker)
            is PictureCharacter -> canvas.withSave {
                scale(1f / Figure.HEAD_SCALE, 1f / Figure.HEAD_SCALE)
                translate(-Figure.GRID_ORIGIN_X, -Figure.GRID_ORIGIN_Y)
                drawPictureHead(this, character, face, gaze)
            }
        }
        if (festival != null) canvas.onHat(character) { art.drawHat(this, festival) }
    }

    private inline fun Canvas.onHat(character: PeekCharacter, draw: Canvas.() -> Unit) = withSave {
        val spot = character.hat
        translate(spot.x, spot.y)
        rotate(spot.tilt)
        scale(spot.size, spot.size)
        draw()
    }

    private fun drawDrawnHead(canvas: Canvas, character: DrawnCharacter, face: Expression, gaze: Float, sticker: Boolean) {
        if (sticker) {
            drawEdge(canvas, character.silhouette, 0f)
        } else {
            // Too faint for a wallpaper, and it would stick out above the icon.
            character.steam?.let { canvas.drawPath(it.path, it.paint) }
        }
        character.head.forEach { canvas.drawPath(it.path, it.paint) }

        val f = character.face
        for (side in SIDES) {
            canvas.withSave {
                translate(side * f.eyeX, f.eyeY)
                drawEye(this, f, face, side, gaze)
            }
            f.blushY?.let {
                fill.color = BLUSH
                val x = side * (f.eyeX + 13f)
                canvas.drawOval(x - 8f, it - 5f, x + 8f, it + 5f, fill)
            }
        }
        f.nose?.let {
            facePath.rewind()
            facePath.moveTo(-5f, f.mouthY - 6f)
            facePath.lineTo(5f, f.mouthY - 6f)
            facePath.lineTo(0f, f.mouthY)
            facePath.close()
            fill.color = it
            canvas.drawPath(facePath, fill)
        }
        drawMouth(canvas, f, face)
    }

    private fun drawEye(canvas: Canvas, f: FaceLayout, face: Expression, side: Float, gaze: Float) {
        facePath.rewind()
        when (face) {
            Expression.JOY -> smileEye()
            Expression.WINK -> if (side > 0) smileEye()
            Expression.ASLEEP -> {
                facePath.moveTo(-10f, 0f)
                facePath.quadTo(0f, 9f, 10f, 0f)
            }
            Expression.BLINK -> {
                facePath.moveTo(-9f, 1f)
                facePath.lineTo(9f, 1f)
            }
            Expression.FAINTED -> crossEye()
            Expression.OPEN, Expression.DROWSY, Expression.AMAZED -> Unit
        }
        if (!facePath.isEmpty) {
            stroke.color = f.closedInk
            stroke.strokeWidth = 4.8f
            canvas.drawPath(facePath, stroke)
            return
        }
        val size = if (face == Expression.AMAZED) 1.15f else 1f
        canvas.withSave {
            if (face == Expression.DROWSY) clipRect(-20f, -1f, 20f, 20f)
            translate(gaze * 3f, 0f)
            scale(size, size)
            fill.color = f.ink
            drawOval(-10.5f, -13f, 10.5f, 13f, fill)
            if (!f.screen) {
                fill.color = WHITE
                drawCircle(3.5f, -5f, 4.4f, fill)
                drawCircle(-4f, 5f, 2.1f, fill)
            }
        }
        if (face == Expression.DROWSY) {
            stroke.color = f.closedInk
            stroke.strokeWidth = 4f
            canvas.drawLine(-11f, -1f, 11f, -1f, stroke)
        }
    }

    private fun smileEye() {
        facePath.moveTo(-10f, 4f)
        facePath.quadTo(0f, -11f, 10f, 4f)
    }

    private fun crossEye() {
        facePath.moveTo(-7f, -7f)
        facePath.lineTo(7f, 7f)
        facePath.moveTo(7f, -7f)
        facePath.lineTo(-7f, 7f)
    }

    private fun drawMouth(canvas: Canvas, f: FaceLayout, face: Expression) {
        val y = f.mouthY
        facePath.rewind()
        when (face) {
            Expression.ASLEEP, Expression.AMAZED -> {
                fill.color = f.ink
                val r = if (face == Expression.AMAZED) 6.5f else 4.5f
                canvas.drawOval(-r, y + 1f, r, y + 3f + 2 * r, fill)
                return
            }
            Expression.DROWSY -> {
                facePath.moveTo(-7f, y + 5f)
                facePath.lineTo(7f, y + 5f)
            }
            Expression.FAINTED -> {
                facePath.moveTo(-9f, y + 9f)
                facePath.quadTo(0f, y, 9f, y + 9f)
            }
            Expression.OPEN, Expression.BLINK, Expression.JOY, Expression.WINK -> if (f.screen) {
                facePath.moveTo(-9f, y)
                facePath.quadTo(0f, y + 9f, 9f, y)
            } else {
                facePath.moveTo(-11f, y)
                facePath.lineTo(11f, y)
                facePath.quadTo(10f, y + 15f, 0f, y + 15f)
                facePath.quadTo(-10f, y + 15f, -11f, y)
                facePath.close()
                fill.color = MOUTH
                canvas.drawPath(facePath, fill)
                fill.color = TONGUE
                canvas.drawOval(-6f, y + 7.5f, 6f, y + 14f, fill)
                stroke.color = INK
                stroke.strokeWidth = 2.5f
                canvas.drawPath(facePath, stroke)
                return
            }
        }
        stroke.color = f.ink
        stroke.strokeWidth = 4.5f
        canvas.drawPath(facePath, stroke)
    }

    private fun drawPictureHead(canvas: Canvas, character: PictureCharacter, face: Expression, gaze: Float) {
        character.draw(canvas)
        val e = character.eyes
        drawPictureEye(canvas, e.leftX, e.leftY, e.size, character.color, if (face == Expression.WINK) Expression.OPEN else face, gaze)
        drawPictureEye(canvas, e.rightX, e.rightY, e.size, character.color, if (face == Expression.WINK) Expression.JOY else face, gaze)
    }

    private fun drawPictureEye(canvas: Canvas, x: Float, y: Float, size: Float, lid: Int, face: Expression, gaze: Float) {
        canvas.withSave {
            translate(x, y)
            scale(size, size)
            facePath.rewind()
            when (face) {
                Expression.FAINTED -> {
                    facePath.moveTo(-5f, -5f); facePath.lineTo(5f, 5f)
                    facePath.moveTo(5f, -5f); facePath.lineTo(-5f, 5f)
                }
                Expression.JOY -> {
                    facePath.moveTo(-6f, 3f); facePath.quadTo(0f, -8f, 6f, 3f)
                }
                Expression.ASLEEP -> {
                    facePath.moveTo(-6f, 0f); facePath.quadTo(0f, 6f, 6f, 0f)
                }
                Expression.BLINK -> {
                    facePath.moveTo(-6f, 0f); facePath.lineTo(6f, 0f)
                }
                Expression.OPEN, Expression.WINK, Expression.DROWSY, Expression.AMAZED -> Unit
            }
            stroke.color = INK
            stroke.strokeWidth = PICTURE_LINE
            if (facePath.isEmpty) {
                drawPictureOpenEye(this, gaze, face)
            } else {
                // A closed eyelid, otherwise the real open eye would show behind the line.
                fill.color = lid
                drawCircle(0f, 0f, LID_RADIUS, fill)
                drawPath(facePath, stroke)
            }
        }
    }

    private fun drawPictureOpenEye(canvas: Canvas, gaze: Float, face: Expression) {
        val amazed = face == Expression.AMAZED
        val drowsy = face == Expression.DROWSY
        val radius = if (amazed) 8.5f else 7.5f
        fill.color = WHITE
        canvas.drawCircle(0f, 0f, radius, fill)
        fill.color = INK
        canvas.drawCircle(gaze * 3f, if (drowsy) 2.5f else 0f, if (amazed) 2.8f else 3.8f, fill)
        // Heavy upper eyelid.
        if (drowsy) canvas.drawArc(-radius, -radius, radius, radius, 180f, 180f, true, fill)
        canvas.drawCircle(0f, 0f, radius, stroke)
    }

    companion object {
        /** Furthest a head can reach past the icon edge, in units, overshoot included. */
        private const val REACH = 120f

        /** Same for a whole figure: sideways from the middle of the icon, and below it. */
        private const val FIGURE_SIDE = 135f
        private const val FIGURE_BELOW = 210f

        private const val FAR = 2000f
        private const val FIGURE_HEIGHT = 200f

        /** Hips below the icon, so that raised hands reach it. */
        private const val HANG_HIPS = 151f

        /** How much lower a figure hangs when it wears a hat. */
        private const val HAT_DROP = 48f
        private const val SLEEP_X = 60f

        /** A lying head is a little off the line of the hips. */
        private const val SLEEP_LIFT = 9f

        /** Ropes, the board between them and the hammock. */
        private const val ROPE_X = 66f
        private const val ROPE_WIDTH = 6f
        private const val BOARD_X = 74f
        private const val BOARD_WIDTH = 13f
        private const val CLOTH_X = 94f
        private const val CLOTH_Y = 6f
        private const val ROPE = 0xFF9A6233.toInt()
        private const val WOOD = 0xFFC9853F.toInt()
        private const val CLOTH = 0xFFFFEFCF.toInt()

        /** Holding the icon itself when they are below it. */
        private val HANDS_ON_ICON = setOf(PeekStyle.SWING, PeekStyle.WAVE, PeekStyle.PARTY)

        private const val ARM_WIDTH = 17f
        private const val LEG_WIDTH = 20f
        private const val TAIL_WIDTH = 11f
        private const val SIDE_EXTRA = 10f

        /** Widest head including its edge. */
        private const val HEAD_WIDTH = 122f
        private const val PAW_X = 57f
        private const val PAW_WIDTH = 15f
        private const val PAW_OUTER = 62f
        private const val LID_RADIUS = 9.3f
        private const val PICTURE_LINE = 3.6f
        private const val EDGE_SHADOW = 0x731D1838
        private const val BLUSH = 0x73FF5C8A
        private const val MOUTH = 0xFF7A1233.toInt()
        private const val TONGUE = 0xFFFF7FA6.toInt()
        private const val HEART = 0xFFFF4F7B.toInt()
        private const val SHIRT = 0xFFFFB01F.toInt()
        private const val TROUSERS = 0xFF2B2745.toInt()
        private const val STAR = 0xFFFFE45C.toInt()
        private val SIDES = floatArrayOf(-1f, 1f)
        private val FILL_ONLY = booleanArrayOf(false)
        private val EDGE_THEN_FILL = booleanArrayOf(true, false)
        private val JOYFUL = setOf(PeekStyle.DANCE, PeekStyle.SWING, PeekStyle.HUG, PeekStyle.GIFT, PeekStyle.PARTY)

        /** Photos are a full grid wide. */
        private const val PICTURE_HALF_WIDTH = 50f / Figure.HEAD_SCALE

        private fun PeekCharacter.halfWidth() = (this as? DrawnCharacter)?.halfWidth ?: PICTURE_HALF_WIDTH
        private fun PeekCharacter.figureTop() = (this as? DrawnCharacter)?.figureTop ?: Figure.fromGridY(top)

        /** How far a hat sticks out above the head. */
        private fun PeekCharacter.hatExtra(festival: Festival?): Float =
            if (festival == null) 0f else (figureTop() - hat.y + FestivalArt.hatHeight(festival) * hat.size).coerceAtLeast(0f)

        private fun PeekCharacter.hatOnGrid(festival: Festival?) = hatExtra(festival) * Figure.HEAD_SCALE

        /** Where [character] goes with [room] units between the icon and the top of the screen. */
        fun place(style: PeekStyle, character: PeekCharacter, room: Float, festival: Festival? = null): Placement {
            val top = if (style == PeekStyle.TOP) -character.reveal - character.hatOnGrid(festival) - 4f else character.figureTop() - character.hatExtra(festival)
            return Gestures.place(style, top, character.halfWidth(), room)
        }

        /** Middle of the face of a figure hanging below the icon, in pixels under the icon. */
        fun hangingFace(unit: Float, festival: Festival?): Float =
            (HANG_HIPS - 85f + if (festival != null) HAT_DROP else 0f) * unit * Gestures.BELOW

        /** Everything [draw] can touch, icon included. Kept tight: Android ignores taps under an overlay. */
        fun bounds(
            icon: RectF, unit: Float, character: PeekCharacter, style: PeekStyle, roomAbove: Float, festival: Festival? = null,
        ): RectF {
            val hat = character.hatOnGrid(festival)
            if (!style.isGesture) return RectF(icon).apply { inset(-(REACH + hat) * unit, -(REACH + hat) * unit) }
            val place = place(style, character, roomAbove / unit, festival)
            val scale = unit * place.scale
            val side = maxOf((FIGURE_SIDE + if (festival != null) 20f else 0f) * scale, icon.width() / 2f + 40f * scale)
            val below = when {
                !place.above && style == PeekStyle.SLEEP -> 160f
                !place.above -> FIGURE_BELOW + if (festival != null) HAT_DROP else 0f
                style == PeekStyle.HUG -> 60f
                festival == Festival.CHRISTMAS -> 34f
                else -> 10f
            }
            return RectF(
                icon.centerX() - side,
                if (place.above) icon.top - roomAbove else icon.top - 10f * scale,
                icon.centerX() + side,
                icon.bottom + below * scale,
            )
        }
    }
}
