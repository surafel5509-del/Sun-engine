package com.k2dengine.rendering

import com.badlogic.gdx.graphics.OrthographicCamera as GdxOrthographicCamera
import com.badlogic.gdx.math.Vector3 as GdxVector3
import com.k2dengine.math.Matrix3
import com.k2dengine.math.Rect
import com.k2dengine.math.Vector2
import com.k2dengine.core.Engine

/**
 * 2D Camera with orthographic projection.
 * Supports viewport management, zoom, and coordinate conversion.
 */
class Camera(
    var viewportWidth: Float = 1f,
    var viewportHeight: Float = 1f
) {
    
    private val _gdxCamera = GdxOrthographicCamera(viewportWidth, viewportHeight)
    private var _zoom = 1f
    private var _targetZoom = 1f
    private var _zoomSpeed = 5f
    
    var position: Vector2 = Vector2(0f, 0f)
        set(value) {
            field = value
            _gdxCamera.position.set(value.x, value.y, 0f)
        }
    
    var rotation: Float = 0f
        set(value) {
            field = value
            _gdxCamera.rotate(value - rotation)
        }
    
    var zoom: Float
        get() = _zoom
        set(value) {
            _zoom = value.coerceIn(0.01f, 100f)
            _gdxCamera.zoom = _zoom
        }
    
    var targetZoom: Float
        get() = _targetZoom
        set(value) {
            _targetZoom = value.coerceIn(0.01f, 100f)
        }
    
    var zoomSpeed: Float = 5f
        set(value) { _zoomSpeed = value.coerceIn(0.1f, 100f) }
    
    val viewport: Rect get() = Rect(
        position.x - viewportWidth * 0.5f * zoom,
        position.y - viewportHeight * 0.5f * zoom,
        viewportWidth * zoom,
        viewportHeight * zoom
    )
    
    val bounds: Rect get() = viewport
    
    val projectionMatrix: com.badlogic.gdx.math.Matrix4 get() = _gdxCamera.combined
    val viewMatrix: com.badlogic.gdx.math.Matrix4 get() = _gdxCamera.view
    
    // Viewport management
    fun setViewport(width: Float, height: Float) {
        viewportWidth = width
        viewportHeight = height
        _gdxCamera.setToOrtho(false, width, height)
    }
    
    fun update() {
        // Smooth zoom
        if (_zoom != _targetZoom) {
            _zoom = _zoom + (_targetZoom - _zoom) * _zoomSpeed * Engine.instance?.deltaTime!!
            _zoom = _zoom.coerceIn(0.01f, 100f)
            _gdxCamera.zoom = _zoom
        }
        _gdxCamera.update()
    }
    
    // Coordinate conversion
    fun screenToWorld(screenX: Float, screenY: Float): Vector2 {
        val vec = GdxVector3(screenX, screenY, 0f)
        _gdxCamera.unproject(vec)
        return Vector2(vec.x, vec.y)
    }
    
    fun screenToWorld(screenPos: Vector2): Vector2 = screenToWorld(screenPos.x, screenPos.y)
    
    fun worldToScreen(worldX: Float, worldY: Float): Vector2 {
        val vec = GdxVector3(worldX, worldY, 0f)
        _gdxCamera.project(vec)
        return Vector2(vec.x, vec.y)
    }
    
    fun worldToScreen(worldPos: Vector2): Vector2 = worldToScreen(worldPos.x, worldPos.y)
    
    fun screenToWorldRay(screenX: Float, screenY: Float): Ray {
        val vec = GdxVector3(screenX, screenY, 0f)
        _gdxCamera.unproject(vec)
        return Ray(Vector2(vec.x, vec.y), Vector2(0f, 0f)) // Direction not used for orthographic
    }
    
    // Viewport bounds checking
    fun isVisible(worldRect: Rect): Boolean = viewport.intersects(worldRect)
    fun isVisible(worldPos: Vector2, radius: Float = 0f): Boolean {
        val halfW = viewportWidth * 0.5f * zoom + radius
        val halfH = viewportHeight * 0.5f * zoom + radius
        return worldPos.x >= position.x - halfW && worldPos.x <= position.x + halfW &&
               worldPos.y >= position.y - halfH && worldPos.y <= position.y + halfH
    }
    
    // Camera movement
    fun move(delta: Vector2): Camera {
        position = position + delta
        return this
    }
    
    fun moveTo(target: Vector2): Camera {
        position = target
        return this
    }
    
    fun follow(target: Vector2, lerpFactor: Float = 0.1f): Camera {
        position.lerp(target, lerpFactor)
        return this
    }
    
    fun shake(intensity: Float, duration: Float) {
        // TODO: Implement camera shake
    }
    
    // Matrix for shader
    val viewProjectionMatrix: Matrix3 get() = Matrix3().apply {
        val proj = _gdxCamera.combined
        // Convert 4x4 to 3x3 (ignoring Z)
        val v = proj.`val`
        this[0, 0] = v[com.badlogic.gdx.math.Matrix4.M00]
        this[0, 1] = v[com.badlogic.gdx.math.Matrix4.M01]
        this[0, 2] = v[com.badlogic.gdx.math.Matrix4.M03]
        this[1, 0] = v[com.badlogic.gdx.math.Matrix4.M10]
        this[1, 1] = v[com.badlogic.gdx.math.Matrix4.M11]
        this[1, 2] = v[com.badlogic.gdx.math.Matrix4.M13]
        this[2, 0] = 0f
        this[2, 1] = 0f
        this[2, 2] = 1f
    }
    
    companion object {
        fun createMain(viewportWidth: Float, viewportHeight: Float): Camera {
            return Camera(viewportWidth, viewportHeight).apply {
                position.set(viewportWidth * 0.5f, viewportHeight * 0.5f)
            }
        }
    }
    
    override fun toString(): String = "Camera(pos=$position, zoom=$zoom, viewport=${viewportWidth}x$viewportHeight)"
}

/**
 * Simple ray for 2D (origin + direction).
 */
data class Ray(
    var origin: Vector2 = Vector2(0f, 0f),
    var direction: Vector2 = Vector2(0f, 1f)
) {
    fun getPoint(t: Float): Vector2 = origin + direction * t
}
