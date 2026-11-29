package com.k2dengine.rendering

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.GL20
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture as GdxTexture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.graphics.glutils.ShaderProgram
import com.k2dengine.math.Color
import com.k2dengine.math.Matrix3
import com.k2dengine.math.Rect
import com.k2dengine.math.Vector2
import com.k2dengine.scene.Scene
import kotlin.math.*

/**
 * Central rendering system managing cameras, batches, and render pipeline.
 */
class RenderManager {
    
    companion object {
        // Shared white texture for drawing primitives
        val whiteTexture: GdxTexture = GdxTexture(1, 1, Pixmap.Format.RGBA8888).apply {
            val pixmap = Pixmap(1, 1, Pixmap.Format.RGBA8888)
            pixmap.setColor(1f, 1f, 1f, 1f)
            pixmap.fill()
            draw(pixmap, 0, 0)
            pixmap.dispose()
        }
    }
    
    // Main batch for sprite rendering
    val spriteBatch = RenderBatch(2000)
    
    // Shape renderer for debug drawing
    private val _shapeRenderer = ShapeRenderer()
    val shapeRenderer: ShapeRenderer get() = _shapeRenderer
    
    // Cameras
    private val _cameras = mutableListOf<Camera>()
    var activeCamera: Camera? = null
    
    // Render state
    private var _frameBegun = false
    var renderDebugShapes = false
    
    // Statistics
    var totalDrawCalls = 0
    var totalVertices = 0
    
    // Viewport
    var viewportWidth: Float = 0f
    var viewportHeight: Float = 0f
    
    fun initialize() {
        // Create default camera
        activeCamera = Camera(1f, 1f).apply {
            position.set(0.5f, 0.5f)
        }
        addCamera(mainCamera!!)
    }
    
    fun resize(width: Int, height: Int) {
        viewportWidth = width.toFloat()
        viewportHeight = height.toFloat()
        
        for (camera in _cameras) {
            camera.setViewport(width.toFloat(), height.toFloat())
        }
    }
    
    fun addCamera(camera: Camera) {
        if (!_cameras.contains(camera)) {
            _cameras.add(camera)
        }
    }
    
    fun removeCamera(camera: Camera) {
        _cameras.remove(camera)
        if (activeCamera == camera) {
            activeCamera = _cameras.firstOrNull()
        }
    }
    
    /** Makes [camera] the active camera and registers it. */
    fun useCamera(camera: Camera) {
        activeCamera = camera
        if (!_cameras.contains(camera)) addCamera(camera)
    }
    
    /** The camera used for rendering (alias of [activeCamera]). */
    var mainCamera: Camera?
        get() = activeCamera
        set(value) { activeCamera = value }

    val cameras: List<Camera> get() = _cameras.toList()
    
    // Frame rendering
    fun beginFrame() {
        require(!_frameBegun) { "Frame already begun" }
        _frameBegun = true
        totalDrawCalls = 0
        totalVertices = 0
        
        // Update cameras
        for (camera in _cameras) {
            camera.update()
        }
        
        // Begin sprite batch
        spriteBatch.begin()
        
        // Set main camera projection
        activeCamera?.let { camera ->
            spriteBatch.setProjectionMatrix(camera.projectionMatrix)
        }
    }
    
    fun renderScene(scene: Scene) {
        require(_frameBegun) { "Frame not begun" }
        
        // Collect all sprite renderers
        val renderers = mutableListOf<SpriteRenderer>()
        for (go in scene.allObjects) {
            if (go.activeInHierarchy) {
                renderers.addAll(go.getComponents<SpriteRenderer>())
            }
        }
        
        // Sort by layer and order
        renderers.sortBy { it.sortingLayer * 10000 + it.sortingOrder }
        
        // Render with camera
        activeCamera?.let { camera ->
            // Set view matrix
            val viewMatrix = camera.viewMatrix
            val projMatrix = camera.projectionMatrix
            val combined = projMatrix.cpy().mul(viewMatrix)
            spriteBatch.setProjectionMatrix(combined)
            
            // Draw sprites
            for (renderer in renderers) {
                renderer.sprite?.let { sprite ->
                    // Update sprite transform from GameObject
                    sprite.position.set(renderer.transform.worldPosition)
                    sprite.rotation = renderer.transform.worldRotation * 180f / PI.toFloat()
                    sprite.scale.set(renderer.transform.worldScale)
                    sprite.color.set(renderer.color)
                    sprite.flipX = renderer.flipX
                    sprite.flipY = renderer.flipY
                    
                    // Apply material if present
                    renderer.material?.apply(spriteBatch.batch)
                    
                    spriteBatch.draw(sprite)
                    
                    // Reset shader if material was used
                    renderer.material?.let { spriteBatch.setShader(Material.DEFAULT.shader) }
                }
            }
        }
    }
    
    fun endFrame() {
        require(_frameBegun) { "Frame not begun" }
        
        spriteBatch.end()
        totalDrawCalls = spriteBatch.drawCalls
        totalVertices = spriteBatch.verticesDrawn
        
        _frameBegun = false
    }
    
    // Debug rendering
    fun renderDebug() {
        if (!renderDebugShapes) return
        
        activeCamera?.let { camera ->
            _shapeRenderer.setProjectionMatrix(camera.projectionMatrix)
            _shapeRenderer.begin(ShapeRenderer.ShapeType.Line)
            
            // Draw camera bounds
            val vp = camera.viewport
            _shapeRenderer.setColor(Color.CYAN.toGdx())
            _shapeRenderer.rect(vp.x, vp.y, vp.width, vp.height)
            
            _shapeRenderer.end()
        }
    }
    
    // Shape rendering helpers
    fun drawRect(rect: Rect, color: Color = Color.WHITE, filled: Boolean = false) {
        activeCamera?.let { camera ->
            _shapeRenderer.setProjectionMatrix(camera.projectionMatrix)
            _shapeRenderer.begin(if (filled) ShapeRenderer.ShapeType.Filled else ShapeRenderer.ShapeType.Line)
            _shapeRenderer.setColor(color.toGdx())
            _shapeRenderer.rect(rect.x, rect.y, rect.width, rect.height)
            _shapeRenderer.end()
        }
    }
    
    fun drawCircle(center: Vector2, radius: Float, color: Color = Color.WHITE, filled: Boolean = false, segments: Int = 32) {
        activeCamera?.let { camera ->
            _shapeRenderer.setProjectionMatrix(camera.projectionMatrix)
            _shapeRenderer.begin(if (filled) ShapeRenderer.ShapeType.Filled else ShapeRenderer.ShapeType.Line)
            _shapeRenderer.setColor(color.toGdx())
            _shapeRenderer.circle(center.x, center.y, radius, segments)
            _shapeRenderer.end()
        }
    }
    
    fun drawLine(start: Vector2, end: Vector2, color: Color = Color.WHITE, width: Float = 1f) {
        activeCamera?.let { camera ->
            _shapeRenderer.setProjectionMatrix(camera.projectionMatrix)
            _shapeRenderer.begin(ShapeRenderer.ShapeType.Line)
            _shapeRenderer.setColor(color.toGdx())
            _shapeRenderer.line(start.x, start.y, end.x, end.y)
            _shapeRenderer.end()
        }
    }
    
    fun drawPolygon(points: List<Vector2>, color: Color = Color.WHITE, filled: Boolean = false) {
        activeCamera?.let { camera ->
            _shapeRenderer.setProjectionMatrix(camera.projectionMatrix)
            _shapeRenderer.begin(if (filled) ShapeRenderer.ShapeType.Filled else ShapeRenderer.ShapeType.Line)
            _shapeRenderer.setColor(color.toGdx())
            val floatArray = points.flatMap { listOf(it.x, it.y) }.toFloatArray()
            _shapeRenderer.polygon(floatArray)
            _shapeRenderer.end()
        }
    }
    
    // Screenshot
    fun takeScreenshot(): com.badlogic.gdx.graphics.Pixmap {
        val pixmap = Pixmap(Gdx.graphics.width, Gdx.graphics.height, Pixmap.Format.RGBA8888)
        Gdx.gl.glReadPixels(0, 0, Gdx.graphics.width, Gdx.graphics.height, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, pixmap.pixels)
        // Flip vertically
        val flipped = Pixmap(Gdx.graphics.width, Gdx.graphics.height, Pixmap.Format.RGBA8888)
        for (y in 0 until Gdx.graphics.height) {
            val srcOffset = y * Gdx.graphics.width * 4
            val dstOffset = (Gdx.graphics.height - 1 - y) * Gdx.graphics.width * 4
            System.arraycopy(pixmap.pixels, srcOffset, flipped.pixels, dstOffset, Gdx.graphics.width * 4)
        }
        pixmap.dispose()
        return flipped
    }
    
    fun saveScreenshot(file: java.io.File) {
        val pixmap = takeScreenshot()
        com.badlogic.gdx.graphics.PixmapIO.writePNG(com.badlogic.gdx.files.FileHandle(file), pixmap)
        pixmap.dispose()
    }
    
    // Cleanup
    fun dispose() {
        spriteBatch.dispose()
        _shapeRenderer.dispose()
        // Note: whiteTexture is managed by companion object
    }
}
