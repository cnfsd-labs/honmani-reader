package app.honmani.reader.data.settings

import app.honmani.reader.audio.AmbienceScene
import app.honmani.reader.platform.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The background sound while reading: which one (none by default) and how loud. */
class AmbienceSettings(private val preferences: KeyValueStore) {
    private val _scene = MutableStateFlow(readScene())
    val scene: StateFlow<AmbienceScene> = _scene.asStateFlow()

    private val _volume = MutableStateFlow(readVolume())

    /** 5 to 100, on top of the device's media volume. */
    val volume: StateFlow<Int> = _volume.asStateFlow()

    fun setScene(scene: AmbienceScene) {
        _scene.value = scene
        preferences.edit { putString(KEY_SCENE, scene.name) }
    }

    fun setVolume(percent: Int) {
        val value = percent.coerceIn(MIN_VOLUME, MAX_VOLUME)
        _volume.value = value
        preferences.edit { putInt(KEY_VOLUME, value) }
    }

    /** Reads the stored values again (a backup was restored). */
    fun reload() {
        _scene.value = readScene()
        _volume.value = readVolume()
    }

    private fun readScene(): AmbienceScene {
        val name = preferences.getString(KEY_SCENE, null)
        return AmbienceScene.entries.firstOrNull { it.name == name } ?: AmbienceScene.OFF
    }

    private fun readVolume(): Int = preferences.getInt(KEY_VOLUME, DEFAULT_VOLUME).coerceIn(MIN_VOLUME, MAX_VOLUME)

    companion object {
        const val KEY_SCENE = "ambience_scene"
        const val KEY_VOLUME = "ambience_volume"
        const val MIN_VOLUME = 5
        const val MAX_VOLUME = 100
        const val DEFAULT_VOLUME = 50
    }
}
