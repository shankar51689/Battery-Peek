package com.ms.jhaanko.ui

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ms.jhaanko.JhaankoApp
import com.ms.jhaanko.autoadjust.AutoAdjustService
import com.ms.jhaanko.autoadjust.AutoAdjustState
import com.ms.jhaanko.data.IconPosition
import com.ms.jhaanko.data.PeekSettings
import com.ms.jhaanko.overlay.PeekService
import com.ms.jhaanko.peek.PeekCharacter
import com.ms.jhaanko.peek.PeekStyle
import com.ms.jhaanko.photo.SavedCharacter
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class HomeViewModel(private val app: JhaankoApp) : ViewModel() {

    /** Null while loading from disk. */
    val settings: StateFlow<PeekSettings?> = app.settings.settings
    val tuning: StateFlow<Boolean> = app.tuning.asStateFlow()
    val savedCharacters: StateFlow<List<SavedCharacter>> = app.characters.saved
    val autoAdjust: StateFlow<AutoAdjustState> = app.autoAdjust.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        update { it.copy(enabled = enabled) }
        if (enabled) {
            PeekService.start(app)
        } else {
            setTuning(false)
            PeekService.stop(app)
        }
    }

    /** The service may have been killed by the phone, or the permission taken away, since the last visit. */
    fun syncService(canDrawOverlays: Boolean) {
        if (settings.value?.enabled != true) return
        if (canDrawOverlays) PeekService.start(app) else setEnabled(false)
    }

    fun resolve(characterKey: String): PeekCharacter = app.characters.resolve(characterKey)

    fun deleteCharacter(character: SavedCharacter) {
        update { if (it.characterKey == character.key) it.copy(characterKey = PeekSettings().characterKey) else it }
        viewModelScope.launch { app.characters.delete(character.id) }
    }

    fun toggleStyle(style: PeekStyle) = update { it.toggle(style, it.festival()) }

    fun updatePosition(transform: (IconPosition) -> IconPosition) =
        update { it.copy(position = transform(it.position)) }

    fun update(transform: (PeekSettings) -> PeekSettings) = app.settings.update(transform)

    fun setTuning(on: Boolean) {
        app.tuning.value = on
    }

    /** Call before asking for consent, so the plain screen is already there when the capture starts. */
    fun beginAutoAdjust() {
        setTuning(false)
        app.autoAdjust.value = AutoAdjustState.RUNNING
    }

    /** [consent] is null when the user said no. */
    fun onCaptureConsent(resultCode: Int, consent: Intent?) {
        if (consent == null) cancelAutoAdjust() else AutoAdjustService.start(app, resultCode, consent)
    }

    fun cancelAutoAdjust() {
        app.autoAdjust.compareAndSet(AutoAdjustState.RUNNING, AutoAdjustState.IDLE)
    }

    fun showNow() {
        app.peekRequests.tryEmit(Unit)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer { HomeViewModel(this[APPLICATION_KEY] as JhaankoApp) }
        }
    }
}
