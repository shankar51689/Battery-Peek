package com.ms.jhaanko.ui

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.ms.jhaanko.JhaankoApp
import com.ms.jhaanko.peek.EyeLayout
import com.ms.jhaanko.photo.CharacterMaker
import com.ms.jhaanko.photo.MakeResult
import com.ms.jhaanko.photo.ManualCrop
import com.ms.jhaanko.photo.PhotoCharacter
import com.ms.jhaanko.photo.PhotoKind
import com.ms.jhaanko.photo.PhotoProblem
import com.ms.jhaanko.photo.loadPhoto
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface PhotoStep {
    data object Closed : PhotoStep
    data class Working(val downloading: Boolean = false) : PhotoStep
    data class Problem(val problem: PhotoProblem) : PhotoStep
    data class Crop(val photo: Bitmap) : PhotoStep
    data class Edit(
        val character: PhotoCharacter,
        val kind: PhotoKind,
        val blurry: Boolean,
        val name: String = "",
        val saving: Boolean = false,
        val saveFailed: Boolean = false,
    ) : PhotoStep
}

/** Walks one photo from the picker to a saved character. */
class PhotoCharacterViewModel(private val app: JhaankoApp) : ViewModel() {

    private val maker = CharacterMaker()
    private val state = MutableStateFlow<PhotoStep>(PhotoStep.Closed)
    val step: StateFlow<PhotoStep> = state.asStateFlow()

    private var photo: Bitmap? = null
    private var job: Job? = null

    fun onPicked(uri: Uri) = work {
        val loaded = app.contentResolver.loadPhoto(uri)
        photo = loaded
        if (loaded == null) MakeResult.Failed(PhotoProblem.UNREADABLE) else make(loaded, wholeThing = false)
    }

    /** The app took only the head, but the user wants everything that was in front. */
    fun useWholeThing() {
        val current = photo ?: return
        work { make(current, wholeThing = true) }
    }

    fun openCrop() {
        photo?.let { state.value = PhotoStep.Crop(it) }
    }

    fun onCropped(crop: ManualCrop) {
        val current = photo ?: return
        work { maker.makeManually(current, crop) }
    }

    fun setEyes(transform: (EyeLayout) -> EyeLayout) =
        edit { it.copy(character = it.character.withEyes(transform(it.character.eyes))) }

    fun setName(name: String) = edit { it.copy(name = name.take(MAX_NAME_LENGTH)) }

    /** Saves and selects the character. */
    fun save(defaultName: String) {
        val draft = state.value as? PhotoStep.Edit ?: return
        if (draft.saving) return
        state.value = draft.copy(saving = true, saveFailed = false)
        viewModelScope.launch {
            try {
                val saved = app.characters.save(draft.name.trim().ifEmpty { defaultName }, draft.character)
                app.settings.update { it.copy(characterKey = saved.key) }
                close()
            } catch (e: IOException) {
                Log.w("PhotoCharacter", "Could not save", e)
                edit { it.copy(saving = false, saveFailed = true) }
            }
        }
    }

    fun close() {
        job?.cancel()
        photo = null
        state.value = PhotoStep.Closed
    }

    private suspend fun make(photo: Bitmap, wholeThing: Boolean) = maker.make(photo, wholeThing) {
        state.update { if (it is PhotoStep.Working) PhotoStep.Working(downloading = true) else it }
    }

    private fun work(block: suspend () -> MakeResult) {
        job?.cancel()
        state.value = PhotoStep.Working()
        job = viewModelScope.launch {
            state.value = when (val result = block()) {
                is MakeResult.Made -> PhotoStep.Edit(result.character, result.kind, result.blurry)
                is MakeResult.Failed -> PhotoStep.Problem(result.problem)
            }
        }
    }

    private fun edit(transform: (PhotoStep.Edit) -> PhotoStep) =
        state.update { if (it is PhotoStep.Edit) transform(it) else it }

    companion object {
        private const val MAX_NAME_LENGTH = 16

        val Factory = viewModelFactory {
            initializer { PhotoCharacterViewModel(this[APPLICATION_KEY] as JhaankoApp) }
        }
    }
}
