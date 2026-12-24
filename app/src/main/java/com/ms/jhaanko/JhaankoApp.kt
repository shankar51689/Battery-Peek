package com.ms.jhaanko

import android.app.Application
import com.ms.jhaanko.autoadjust.AutoAdjustState
import com.ms.jhaanko.data.SettingsRepository
import com.ms.jhaanko.photo.CharacterRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/** Small enough that the Application is the dependency container. */
class JhaankoApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val settings: SettingsRepository by lazy { SettingsRepository(this, appScope) }
    val characters: CharacterRepository by lazy { CharacterRepository(this, appScope) }

    /** True while the user is lining the guide box up with the battery icon. */
    val tuning = MutableStateFlow(false)

    val autoAdjust = MutableStateFlow(AutoAdjustState.IDLE)

    /** "Show it now" taps from the UI. Dropped when the service is not running. */
    val peekRequests = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
}
