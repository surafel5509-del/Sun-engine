package com.k2dengine.rendering

import com.badlogic.gdx.graphics.Texture as GdxTexture
import com.badlogic.gdx.graphics.g2d.TextureRegion as GdxTextureRegion
import com.badlogic.gdx.graphics.g2d.TextureAtlas as GdxTextureAtlas
import com.badlogic.gdx.graphics.g2d.Sprite as GdxSprite
import com.k2dengine.math.Color
import com.k2dengine.math.Rect
import com.k2dengine.math.Vector2
import kotlin.math.*

/**
 * Sprite represents a drawable 2D image with transformation and color properties.
 * Wraps LibGDX Sprite/TextureRegion for rendering.
 */
class Sprite(
    texture: Texture? = null,
    region: TextureRegion? = null
) {
    
    internal var _gdxSprite: GdxSprite? = null
    internal var _texture: Texture? = texture
    internal var _region: TextureRegion? = region
    
    var position: Vector2 = Vector2(0f, 0f)
    var rotation: Float = 0f
    var scale: Vector2 = Vector2(1f, 1f)
    var origin: Vector2 = Vector2(0.5f, 0.5f) // Normalized (0-1)
    var color: Color = Color.WHITE
    var flipX: Boolean = false
    var flipY: Boolean = false
    var zIndex: Int = 0
    
    init {
        if (texture != null) {
            _gdxSprite = GdxSprite(texture.gdxTexture)
        } else if (region != null) {
            _gdxSprite = GdxSprite(region.gdxRegion)
        }
        syncToGdx()
    }
    
    constructor(gdxSprite: GdxSprite) : this() {
        _gdxSprite = gdxSprite
        syncFromGdx()
    }
    
    // Texture/Region properties
    val texture: Texture? get() = _texture
    val region: TextureRegion? get() = _region
    val gdxSprite: GdxSprite? get() = _gdxSprite
    
    val width: Float get() = _gdxSprite?.width
        ?: _region?.width?.toFloat()
        ?: _texture?.width?.toFloat()
        ?: 0f
    val height: Float get() = _gdxSprite?.height
        ?: _region?.height?.toFloat()
        ?: _texture?.height?.toFloat()
        ?: 0f
    val size: Vector2 get() = Vector2(width, height)
    
    val rect: Rect get() = Rect(position.x, position.y, width * scale.x, height * scale.y)
    val center: Vector2 get() = position + Vector2(width * 0.5f * scale.x, height * 0.5f * scale.y)
    
    // Sync with LibGDX sprite
    private fun syncToGdx() {
        _gdxSprite?.let { sprite ->
            sprite.setPosition(position.x, position.y)
            sprite.setRotation(rotation)
            sprite.setScale(scale.x, scale.y)
            sprite.setOrigin(origin.x * width, origin.y * height)
            sprite.color.set(color.r, color.g, color.b, color.a)
            sprite.setFlip(flipX, flipY)
        }
    }
    
    private fun syncFromGdx() {
        _gdxSprite?.let { sprite ->
            position.set(sprite.x, sprite.y)
            rotation = sprite.rotation
            scale.set(sprite.scaleX, sprite.scaleY)
            origin.set(sprite.originX / width, sprite.originY / height)
            color.set(sprite.color.r, sprite.color.g, sprite.color.b, sprite.color.a)
            flipX = sprite.isFlipX
            flipY = sprite.isFlipY
        }
    }
    
    fun updateGdx() { syncToGdx() }
    
    // Drawing
    fun draw(batch: com.badlogic.gdx.graphics.g2d.SpriteBatch) {
        syncToGdx()
        _gdxSprite?.draw(batch)
    }
    
    fun draw(batch: com.badlogic.gdx.graphics.g2d.SpriteBatch, alpha: Float) {
        val oldAlpha = color.a
        color.a = alpha
        draw(batch)
        color.a = oldAlpha
    }
    
    // Fluent setters
    fun setPosition(x: Float, y: Float): Sprite { position.set(x, y); return this }
    fun setPosition(pos: Vector2): Sprite { position.set(pos); return this }
    fun setRotation(degrees: Float): Sprite { rotation = degrees; return this }
    fun setRotationRad(radians: Float): Sprite { rotation = radians * 180f / PI.toFloat(); return this }
    fun setScale(x: Float, y: Float): Sprite { scale.set(x, y); return this }
    fun setScale(scale: Vector2): Sprite { this.scale.set(scale); return this }
    fun setScaleUniform(scale: Float): Sprite { this.scale.set(scale, scale); return this }
    fun setOrigin(x: Float, y: Float): Sprite { origin.set(x, y); return this }
    fun setOrigin(origin: Vector2): Sprite { this.origin.set(origin); return this }
    fun setOriginCenter(): Sprite { origin.set(0.5f, 0.5f); return this }
    fun setColor(color: Color): Sprite { this.color.set(color); return this }
    fun setColor(r: Float, g: Float, b: Float, a: Float = 1f): Sprite { color.set(r, g, b, a); return this }
    fun setAlpha(alpha: Float): Sprite { color.a = alpha; return this }
    fun setFlip(x: Boolean, y: Boolean): Sprite { flipX = x; flipY = y; return this }
    fun setZIndex(z: Int): Sprite { zIndex = z; return this }
    
    // Region manipulation
    fun setRegion(region: TextureRegion) {
        _region = region
        _gdxSprite = GdxSprite(region.gdxRegion)
        syncToGdx()
    }
    
    fun setTexture(texture: Texture) {
        _texture = texture
        _region = null
        _gdxSprite = GdxSprite(texture.gdxTexture)
        syncToGdx()
    }
    
    // Utility
    fun copy(): Sprite {
        val src = this
        return Sprite().apply {
            position.set(src.position)
            rotation = src.rotation
            scale.set(src.scale)
            origin.set(src.origin)
            color.set(src.color)
            flipX = src.flipX
            flipY = src.flipY
            zIndex = src.zIndex
            val texture = src._texture
            val region = src._region
            if (texture != null) setTexture(texture)
            else if (region != null) setRegion(region)
        }
    }
    
    override fun toString(): String = "Sprite(pos=$position, size=${size}, rot=$rotation°)"
}

/**
 * Texture wrapper for LibGDX Texture.
 */
class Texture(private val _gdxTexture: GdxTexture) {
    
    val gdxTexture: GdxTexture get() = _gdxTexture
    val width: Int get() = _gdxTexture.width
    val height: Int get() = _gdxTexture.height
    
    fun dispose() { _gdxTexture.dispose() }
    
    fun createRegion(x: Int, y: Int, width: Int, height: Int): TextureRegion {
        return TextureRegion(GdxTextureRegion(_gdxTexture, x, y, width, height))
    }
    
    fun createRegion(region: Rect): TextureRegion = createRegion(region.x.toInt(), region.y.toInt(), region.width.toInt(), region.height.toInt())
    
    companion object {
        fun load(path: String): Texture = Texture(GdxTexture(path))
        fun loadFromFile(file: java.io.File): Texture =
            Texture(GdxTexture(com.badlogic.gdx.files.FileHandle(file)))
        fun create(width: Int, height: Int, format: com.badlogic.gdx.graphics.Pixmap.Format = com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888): Texture = Texture(GdxTexture(width, height, format))
    }
}

/**
 * TextureRegion wrapper for LibGDX TextureRegion.
 */
class TextureRegion(private val _gdxRegion: GdxTextureRegion) {
    
    val gdxRegion: GdxTextureRegion get() = _gdxRegion
    val texture: Texture get() = Texture(_gdxRegion.texture)
    val width: Int get() = _gdxRegion.regionWidth
    val height: Int get() = _gdxRegion.regionHeight
    val u: Float get() = _gdxRegion.u
    val v: Float get() = _gdxRegion.v
    val u2: Float get() = _gdxRegion.u2
    val v2: Float get() = _gdxRegion.v2
    
    fun flip(x: Boolean, y: Boolean) { _gdxRegion.flip(x, y) }
    
    companion object {
        fun create(texture: Texture, x: Int, y: Int, width: Int, height: Int): TextureRegion = TextureRegion(GdxTextureRegion(texture.gdxTexture, x, y, width, height))
        fun create(texture: Texture, region: Rect): TextureRegion = create(texture, region.x.toInt(), region.y.toInt(), region.width.toInt(), region.height.toInt())
    }
}

/**
 * TextureAtlas for packed sprites.
 */
class TextureAtlas(private val _gdxAtlas: GdxTextureAtlas) {
    val gdxAtlas: GdxTextureAtlas get() = _gdxAtlas
    
    fun findRegion(name: String): TextureRegion? = _gdxAtlas.findRegion(name)?.let { TextureRegion(it) }
    fun findRegions(name: String): List<TextureRegion> = _gdxAtlas.findRegions(name).map { TextureRegion(it) }
    fun createSprite(name: String): Sprite = Sprite(region = findRegion(name)!!)
    
    fun dispose() { _gdxAtlas.dispose() }
    
    companion object {
        fun load(path: String): TextureAtlas = TextureAtlas(GdxTextureAtlas(path))
    }
}
