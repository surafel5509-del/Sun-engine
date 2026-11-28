package com.k2dengine.math

import com.badlogic.gdx.math.Rectangle as GdxRectangle
import kotlin.math.min
import kotlin.math.max

/**
 * 2D Rectangle with utility functions for collision, containment, and intersection.
 */
data class Rect(
    var x: Float = 0f,
    var y: Float = 0f,
    var width: Float = 0f,
    var height: Float = 0f
) {
    
    companion object {
        val ZERO = Rect(0f, 0f, 0f, 0f)
        val ONE = Rect(0f, 0f, 1f, 1f)
    }
    
    constructor(r: Rect) : this(r.x, r.y, r.width, r.height)
    constructor(gdx: GdxRectangle) : this(gdx.x, gdx.y, gdx.width, gdx.height)
    constructor(position: Vector2, size: Vector2) : this(position.x, position.y, size.x, size.y)
    
    // Properties
    val left: Float get() = x
    val right: Float get() = x + width
    val bottom: Float get() = y
    val top: Float get() = y + height
    val centerX: Float get() = x + width * 0.5f
    val centerY: Float get() = y + height * 0.5f
    val center: Vector2 get() = Vector2(centerX, centerY)
    val size: Vector2 get() = Vector2(width, height)
    val position: Vector2 get() = Vector2(x, y)
    val area: Float get() = width * height
    val aspectRatio: Float get() = if (height != 0f) width / height else 0f
    
    // Mutating setters
    fun set(x: Float, y: Float, width: Float, height: Float): Rect {
        this.x = x; this.y = y; this.width = width; this.height = height
        return this
    }
    fun set(other: Rect): Rect { x = other.x; y = other.y; width = other.width; height = other.height; return this }
    fun setPosition(pos: Vector2): Rect { x = pos.x; y = pos.y; return this }
    fun setSize(size: Vector2): Rect { width = size.x; height = size.y; return this }
    fun setCenter(center: Vector2): Rect { x = center.x - width * 0.5f; y = center.y - height * 0.5f; return this }
    
    // Copy
    fun copy(): Rect = Rect(this)
    fun toGdx(): GdxRectangle = GdxRectangle(x, y, width, height)
    
    // Containment
    fun contains(px: Float, py: Float): Boolean = px >= x && px <= right && py >= y && py <= top
    fun contains(point: Vector2): Boolean = contains(point.x, point.y)
    fun contains(other: Rect): Boolean = 
        other.x >= x && other.right <= right && other.y >= y && other.top <= top
    
    // Intersection
    fun intersects(other: Rect): Boolean = 
        x < other.right && right > other.x && y < other.top && top > other.y
    
    fun intersection(other: Rect): Rect? {
        if (!intersects(other)) return null
        val left = max(x, other.x)
        val right = min(this.right, other.right)
        val bottom = max(y, other.y)
        val top = min(this.top, other.top)
        return Rect(left, bottom, right - left, top - bottom)
    }
    
    fun union(other: Rect): Rect {
        val left = min(x, other.x)
        val right = max(this.right, other.right)
        val bottom = min(y, other.y)
        val top = max(this.top, other.top)
        return Rect(left, bottom, right - left, top - bottom)
    }
    
    // Transformations
    fun translate(offset: Vector2): Rect { x += offset.x; y += offset.y; return this }
    fun translated(offset: Vector2): Rect = copy().translate(offset)
    fun scale(sx: Float, sy: Float): Rect { width *= sx; height *= sy; return this }
    fun scale(scalar: Float): Rect { width *= scalar; height *= scalar; return this }
    fun scaled(scalar: Float): Rect = copy().scale(scalar)
    fun expand(amount: Float): Rect { x -= amount; y -= amount; width += amount * 2; height += amount * 2; return this }
    fun expanded(amount: Float): Rect = copy().expand(amount)
    fun clampTo(other: Rect): Rect {
        x = x.coerceIn(other.x, other.right - width)
        y = y.coerceIn(other.y, other.top - height)
        return this
    }
    
    override fun toString(): String = "Rect(x=$x, y=$y, w=$width, h=$height)"
}