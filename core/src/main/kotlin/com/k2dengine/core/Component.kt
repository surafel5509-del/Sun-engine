package com.k2dengine.core

import com.k2dengine.math.Transform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Base class for all components attached to GameObjects.
 * Components add behavior and functionality to GameObjects.
 */
abstract class Component : CoroutineScope by CoroutineScope(SupervisorJob()) {
    
    internal var _gameObject: GameObject? = null
    internal var _enabled = true
    internal var _initialized = false
    internal var _started = false
    
    /** The GameObject this component is attached to */
    val gameObject: GameObject
        get() = _gameObject!!
    
    /** The Transform of the GameObject */
    val transform: Transform get() = gameObject.transform
    
    /** Whether this component is enabled and will receive updates */
    var enabled: Boolean
        get() = _enabled
        set(value) {
            if (_enabled != value) {
                _enabled = value
                if (value) onEnable() else onDisable()
            }
        }
    
    /** Called once when the component is first added to a GameObject */
    protected open fun onAwake() {}
    
    /** Called once after all components are initialized, before first update */
    protected open fun onStart() {}
    
    /** Called every frame when enabled */
    protected open fun onUpdate(deltaTime: Float) {}
    
    /** Called every fixed physics step when enabled */
    protected open fun onFixedUpdate(fixedDeltaTime: Float) {}
    
    /** Called after all updates, before rendering */
    protected open fun onLateUpdate(deltaTime: Float) {}
    
    /** Called when component becomes enabled */
    protected open fun onEnable() {}
    
    /** Called when component becomes disabled */
    protected open fun onDisable() {}
    
    /** Called when the GameObject is being destroyed */
    protected open fun onDestroy() {
        coroutineContext[Job]?.cancel()
    }
    
    /** Called when the scene is loaded */
    protected open fun onSceneLoad() {}
    
    /** Called when the scene is unloaded */
    protected open fun onSceneUnload() {}
    
    // Internal lifecycle methods
    internal fun _awake() {
        if (!_initialized) {
            _initialized = true
            onAwake()
        }
    }
    
    internal fun _start() {
        if (!_started) {
            _started = true
            onStart()
        }
    }
    
    internal fun _update(deltaTime: Float) {
        if (_enabled && _started) onUpdate(deltaTime)
    }
    
    internal fun _fixedUpdate(fixedDeltaTime: Float) {
        if (_enabled && _started) onFixedUpdate(fixedDeltaTime)
    }
    
    internal fun _lateUpdate(deltaTime: Float) {
        if (_enabled && _started) onLateUpdate(deltaTime)
    }
    
    internal fun _destroy() {
        onDestroy()
    }

    internal fun _sceneLoad() { onSceneLoad() }

    internal fun _sceneUnload() { onSceneUnload() }

    internal fun _enable() { onEnable() }

    internal fun _disable() { onDisable() }
    
    /** Get a component of type T on the same GameObject */
    inline fun <reified T : Component> getComponent(): T? = gameObject.getComponent<T>()
    
    /** Get a component of type T on the same GameObject, or add it if missing */
    inline fun <reified T : Component> getOrAddComponent(): T = gameObject.getOrAddComponent<T>()
    
    /** Get all components of type T on the same GameObject */
    inline fun <reified T : Component> getComponents(): List<T> = gameObject.getComponents<T>()
    
    /** Find a component of type T in children */
    inline fun <reified T : Component> getComponentInChildren(): T? = gameObject.getComponentInChildren<T>()
    
    /** Find all components of type T in children */
    inline fun <reified T : Component> getComponentsInChildren(): List<T> = gameObject.getComponentsInChildren<T>()
    
    /** Find a component of type T in parent */
    inline fun <reified T : Component> getComponentInParent(): T? = gameObject.getComponentInParent<T>()
}

/**
 * Interface for components that need custom serialization
 */
interface SerializableComponent {
    fun toData(): Map<String, Any>
    fun fromData(data: Map<String, Any>)
}

/**
 * Interface for components that can be pooled
 */
interface PooledComponent {
    fun onPoolGet()
    fun onPoolRelease()
}