package com.ms.jhaanko.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import com.ms.jhaanko.R
import com.ms.jhaanko.data.PeekSettings
import com.ms.jhaanko.peek.Mood
import com.ms.jhaanko.peek.PeekRenderer
import com.ms.jhaanko.peek.PeekStyle
import com.ms.jhaanko.peek.PeekTimeline
import com.ms.jhaanko.photo.CharacterRepository
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Owns the overlay window. TYPE_APPLICATION_OVERLAY sits above apps but below the status bar,
 * which is exactly what makes the character look like it is behind the battery icon.
 *
 * The window exists only while a character is on screen. Call from the main thread only.
 */
class PeekOverlayController(serviceContext: Context, private val characters: CharacterRepository) {

    private val geometry = ScreenGeometry(serviceContext)
    private val context = geometry.context
    private val windowManager = geometry.windowManager
    private var view: PeekOverlayView? = null

    val canDraw: Boolean get() = Settings.canDrawOverlays(context)

    /** A message is on screen and should not be interrupted by an ordinary peek. */
    val isSpeaking: Boolean get() = view?.isSpeaking == true

    fun peek(settings: PeekSettings, style: PeekStyle, mood: Mood) {
        show(settings, style, mood, guide = false)
    }

    /** Asks for a charger. False when it could not be shown right now. */
    fun remindToCharge(settings: PeekSettings, mood: Mood, percent: Int): Boolean = show(
        settings, PeekStyle.WAVE, mood, guide = false,
        SpeechBubble(context, context.getString(R.string.charge_title, percent), context.getString(R.string.charge_body)),
    )

    fun showGuide(settings: PeekSettings, mood: Mood) {
        show(settings, PeekStyle.TOP, mood, guide = true)
    }

    fun hide() {
        val current = view ?: return
        view = null
        windowManager.removeViewImmediate(current)
    }

    private fun show(settings: PeekSettings, style: PeekStyle, mood: Mood, guide: Boolean, bubble: SpeechBubble? = null): Boolean {
        if (!canDraw) {
            hide()
            return false
        }
        val screen = geometry.screenSize()
        // In landscape the status bar is usually hidden (videos, games) and the icon has moved.
        if (screen.x > screen.y) {
            hide()
            return false
        }

        val unit = geometry.unit(settings.characterScale)
        val icon = geometry.toPixels(settings.position)
        val character = characters.resolve(settings.characterKey)
        // Next to a message the character always hangs below the icon.
        val roomAbove = if (bubble != null) 0f else geometry.roomAbove(settings.position)
        // The guide is for measuring, so it shows the plain character.
        val festival = if (guide) null else settings.festival()
        val bounds = PeekRenderer.bounds(icon, unit, character, style, roomAbove, festival)
        if (bubble != null) {
            bubble.placeBeside(
                left = icon.centerX() - BUBBLE_GAP * unit,
                right = icon.centerX() + BUBBLE_GAP * unit,
                faceY = icon.bottom + PeekRenderer.hangingFace(unit, festival),
                top = icon.bottom + 3f * geometry.density,
                screenWidth = screen.x.toFloat(),
            )
            bounds.union(bubble.bounds)
        }
        val window = Rect(
            floor(bounds.left).toInt().coerceAtLeast(0),
            floor(bounds.top).toInt().coerceAtLeast(0),
            ceil(bounds.right).toInt().coerceAtMost(screen.x),
            ceil(bounds.bottom).toInt(),
        )
        bubble?.offset(-window.left.toFloat(), -window.top.toFloat())
        val scene = PeekOverlayView.Scene(
            icon = RectF(icon).apply { offset(-window.left.toFloat(), -window.top.toFloat()) },
            unit = unit,
            roomAbove = roomAbove,
            character = character,
            style = style,
            mood = mood,
            // Everybody needs time to read.
            speed = if (bubble != null) 1f else settings.speed,
            guide = guide,
            festival = festival,
            durationMs = if (bubble != null) PeekTimeline.REMINDER_MS else PeekTimeline.durationMs(style),
            bubble = bubble,
        )

        val params = layoutParams(window)
        val current = view
        if (current != null) {
            windowManager.updateViewLayout(current, params)
            current.show(scene)
            return true
        }
        val created = PeekOverlayView(context, onFinished = ::hide)
        try {
            windowManager.addView(created, params)
            view = created
            created.show(scene)
            return true
        } catch (e: WindowManager.BadTokenException) {
            // The permission can be revoked between the check above and this call.
            Log.w(TAG, "Overlay window was refused", e)
            return false
        }
    }

    private fun layoutParams(bounds: Rect) = WindowManager.LayoutParams(
        bounds.width(),
        bounds.height(),
        bounds.left,
        bounds.top,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        @Suppress("RtlHardcoded") // x is measured from the physical left edge.
        gravity = Gravity.TOP or Gravity.LEFT
        title = TAG
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private companion object {
        const val TAG = "JhaankoOverlay"

        /** From the middle of the character to the bubble, in its units. */
        const val BUBBLE_GAP = 92f
    }
}
