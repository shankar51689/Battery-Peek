package com.ms.jhaanko.ui

import android.content.Context
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withSave
import com.ms.jhaanko.R
import com.ms.jhaanko.data.PeekSettings
import com.ms.jhaanko.overlay.ScreenGeometry
import com.ms.jhaanko.peek.Festival
import com.ms.jhaanko.peek.Gestures
import com.ms.jhaanko.peek.Mood
import com.ms.jhaanko.peek.PeekCharacter
import com.ms.jhaanko.peek.PeekPose
import com.ms.jhaanko.peek.PeekRenderer
import com.ms.jhaanko.peek.PeekStyle
import com.ms.jhaanko.peek.PeekTimeline

private const val PAUSE_MS = 500f

/** 19 dp character on a 100 unit grid against the usual 13 dp icon. */
private const val UNIT_PER_ICON_HEIGHT = 0.19f / 13f

/** The scene is laid out in the units of the character, around a battery of this size. */
private const val BATTERY_WIDTH = 176f
private const val BATTERY_HEIGHT = 66f
private const val SCENE_WIDTH = 246f
private const val SCENE_HEIGHT = 286f

/** Plays the chosen styles one after the other. */
@Stable
private class Playback(first: PeekStyle) {
    var style by mutableStateOf(first)
    var elapsed by mutableFloatStateOf(0f)
}

/** Starts again with [startWith] whenever that or the choice changes. */
@Composable
private fun rememberPlayback(settings: PeekSettings, startWith: PeekStyle?, festival: Festival?): Playback {
    val styles = remember(settings.styles, festival) { settings.stylesOn(festival).sorted() }
    val playback = remember { Playback(startWith?.takeIf { it in styles } ?: styles.first()) }
    val speed by rememberUpdatedState(settings.speed)
    LaunchedEffect(styles, startWith) {
        var index = styles.indexOf(startWith).coerceAtLeast(0)
        var last = withFrameMillis { it }
        while (true) {
            playback.style = styles[index % styles.size]
            playback.elapsed = 0f
            val end = PeekTimeline.durationMs(playback.style) + PAUSE_MS
            while (playback.elapsed < end) {
                val now = withFrameMillis { it }
                playback.elapsed += (now - last) * speed
                last = now
            }
            index++
        }
    }
    return playback
}

/** The space above the battery icon of this phone, in units of the character. Decides what fits on top of it. */
@Composable
fun rememberRoomAbove(settings: PeekSettings): Float {
    val context = LocalContext.current
    val geometry = remember(context) { ScreenGeometry(context) }
    val configuration = LocalConfiguration.current
    return remember(geometry, configuration, settings.position, settings.characterScale) {
        geometry.roomAbove(settings.position) / geometry.unit(settings.characterScale)
    }
}

/** A plain battery icon with [character] playing around it, in the proportions of the real status bar. */
@Composable
fun PeekPreview(
    character: PeekCharacter,
    settings: PeekSettings,
    modifier: Modifier = Modifier,
    iconHeight: Dp = 13.dp,
    height: Dp = 104.dp,
) {
    val renderer = remember { PeekRenderer() }
    val battery = rememberBatteryPainter()
    val room = rememberRoomAbove(settings)
    val festival = remember(settings.festivalLooks) { settings.festival() }
    val playback = rememberPlayback(settings, startWith = null, festival)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .background(Palette.of("").stage, RoundedCornerShape(28.dp)),
    ) {
        val h = iconHeight.toPx()
        val icon = RectF(center.x - h, center.y - h / 2f, center.x + h, center.y + h / 2f)
        drawIntoCanvas {
            battery.draw(it.nativeCanvas, icon)
            val unit = h * UNIT_PER_ICON_HEIGHT * settings.characterScale.coerceAtMost(1.3f)
            renderer.draw(
                canvas = it.nativeCanvas,
                icon = icon,
                unit = unit,
                character = character,
                style = playback.style,
                elapsedMs = playback.elapsed,
                pose = PeekTimeline.poseAt(playback.elapsed, PeekTimeline.durationMs(playback.style)),
                mood = Mood.NORMAL,
                roomAbove = minOf(room * unit, icon.top),
                sticker = true,
                festival = festival,
            )
        }
    }
}

/** The big animated scene of the home screen. It shows what will happen on this phone, given its [room]. */
@Composable
fun GestureStage(
    character: PeekCharacter,
    settings: PeekSettings,
    startWith: PeekStyle?,
    room: Float,
    festival: Festival?,
    modifier: Modifier = Modifier,
) {
    val renderer = remember { PeekRenderer() }
    val battery = rememberBatteryPainter()
    val playback = rememberPlayback(settings, startWith, festival)
    val batteryY by animateFloatAsState(batteryY(playback.style, character, room, festival), label = "battery")
    Canvas(modifier) {
        drawIntoCanvas {
            drawScene(
                it.nativeCanvas, size.width, size.height, renderer, battery, character, playback.style, playback.elapsed,
                PeekTimeline.poseAt(playback.elapsed, PeekTimeline.durationMs(playback.style)), room, batteryY, festival,
            )
        }
    }
}

/** One still frame, for the gesture buttons. */
@Composable
fun GesturePicture(character: PeekCharacter, style: PeekStyle, room: Float, festival: Festival?, modifier: Modifier = Modifier) {
    val renderer = remember { PeekRenderer() }
    val battery = rememberBatteryPainter()
    Canvas(modifier) {
        drawIntoCanvas {
            drawScene(
                it.nativeCanvas, size.width, size.height, renderer, battery, character, style, STILL_MS,
                PeekPose(reveal = 1f, gaze = 0f, blink = false), room, batteryY(style, character, room, festival), festival,
            )
        }
    }
}

/** A moment at which every gesture is easy to recognise. */
private const val STILL_MS = 640f

/** Middle of the battery, from the top of the scene: low when the character is on top of it. */
private fun batteryY(style: PeekStyle, character: PeekCharacter, room: Float, festival: Festival?): Float = when (style) {
    PeekStyle.SIDE -> 160f
    PeekStyle.SWING, PeekStyle.HANG -> BATTERY_ON_TOP
    else -> when {
        !PeekRenderer.place(style, character, room, festival).above -> BATTERY_ON_TOP
        festival != null -> batteryBelow(style) + SPACE_FOR_HAT
        else -> batteryBelow(style)
    }
}

private const val BATTERY_ON_TOP = 48f
private const val SPACE_FOR_HAT = 44f

private fun batteryBelow(style: PeekStyle): Float = when (style) {
    PeekStyle.HUG -> 182f
    PeekStyle.TOP -> 200f
    PeekStyle.SIT, PeekStyle.GIFT -> 212f
    else -> 236f
}

private fun drawScene(
    canvas: NativeCanvas, width: Float, height: Float, renderer: PeekRenderer, battery: BatteryPainter,
    character: PeekCharacter, style: PeekStyle, elapsed: Float, pose: PeekPose, room: Float, batteryY: Float, festival: Festival?,
) {
    val sceneHeight = if (festival == null) SCENE_HEIGHT else SCENE_HEIGHT + SPACE_FOR_HAT
    val scale = minOf(width / SCENE_WIDTH, height / sceneHeight)
    // Leave room for the face that comes out sideways.
    val shift = if (style == PeekStyle.SIDE) -38f else 0f
    canvas.withSave {
        translate(width / 2f, (height - sceneHeight * scale) / 2f)
        scale(scale, scale)
        val icon = RectF(
            shift - BATTERY_WIDTH / 2f, batteryY - BATTERY_HEIGHT / 2f,
            shift + BATTERY_WIDTH / 2f, batteryY + BATTERY_HEIGHT / 2f,
        )
        // The scene has space for full size, also below the battery.
        val unit = if (style.isGesture && !PeekRenderer.place(style, character, room, festival).above) 1f / Gestures.BELOW else 1f
        renderer.draw(this, icon, unit, character, style, elapsed, pose, Mood.NORMAL, roomAbove = room * unit, festival = festival)
        battery.draw(this, icon)
    }
}

@Composable
private fun rememberBatteryPainter(): BatteryPainter {
    val context = LocalContext.current
    return remember(context) { BatteryPainter(context) }
}

private class BatteryPainter(context: Context) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = context.resources.getFont(R.font.baloo2)
        fontVariationSettings = "'wght' 800"
        color = Ink.toArgb()
    }
    private val inside = Path()

    fun draw(canvas: NativeCanvas, icon: RectF) {
        val h = icon.height()
        val rim = h * 0.09f
        fill.color = Color.White.toArgb()
        canvas.drawRoundRect(icon.right - h * 0.05f, icon.centerY() - h * 0.17f, icon.right + h * 0.13f, icon.centerY() + h * 0.17f, h * 0.07f, h * 0.07f, fill)
        canvas.drawRoundRect(icon, h / 2f, h / 2f, fill)
        inside.rewind()
        inside.addRoundRect(
            icon.left + rim, icon.top + rim, icon.right - rim, icon.bottom - rim, h / 2f - rim, h / 2f - rim, Path.Direction.CW,
        )
        canvas.withSave {
            clipPath(inside)
            fill.color = 0xFFDDF7E6.toInt()
            drawRect(icon, fill)
            val level = icon.left + icon.width() * 0.66f
            fill.color = BatteryGreen.toArgb()
            drawRect(icon.left, icon.top, level, icon.bottom, fill)
            fill.color = 0x47FFFFFF
            drawRect(icon.left, icon.top, level, icon.top + h * 0.35f, fill)
        }
        text.textSize = h * 0.5f
        canvas.drawText("64%", icon.centerX(), icon.centerY() - (text.ascent() + text.descent()) / 2f, text)
    }
}

@Composable
fun CharacterPortrait(character: PeekCharacter, festival: Festival?, modifier: Modifier = Modifier) {
    val renderer = remember { PeekRenderer() }
    Canvas(modifier) {
        drawIntoCanvas { renderer.drawPortrait(it.nativeCanvas, size.minDimension, character, festival) }
    }
}
