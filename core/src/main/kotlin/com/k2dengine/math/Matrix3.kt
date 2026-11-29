package com.k2dengine.math

import com.badlogic.gdx.math.Matrix3 as GdxMatrix3
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.*

/**
 * 3x3 Matrix for 2D transformations (translation, rotation, scale, shear).
 * Column-major order for OpenGL compatibility.
 */
class Matrix3 internal constructor(
    internal val values: FloatArray = FloatArray(9).apply { 
        this[0] = 1f; this[4] = 1f; this[8] = 1f 
    }
) {
    
    companion object {
        val IDENTITY = Matrix3()
        
        fun translation(x: Float, y: Float): Matrix3 = Matrix3().apply { setTranslation(x, y) }
        fun translation(v: Vector2): Matrix3 = translation(v.x, v.y)
        
        fun rotation(radians: Float): Matrix3 = Matrix3().apply { setRotation(radians) }
        fun rotationDeg(degrees: Float): Matrix3 = rotation(degrees * PI.toFloat() / 180f)
        
        fun scale(x: Float, y: Float): Matrix3 = Matrix3().apply { setScale(x, y) }
        fun scale(scalar: Float): Matrix3 = scale(scalar, scalar)
        fun scale(v: Vector2): Matrix3 = scale(v.x, v.y)
        
        fun trs(translation: Vector2, rotation: Float, scale: Vector2): Matrix3 = 
            Matrix3().apply { setTRS(translation, rotation, scale) }
    }
    
    constructor(m: Matrix3) : this(m.values.copyOf())

    /** Replaces the contents of this matrix with [other]. */
    fun set(other: Matrix3): Matrix3 {
        System.arraycopy(other.values, 0, values, 0, 9)
        return this
    }
    constructor(gdx: GdxMatrix3) : this(gdx.`val`.copyOf())
    
    // Element access (column-major: m00, m10, m20, m01, m11, m21, m02, m12, m22)
    operator fun get(row: Int, col: Int): Float = values[col * 3 + row]
    operator fun set(row: Int, col: Int, value: Float) { values[col * 3 + row] = value }
    
    var m00: Float
        get() = values[0]
        set(v) { values[0] = v }
    var m10: Float
        get() = values[1]
        set(v) { values[1] = v }
    var m20: Float
        get() = values[2]
        set(v) { values[2] = v }
    var m01: Float
        get() = values[3]
        set(v) { values[3] = v }
    var m11: Float
        get() = values[4]
        set(v) { values[4] = v }
    var m21: Float
        get() = values[5]
        set(v) { values[5] = v }
    var m02: Float
        get() = values[6]
        set(v) { values[6] = v }
    var m12: Float
        get() = values[7]
        set(v) { values[7] = v }
    var m22: Float
        get() = values[8]
        set(v) { values[8] = v }
    
    // Setters
    fun setIdentity(): Matrix3 {
        values[0] = 1f; values[1] = 0f; values[2] = 0f
        values[3] = 0f; values[4] = 1f; values[5] = 0f
        values[6] = 0f; values[7] = 0f; values[8] = 1f
        return this
    }
    
    fun setTranslation(x: Float, y: Float): Matrix3 {
        values[6] = x; values[7] = y
        return this
    }
    
    fun setTranslation(v: Vector2): Matrix3 = setTranslation(v.x, v.y)
    
    val translation: Vector2 get() = Vector2(values[6], values[7])
    
    fun setRotation(radians: Float): Matrix3 {
        val c = cos(radians)
        val s = sin(radians)
        values[0] = c; values[3] = -s
        values[1] = s; values[4] = c
        return this
    }
    
    fun setRotationDeg(degrees: Float): Matrix3 = setRotation(degrees * PI.toFloat() / 180f)
    
    val rotation: Float get() = atan2(values[1], values[0])
    val rotationDeg: Float get() = rotation * 180f / PI.toFloat()
    
    fun setScale(x: Float, y: Float): Matrix3 {
        values[0] = x; values[3] = 0f
        values[1] = 0f; values[4] = y
        return this
    }
    
    fun setScale(v: Vector2): Matrix3 = setScale(v.x, v.y)
    
    val scale: Vector2 get() = Vector2(
        sqrt(values[0] * values[0] + values[1] * values[1]),
        sqrt(values[3] * values[3] + values[4] * values[4])
    )
    
    fun setTRS(translation: Vector2, rotation: Float, scale: Vector2): Matrix3 {
        val c = cos(rotation)
        val s = sin(rotation)
        values[0] = c * scale.x; values[3] = -s * scale.y; values[6] = translation.x
        values[1] = s * scale.x; values[4] = c * scale.y; values[7] = translation.y
        values[2] = 0f; values[5] = 0f; values[8] = 1f
        return this
    }
    
    // Operations
    operator fun times(other: Matrix3): Matrix3 {
        val result = Matrix3()
        for (row in 0..2) {
            for (col in 0..2) {
                var sum = 0f
                for (k in 0..2) {
                    sum += this[row, k] * other[k, col]
                }
                result[row, col] = sum
            }
        }
        return result
    }
    
    operator fun timesAssign(other: Matrix3) {
        val result = this * other
        values[0] = result.values[0]; values[1] = result.values[1]; values[2] = result.values[2]
        values[3] = result.values[3]; values[4] = result.values[4]; values[5] = result.values[5]
        values[6] = result.values[6]; values[7] = result.values[7]; values[8] = result.values[8]
    }
    
    fun mulVec(v: Vector2): Vector2 {
        val x = values[0] * v.x + values[3] * v.y + values[6]
        val y = values[1] * v.x + values[4] * v.y + values[7]
        return Vector2(x, y)
    }
    
    fun mulVecInPlace(v: Vector2): Vector2 {
        val x = values[0] * v.x + values[3] * v.y + values[6]
        val y = values[1] * v.x + values[4] * v.y + values[7]
        v.x = x; v.y = y
        return v
    }
    
    fun mulDir(v: Vector2): Vector2 {
        val x = values[0] * v.x + values[3] * v.y
        val y = values[1] * v.x + values[4] * v.y
        return Vector2(x, y)
    }
    
    // Inverse
    fun invert(): Boolean {
        val det = determinant()
        if (abs(det) < 1e-6f) return false
        
        val invDet = 1f / det
        val result = FloatArray(9)
        
        result[0] = (values[4] * values[8] - values[5] * values[7]) * invDet
        result[1] = (values[2] * values[7] - values[1] * values[8]) * invDet
        result[2] = (values[1] * values[5] - values[2] * values[4]) * invDet
        result[3] = (values[5] * values[6] - values[3] * values[8]) * invDet
        result[4] = (values[0] * values[8] - values[2] * values[6]) * invDet
        result[5] = (values[2] * values[3] - values[0] * values[5]) * invDet
        result[6] = (values[3] * values[7] - values[4] * values[6]) * invDet
        result[7] = (values[1] * values[6] - values[0] * values[7]) * invDet
        result[8] = (values[0] * values[4] - values[1] * values[3]) * invDet
        
        values[0] = result[0]; values[1] = result[1]; values[2] = result[2]
        values[3] = result[3]; values[4] = result[4]; values[5] = result[5]
        values[6] = result[6]; values[7] = result[7]; values[8] = result[8]
        return true
    }
    
    fun inverted(): Matrix3? {
        val copy = Matrix3(this)
        return if (copy.invert()) copy else null
    }
    
    val determinant: Float get() = 
        values[0] * (values[4] * values[8] - values[5] * values[7]) -
        values[3] * (values[1] * values[8] - values[2] * values[7]) +
        values[6] * (values[1] * values[5] - values[2] * values[4])
    
    fun transpose(): Matrix3 {
        val t = Matrix3()
        for (i in 0..2) for (j in 0..2) t[i, j] = this[j, i]
        return t
    }
    
    fun toGdx(): GdxMatrix3 = GdxMatrix3(values)
    
    fun copy(): Matrix3 = Matrix3(this)
    
    override fun toString(): String = 
        "Matrix3(\n  ${values[0]} ${values[3]} ${values[6]}\n  ${values[1]} ${values[4]} ${values[7]}\n  ${values[2]} ${values[5]} ${values[8]}\n)"
}