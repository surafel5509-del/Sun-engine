package com.k2dengine.math

import com.badlogic.gdx.math.Vector2 as GdxVector2
import kotlin.math.sqrt
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.PI
import kotlin.math.*

/**
 * 2D Vector implementation with operator overloading and utility functions.
 * Wraps LibGDX Vector2 for performance while providing idiomatic Kotlin API.
 */
data class Vector2(
    var x: Float = 0f,
    var y: Float = 0f
) {
    
    companion object {
        // These are factory getters, not shared instances: Vector2 is mutable,
        // so handing out a single global instance means one object's
        // `position.x = ...` silently rewrites every other object's position.
        val ZERO: Vector2 get() = Vector2(0f, 0f)
        val ONE: Vector2 get() = Vector2(1f, 1f)
        val UP: Vector2 get() = Vector2(0f, 1f)
        val DOWN: Vector2 get() = Vector2(0f, -1f)
        val LEFT: Vector2 get() = Vector2(-1f, 0f)
        val RIGHT: Vector2 get() = Vector2(1f, 0f)
        val X: Vector2 get() = Vector2(1f, 0f)
        val Y: Vector2 get() = Vector2(0f, 1f)
    }
    
    // Constructors
    constructor(v: Vector2) : this(v.x, v.y)
    constructor(gdx: GdxVector2) : this(gdx.x, gdx.y)
    
    // Conversion
    fun toGdx(): GdxVector2 = GdxVector2(x, y)
    fun copy(): Vector2 = Vector2(this)
    
    // Arithmetic operators
    operator fun plus(other: Vector2): Vector2 = Vector2(x + other.x, y + other.y)
    operator fun minus(other: Vector2): Vector2 = Vector2(x - other.x, y - other.y)
    operator fun unaryMinus(): Vector2 = Vector2(-x, -y)
    operator fun times(scalar: Float): Vector2 = Vector2(x * scalar, y * scalar)
    operator fun div(scalar: Float): Vector2 = Vector2(x / scalar, y / scalar)
    operator fun times(other: Vector2): Vector2 = Vector2(x * other.x, y * other.y)
    
    // Component-wise operations
    fun componentMin(other: Vector2): Vector2 = Vector2(min(x, other.x), min(y, other.y))
    fun componentMax(other: Vector2): Vector2 = Vector2(max(x, other.x), max(y, other.y))
    fun componentClamp(min: Vector2, max: Vector2): Vector2 = 
        Vector2(this.x.coerceIn(min.x, max.x), this.y.coerceIn(min.y, max.y))
    
    // Vector operations
    val length: Float get() = sqrt(x * x + y * y)
    val lengthSquared: Float get() = x * x + y * y
    
    fun normalize(): Vector2 {
        val len = length
        if (len > 0f) { x /= len; y /= len }
        return this
    }
    
    fun normalized(): Vector2 = copy().normalize()
    
    fun limit(maxLength: Float): Vector2 {
        val lenSq = lengthSquared
        if (lenSq > maxLength * maxLength) {
            val len = sqrt(lenSq)
            x = x / len * maxLength
            y = y / len * maxLength
        }
        return this
    }
    
    fun dot(other: Vector2): Float = x * other.x + y * other.y
    fun cross(other: Vector2): Float = x * other.y - y * other.x
    
    fun angle(): Float = atan2(y, x)
    fun angleDeg(): Float = angle() * 180f / PI.toFloat()
    
    fun angleTo(other: Vector2): Float = atan2(cross(other), dot(other))
    fun angleToDeg(other: Vector2): Float = angleTo(other) * 180f / PI.toFloat()
    
    fun rotate(angle: Float): Vector2 {
        val cosA = cos(angle)
        val sinA = sin(angle)
        val newX = x * cosA - y * sinA
        val newY = x * sinA + y * cosA
        x = newX
        y = newY
        return this
    }
    
    fun rotated(angle: Float): Vector2 = copy().rotate(angle)
    
    fun rotateDeg(degrees: Float): Vector2 = rotate(degrees * PI.toFloat() / 180f)
    fun rotatedDeg(degrees: Float): Vector2 = copy().rotateDeg(degrees)
    
    fun distanceTo(other: Vector2): Float = sqrt((x - other.x).pow(2) + (y - other.y).pow(2))
    fun distanceSquaredTo(other: Vector2): Float = (x - other.x).pow(2) + (y - other.y).pow(2)
    
    fun lerp(target: Vector2, t: Float): Vector2 {
        x += (target.x - x) * t
        y += (target.y - y) * t
        return this
    }
    
    fun lerped(target: Vector2, t: Float): Vector2 = copy().lerp(target, t)
    
    fun set(x: Float, y: Float): Vector2 { this.x = x; this.y = y; return this }
    fun set(other: Vector2): Vector2 { x = other.x; y = other.y; return this }
    
    override fun toString(): String = "Vector2(x=$x, y=$y)"
}
