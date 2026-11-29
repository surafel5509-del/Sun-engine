package com.k2dengine.rendering

import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.badlogic.gdx.graphics.Color as GdxColor
import com.badlogic.gdx.graphics.GL20
import com.k2dengine.math.Color
import com.k2dengine.math.Matrix3
import com.k2dengine.math.Vector2

/**
 * High-performance 2D render batch for drawing sprites, shapes, and text.
 * Wraps LibGDX SpriteBatch with additional features.
 */
class RenderBatch(
    private val capacity: Int = 1000,
    private val shader: ShaderProgram? = null
) {
    
    // GL resources are created lazily so a RenderBatch can be constructed off
    // the GL thread (e.g. while the host Activity is still starting up).
    private var _batchRef: SpriteBatch? = null

    /** True once the underlying [SpriteBatch] has been created. */
    val isInitialized: Boolean get() = _batchRef != null

    /** Creates the underlying GL resources. Must be called on the GL thread. */
    fun initialize() {
        if (_batchRef == null) {
            _batchRef = SpriteBatch(capacity, shader)
        }
    }

    private val _batch: SpriteBatch
        get() = _batchRef ?: SpriteBatch(capacity, shader).also { _batchRef = it }

    private var _drawCalls = 0
    private var _verticesDrawn = 0
    
    // State
    var color: Color = Color.WHITE
    var transformMatrix: Matrix3 = Matrix3.IDENTITY
    var projectionMatrix: Matrix3 = Matrix3.IDENTITY
    
    val batch: SpriteBatch get() = _batch
    val drawCalls: Int get() = _drawCalls
    val verticesDrawn: Int get() = _verticesDrawn
    
    // Shader management
    fun setShader(shader: ShaderProgram?) {
        _batch.setShader(shader)
    }
    
    fun getShader(): ShaderProgram? = _batch.shader
    
    // Begin/End
    fun begin() {
        _batch.begin()
        _drawCalls = 0
        _verticesDrawn = 0
    }
    
    fun end() {
        _batch.end()
    }
    
    fun isDrawing(): Boolean = _batch.isDrawing
    
    // Projection
    fun setProjectionMatrix(matrix: com.badlogic.gdx.math.Matrix4) {
        _batch.setProjectionMatrix(matrix)
    }
    
    fun applyProjectionMatrix(matrix: Matrix3) {
        projectionMatrix = matrix
        // Convert to 4x4 for LibGDX
        val m4 = com.badlogic.gdx.math.Matrix4(floatArrayOf(
            matrix.values[0], matrix.values[1], 0f, 0f,
            matrix.values[3], matrix.values[4], 0f, 0f,
            0f, 0f, 1f, 0f,
            matrix.values[6], matrix.values[7], 0f, 1f
        ))
        _batch.setProjectionMatrix(m4)
    }
    
    fun getProjectionMatrix(): com.badlogic.gdx.math.Matrix4 = _batch.projectionMatrix
    
    // Transform
    fun applyTransformMatrix(matrix: Matrix3) {
        transformMatrix = matrix
        val m4 = com.badlogic.gdx.math.Matrix4(floatArrayOf(
            matrix.values[0], matrix.values[1], 0f, 0f,
            matrix.values[3], matrix.values[4], 0f, 0f,
            0f, 0f, 1f, 0f,
            matrix.values[6], matrix.values[7], 0f, 1f
        ))
        _batch.setTransformMatrix(m4)
    }
    
    // Color
    fun applyColor(color: Color) {
        this.color = color
        _batch.setColor(color.r, color.g, color.b, color.a)
    }
    
    fun setColor(r: Float, g: Float, b: Float, a: Float = 1f) {
        color.set(r, g, b, a)
        _batch.setColor(r, g, b, a)
    }
    
    // Drawing sprites
    fun draw(sprite: Sprite) {
        if (!_batch.isDrawing) return
        sprite.draw(_batch)
        _drawCalls++
        _verticesDrawn += 4
    }
    
    fun draw(sprite: Sprite, x: Float, y: Float) {
        val oldPos = sprite.position.copy()
        sprite.position.set(x, y)
        draw(sprite)
        sprite.position.set(oldPos)
    }
    
    fun draw(texture: Texture, x: Float, y: Float, width: Float? = null, height: Float? = null) {
        if (!_batch.isDrawing) return
        val w = width ?: texture.width.toFloat()
        val h = height ?: texture.height.toFloat()
        _batch.draw(texture.gdxTexture, x, y, w, h)
        _drawCalls++
        _verticesDrawn += 4
    }
    
    fun draw(texture: Texture, x: Float, y: Float, originX: Float, originY: Float, 
             width: Float, height: Float, scaleX: Float, scaleY: Float, rotation: Float) {
        if (!_batch.isDrawing) return
        _batch.draw(
            com.badlogic.gdx.graphics.g2d.TextureRegion(texture.gdxTexture),
            x, y, originX, originY, width, height, scaleX, scaleY, rotation
        )
        _drawCalls++
        _verticesDrawn += 4
    }
    
    fun draw(region: TextureRegion, x: Float, y: Float, 
             originX: Float = 0f, originY: Float = 0f,
             width: Float? = null, height: Float? = null,
             scaleX: Float = 1f, scaleY: Float = 1f, rotation: Float = 0f) {
        if (!_batch.isDrawing) return
        val w = width ?: region.width.toFloat()
        val h = height ?: region.height.toFloat()
        _batch.draw(region.gdxRegion, x, y, originX, originY, w, h, scaleX, scaleY, rotation)
        _drawCalls++
        _verticesDrawn += 4
    }
    
    // Drawing texture regions from atlas
    fun draw(atlasRegion: com.badlogic.gdx.graphics.g2d.TextureAtlas.AtlasRegion, x: Float, y: Float) {
        if (!_batch.isDrawing) return
        _batch.draw(atlasRegion, x, y)
        _drawCalls++
        _verticesDrawn += 4
    }
    
    // Drawing rectangles
    fun drawRect(x: Float, y: Float, width: Float, height: Float, color: Color? = null) {
        if (!_batch.isDrawing) return
        val prevColor = this.color
        color?.let { applyColor(it) }
        _batch.draw(RenderManager.whiteTexture, x, y, width, height)
        color?.let { applyColor(prevColor) }
        _drawCalls++
        _verticesDrawn += 4
    }
    
    fun drawRect(rect: com.k2dengine.math.Rect, color: Color? = null) {
        drawRect(rect.x, rect.y, rect.width, rect.height, color)
    }
    
    // Drawing lines (using stretched 1x1 texture)
    fun drawLine(x1: Float, y1: Float, x2: Float, y2: Float, thickness: Float = 1f, color: Color? = null) {
        if (!_batch.isDrawing) return
        val prevColor = this.color
        color?.let { applyColor(it) }
        
        val dx = x2 - x1
        val dy = y2 - y1
        val length = kotlin.math.hypot(dx, dy)
        val angle = kotlin.math.atan2(dy, dx) * 180f / kotlin.math.PI.toFloat()

        _batch.draw(
            com.badlogic.gdx.graphics.g2d.TextureRegion(RenderManager.whiteTexture),
            x1, y1, 0f, thickness * 0.5f, length, thickness, 1f, 1f, angle
        )
        
        color?.let { applyColor(prevColor) }
        _drawCalls++
        _verticesDrawn += 4
    }
    
    fun drawLine(p1: Vector2, p2: Vector2, thickness: Float = 1f, color: Color? = null) {
        drawLine(p1.x, p1.y, p2.x, p2.y, thickness, color)
    }
    
    // Drawing circles (approximated with lines)
    fun drawCircle(centerX: Float, centerY: Float, radius: Float, segments: Int = 16, color: Color? = null) {
        if (!_batch.isDrawing) return
        val prevColor = this.color
        color?.let { applyColor(it) }
        
        val angleStep = 2f * Math.PI / segments
        var prevX = centerX + radius
        var prevY = centerY
        
        for (i in 1..segments) {
            val angle = i * angleStep
            val x = centerX + radius * Math.cos(angle).toFloat()
            val y = centerY + radius * Math.sin(angle).toFloat()
            drawLine(prevX, prevY, x, y, 1f)
            prevX = x
            prevY = y
        }
        
        color?.let { applyColor(prevColor) }
    }
    
    fun drawCircle(center: Vector2, radius: Float, segments: Int = 16, color: Color? = null) {
        drawCircle(center.x, center.y, radius, segments, color)
    }
    
    // Drawing polygons
    fun drawPolygon(points: List<Vector2>, color: Color? = null, closed: Boolean = true) {
        if (!_batch.isDrawing || points.size < 2) return
        val prevColor = this.color
        color?.let { applyColor(it) }
        
        for (i in 0 until points.size - 1) {
            drawLine(points[i], points[i + 1], 1f)
        }
        
        if (closed && points.size > 2) {
            drawLine(points.last(), points.first(), 1f)
        }
        
        color?.let { applyColor(prevColor) }
    }
    
    // Flush
    fun flush() {
        _batch.flush()
    }
    
    // Dispose
    fun dispose() {
        _batchRef?.dispose()
        _batchRef = null
    }
    
    // Blending
    fun enableBlending() { _batch.enableBlending() }
    fun disableBlending() { _batch.disableBlending() }
    fun setBlendFunction(srcFunc: Int, dstFunc: Int) { _batch.setBlendFunction(srcFunc, dstFunc) }
    fun setBlendFunctionSeparate(srcFunc: Int, dstFunc: Int, srcFuncAlpha: Int, dstFuncAlpha: Int) { 
        _batch.setBlendFunctionSeparate(srcFunc, dstFunc, srcFuncAlpha, dstFuncAlpha) 
    }
    
    // Reset stats
    fun resetStats() {
        _drawCalls = 0
        _verticesDrawn = 0
    }
}