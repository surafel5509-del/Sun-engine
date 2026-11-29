package com.k2dengine.rendering

import com.k2dengine.core.Component
import com.k2dengine.math.Color
import com.k2dengine.math.Vector2
import kotlin.math.*

/**
 * Component that renders a Sprite on a GameObject.
 * Handles sprite drawing with transform hierarchy support.
 */
class SpriteRenderer : Component() {
    
    var sprite: Sprite? = null
        set(value) {
            field = value
            if (value != null) {
                value.zIndex = sortingOrder
            }
        }
    
    var color: Color = Color.WHITE
        set(value) {
            field = value
            sprite?.color = value
        }
    
    var flipX: Boolean = false
        set(value) {
            field = value
            sprite?.flipX = value
        }
    
    var flipY: Boolean = false
        set(value) {
            field = value
            sprite?.flipY = value
        }
    
    var sortingLayer: Int = 0
    var sortingOrder: Int = 0
        set(value) {
            field = value
            sprite?.zIndex = value
        }
    
    var drawMode: DrawMode = DrawMode.Normal
    var size: Vector2 = Vector2(1f, 1f)
        set(value) {
            field = value
            if (drawMode == DrawMode.Tiled || drawMode == DrawMode.Sliced) {
                updateDrawMode()
            }
        }
    
    // Internal
    private var _material: Material? = null
    private var _sharedMaterial: Boolean = true
    
    enum class DrawMode {
        Normal,      // Simple sprite
        Tiled,       // Tile to fill size
        Sliced       // 9-slice scaling
    }
    
    // Material property
    var material: Material?
        get() = _material
        set(value) {
            if (_material === value) return
            if (!_sharedMaterial) _material?.dispose()
            _material = value
            _sharedMaterial = true
        }
    
    fun useMaterial(material: Material) {
        if (_material === material) return
        if (!_sharedMaterial) _material?.dispose()
        _material = material
        _sharedMaterial = false
    }
    
    override fun onAwake() {
        if (sprite == null) {
            // Create default white sprite if none assigned
            sprite = Sprite(Texture.create(1, 1)).apply { setColor(Color.WHITE) }
        }
        updateSpriteFromTransform()
    }
    
    override fun onUpdate(deltaTime: Float) {
        updateSpriteFromTransform()
    }
    
    private fun updateSpriteFromTransform() {
        sprite?.let { s ->
            s.position.set(transform.worldPosition)
            s.rotation = transform.worldRotation * 180f / PI.toFloat()
            s.scale.set(transform.worldScale)
        }
    }
    
    private fun updateDrawMode() {
        // TODO: Implement tiled and sliced drawing modes
    }
    
    override fun onDisable() {
        // Sprite stays but won't be rendered
    }
    
    override fun onDestroy() {
        if (!_sharedMaterial) _material?.dispose()
        sprite = null
    }
    
    // Fluent setters
    fun setSprite(sprite: Sprite): SpriteRenderer {
        this.sprite = sprite
        return this
    }
    
    fun setColor(color: Color): SpriteRenderer {
        this.color = color
        return this
    }
    
    fun setSortingLayer(layer: Int): SpriteRenderer {
        sortingLayer = layer
        return this
    }
    
    fun setSortingOrder(order: Int): SpriteRenderer {
        sortingOrder = order
        return this
    }
    
    fun setDrawMode(mode: DrawMode): SpriteRenderer {
        drawMode = mode
        return this
    }
    
    fun setSize(size: Vector2): SpriteRenderer {
        this.size = size
        return this
    }
    
    override fun toString(): String = "SpriteRenderer(sprite=${sprite?.texture?.width}x${sprite?.texture?.height})"
}

/**
 * Material for custom shader rendering.
 */
class Material(
    val shader: com.badlogic.gdx.graphics.glutils.ShaderProgram,
    val ownsShader: Boolean = true
) {
    
    private val _uniforms = mutableMapOf<String, Any>()
    private val _textures = mutableMapOf<Int, com.badlogic.gdx.graphics.Texture>()
    
    fun setUniform(name: String, value: Float) { _uniforms[name] = value }
    fun setUniform(name: String, value: Int) { _uniforms[name] = value }
    fun setUniform(name: String, value: com.k2dengine.math.Vector2) { _uniforms[name] = value }
    fun setUniform(name: String, value: com.k2dengine.math.Color) { _uniforms[name] = value }
    fun setUniform(name: String, value: com.k2dengine.math.Matrix3) { _uniforms[name] = value }
    fun setUniform(name: String, value: com.badlogic.gdx.math.Matrix4) { _uniforms[name] = value }
    
    fun setTexture(unit: Int, texture: com.badlogic.gdx.graphics.Texture) {
        _textures[unit] = texture
    }
    
    fun apply(batch: com.badlogic.gdx.graphics.g2d.SpriteBatch) {
        batch.setShader(shader)
        for ((name, value) in _uniforms) {
            when (value) {
                is Float -> shader.setUniformf(name, value)
                is Int -> shader.setUniformi(name, value)
                is com.k2dengine.math.Vector2 -> shader.setUniformf(name, value.x, value.y)
                is com.k2dengine.math.Color -> shader.setUniformf(name, value.r, value.g, value.b, value.a)
                is com.k2dengine.math.Matrix3 -> {
                    val m4 = com.badlogic.gdx.math.Matrix4(floatArrayOf(
                        value.values[0], value.values[1], 0f, 0f,
                        value.values[3], value.values[4], 0f, 0f,
                        0f, 0f, 1f, 0f,
                        value.values[6], value.values[7], 0f, 1f
                    ))
                    shader.setUniformMatrix(name, m4)
                }
                is com.badlogic.gdx.math.Matrix4 -> shader.setUniformMatrix(name, value)
            }
        }
        for ((unit, texture) in _textures) {
            texture.bind(unit)
            shader.setUniformi("u_texture$unit", unit)
        }
    }
    
    fun dispose() {
        if (ownsShader) shader.dispose()
    }
    
    companion object {
        /**
         * Default sprite material. The shader is compiled lazily so that merely
         * referencing [Material] never touches OpenGL off the render thread.
         */
        val DEFAULT: Material by lazy { createDefault() }

        private fun createDefault(): Material = Material(
            com.badlogic.gdx.graphics.glutils.ShaderProgram(
                """
                attribute vec4 a_position;
                attribute vec4 a_color;
                attribute vec2 a_texCoord0;
                uniform mat4 u_projTrans;
                varying vec4 v_color;
                varying vec2 v_texCoords;
                void main() {
                    v_color = a_color;
                    v_texCoords = a_texCoord0;
                    gl_Position = u_projTrans * a_position;
                }
                """.trimIndent(),
                """
                #ifdef GL_ES
                precision mediump float;
                #endif
                varying vec4 v_color;
                varying vec2 v_texCoords;
                uniform sampler2D u_texture0;
                void main() {
                    gl_FragColor = v_color * texture2D(u_texture0, v_texCoords);
                }
                """.trimIndent()
            ).also { if (!it.isCompiled) throw RuntimeException("Shader compile error: ${it.log}") },
            ownsShader = false
        )
    }
}
