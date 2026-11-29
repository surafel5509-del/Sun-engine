package com.k2dengine.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music as GdxMusic
import com.badlogic.gdx.audio.Sound as GdxSound
import com.badlogic.gdx.files.FileHandle
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import com.k2dengine.core.Engine

/**
 * Audio system managing sound effects and music playback.
 */
class AudioManager {
    
    // Master volumes
    var masterVolume: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            updateAllVolumes()
        }
    
    var musicVolume: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            _currentMusic?.volume = field * masterVolume
            _musicChannels.values.forEach { it.volume = field * masterVolume }
        }
    
    var sfxVolume: Float = 1f
        set(value) {
            field = value.coerceIn(0f, 1f)
            _soundChannels.values.forEach { it.volume = field * masterVolume }
        }
    
    // Music
    private var _currentMusic: Music? = null
    private val _musicChannels = mutableMapOf<String, MusicChannel>()
    
    // Sound effects
    private val _soundChannels = mutableMapOf<Long, SoundChannel>()
    private var _nextSoundId = 0L
    
    // Audio focus (Android)
    private var _audioFocus = true
    
    // Events
    val musicEvents: ReceiveChannel<MusicEvent> = _musicEventChannel
    private val _musicEventChannel = Channel<MusicEvent>(100)
    
    val sfxEvents: ReceiveChannel<SfxEvent> = _sfxEventChannel
    private val _sfxEventChannel = Channel<SfxEvent>(100)
    
    fun initialize() {
        // Audio focus handling for Android
        // TODO: Implement audio focus listener
    }
    
    fun update(deltaTime: Float) {
        // Update music channels
        for ((name, channel) in _musicChannels) {
            channel.update(deltaTime)
            if (channel.music.isPlaying && channel.music.position >= channel.music.duration) {
                if (channel.loop) {
                    channel.music.position = 0f
                } else {
                    stopMusic(name)
                }
            }
        }
        
        // Clean up finished sound channels
        _soundChannels.entries.removeIf { (_, channel) ->
            if (!channel.sound.isPlaying) {
                channel.sound.dispose()
                _sfxEventChannel.trySend(SfxEvent.Stopped(channel.id))
                true
            } else false
        }
    }
    
    fun pause() {
        _currentMusic?.pause()
        for (channel in _musicChannels.values) {
            channel.music.pause()
        }
        for (channel in _soundChannels.values) {
            channel.sound.pause()
        }
    }
    
    fun resume() {
        if (_audioFocus) {
            _currentMusic?.play()
            for (channel in _musicChannels.values) {
                if (channel.wasPlaying) channel.music.play()
            }
            for (channel in _soundChannels.values) {
                if (channel.wasPlaying) channel.sound.resume()
            }
        }
    }
    
    fun dispose() {
        _currentMusic?.dispose()
        for (channel in _musicChannels.values) {
            channel.music.dispose()
        }
        for (channel in _soundChannels.values) {
            channel.sound.dispose()
        }
        _musicChannels.clear()
        _soundChannels.clear()
        _musicEventChannel.close()
        _sfxEventChannel.close()
    }
    
    // Music playback
    fun playMusic(path: String, loop: Boolean = true, fadeIn: Float = 0f): Music {
        val music = loadMusic(path)
        playMusic(music, loop, fadeIn)
        return music
    }
    
    fun playMusic(music: Music, loop: Boolean = true, fadeIn: Float = 0f) {
        stopCurrentMusic(fadeIn)
        
        val channel = MusicChannel(music, loop, fadeIn)
        _musicChannels[music.path] = channel
        _currentMusic = music
        
        music.loop = loop
        music.volume = musicVolume * masterVolume
        if (fadeIn > 0f) {
            music.volume = 0f
            channel.fadeIn(fadeIn)
        }
        music.play()
        
        _musicEventChannel.trySend(MusicEvent.Started(music.path))
    }
    
    fun stopMusic(path: String? = null, fadeOut: Float = 0f) {
        val targetPath = path ?? _currentMusic?.path
        targetPath?.let { path ->
            _musicChannels[path]?.let { channel ->
                if (fadeOut > 0f) {
                    channel.fadeOut(fadeOut) { stopMusicInternal(path) }
                } else {
                    stopMusicInternal(path)
                }
            }
        }
    }
    
    private fun stopMusicInternal(path: String) {
        _musicChannels.remove(path)?.let { channel ->
            channel.music.stop()
            channel.music.dispose()
            _musicEventChannel.trySend(MusicEvent.Stopped(path))
            if (_currentMusic?.path == path) _currentMusic = null
        }
    }
    
    private fun stopCurrentMusic(fadeOut: Float) {
        _currentMusic?.let { music ->
            stopMusic(music.path, fadeOut)
        }
    }
    
    fun pauseMusic(path: String? = null) {
        val targetPath = path ?? _currentMusic?.path
        targetPath?.let { _musicChannels[it]?.music?.pause() }
    }
    
    fun resumeMusic(path: String? = null) {
        val targetPath = path ?? _currentMusic?.path
        targetPath?.let { _musicChannels[it]?.music?.play() }
    }
    
    fun setMusicVolume(path: String, volume: Float) {
        _musicChannels[path]?.music?.volume = volume.coerceIn(0f, 1f) * musicVolume * masterVolume
    }
    
    fun getMusicVolume(path: String): Float = _musicChannels[path]?.music?.volume ?: 0f
    
    val currentMusic: Music? get() = _currentMusic
    fun isMusicPlaying(path: String? = null): Boolean = (path?.let { _musicChannels[it]?.music?.isPlaying == true } 
        ?: _currentMusic?.isPlaying == true)
    
    // Sound effects
    fun playSound(path: String, volume: Float = 1f, pitch: Float = 1f, pan: Float = 0f, loop: Boolean = false): Long {
        val sound = loadSound(path)
        return playSound(sound, volume, pitch, pan, loop)
    }
    
    fun playSound(sound: Sound, volume: Float = 1f, pitch: Float = 1f, pan: Float = 0f, loop: Boolean = false): Long {
        val id = _nextSoundId++
        val channel = SoundChannel(id, sound, volume, pitch, pan, loop)
        _soundChannels[id] = channel
        
        sound.play(
            (volume * sfxVolume * masterVolume).coerceIn(0f, 1f),
            pitch.coerceIn(0.5f, 2f),
            pan.coerceIn(-1f, 1f)
        )
        if (loop) {
            sound.loop(id)
        }
        
        _sfxEventChannel.trySend(SfxEvent.Started(id, sound.path))
        return id
    }
    
    fun stopSound(id: Long) {
        _soundChannels[id]?.let { channel ->
            channel.sound.stop(id)
            channel.sound.dispose()
            _soundChannels.remove(id)
            _sfxEventChannel.trySend(SfxEvent.Stopped(id))
        }
    }
    
    fun pauseSound(id: Long) {
        _soundChannels[id]?.sound?.pause(id)
    }
    
    fun resumeSound(id: Long) {
        _soundChannels[id]?.sound?.resume(id)
    }
    
    fun setSoundVolume(id: Long, volume: Float) {
        _soundChannels[id]?.sound?.setVolume(id, (volume * sfxVolume * masterVolume).coerceIn(0f, 1f))
    }
    
    fun setSoundPitch(id: Long, pitch: Float) {
        _soundChannels[id]?.sound?.setPitch(id, pitch.coerceIn(0.5f, 2f))
    }
    
    fun setSoundPan(id: Long, pan: Float) {
        _soundChannels[id]?.sound?.setPan(id, pan.coerceIn(-1f, 1f), (sfxVolume * masterVolume).coerceIn(0f, 1f))
    }
    
    fun isSoundPlaying(id: Long): Boolean = _soundChannels[id]?.sound?.isPlaying(id) == true
    
    fun stopAllSounds() {
        for (id in _soundChannels.keys) {
            stopSound(id)
        }
    }
    
    // Loading
    fun loadMusic(path: String): Music {
        val file = Gdx.files.internal(path)
        return Music(Gdx.audio.newMusic(file), path)
    }
    
    fun loadSound(path: String): Sound {
        val file = Gdx.files.internal(path)
        return Sound(Gdx.audio.newSound(file), path)
    }
    
    // 3D audio (stereo panning based on position)
    fun playSound3D(path: String, listenerPos: com.k2dengine.math.Vector2, sourcePos: com.k2dengine.math.Vector2, 
                     maxDistance: Float = 10f, volume: Float = 1f, pitch: Float = 1f): Long {
        val direction = (sourcePos - listenerPos).normalized()
        val distance = listenerPos.distanceTo(sourcePos)
        val pan = direction.x.coerceIn(-1f, 1f)
        val attenuation = (1f - distance / maxDistance).coerceIn(0f, 1f)
        return playSound(path, volume * attenuation, pitch, pan)
    }
    
    // Internal
    private fun updateAllVolumes() {
        _currentMusic?.volume = musicVolume * masterVolume
        for (channel in _musicChannels.values) {
            channel.music.volume = musicVolume * masterVolume
        }
        for (channel in _soundChannels.values) {
            channel.sound.setVolume(channel.id, sfxVolume * masterVolume)
        }
    }
    
    // Audio focus (Android)
    fun onAudioFocusGained() {
        _audioFocus = true
        resume()
    }
    
    fun onAudioFocusLost() {
        _audioFocus = false
        pause()
    }
}

/**
 * Music wrapper.
 */
class Music(private val _gdxMusic: GdxMusic, val path: String) {
    
    val gdxMusic: GdxMusic get() = _gdxMusic
    
    var volume: Float
        get() = _gdxMusic.volume
        set(value) { _gdxMusic.volume = value.coerceIn(0f, 1f) }
    
    var loop: Boolean
        get() = _gdxMusic.isLooping
        set(value) { _gdxMusic.isLooping = value }
    
    var position: Float
        get() = _gdxMusic.position
        set(value) { _gdxMusic.position = value }
    
    val duration: Float get() = _gdxMusic.length
    val isPlaying: Boolean get() = _gdxMusic.isPlaying
    
    fun play() { _gdxMusic.play() }
    fun pause() { _gdxMusic.pause() }
    fun stop() { _gdxMusic.stop() }
    fun dispose() { _gdxMusic.dispose() }
    
    // Fading
    fun fadeIn(duration: Float, onComplete: (() -> Unit)? = null) {
        // TODO: Implement coroutine-based fading
    }
    
    fun fadeOut(duration: Float, onComplete: (() -> Unit)? = null) {
        // TODO: Implement coroutine-based fading
    }
}

/**
 * Sound effect wrapper.
 */
class Sound(private val _gdxSound: GdxSound, val path: String) {
    
    val gdxSound: GdxSound get() = _gdxSound
    
    fun play(volume: Float = 1f, pitch: Float = 1f, pan: Float = 0f): Long {
        return _gdxSound.play(volume, pitch, pan)
    }
    
    fun play(id: Long, volume: Float = 1f, pitch: Float = 1f, pan: Float = 0f) {
        _gdxSound.play(volume, pitch, pan)
    }
    
    fun loop(id: Long) { _gdxSound.loop(id) }
    fun stop(id: Long) { _gdxSound.stop(id) }
    fun pause(id: Long) { _gdxSound.pause(id) }
    fun resume(id: Long) { _gdxSound.resume(id) }
    fun dispose() { _gdxSound.dispose() }
    
    fun setVolume(id: Long, volume: Float) { _gdxSound.setVolume(id, volume) }
    fun setPitch(id: Long, pitch: Float) { _gdxSound.setPitch(id, pitch) }
    fun setPan(id: Long, pan: Float, volume: Float = 1f) { _gdxSound.setPan(id, pan, volume) }
    fun setLooping(id: Long, looping: Boolean) { _gdxSound.setLooping(id, looping) }
    
    fun isPlaying(id: Long): Boolean = _gdxSound.isPlaying(id)
}

/**
 * Music channel for tracking state.
 */
class MusicChannel(
    val music: Music,
    val loop: Boolean,
    val fadeInDuration: Float
) {
    var wasPlaying = false
    var fadeInProgress = false
    var fadeOutProgress = false
    
    fun update(deltaTime: Float) {
        // Handle fade in/out
    }
    
    fun fadeIn(duration: Float) {
        fadeInProgress = true
        // TODO: Implement
    }
    
    fun fadeOut(duration: Float, onComplete: () -> Unit) {
        fadeOutProgress = true
        // TODO: Implement
    }
}

/**
 * Sound channel for tracking state.
 */
class SoundChannel(
    val id: Long,
    val sound: Sound,
    val initialVolume: Float,
    val initialPitch: Float,
    val initialPan: Float,
    val loop: Boolean
) {
    var wasPlaying = true
}

/**
 * Music events.
 */
sealed class MusicEvent {
    data class Started(val path: String) : MusicEvent()
    data class Stopped(val path: String) : MusicEvent()
    data class Paused(val path: String) : MusicEvent()
    data class Resumed(val path: String) : MusicEvent()
    data class Looped(val path: String) : MusicEvent()
    data class Finished(val path: String) : MusicEvent()
}

/**
 * Sound effect events.
 */
sealed class SfxEvent {
    data class Started(val id: Long, val path: String) : SfxEvent()
    data class Stopped(val id: Long) : SfxEvent()
    data class Paused(val id: Long) : SfxEvent()
    data class Resumed(val id: Long) : SfxEvent()
}

/**
 * Audio source component for GameObjects.
 */
class AudioSource : com.k2dengine.core.Component() {
    
    var clip: AudioClip? = null
    var volume = 1f
    var pitch = 1f
    var pan = 0f
    var loop = false
    var playOnAwake = true
    var spatialBlend = 0f // 0 = 2D, 1 = 3D
    var maxDistance = 10f
    var minDistance = 1f
    var rolloffMode: RolloffMode = RolloffMode.Logarithmic
    
    private var _playingId: Long = -1
    private var _isPlaying = false
    
    enum class RolloffMode {
        Linear, Logarithmic, Custom
    }
    
    override fun onAwake() {
        if (playOnAwake && clip != null) {
            play()
        }
    }
    
    override fun onDestroy() {
        stop()
    }
    
    fun play() {
        clip?.let { audioClip ->
            if (spatialBlend > 0f && audioClip.is3D) {
                // 3D audio - would need listener position
                _playingId = Engine.instance?.audioManager?.playSound3D(
                    audioClip.path, 
                    com.k2dengine.math.Vector2.ZERO, // listener
                    transform.worldPosition,
                    maxDistance,
                    volume,
                    pitch
                ) ?: -1
            } else {
                _playingId = Engine.instance?.audioManager?.playSound(
                    audioClip, volume, pitch, pan, loop
                ) ?: -1
            }
            _isPlaying = true
        }
    }
    
    fun stop() {
        if (_playingId >= 0) {
            Engine.instance?.audioManager?.stopSound(_playingId)
            _playingId = -1
            _isPlaying = false
        }
    }
    
    fun pause() {
        if (_playingId >= 0) {
            Engine.instance?.audioManager?.pauseSound(_playingId)
        }
    }
    
    fun resume() {
        if (_playingId >= 0) {
            Engine.instance?.audioManager?.resumeSound(_playingId)
        }
    }
    
    fun setVolume(volume: Float) {
        this.volume = volume
        if (_playingId >= 0) {
            Engine.instance?.audioManager?.setSoundVolume(_playingId, volume)
        }
    }
    
    fun setPitch(pitch: Float) {
        this.pitch = pitch
        if (_playingId >= 0) {
            Engine.instance?.audioManager?.setSoundPitch(_playingId, pitch)
        }
    }
    
    val isPlaying: Boolean get() = _isPlaying && (_playingId < 0 || Engine.instance?.audioManager?.isSoundPlaying(_playingId) == true)
}

/**
 * Audio clip asset.
 */
class AudioClip(
    val path: String,
    val isMusic: Boolean = false,
    val is3D: Boolean = false
) {
    val sound: Sound? get() = if (!isMusic) Engine.instance?.audioManager?.loadSound(path) else null
    val music: com.k2dengine.audio.Music? get() = if (isMusic) Engine.instance?.audioManager?.loadMusic(path) else null
    
    companion object {
        fun music(path: String) = AudioClip(path, isMusic = true)
        fun sound(path: String, is3D: Boolean = false) = AudioClip(path, isMusic = false, is3D = is3D)
    }
}
