package com.ms.jhaanko.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ms.jhaanko.peek.PeekStyle
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "peek_settings")

/**
 * Memory first, disk second: sliders update [settings] instantly so the overlay follows the finger,
 * and only the value that stays put for a moment is written to disk.
 */
class SettingsRepository(private val context: Context, scope: CoroutineScope) {

    private val state = MutableStateFlow<PeekSettings?>(null)

    /** Null until the first read from disk has finished. */
    val settings: StateFlow<PeekSettings?> = state.asStateFlow()

    init {
        scope.launch {
            state.value = context.dataStore.data
                .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
                .first()
                .toSettings()
            state.filterNotNull().drop(1).collectLatest { latest ->
                delay(SAVE_DELAY_MS)
                save(latest)
            }
        }
    }

    suspend fun awaitLoaded(): PeekSettings = state.filterNotNull().first()

    fun update(transform: (PeekSettings) -> PeekSettings) {
        state.update { current -> current?.let(transform) }
    }

    private suspend fun save(s: PeekSettings) {
        context.dataStore.edit { p ->
            p[Keys.ENABLED] = s.enabled
            p[Keys.CHARACTER] = s.characterKey
            val (festive, usual) = s.styles.partition { it.festival != null }
            p[Keys.GESTURES] = usual.mapTo(mutableSetOf()) { it.name }
            p[Keys.FESTIVAL_GESTURES] = festive.mapTo(mutableSetOf()) { it.name }
            p[Keys.FESTIVAL_LOOKS] = s.festivalLooks
            p[Keys.INTERVAL] = s.intervalSeconds
            p[Keys.ON_CHARGE] = s.onCharge
            p[Keys.ON_LOW] = s.onLow
            p[Keys.ON_UNLOCK] = s.onUnlock
            p[Keys.RIGHT] = s.position.rightMarginDp
            p[Keys.VERTICAL] = s.position.verticalOffsetDp
            p[Keys.WIDTH] = s.position.widthDp
            p[Keys.HEIGHT] = s.position.heightDp
            p[Keys.SCALE] = s.characterScale
            p[Keys.SPEED] = s.speed
        }
    }

    private fun Preferences.toSettings(): PeekSettings {
        val d = PeekSettings()
        return PeekSettings(
            enabled = this[Keys.ENABLED] ?: d.enabled,
            characterKey = this[Keys.CHARACTER] ?: d.characterKey,
            // Before gestures there were three ways to peek, all on by default. Whoever never changed that
            // gets the new default; a real choice is kept.
            // Festival gestures are stored apart, so that they start switched on for everyone.
            styles = (this[Keys.GESTURES]?.toStyles()
                ?: this[Keys.STYLES]?.toStyles()?.takeIf { it.size in 1..2 }
                ?: (d.styles - PeekSettings.FESTIVAL_STYLES)) +
                (this[Keys.FESTIVAL_GESTURES]?.toStyles() ?: PeekSettings.FESTIVAL_STYLES),
            intervalSeconds = this[Keys.INTERVAL] ?: d.intervalSeconds,
            onCharge = this[Keys.ON_CHARGE] ?: d.onCharge,
            onLow = this[Keys.ON_LOW] ?: d.onLow,
            onUnlock = this[Keys.ON_UNLOCK] ?: d.onUnlock,
            position = IconPosition(
                rightMarginDp = this[Keys.RIGHT] ?: d.position.rightMarginDp,
                verticalOffsetDp = this[Keys.VERTICAL] ?: d.position.verticalOffsetDp,
                widthDp = this[Keys.WIDTH] ?: d.position.widthDp,
                heightDp = this[Keys.HEIGHT] ?: d.position.heightDp,
            ),
            characterScale = this[Keys.SCALE] ?: d.characterScale,
            speed = this[Keys.SPEED] ?: d.speed,
            festivalLooks = this[Keys.FESTIVAL_LOOKS] ?: d.festivalLooks,
        )
    }

    private fun Set<String>.toStyles(): Set<PeekStyle> =
        mapNotNull { name -> PeekStyle.entries.find { it.name == name } }.toSet()

    private object Keys {
        val ENABLED = booleanPreferencesKey("enabled")
        val CHARACTER = stringPreferencesKey("character")
        /** Only read, for settings saved before there were gestures. */
        val STYLES = stringSetPreferencesKey("styles")
        val GESTURES = stringSetPreferencesKey("gestures")
        val FESTIVAL_GESTURES = stringSetPreferencesKey("festival_gestures")
        val FESTIVAL_LOOKS = booleanPreferencesKey("festival_looks")
        val INTERVAL = intPreferencesKey("interval_seconds")
        val ON_CHARGE = booleanPreferencesKey("on_charge")
        val ON_LOW = booleanPreferencesKey("on_low")
        val ON_UNLOCK = booleanPreferencesKey("on_unlock")
        val RIGHT = floatPreferencesKey("right_margin_dp")
        val VERTICAL = floatPreferencesKey("vertical_offset_dp")
        val WIDTH = floatPreferencesKey("icon_width_dp")
        val HEIGHT = floatPreferencesKey("icon_height_dp")
        val SCALE = floatPreferencesKey("character_scale")
        val SPEED = floatPreferencesKey("speed")
    }

    private companion object {
        const val SAVE_DELAY_MS = 300L
    }
}
