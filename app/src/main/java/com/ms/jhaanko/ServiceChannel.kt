package com.ms.jhaanko

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

const val SERVICE_CHANNEL_ID = "peek_service"

fun Context.ensureServiceChannel() {
    getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(
            SERVICE_CHANNEL_ID,
            getString(R.string.channel_name),
            NotificationManager.IMPORTANCE_MIN,
        ),
    )
}
