package com.k2dengine.assets

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.assets.AssetManager as GdxAssetManager
import com.badlogic.gdx.assets.loaders.FileHandleResolver
import com.badlogic.gdx.assets.loaders.resolvers.InternalFileHandleResolver
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.TextureAtlas
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGeneratorLoader
import com.badlogic.gdx.graphics.g2d.freetype.FreetypeFontLoader
import com.badlogic.gdx.utils.Json
import com.k2dengine.audio.AudioClip
import com.k2dengine.rendering.Sprite
import com.k2dengine.rendering.Texture as K2DTexture
import com.k2dengine.rendering.TextureAtlas as K2DTextureAtlas
import com.k2dengine.rendering.TextureRegion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import com.k2dengine.core.Engine

/**
 * Asset management system with async loading, caching, and reference counting.
 */
class AssetManager : CoroutineScope by CoroutineScope(SupervisorJob()) {
    
    private val _gdxAssetManager = GdxAssetManager()
    private val _cache = ConcurrentHashMap<String, AssetEntry<*>>()
    private val _referenceCounts = ConcurrentHashMap<String, Int>()
    private val _loadingCallbacks = mutableMapOf<String, mutableListOf<(AssetEntry<*>) -> Unit>>()
    private val _loadQueue = Channel<LoadRequest>(100)
    private val _loadEvents = Channel<LoadEvent>(100)
    
    val loadEvents: ReceiveChannel<LoadEvent> = _loadEvents
    val progress: Float get() = _gdxAssetManager.progress
    val isLoading: Boolean get() = _gdxAssetManager.update()
    
    // Loaders registered
    private var _loadersInitialized = false
    
    fun initialize() {
        if (!_loadersInitialized) {
            // Register FreeType font loader
            _gdxAssetManager.setLoader(FreeTypeFontGenerator::class.java, FreeTypeFontGeneratorLoader(InternalFileHandleResolver()))
            _gdxAssetManager.setLoader(BitmapFont::class.java, FreetypeFontLoader(InternalFileHandleResolver()))
            
            // Start load queue processor
            launch { processLoadQueue() }
            
            _loadersInitialized = true
        }
    }
    
    fun update(deltaTime: Float): Boolean {
        return _gdxAssetManager.update()
    }
    
    fun finishLoading() {
        _gdxAssetManager.finishLoading()
    }
    
    fun finishLoadingAsset(assetName: String) {
        _gdxAssetManager.finishLoadingAsset(assetName)
    }
    
    // ========================================================================
    // Texture Loading
    // ========================================================================
    
    fun loadTexture(path: String, params: TextureLoader.TextureParams? = null): AssetHandle<Texture> {
        val key = "texture:$path"
        return getOrLoad(key, path, params) { p ->
            val texture = Texture(p)
            K2DTexture(texture)
        }
    }
    
    fun loadTextureAsync(path: String, callback: (AssetHandle<Texture>) -> Unit, params: TextureLoader.TextureParams? = null) {
        val key = "texture:$path"
        loadAsync(key, path, params, callback) { p ->
            val texture = Texture(p)
            K2DTexture(texture)
        }
    }
    
    // ========================================================================
    // TextureAtlas Loading
    // ========================================================================
    
    fun loadTextureAtlas(path: String): AssetHandle<TextureAtlas> {
        val key = "atlas:$path"
        return getOrLoad(key, path, null) { p ->
            TextureAtlas(p)
            K2DTextureAtlas(TextureAtlas(p))
        }
    }
    
    fun loadTextureAtlasAsync(path: String, callback: (AssetHandle<TextureAtlas>) -> Unit) {
        val key = "atlas:$path"
        loadAsync(key, path, null, callback) { p ->
            TextureAtlas(p)
            K2DTextureAtlas(TextureAtlas(p))
        }
    }
    
    // ========================================================================
    // BitmapFont Loading
    // ========================================================================
    
    fun loadFont(path: String, size: Int, params: FontLoader.FontParams? = null): AssetHandle<BitmapFont> {
        val key = "font:$path:$size"
        return getOrLoad(key, path, params) { p ->
            val generator = FreeTypeFontGenerator(p)
            val parameter = FreetypeFontLoader.FreeTypeFontLoaderParameter().apply {
                fontFileName = p.name()
                fontParameters.size = size
                params?.applyTo(this)
            }
            val font = generator.generateFont(parameter)
            generator.dispose()
            font
        }
    }
    
    fun loadFontAsync(path: String, size: Int, callback: (AssetHandle<BitmapFont>) -> Unit, params: FontLoader.FontParams? = null) {
        val key = "font:$path:$size"
        loadAsync(key, path, params, callback) { p ->
            val generator = FreeTypeFontGenerator(p)
            val parameter = FreetypeFontLoader.FreeTypeFontLoaderParameter().apply {
                fontFileName = p.name()
                fontParameters.size = size
                params?.applyTo(this)
            }
            val font = generator.generateFont(parameter)
            generator.dispose()
            font
        }
    }
    
    // ========================================================================
    // Audio Loading
    // ========================================================================
    
    fun loadMusic(path: String): AssetHandle<Music> {
        val key = "music:$path"
        return getOrLoad(key, path, null) { p -> Gdx.audio.newMusic(p) }
    }
    
    fun loadMusicAsync(path: String, callback: (AssetHandle<Music>) -> Unit) {
        val key = "music:$path"
        loadAsync(key, path, null, callback) { p -> Gdx.audio.newMusic(p) }
    }
    
    fun loadSound(path: String): AssetHandle<Sound> {
        val key = "sound:$path"
        return getOrLoad(key, path, null) { p -> Gdx.audio.newSound(p) }
    }
    
    fun loadSoundAsync(path: String, callback: (AssetHandle<Sound>) -> Unit) {
        val key = "sound:$path"
        loadAsync(key, path, null, callback) { p -> Gdx.audio.newSound(p) }
    }
    
    fun loadAudioClip(clip: AudioClip): AssetHandle<*> {
        return if (clip.isMusic) loadMusic(clip.path) else loadSound(clip.path)
    }
    
    // ========================================================================
    // JSON/Data Loading
    // ========================================================================
    
    fun loadJson(path: String): AssetHandle<String> {
        val key = "json:$path"
        return getOrLoad(key, path, null) { p -> p.readString() }
    }
    
    fun loadJsonAsync(path: String, callback: (AssetHandle<String>) -> Unit) {
        val key = "json:$path"
        loadAsync(key, path, null, callback) { p -> p.readString() }
    }
    
    fun loadBytes(path: String): AssetHandle<ByteArray> {
        val key = "bytes:$path"
        return getOrLoad(key, path, null) { p -> p.readBytes() }
    }
    
    fun loadBytesAsync(path: String, callback: (AssetHandle<ByteArray>) -> Unit) {
        val key = "bytes:$path"
        loadAsync(key, path, null, callback) { p -> p.readBytes() }
    }
    
    // ========================================================================
    // Pixmap Loading
    // ========================================================================
    
    fun loadPixmap(path: String): AssetHandle<Pixmap> {
        val key = "pixmap:$path"
        return getOrLoad(key, path, null) { p -> Pixmap(p) }
    }
    
    // ========================================================================
    // Generic Asset Access
    // ========================================================================
    
    @Suppress("UNCHECKED_CAST")
    fun <T> get(key: String): AssetHandle<T>? {
        val entry = _cache[key] as? AssetEntry<T>
        return entry?.handle
    }
    
    @Suppress("UNCHECKED_CAST")
    fun <T> get(path: String, type: Class<T>): AssetHandle<T>? {
        val prefix = when (type) {
            Texture::class.java -> "texture:"
            TextureAtlas::class.java -> "atlas:"
            BitmapFont::class.java -> "font:"
            Music::class.java -> "music:"
            Sound::class.java -> "sound:"
            String::class.java -> "json:"
            ByteArray::class.java -> "bytes:"
            Pixmap::class.java -> "pixmap:"
            else -> ""
        }
        return get("$prefix$path")
    }
    
    fun has(key: String): Boolean = _cache.containsKey(key)
    fun has(path: String, type: Class<*>): Boolean = get(path, type) != null
    
    // ========================================================================
    // Reference Counting
    // ========================================================================
    
    fun retain(key: String): Int {
        val count = _referenceCounts.compute(key) { _, v -> (v ?: 0) + 1 }
        _cache[key]?.lastAccessed = System.currentTimeMillis()
        return count
    }
    
    fun release(key: String): Int {
        val count = _referenceCounts.computeIfPresent(key) { _, v ->
            val newV = v - 1
            if (newV <= 0) null else newV
        } ?: 0
        
        if (count == 0) {
            unload(key)
        }
        return count
    }
    
    fun retain(path: String, type: Class<*>) {
        val prefix = when (type) {
            Texture::class.java -> "texture:"
            TextureAtlas::class.java -> "atlas:"
            BitmapFont::class.java -> "font:"
            Music::class.java -> "music:"
            Sound::class.java -> "sound:"
            String::class.java -> "json:"
            ByteArray::class.java -> "bytes:"
            Pixmap::class.java -> "pixmap:"
            else -> ""
        }
        retain("$prefix$path")
    }
    
    fun release(path: String, type: Class<*>) {
        val prefix = when (type) {
            Texture::class.java -> "texture:"
            TextureAtlas::class.java -> "atlas:"
            BitmapFont::class.java -> "font:"
            Music::class.java -> "music:"
            Sound::class.java -> "sound:"
            String::class.java -> "json:"
            ByteArray::class.java -> "bytes:"
            Pixmap::class.java -> "pixmap:"
            else -> ""
        }
        release("$prefix$path")
    }
    
    fun getRefCount(key: String): Int = _referenceCounts[key] ?: 0
    
    // ========================================================================
    // Unloading
    // ========================================================================
    
    fun unload(key: String) {
        _cache.remove(key)?.asset?.let { asset ->
            when (asset) {
                is Texture -> asset.dispose()
                is TextureAtlas -> asset.dispose()
                is BitmapFont -> asset.dispose()
                is Music -> asset.dispose()
                is Sound -> asset.dispose()
                is Pixmap -> asset.dispose()
            }
        }
        _referenceCounts.remove(key)
        _loadingCallbacks.remove(key)
    }
    
    fun unload(path: String, type: Class<*>) {
        val prefix = when (type) {
            Texture::class.java -> "texture:"
            TextureAtlas::class.java -> "atlas:"
            BitmapFont::class.java -> "font:"
            Music::class.java -> "music:"
            Sound::class.java -> "sound:"
            String::class.java -> "json:"
            ByteArray::class.java -> "bytes:"
            Pixmap::class.java -> "pixmap:"
            else -> ""
        }
        unload("$prefix$path")
    }
    
    fun unloadAll() {
        for (entry in _cache.values) {
            when (entry.asset) {
                is Texture -> entry.asset.dispose()
                is TextureAtlas -> entry.asset.dispose()
                is BitmapFont -> entry.asset.dispose()
                is Music -> entry.asset.dispose()
                is Sound -> entry.asset.dispose()
                is Pixmap -> entry.asset.dispose()
            }
        }
        _cache.clear()
        _referenceCounts.clear()
        _loadingCallbacks.clear()
        _gdxAssetManager.clear()
    }
    
    fun unloadUnused() {
        val keysToRemove = _cache.entries.filter { (_, entry) ->
            _referenceCounts[entry.key] == 0
        }.map { it.key }.toList()
        
        for (key in keysToRemove) {
            unload(key)
        }
    }
    
    // ========================================================================
    // Internal Loading
    // ========================================================================
    
    private fun <T, P> getOrLoad(key: String, path: String, params: P?, loader: (FileHandle) -> T): AssetHandle<T> {
        // Check cache
        if (_cache.containsKey(key)) {
            val entry = _cache[key]!!
            retain(key)
            return entry.handle as AssetHandle<T>
        }
        
        // Load synchronously
        val file = Gdx.files.internal(path)
        val asset = loader(file)
        val entry = AssetEntry(key, asset, params)
        _cache[key] = entry
        _referenceCounts[key] = 1
        
        return entry.handle as AssetHandle<T>
    }
    
    private fun <T, P> loadAsync(
        key: String, 
        path: String, 
        params: P?, 
        callback: (AssetHandle<T>) -> Unit,
        loader: (FileHandle) -> T
    ) {
        // Check cache first
        if (_cache.containsKey(key)) {
            val entry = _cache[key]!!
            retain(key)
            callback(entry.handle as AssetHandle<T>)
            return
        }
        
        // Check if already loading
        val callbacks = _loadingCallbacks.computeIfAbsent(key) { mutableListOf() }
        callbacks.add({ entry -> callback(entry.handle as AssetHandle<T>) })
        
        if (callbacks.size == 1) {
            // First request, start loading
            _loadQueue.send(LoadRequest(key, path, params, loader))
        }
    }
    
    private fun processLoadQueue() {
        for (request in _loadQueue) {
            try {
                val file = Gdx.files.internal(request.path)
                val asset = request.loader(file)
                val entry = AssetEntry(request.key, asset, request.params)
                _cache[request.key] = entry
                _referenceCounts[request.key] = 1
                
                // Notify callbacks
                _loadingCallbacks.remove(request.key)?.forEach { it(entry) }
                
                _loadEvents.trySend(LoadEvent.Success(request.key, request.path))
            } catch (e: Exception) {
                _loadingCallbacks.remove(request.key)?.forEach { it(null) }
                _loadEvents.trySend(LoadEvent.Failure(request.key, request.path, e.message ?: "Unknown error"))
            }
        }
    }
    
    // ========================================================================
    // Asset Preloading
    // ========================================================================
    
    fun preload(assets: List<PreloadAsset>) {
        for (asset in assets) {
            when (asset.type) {
                AssetType.Texture -> loadTextureAsync(asset.path) { _ }
                AssetType.TextureAtlas -> loadTextureAtlasAsync(asset.path) { _ }
                AssetType.Font -> loadFontAsync(asset.path, asset.fontSize!!) { _ }
                AssetType.Music -> loadMusicAsync(asset.path) { _ }
                AssetType.Sound -> loadSoundAsync(asset.path) { _ }
                AssetType.Json -> loadJsonAsync(asset.path) { _ }
                AssetType.Bytes -> loadBytesAsync(asset.path) { _ }
            }
        }
    }
    
    fun preloadScene(sceneName: String) {
        // Load scene manifest and preload assets
        val manifest = loadJson("scenes/$sceneName/manifest.json")
        if (manifest != null) {
            val json = Json()
            val assets = json.fromJson(Array<PreloadAsset>::class.java, manifest.asset!!)
            preload(assets.toList())
        }
    }
    
    // ========================================================================
    // Utility
    // ========================================================================
    
    fun getLoadedAssets(): List<String> = _cache.keys.toList()
    fun getLoadingAssets(): List<String> = _gdxAssetManager.getAssetNames().toList()
    fun getQueuedAssets(): Int = _gdxAssetManager.getQueuedAssets()
    
    fun dispose() {
        unloadAll()
        _loadQueue.close()
        _loadEvents.close()
        _gdxAssetManager.dispose()
        coroutineContext[Job]?.cancel()
    }
}

/**
 * Asset handle with metadata.
 */
class AssetHandle<T>(
    val key: String,
    val asset: T,
    val params: Any?,
    val loadTime: Long = System.currentTimeMillis()
) {
    var lastAccessed = System.currentTimeMillis()
    
    fun get(): T = asset
    fun use(): T { lastAccessed = System.currentTimeMillis(); return asset }
}

/**
 * Internal asset entry.
 */
class AssetEntry<T>(
    val key: String,
    val asset: T,
    val params: Any?
) {
    val handle = AssetHandle(key, asset, params)
    var lastAccessed = System.currentTimeMillis()
}

/**
 * Load request for async queue.
 */
data class LoadRequest<P>(
    val key: String,
    val path: String,
    val params: P?,
    val loader: (com.badlogic.gdx.files.FileHandle) -> Any
)

/**
 * Load events.
 */
sealed class LoadEvent {
    data class Success(val key: String, val path: String) : LoadEvent()
    data class Failure(val key: String, val path: String, val error: String) : LoadEvent()
    data class Progress(val key: String, val progress: Float) : LoadEvent()
}

/**
 * Preload asset descriptor.
 */
data class PreloadAsset(
    val type: AssetType,
    val path: String,
    val fontSize: Int? = null
)

enum class AssetType {
    Texture, TextureAtlas, Font, Music, Sound, Json, Bytes
}

/**
 * Texture loader parameters.
 */
class TextureLoader {
    data class TextureParams(
        val minFilter: Texture.TextureFilter = Texture.TextureFilter.Linear,
        val magFilter: Texture.TextureFilter = Texture.TextureFilter.Linear,
        val wrapU: Texture.TextureWrap = Texture.TextureWrap.ClampToEdge,
        val wrapV: Texture.TextureWrap = Texture.TextureWrap.ClampToEdge,
        val genMipMaps: Boolean = false,
        val format: Pixmap.Format = Pixmap.Format.RGBA8888
    )
}

/**
 * Font loader parameters.
 */
class FontLoader {
    data class FontParams(
        val color: com.badlogic.gdx.graphics.Color = com.badlogic.gdx.graphics.Color.WHITE,
        val borderWidth: Float = 0f,
        val borderColor: com.badlogic.gdx.graphics.Color = com.badlogic.gdx.graphics.Color.BLACK,
        val borderStraight: Boolean = true,
        val shadowOffsetX: Int = 0,
        val shadowOffsetY: Int = 0,
        val shadowColor: com.badlogic.gdx.graphics.Color = com.badlogic.gdx.graphics.Color.BLACK,
        val spaceX: Int = 0,
        val spaceY: Int = 0,
        val kerning: Boolean = true,
        val glyphLayout: Boolean = true
    ) {
        fun applyTo(parameter: FreetypeFontLoader.FreeTypeFontLoaderParameter) {
            parameter.color = color
            parameter.borderWidth = borderWidth
            parameter.borderColor = borderColor
            parameter.borderStraight = borderStraight
            parameter.shadowOffsetX = shadowOffsetX
            parameter.shadowOffsetY = shadowOffsetY
            parameter.shadowColor = shadowColor
            parameter.spaceX = spaceX
            parameter.spaceY = spaceY
            parameter.kerning = kerning
            parameter.glyphLayout = glyphLayout
        }
    }
}

/**
 * Extension for easy asset access.
 */
fun Engine.assetManager(): AssetManager = this.assetManager
