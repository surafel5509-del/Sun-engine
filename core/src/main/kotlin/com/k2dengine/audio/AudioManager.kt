package com.k2dengine.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music as GdxMusic
import com.badlogic.gdx.audio.Sound as GdxSound
import com.badlogic.gdx.files.FileHandle
import com.k2dengine.core.Component
import com.k2dengine.math.Vector2
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import java.util.concurrent.ConcurrentHashMap

/**
 * Audio system managing music playback and one-shot sound effects.
 *
 * All volumes are linear in the 0..1 range and are multiplied with
 * [masterVolume].
 */
class AudioManager {

    // ----------------------------------------------------------------
    // Volumes
    // ----------------------------------------------------------------

    var masterVolume: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            applyVolumes()
        }

    var musicVolume: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            applyVolumes()
        }

    var sfxVolume: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            applyVolumes()
        }

    var muted: Boolean = false
        set(value) {
            field = value
            applyVolumes()
        }

    // ----------------------------------------------------------------
    // Channels
    // ----------------------------------------------------------------

    private val _musicChannels = ConcurrentHashMap<String, MusicChannel>()
    private val _soundInstances = ConcurrentHashMap<Long, SoundInstance>()
    private var _nextSoundId = 1L

    private val _musicEventChannel = Channel<MusicEvent>(64)
    private val _sfxEventChannel = Channel<SfxEvent>(64)

    val musicEvents: ReceiveChannel<MusicEvent> = _musicEventChannel
    val sfxEvents: ReceiveChannel<SfxEvent> = _sfxEventChannel

    private var _initialized = false
    private var _paused = false

    // ----------------------------------------------------------------
    // Lifecycle
    // ----------------------------------------------------------------

    fun initialize() {
        if (_initialized) return
        _initialized = true
    }

    fun update(deltaTime: Float) {
        for ((name, channel) in _musicChannels) {
            channel.update(deltaTime)
            val music = channel.music
            if (!music.isPlaying && !channel.paused && channel.loop && music.position > 0f) {
                music.play()
            }
            if (!channel.loop && !music.isPlaying && !channel.paused) {
                stopMusic(name)
            }
        }

        _elapsed += deltaTime
        val finished = _soundInstances.filterValues { _elapsed - it.startedAt >= it.maxAge }.keys
        for (id in finished) {
            _soundInstances.remove(id)?.sound?.dispose()
            _sfxEventChannel.trySend(SfxEvent.Stopped(id))
        }
    }

    fun pause() {
        _paused = true
        for (channel in _musicChannels.values) {
            if (channel.music.isPlaying) {
                channel.music.pause()
                channel.paused = true
            }
        }
        for (instance in _soundInstances.values) {
            instance.sound.pause()
        }
    }

    fun resume() {
        _paused = false
        for (channel in _musicChannels.values) {
            if (channel.paused) {
                channel.music.play()
                channel.paused = false
            }
        }
        for (instance in _soundInstances.values) {
            instance.sound.resume()
        }
    }

    fun dispose() {
        for (channel in _musicChannels.values) {
            runCatching { channel.music.dispose() }
        }
        _musicChannels.clear()
        for (instance in _soundInstances.values) {
            runCatching { instance.sound.dispose() }
        }
        _soundInstances.clear()
        _musicEventChannel.close()
        _sfxEventChannel.close()
        _initialized = false
    }

    // ----------------------------------------------------------------
    // Music
    // ----------------------------------------------------------------

    fun loadMusic(path: String): GdxMusic = Gdx.audio.newMusic(resolve(path))

    fun playMusic(
        path: String,
        loop: Boolean = true,
        volume: Float = 1f,
        fadeIn: Float = 0f
    ): String {
        val key = path
        stopMusic(key)
        val music = runCatching { loadMusic(path) }.getOrNull() ?: return key
        music.isLooping = loop
        music.volume = (if (muted) 0f else volume * musicVolume * masterVolume).coerceIn(0f, 1f)
        music.play()
        val channel = MusicChannel(key, music, loop, volume)
        if (fadeIn > 0f) channel.fadeIn = fadeIn
        _musicChannels[key] = channel
        _musicEventChannel.trySend(MusicEvent.Started(key))
        return key
    }

    fun stopMusic(name: String? = null) {
        if (name == null) {
            for (key in _musicChannels.keys.toList()) stopMusic(key)
            return
        }
        _musicChannels.remove(name)?.let { channel ->
            runCatching {
                channel.music.stop()
                channel.music.dispose()
            }
            _musicEventChannel.trySend(MusicEvent.Stopped(name))
        }
    }

    fun pauseMusic(name: String? = null) {
        for ((key, channel) in _musicChannels) {
            if (name == null || name == key) {
                channel.music.pause()
                channel.paused = true
            }
        }
    }

    fun resumeMusic(name: String? = null) {
        for ((key, channel) in _musicChannels) {
            if (name == null || name == key) {
                channel.music.play()
                channel.paused = false
            }
        }
    }

    fun setMusicVolume(name: String, volume: Float) {
        _musicChannels[name]?.volume = volume.coerceIn(0f, 1f)
        applyVolumes()
    }

    val isMusicPlaying: Boolean get() = _musicChannels.values.any { it.music.isPlaying }

    fun isMusicPlaying(name: String): Boolean = _musicChannels[name]?.music?.isPlaying == true

    // ----------------------------------------------------------------
    // Sound effects
    // ----------------------------------------------------------------

    fun loadSound(path: String): GdxSound = Gdx.audio.newSound(resolve(path))

    fun playSound(
        path: String,
        volume: Float = 1f,
        pitch: Float = 1f,
        pan: Float = 0f,
        loop: Boolean = false
    ): Long {
        val sound = runCatching { loadSound(path) }.getOrNull() ?: return -1L
        val effective = if (muted) 0f else (volume * sfxVolume * masterVolume).coerceIn(0f, 1f)
        val id = if (pan == 0f && pitch == 1f) {
            sound.play(effective, 1f, 0f)
        } else {
            sound.play(effective, pitch, pan.coerceIn(-1f, 1f))
        }
        if (loop) sound.setLooping(id, true)
        _soundInstances[id] = SoundInstance(id, sound, volume, _elapsed)
        _sfxEventChannel.trySend(SfxEvent.Started(id))
        return id
    }

    fun playSound(sound: GdxSound, volume: Float = 1f, pitch: Float = 1f, pan: Float = 0f): Long {
        val id = sound.play(if (muted) 0f else volume * sfxVolume * masterVolume, pitch, pan)
        _soundInstances[id] = SoundInstance(id, sound, volume, _elapsed)
        return id
    }

    /** Plays a sound positioned in the world (panning is derived from x). */
    fun playSound3D(
        path: String,
        position: Vector2,
        listener: Vector2 = Vector2(),
        volume: Float = 1f
    ): Long {
        val pan = (position.x - listener.x).coerceIn(-1f, 1f) / 400f
        return playSound(path, volume, 1f, pan)
    }

    fun stopSound(id: Long) {
        _soundInstances.remove(id)?.let { instance ->
            runCatching {
                instance.sound.stop(id)
                instance.sound.dispose()
            }
            _sfxEventChannel.trySend(SfxEvent.Stopped(id))
        }
    }

    fun stopAllSounds() {
        for (id in _soundInstances.keys.toList()) stopSound(id)
    }

    fun pauseSound(id: Long) {
        _soundInstances[id]?.let { runCatching { it.sound.pause(id) } }
    }

    fun resumeSound(id: Long) {
        _soundInstances[id]?.let { runCatching { it.sound.resume(id) } }
    }

    fun setSoundVolume(id: Long, volume: Float) {
        _soundInstances[id]?.let { instance ->
            instance.volume = volume
            runCatching { instance.sound.setVolume(id, volume * sfxVolume * masterVolume) }
        }
    }

    fun setSoundPitch(id: Long, pitch: Float) {
        _soundInstances[id]?.let { runCatching { it.sound.setPitch(id, pitch) } }
    }

    fun isSoundPlaying(id: Long): Boolean = _soundInstances.containsKey(id)

    // ----------------------------------------------------------------
    // Internals
    // ----------------------------------------------------------------

    private fun resolve(path: String): FileHandle {
        val internal = Gdx.files.internal(path)
        return if (internal.exists()) internal else Gdx.files.absolute(path)
    }

    private fun applyVolumes() {
        val musicGain = if (muted) 0f else musicVolume * masterVolume
        val sfxGain = if (muted) 0f else sfxVolume * masterVolume
        for (channel in _musicChannels.values) {
            runCatching { channel.music.volume = (channel.volume * musicGain).coerceIn(0f, 1f) }
        }
        for (instance in _soundInstances.values) {
            runCatching { instance.sound.setVolume(instance.id, (instance.volume * sfxGain).coerceIn(0f, 1f)) }
        }
    }

    /** Volume automation for a playing music track. */
    private inner class MusicChannel(
        val name: String,
        val music: GdxMusic,
        val loop: Boolean,
        var volume: Float
    ) {
        var paused = false
        var fadeIn = 0f
        private var _elapsed = 0f

        fun update(deltaTime: Float) {
            if (fadeIn <= 0f) return
            _elapsed += deltaTime
            val t = (_elapsed / fadeIn).coerceIn(0f, 1f)
            runCatching {
                music.volume = (volume * t * musicVolume * masterVolume).coerceIn(0f, 1f)
            }
            if (t >= 1f) fadeIn = 0f
        }
    }

    private var _elapsed = 0f

    private class SoundInstance(
        val id: Long,
        val sound: GdxSound,
        var volume: Float,
        val startedAt: Float,
        val maxAge: Float = 5f
    )
}

/**
 * A clip is either music (streamed) or a sound effect (fully loaded).
 */
data class AudioClip(
    val path: String,
    val isMusic: Boolean = false,
    val volume: Float = 1f
)

/**
 * Component that plays a sound when the game object starts and optionally
 * loops it.
 */
class AudioSource : Component() {

    var clip: AudioClip? = null
    var loop = false
    var playOnAwake = false
    var spatial = false

    private var _playingId = -1L

    override fun onStart() {
        if (playOnAwake) play()
    }

    override fun onDestroy() {
        stop()
    }

    fun play(): Long {
        val clip = clip ?: return -1L
        val audio = com.k2dengine.core.Engine.instance?.audioManager ?: return -1L
        _playingId = if (clip.isMusic) {
            audio.playMusic(clip.path, loop, clip.volume)
            -1L
        } else if (spatial) {
            audio.playSound3D(clip.path, transform.worldPosition, volume = clip.volume)
        } else {
            audio.playSound(clip.path, clip.volume, loop = loop)
        }
        return _playingId
    }

    fun stop() {
        val audio = com.k2dengine.core.Engine.instance?.audioManager ?: return
        if (_playingId >= 0) audio.stopSound(_playingId)
        clip?.takeIf { it.isMusic }?.let { audio.stopMusic(it.path) }
        _playingId = -1L
    }

    fun pause() {
        val audio = com.k2dengine.core.Engine.instance?.audioManager ?: return
        if (_playingId >= 0) audio.pauseSound(_playingId)
    }

    fun resume() {
        val audio = com.k2dengine.core.Engine.instance?.audioManager ?: return
        if (_playingId >= 0) audio.resumeSound(_playingId)
    }

    fun setVolume(volume: Float) {
        val audio = com.k2dengine.core.Engine.instance?.audioManager ?: return
        if (_playingId >= 0) audio.setSoundVolume(_playingId, volume)
    }

    val isPlaying: Boolean
        get() = _playingId >= 0 &&
            (com.k2dengine.core.Engine.instance?.audioManager?.isSoundPlaying(_playingId) == true)
}

/**
 * Music playback events.
 */
sealed class MusicEvent {
    data class Started(val name: String) : MusicEvent()
    data class Stopped(val name: String) : MusicEvent()
}

/**
 * Sound effect events.
 */
sealed class SfxEvent {
    data class Started(val id: Long) : SfxEvent()
    data class Stopped(val id: Long) : SfxEvent()
}
