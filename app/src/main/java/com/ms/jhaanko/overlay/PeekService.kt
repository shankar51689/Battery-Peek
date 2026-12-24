package com.ms.jhaanko.overlay

import android.app.KeyguardManager
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import com.ms.jhaanko.JhaankoApp
import com.ms.jhaanko.MainActivity
import com.ms.jhaanko.R
import com.ms.jhaanko.SERVICE_CHANNEL_ID
import com.ms.jhaanko.autoadjust.AutoAdjustState
import com.ms.jhaanko.data.PeekSettings
import com.ms.jhaanko.ensureServiceChannel
import com.ms.jhaanko.peek.BatteryState
import com.ms.jhaanko.peek.LOW_BATTERY_PERCENT
import com.ms.jhaanko.peek.Mood
import com.ms.jhaanko.peek.chargeReminderDue
import com.ms.jhaanko.peek.needsCharge
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Decides when the character shows up. Idle between peeks, and fully asleep while the screen is off. */
class PeekService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as JhaankoApp
    private lateinit var overlay: PeekOverlayController

    private val screenOn = MutableStateFlow(true)
    private var battery: BatteryState? = null

    /** Stays set until the reminder was really seen, e.g. while the screen is off or a video plays in landscape. */
    private var reminderPending = false

    private val mood get() = battery?.let(Mood::of) ?: Mood.NORMAL

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> onBatteryChanged(intent)
                Intent.ACTION_SCREEN_ON -> screenOn.value = true
                Intent.ACTION_SCREEN_OFF -> {
                    // Not read to the end, so say it again later.
                    if (overlay.isSpeaking) reminderPending = true
                    screenOn.value = false
                }
                Intent.ACTION_USER_PRESENT -> scope.launch {
                    delay(UNLOCK_DELAY)
                    if (!remindIfPending()) peekIf { it.onUnlock }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        overlay = PeekOverlayController(this, app.characters)
        screenOn.value = getSystemService(PowerManager::class.java).isInteractive
        registerReceiver(
            receiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            },
        )
        scope.launch { runPeekLoop() }
        scope.launch { app.peekRequests.collect { showNow() } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!enterForeground()) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP) {
            app.settings.update { it.copy(enabled = false) }
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        scope.cancel()
        overlay.hide()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private suspend fun runPeekLoop() {
        // Auto adjust photographs the status bar, so the character must not be in the picture.
        val mayShow = combine(screenOn, app.autoAdjust) { on, adjust -> on && adjust != AutoAdjustState.RUNNING }
        combine(app.settings.settings.filterNotNull(), app.tuning, mayShow.distinctUntilChanged(), ::Triple)
            .collectLatest { (settings, tuning, mayShowNow) ->
                when {
                    !mayShowNow -> overlay.hide()
                    tuning -> overlay.showGuide(settings, mood)
                    else -> {
                        overlay.hide()
                        // It may have been missed while the screen was off.
                        delay(UNLOCK_DELAY)
                        remindIfPending()
                        // collectLatest cancels this loop as soon as anything above changes.
                        while (currentCoroutineContext().isActive) {
                            delay(settings.intervalSeconds.seconds)
                            if (!overlay.canDraw) return@collectLatest stopSelf()
                            if (remindIfPending()) continue
                            overlay.peek(settings, settings.stylesOn(settings.festival()).random(), mood)
                        }
                    }
                }
            }
    }

    private fun peekIf(condition: (PeekSettings) -> Boolean) {
        val settings = app.settings.settings.value ?: return
        if (mayInterrupt() && condition(settings)) {
            overlay.peek(settings, settings.stylesOn(settings.festival()).random(), mood)
        }
    }

    private fun mayInterrupt() =
        !app.tuning.value && app.autoAdjust.value != AutoAdjustState.RUNNING && screenOn.value &&
            // The broadcast above comes a moment late.
            getSystemService(PowerManager::class.java).isInteractive

    /** While the battery is low, the button shows the reminder too. */
    private fun showNow() {
        if (battery?.needsCharge == true) reminderPending = true
        if (!remindIfPending()) peekIf { true }
    }

    /** True when the reminder is on screen now, so nothing else should take its place. */
    private fun remindIfPending(): Boolean {
        val settings = app.settings.settings.value ?: return false
        val now = battery ?: return false
        if (!now.needsCharge || !settings.onLow) {
            reminderPending = false
            return false
        }
        if (overlay.isSpeaking) return true
        // The lock screen covers the character.
        val locked = getSystemService(KeyguardManager::class.java).isKeyguardLocked
        if (!reminderPending || !mayInterrupt() || locked) return false
        reminderPending = !overlay.remindToCharge(settings, mood, now.percent)
        return !reminderPending
    }

    private fun onBatteryChanged(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return
        val now = BatteryState(
            percent = level * 100 / scale,
            charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0,
        )
        val before = battery
        battery = now
        if (chargeReminderDue(before, now)) {
            scope.launch {
                // Android's own low battery message comes at the same moment and would cover the character.
                delay(SYSTEM_MESSAGE)
                reminderPending = true
                remindIfPending()
            }
        }
        if (before == null) return
        val justPluggedIn = now.charging && !before.charging
        val justWentLow = !now.charging &&
            now.percent <= LOW_BATTERY_PERCENT && before.percent > LOW_BATTERY_PERCENT
        peekIf { (justPluggedIn && it.onCharge) || (justWentLow && it.onLow) }
    }

    private fun enterForeground(): Boolean = try {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        true
    } catch (e: IllegalStateException) {
        // ForegroundServiceStartNotAllowedException: the system refused a start from the background.
        Log.w(TAG, "Could not enter the foreground", e)
        false
    }

    private fun buildNotification(): Notification {
        ensureServiceChannel()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, PeekService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_notification),
                    getString(R.string.notification_stop),
                    stop,
                ).build(),
            )
            .build()
    }

    companion object {
        private const val TAG = "PeekService"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_STOP = "com.ms.jhaanko.action.STOP"
        private val UNLOCK_DELAY = 600.milliseconds
        private val SYSTEM_MESSAGE = 7.seconds

        fun start(context: Context) {
            context.startForegroundService(Intent(context, PeekService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PeekService::class.java))
        }
    }
}
