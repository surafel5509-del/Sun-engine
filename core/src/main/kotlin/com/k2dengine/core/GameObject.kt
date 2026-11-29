package com.k2dengine.core

import com.k2dengine.math.Transform
import com.k2dengine.scene.Scene
import kotlinx.coroutines.Job
import java.util.UUID
import com.k2dengine.math.Vector2
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlin.math.*

/**
 * Core entity in the scene hierarchy. Contains components and child GameObjects.
 * Uses composition over inheritance for flexible behavior.
 */
class GameObject(
    var name: String = "GameObject",
    var tag: String = "Untagged",
    var layer: Int = 0
) : CoroutineScope by CoroutineScope(SupervisorJob()) {
    
    internal var _scene: Scene? = null
    internal var _active = true
    internal var _activeInHierarchy = true
    internal var _destroyed = false
    internal val _components = mutableListOf<Component>()
    internal val _children = mutableListOf<GameObject>()
    internal var _parent: GameObject? = null
    internal var _transform: Transform? = null
    
    val id: String = UUID.randomUUID().toString()
    
    /** The scene this GameObject belongs to */
    val scene: Scene get() = _scene!!
    
    /** Whether this GameObject is active (enabled) */
    var active: Boolean
        get() = _active
        set(value) {
            if (_active != value) {
                _active = value
                updateActiveInHierarchy()
            }
        }
    
    /** Whether this GameObject is active in the scene hierarchy */
    val activeInHierarchy: Boolean get() = _activeInHierarchy
    
    /** Whether this GameObject has been marked for destruction */
    val destroyed: Boolean get() = _destroyed
    
    /** The Transform component (always present) */
    val transform: Transform
        get() {
            if (_transform == null) {
                _transform = Transform()
            }
            return _transform!!
        }
    
    /** Parent GameObject in the hierarchy */
    var parent: GameObject?
        get() = _parent
        set(value) {
            if (_parent == value) return
            _parent?.removeChildInternal(this)
            value?.addChildInternal(this)
            _parent = value
            transform.parent = value?.transform
            updateActiveInHierarchy()
        }
    
    /** Children GameObjects */
    val children: List<GameObject> get() = _children.toList()
    val childCount: Int get() = _children.size
    
    /** All components attached to this GameObject */
    /** Snapshot of the attached components. */
    val componentList: List<Component> get() = _components.toList()
    
    init {
        // Transform is created lazily on first access
    }
    
    // Component management
    @Suppress("UNCHECKED_CAST")
    fun <T : Component> addComponent(component: T): T {
        require(!_destroyed) { "Cannot add component to destroyed GameObject" }
        require(component._gameObject == null) { "Component already attached to a GameObject" }
        
        component._gameObject = this
        _components.add(component)
        
        if (_scene != null && _activeInHierarchy) {
            component._awake()
            if (component._initialized) component._start()
        }
        
        return component
    }
    
    inline fun <reified T : Component> addComponent(): T {
        val component = T::class.java.getDeclaredConstructor().newInstance()
        return addComponent(component)
    }
    
    fun <T : Component> getComponent(type: Class<T>): T? {
        for (component in _components) {
            if (type.isInstance(component)) {
                @Suppress("UNCHECKED_CAST")
                return component as T
            }
        }
        return null
    }

    inline fun <reified T : Component> getComponent(): T? = getComponent(T::class.java)
    
    @Suppress("UNCHECKED_CAST")
    inline fun <reified T : Component> getOrAddComponent(): T {
        return getComponent<T>() ?: addComponent<T>()
    }
    
    @Suppress("UNCHECKED_CAST")
    fun <T : Component> getComponents(type: Class<T>): List<T> =
        _components.filter { type.isInstance(it) } as List<T>

    inline fun <reified T : Component> getComponents(): List<T> = getComponents(T::class.java)
    
    fun removeComponent(component: Component): Boolean {
        val index = _components.indexOf(component)
        if (index >= 0) {
            _components.removeAt(index)
            component._gameObject = null
            component._destroy()
            return true
        }
        return false
    }
    
    inline fun <reified T : Component> removeComponent(): Boolean {
        val component = getComponent<T>()
        return component?.let { removeComponent(it) } ?: false
    }
    
    // Hierarchy management
    internal fun addChildInternal(child: GameObject) {
        require(child._parent == null) { "Child already has a parent" }
        require(child != this) { "Cannot add self as child" }
        _children.add(child)
        child._parent = this
        child._scene = _scene
        child.transform.parent = transform
        child.updateActiveInHierarchy()
        
        if (_scene != null && _activeInHierarchy) {
            child.sceneLoadRecursive()
        }
    }
    
    fun addChild(child: GameObject): GameObject {
        addChildInternal(child)
        return child
    }
    
    fun createChild(name: String = "GameObject"): GameObject {
        return addChild(GameObject(name))
    }
    
    internal fun removeChildInternal(child: GameObject): Boolean {
        val removed = _children.remove(child)
        if (removed) {
            child._parent = null
            child._scene = null
            child.transform.parent = null
            child.updateActiveInHierarchy()
            child.sceneUnloadRecursive()
        }
        return removed
    }
    
    fun removeChild(child: GameObject): Boolean {
        return removeChildInternal(child)
    }
    
    fun removeAllChildren() {
        for (child in _children.toList()) {
            removeChildInternal(child)
        }
    }
    
    fun findChild(name: String): GameObject? {
        for (child in _children) {
            if (child.name == name) return child
        }
        return null
    }
    
    fun findChildRecursive(name: String): GameObject? {
        for (child in _children) {
            if (child.name == name) return child
            val found = child.findChildRecursive(name)
            if (found != null) return found
        }
        return null
    }
    
    fun getChild(index: Int): GameObject = _children[index]
    
    // Scene lifecycle
    internal fun setScene(scene: Scene) {
        _scene = scene
        for (child in _children) {
            child.setScene(scene)
        }
    }
    
    internal fun sceneLoadRecursive() {
        for (component in _components) {
            component._awake()
        }
        for (component in _components) {
            component._start()
        }
        for (child in _children) {
            child.sceneLoadRecursive()
        }
    }
    
    internal fun sceneUnloadRecursive() {
        for (component in _components) {
            component._sceneUnload()
        }
        for (child in _children) {
            child.sceneUnloadRecursive()
        }
    }
    
    // Active state
    private fun updateActiveInHierarchy() {
        val newActiveInHierarchy = _active && (_parent?.activeInHierarchy == true || _parent == null)
        if (_activeInHierarchy != newActiveInHierarchy) {
            _activeInHierarchy = newActiveInHierarchy
            for (component in _components) {
                if (newActiveInHierarchy) component._enable() else component._disable()
            }
            for (child in _children) {
                child.updateActiveInHierarchy()
            }
        }
    }
    
    // Destruction
    fun destroy() {
        if (_destroyed) return
        _destroyed = true
        
        // Destroy components
        for (component in _components) {
            component._destroy()
        }
        _components.clear()
        
        // Destroy children
        for (child in _children.toList()) {
            child.destroy()
        }
        _children.clear()
        
        // Remove from parent
        _parent?.removeChildInternal(this)
        
        // Cancel coroutines
        coroutineContext[Job]?.cancel()
    }
    
    // Utility
    fun setPosition(x: Float, y: Float): GameObject {
        transform.position.set(x, y)
        return this
    }
    
    fun setPosition(pos: Vector2): GameObject {
        transform.position.set(pos)
        return this
    }
    
    fun setRotation(radians: Float): GameObject {
        transform.rotation = radians
        return this
    }
    
    fun setRotationDeg(degrees: Float): GameObject {
        transform.rotation = degrees * PI.toFloat() / 180f
        return this
    }
    
    fun setScale(x: Float, y: Float): GameObject {
        transform.scale.set(x, y)
        return this
    }
    
    fun setScale(scale: Vector2): GameObject {
        transform.scale.set(scale)
        return this
    }
    
    fun lookAt(target: Vector2): GameObject {
        transform.lookAt(target)
        return this
    }
    
    // Tag and layer
    fun hasTag(tag: String): Boolean = this.tag == tag
    fun compareTag(tag: String): Boolean = this.tag == tag
    
    fun isInLayer(layer: Int): Boolean = this.layer == layer
    fun isInLayerMask(mask: Int): Boolean = (1 shl layer) and mask != 0
    
    // Search
    /** All components of [type] on this object and its descendants. */
    fun collectComponentsInChildren(type: Class<out Component>): List<Component> {
        val result = mutableListOf<Component>()
        fun walk(go: GameObject) {
            for (component in go._components) {
                if (type.isInstance(component)) result.add(component)
            }
            for (child in go._children) walk(child)
        }
        for (child in _children) walk(child)
        return result
    }

    @Suppress("UNCHECKED_CAST")
    inline fun <reified T : Component> getComponentInChildren(): T? =
        collectComponentsInChildren(T::class.java).firstOrNull() as T?

    @Suppress("UNCHECKED_CAST")
    inline fun <reified T : Component> getComponentsInChildren(): List<T> =
        collectComponentsInChildren(T::class.java) as List<T>

    fun <T : Component> getComponentInParent(type: Class<T>): T? {
        var current = parent
        while (current != null) {
            val found = current.getComponent(type)
            if (found != null) return found
            current = current.parent
        }
        return null
    }

    inline fun <reified T : Component> getComponentInParent(): T? =
        getComponentInParent(T::class.java)
    
    // Static find methods (delegate to scene)
    companion object {
        fun find(name: String): GameObject? = Scene.current?.findByName(name)
        fun findWithTag(tag: String): GameObject? = Scene.current?.findByTag(tag)
        inline fun <reified T : Component> findObjectsOfType(): List<T> =
            Scene.current?.findObjectsOfType<T>() ?: emptyList()
        inline fun <reified T : Component> findObjectOfType(): T? =
            Scene.current?.findObjectOfType<T>()
        fun dontDestroyOnLoad(gameObject: GameObject) = Scene.current?.dontDestroyOnLoad(gameObject)
    }
    
    override fun toString(): String = "GameObject(name=$name, id=$id, active=$activeInHierarchy)"
}
