package com.k2dengine.math

import kotlin.math.*

/**
 * 2D Transform component combining position, rotation, and scale.
 * Provides local-to-world matrix computation with dirty flag optimization.
 */
class Transform(
    position: Vector2 = Vector2(0f, 0f),
    rotation: Float = 0f,
    scale: Vector2 = Vector2(1f, 1f)
) {
    
    var position: Vector2 = Vector2(position)
        set(value) {
            field.set(value.x, value.y)
            markLocalDirty()
        }
    
    var rotation: Float = rotation
        set(value) {
            field = value
            markLocalDirty()
        }
    
    var scale: Vector2 = Vector2(scale)
        set(value) {
            field.set(value.x, value.y)
            markLocalDirty()
        }
    
    private var _localMatrix: Matrix3? = null
    private var _worldMatrix: Matrix3? = null
    private var _localDirty = true
    private var _worldDirty = true
    var parent: Transform? = null
        set(value) {
            field = value
            markWorldDirty()
        }
    
    // Local matrix (relative to parent)
    val localMatrix: Matrix3
        get() {
            if (_localDirty) {
                _localMatrix = _localMatrix ?: Matrix3()
                _localMatrix!!.setTRS(position, rotation, scale)
                _localDirty = false
            }
            return _localMatrix!!
        }
    
    // World matrix (absolute)
    val worldMatrix: Matrix3
        get() {
            if (_worldDirty) {
                _worldMatrix = _worldMatrix ?: Matrix3()
                if (parent != null) {
                    _worldMatrix!!.set(parent!!.worldMatrix).timesAssign(localMatrix)
                } else {
                    _worldMatrix!!.set(localMatrix)
                }
                _worldDirty = false
            }
            return _worldMatrix!!
        }
    
    // World properties (computed from world matrix)
    val worldPosition: Vector2 get() = worldMatrix.translation
    val worldRotation: Float get() = worldMatrix.rotation
    val worldScale: Vector2 get() = worldMatrix.scale
    
    // Local properties (direct access)
    var localPosition: Vector2 = Vector2(0f, 0f)
        set(value) { position = value; markLocalDirty() }
    var localRotation: Float = 0f
        set(value) { rotation = value; markLocalDirty() }
    var localScale: Vector2 = Vector2(1f, 1f)
        set(value) { scale = value; markLocalDirty() }
    
    // Direction vectors
    val right: Vector2 get() = Vector2(cos(rotation), sin(rotation)) * scale.x
    val up: Vector2 get() = Vector2(-sin(rotation), cos(rotation)) * scale.y
    val worldRight: Vector2 get() = worldMatrix.mulDir(Vector2.X)
    val worldUp: Vector2 get() = worldMatrix.mulDir(Vector2.Y)
    
    // Mark dirty
    fun markLocalDirty() {
        _localDirty = true
        markWorldDirty()
    }
    
    fun markWorldDirty() {
        _worldDirty = true
        // Note: In a full implementation, we'd propagate to children
    }
    
    // Convenience setters
    fun setPosition(x: Float, y: Float): Transform {
        position.set(x, y)
        markLocalDirty()
        return this
    }

    fun setPosition(pos: Vector2): Transform = setPosition(pos.x, pos.y)

    fun setScale(x: Float, y: Float): Transform {
        scale.set(x, y)
        markLocalDirty()
        return this
    }

    fun setScale(s: Vector2): Transform = setScale(s.x, s.y)

    fun setRotation(radians: Float): Transform {
        rotation = radians
        markLocalDirty()
        return this
    }

    fun setRotationDeg(degrees: Float): Transform = setRotation(degrees * PI.toFloat() / 180f)

    fun rotateDeg(degrees: Float): Transform = rotateLocal(degrees * PI.toFloat() / 180f)

    fun translate(x: Float, y: Float): Transform = translate(Vector2(x, y))

    // Transform operations
    fun translate(localOffset: Vector2): Transform {
        position = position + localOffset
        markLocalDirty()
        return this
    }
    
    fun translateWorld(worldOffset: Vector2): Transform {
        if (parent != null) {
            position = position + parent!!.worldMatrix.inverted()!!.mulDir(worldOffset)
        } else {
            position = position + worldOffset
        }
        markLocalDirty()
        return this
    }
    
    fun rotateLocal(angle: Float): Transform {
        rotation += angle
        markLocalDirty()
        return this
    }
    
    fun rotateWorld(angle: Float): Transform {
        if (parent != null) {
            rotation += angle // Simplified - would need parent rotation compensation
        } else {
            rotation += angle
        }
        markLocalDirty()
        return this
    }
    
    fun scaleLocal(factor: Vector2): Transform {
        scale = scale * factor
        markLocalDirty()
        return this
    }
    
    fun lookAt(target: Vector2, up: Vector2 = Vector2.UP): Transform {
        val dir = (target - position).normalized()
        rotation = atan2(dir.y, dir.x)
        markLocalDirty()
        return this
    }
    
    // Point transformation
    fun transformPoint(localPoint: Vector2): Vector2 = localMatrix.mulVec(localPoint)
    fun transformPointWorld(localPoint: Vector2): Vector2 = worldMatrix.mulVec(localPoint)
    fun inverseTransformPoint(worldPoint: Vector2): Vector2 = localMatrix.inverted()!!.mulVec(worldPoint)
    fun inverseTransformPointWorld(worldPoint: Vector2): Vector2 = worldMatrix.inverted()!!.mulVec(worldPoint)
    
    fun transformDirection(localDir: Vector2): Vector2 = localMatrix.mulDir(localDir)
    fun transformDirectionWorld(localDir: Vector2): Vector2 = worldMatrix.mulDir(localDir)
    
    // Copy
    fun copy(): Transform = Transform(position.copy(), rotation, scale.copy())
    
    fun set(other: Transform): Transform {
        position.set(other.position)
        rotation = other.rotation
        scale.set(other.scale)
        markLocalDirty()
        return this
    }
    
    fun setIdentity(): Transform {
        position.set(0f, 0f)
        rotation = 0f
        scale.set(1f, 1f)
        markLocalDirty()
        return this
    }
    
    companion object {
        fun fromMatrix(matrix: Matrix3): Transform {
            val t = Transform()
            t.position.set(matrix.translation)
            t.rotation = matrix.rotation
            t.scale.set(matrix.scale)
            return t
        }
    }
    
    override fun toString(): String = 
        "Transform(pos=$position, rot=${rotation * 180f / PI}°, scale=$scale)"
}
