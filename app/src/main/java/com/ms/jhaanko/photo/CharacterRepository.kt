package com.ms.jhaanko.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.ms.jhaanko.peek.CharacterId
import com.ms.jhaanko.peek.EyeLayout
import com.ms.jhaanko.peek.PeekCharacter
import com.ms.jhaanko.peek.builtInCharacter
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** Photo characters live in the app's private storage as `<id>.png` plus `<id>.json`. */
class CharacterRepository(context: Context, scope: CoroutineScope) {

    private val folder = File(context.filesDir, "characters")
    private val state = MutableStateFlow<List<SavedCharacter>>(emptyList())

    /** Oldest first. */
    val saved: StateFlow<List<SavedCharacter>> = state.asStateFlow()

    init {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { loadAll() }
            // Something may have been saved while the old ones were still loading.
            state.update { current -> loaded.filter { old -> current.none { it.id == old.id } } + current }
        }
    }

    /** Never fails: an unknown or deleted character becomes Billu. */
    fun resolve(key: String): PeekCharacter =
        state.value.find { it.key == key }?.character
            ?: builtInCharacter(CharacterId.entries.find { it.name == key } ?: CharacterId.BILLU)

    /** @throws IOException when the phone storage is full. */
    suspend fun save(name: String, character: PhotoCharacter): SavedCharacter {
        val entry = SavedCharacter(UUID.randomUUID().toString(), name, character)
        withContext(Dispatchers.IO) { write(entry) }
        state.update { it + entry }
        return entry
    }

    suspend fun delete(id: String) {
        state.update { list -> list.filterNot { it.id == id } }
        withContext(Dispatchers.IO) {
            info(id).delete()
            picture(id).delete()
        }
    }

    private fun picture(id: String) = File(folder, "$id.png")
    private fun info(id: String) = File(folder, "$id.json")

    private fun write(entry: SavedCharacter) {
        folder.mkdirs()
        val c = entry.character
        val complete = picture(entry.id).outputStream().use { c.bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!complete) throw IOException("Could not write the picture")
        // Written last: a character without this file is ignored.
        info(entry.id).writeText(
            JSONObject()
                .put("name", entry.name)
                .put("created", System.currentTimeMillis())
                .put("top", c.top.toDouble())
                .put("color", c.color)
                .put("leftX", c.eyes.leftX.toDouble())
                .put("leftY", c.eyes.leftY.toDouble())
                .put("rightX", c.eyes.rightX.toDouble())
                .put("rightY", c.eyes.rightY.toDouble())
                .put("eyeSize", c.eyes.size.toDouble())
                .toString(),
        )
    }

    private fun loadAll(): List<SavedCharacter> =
        folder.listFiles { file -> file.extension == "json" }.orEmpty()
            .mapNotNull { file -> load(file) }
            .sortedBy { it.first }
            .map { it.second }

    private fun load(file: File): Pair<Long, SavedCharacter>? = try {
        val id = file.nameWithoutExtension
        val json = JSONObject(file.readText())
        fun number(key: String) = json.getDouble(key).toFloat()
        BitmapFactory.decodeFile(picture(id).path)?.let { bitmap ->
            bitmap.setHasMipMap(true)
            val eyes = EyeLayout(
                number("leftX"), number("leftY"), number("rightX"), number("rightY"), number("eyeSize"),
            )
            val character = PhotoCharacter(bitmap, number("top"), json.getInt("color"), eyes)
            json.getLong("created") to SavedCharacter(id, json.getString("name"), character)
        }
    } catch (e: JSONException) {
        Log.w(TAG, "Skipping a damaged character", e)
        null
    } catch (e: IOException) {
        Log.w(TAG, "Skipping an unreadable character", e)
        null
    }

    private companion object {
        const val TAG = "CharacterRepository"
    }
}
