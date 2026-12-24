package com.ms.jhaanko.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Point
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import android.view.WindowInsets
import android.view.WindowManager
import com.ms.jhaanko.autoadjust.IconBounds
import com.ms.jhaanko.data.IconPosition

/**
 * Screen measurements, and the one place that converts an [IconPosition] to pixels and back,
 * so the overlay and auto adjust can never disagree.
 */
class ScreenGeometry(serviceContext: Context) {

    val context: Context = run {
        val display = serviceContext.getSystemService(DisplayManager::class.java)
            .getDisplay(Display.DEFAULT_DISPLAY)
        val displayContext = serviceContext.createDisplayContext(display)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            displayContext.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        } else {
            displayContext
        }
    }
    val windowManager: WindowManager = context.getSystemService(WindowManager::class.java)

    val density: Float get() = context.resources.displayMetrics.density

    fun screenSize(): Point =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.maximumWindowMetrics.bounds.let { Point(it.width(), it.height()) }
        } else {
            @Suppress("DEPRECATION")
            Point().also { windowManager.defaultDisplay.getRealSize(it) }
        }

    @SuppressLint("InternalInsetResource", "DiscouragedApi")
    fun statusBarHeight(): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return windowManager.maximumWindowMetrics.windowInsets
                .getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
        }
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id != 0) context.resources.getDimensionPixelSize(id) else 0
    }

    fun toPixels(position: IconPosition): RectF {
        val right = screenSize().x - position.rightMarginDp * density
        val centerY = statusBarHeight() / 2f + position.verticalOffsetDp * density
        val halfHeight = position.heightDp * density / 2f
        return RectF(right - position.widthDp * density, centerY - halfHeight, right, centerY + halfHeight)
    }

    /** Pixels per unit of a character, for [com.ms.jhaanko.peek.PeekRenderer]. */
    fun unit(characterScale: Float): Float = BASE_SIZE_DP * density * characterScale / 100f

    /** Pixels between the battery icon and the top of the screen. */
    fun roomAbove(position: IconPosition): Float = toPixels(position).top.coerceAtLeast(0f)

    fun toPosition(bounds: IconBounds) = IconPosition(
        rightMarginDp = (screenSize().x - bounds.right) / density,
        verticalOffsetDp = ((bounds.top + bounds.bottom) / 2f - statusBarHeight() / 2f) / density,
        widthDp = bounds.width / density,
        heightDp = bounds.height / density,
    )

    private companion object {
        const val BASE_SIZE_DP = 19f
    }
}
