package com.k2dengine.assets

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture as GdxTexture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.TextureAtlas as GdxTextureAtlas
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator
import com.k2dengine.audio.AudioClip
import com.k2dengine.rendering.Texture as K2DTexture
import com.k2dengine.rendering.TextureAtlas as K2DTextureAtlas
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Handle to a (possibly still loading) asset.
 */
interface AssetHandle<T> {
    val key: String
    val isLoaded: Boolean
    val isDisposed: Boolean
    fun get(): T?
    fun getOrThrow(): T
    fun dispose()
}

/**
 * Asset loading states reported through [AssetManager.loadEvents].
 */
sealed class LoadEvent {
    data class Started(val key: String) : LoadEvent()
    data class Completed(val key: String, val success: Boolean) : LoadEvent()
}

/**
 * Asset management with caching, async loading and reference counting.
 *
 * Assets are cached by key, e.g. `texture:player.png`, so repeated loads are
 * free. Use [retain]/[release] when several systems share an asset.
 */
class AssetManager : CoroutineScope by CoroutineScope(SupervisorJob() + Dispatchers.IO) {

    private val _cache = ConcurrentHashMap<String, Entry<*>>()
    private val _referenceCounts = ConcurrentHashMap<String, Int>()
    private val _disposables = mutableListOf<com.badlogic.gdx.utils.Disposable>()

    private val _loadEventChannel = Channel<LoadEvent>(128)
    val loadEvents: ReceiveChannel<LoadEvent> = _loadEventChannel

    private var _pendingLoads = 0

    /** 0..1 progress of the outstanding asynchronous loads. */
    val progress: Float
        get() = if (_pendingLoads <= 0) 1f else 1f - (_pendingLoads.toFloat() / _startedLoads.coerceAtLeast(1))

    private var _startedLoads = 0

    val isLoading: Boolean get() = _pendingLoads > 0

    val assetCount: Int get() = _cache.size

    fun initialize() {
        // Nothing to do: assets are created lazily.
    }

    /** Returns true while assets are still loading. */
    fun update(deltaTime: Float): Boolean = isLoading

    // ------------------------------------------------------------------
    // Textures
    // ------------------------------------------------------------------

    fun loadTexture(path: String): AssetHandle<K2DTexture> =
        getOrLoad("texture:$path") {
            K2DTexture(GdxTexture(file(path)))
        }

    fun loadTextureAsync(path: String, callback: ((AssetHandle<K2DTexture>) -> Unit)? = null): AssetHandle<K2DTexture> {
        val handle = loadTexture(path)
        callback?.let { post { it(handle) } }
        return handle
    }

    fun loadTextureAtlas(path: String): AssetHandle<K2DTextureAtlas> =
        getOrLoad("atlas:$path") {
            K2DTextureAtlas(GdxTextureAtlas(file(path)))
        }

    fun loadTextureAtlasAsync(path: String, callback: ((AssetHandle<K2DTextureAtlas>) -> Unit)? = null): AssetHandle<K2DTextureAtlas> {
        val handle = loadTextureAtlas(path)
        callback?.let { post { it(handle) } }
        return handle
    }

    fun loadPixmap(path: String): AssetHandle<Pixmap> =
        getOrLoad("pixmap:$path") {
            Pixmap(file(path))
        }

    // ------------------------------------------------------------------
    // Fonts
    // ------------------------------------------------------------------

    fun loadFont(path: String, size: Int = 16): AssetHandle<BitmapFont> =
        getOrLoad("font:$path:$size") {
            val generator = FreeTypeFontGenerator(file(path))
            try {
                generator.generateFont(
                    FreeTypeFontGenerator.FreeTypeFontParameter().apply {
                        this.size = size
                    }
                )
            } finally {
                generator.dispose()
            }
        }

    fun loadFontAsync(path: String, size: Int = 16, callback: ((AssetHandle<BitmapFont>) -> Unit)? = null): AssetHandle<BitmapFont> {
        val handle = loadFont(path, size)
        callback?.let { post { it(handle) } }
        return handle
    }

    // ------------------------------------------------------------------
    // Audio
    // ------------------------------------------------------------------

    fun loadMusic(path: String): AssetHandle<Music> =
        getOrLoad("music:$path") { Gdx.audio.newMusic(file(path)) }

    fun loadMusicAsync(path: String, callback: ((AssetHandle<Music>) -> Unit)? = null): AssetHandle<Music> {
        val handle = loadMusic(path)
        callback?.let { post { it(handle) } }
        return handle
    }

    fun loadSound(path: String): AssetHandle<Sound> =
        getOrLoad("sound:$path") { Gdx.audio.newSound(file(path)) }

    fun loadSoundAsync(path: String, callback: ((AssetHandle<Sound>) -> Unit)? = null): AssetHandle<Sound> {
        val handle = loadSound(path)
        callback?.let { post { it(handle) } }
        return handle
    }

    fun loadAudioClip(clip: AudioClip): AssetHandle<*> =
        if (clip.isMusic) loadMusic(clip.path) else loadSound(clip.path)

    // ------------------------------------------------------------------
    // Data
    // ------------------------------------------------------------------

    fun loadString(path: String): AssetHandle<String> =
        getOrLoad("json:$path") { file(path).readString("UTF-8") }

    fun loadBytes(path: String): AssetHandle<ByteArray> =
        getOrLoad("bytes:$path") { file(path).readBytes() }

    fun loadBytesAsync(path: String, callback: ((AssetHandle<ByteArray>) -> Unit)? = null): AssetHandle<ByteArray> {
        val handle = loadBytes(path)
        callback?.let { post { it(handle) } }
        return handle
    }

    // ------------------------------------------------------------------
    // Cache helpers
    // ------------------------------------------------------------------

    fun <T> get(key: String): AssetHandle<T>? {
        @Suppress("UNCHECKED_CAST")
        return _cache[key] as? AssetHandle<T>
    }

    fun getTexture(path: String): AssetHandle<K2DTexture>? = get("texture:$path")

    fun has(key: String): Boolean = _cache.containsKey(key)

    fun retain(key: String): Int {
        val count = _referenceCounts.compute(key) { _, value -> (value ?: 0) + 1 } ?: 1
        return count
    }

    fun release(key: String): Int {
        var removed = false
        val count = _referenceCounts.compute(key) { _, value ->
            if (value == null) null else (value - 1).takeIf { it > 0 } ?: run { removed = true; null }
        } ?: 0
        if (removed) unload(key)
        return count
    }

    /** Disposes a single cached asset. */
    fun unload(key: String) {
        _cache.remove(key)?.let { entry ->
            _referenceCounts.remove(key)
            entry.disposeAsset()
        }
    }

    fun unloadAll() {
        for (key in _cache.keys.toList()) unload(key)
        for (disposable in _disposables.toList()) {
            runCatching { disposable.dispose() }
        }
        _disposables.clear()
    }

    fun dispose() {
        unloadAll()
        _loadEventChannel.close()
        coroutineContext[Job]?.cancel()
    }

    // ------------------------------------------------------------------
    // Loading internals
    // ------------------------------------------------------------------

    private fun file(path: String): FileHandle {
        val internal = Gdx.files.internal(path)
        return if (internal.exists()) internal else Gdx.files.absolute(path)
    }

    private fun post(block: () -> Unit) {
        if (Gdx.app == null) block() else Gdx.app.postRunnable(block)
    }

    private fun <T> getOrLoad(key: String, loader: () -> T): AssetHandle<T> {
        @Suppress("UNCHECKED_CAST")
        (_cache[key] as? Entry<T>)?.let { return it }
        _loadEventChannel.trySend(LoadEvent.Started(key))
        return try {
            val entry = Entry(key, loader())
            @Suppress("UNCHECKED_CAST")
            (_cache.putIfAbsent(key, entry) as? Entry<T>) ?: entry.also {
                retain(key)
                _loadEventChannel.trySend(LoadEvent.Completed(key, true))
            }
        } catch (error: Throwable) {
            _loadEventChannel.trySend(LoadEvent.Completed(key, false))
            Entry<T>(key, null, error)
        }
    }

    /** Loads an asset in the background and invokes [callback] on the main thread. */
    fun <T> loadAsync(
        key: String,
        loader: () -> T,
        callback: (AssetHandle<T>) -> Unit
    ) {
        _startedLoads++
        _pendingLoads++
        launch {
            val handle = getOrLoad(key, loader)
            Gdx.app?.postRunnable {
                _pendingLoads = (_pendingLoads - 1).coerceAtLeast(0)
                callback(handle)
            }
        }
    }

    /** Preloads a batch of textures, useful for loading screens. */
    fun preloadTextures(vararg paths: String) {
        for (path in paths) loadTexture(path)
    }

    private class Entry<T>(
        override val key: String,
        private val asset: T?,
        val error: Throwable? = null
    ) : AssetHandle<T> {

        override val isLoaded: Boolean get() = asset != null

        override var isDisposed: Boolean = false
            private set

        override fun get(): T? = asset

        override fun getOrThrow(): T {
            error?.let { throw IllegalStateException("Failed to load asset '$key'", it) }
            return asset ?: throw IllegalStateException("Asset '$key' is not loaded")
        }

        override fun dispose() {
            if (isDisposed) return
            isDisposed = true
            disposeAsset()
        }

        fun disposeAsset() {
            (asset as? com.badlogic.gdx.utils.Disposable)?.let { runCatching { it.dispose() } }
            (asset as? K2DTexture)?.let { runCatching { it.dispose() } }
            (asset as? K2DTextureAtlas)?.let { runCatching { it.dispose() } }
        }

        override fun toString(): String = "AssetHandle($key, loaded=$isLoaded)"
    }
}
