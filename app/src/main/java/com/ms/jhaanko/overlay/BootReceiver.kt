package com.ms.jhaanko.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.ms.jhaanko.JhaankoApp
import kotlinx.coroutines.launch

/** Brings the character back after a restart or an app update, if the user had it on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext as JhaankoApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                if (app.settings.awaitLoaded().enabled && Settings.canDrawOverlays(app)) PeekService.start(app)
            } finally {
                pending.finish()
            }
        }
    }
}
