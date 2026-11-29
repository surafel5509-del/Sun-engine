package com.k2dengine.scene

import com.k2dengine.core.Component
import com.k2dengine.core.GameObject
import com.k2dengine.math.Vector2
import kotlinx.coroutines.Job
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

/**
 * Scene manages a collection of GameObjects and handles the game loop.
 * Only one scene can be active at a time.
 */
class Scene(val name: String = "Scene") : CoroutineScope by CoroutineScope(SupervisorJob()) {
    
    companion object {
        var current: Scene? = null
            private set
        
        private val _scenes = ConcurrentHashMap<String, Scene>()
        val allScenes: Collection<Scene> get() = _scenes.values
        
        fun create(name: String): Scene {
            val scene = Scene(name)
            _scenes[name] = scene
            return scene
        }
        
        fun get(name: String): Scene? = _scenes[name]
        
        fun remove(name: String): Scene? = _scenes.remove(name)
        
        fun clear() { _scenes.clear() }
    }
    
    init {
        _scenes[name] = this
    }

    internal val _rootObjects = mutableListOf<GameObject>()
    /**
     * Camera used to render this scene. When set, the engine switches the
     * renderer to it automatically.
     */
    var camera: com.k2dengine.rendering.Camera? = null
    
    internal val _allObjects = mutableListOf<GameObject>()
    internal val _objectsToAdd = mutableListOf<GameObject>()
    internal val _objectsToRemove = mutableListOf<GameObject>()
    internal val _dontDestroyOnLoad = mutableListOf<GameObject>()
    
    var gravity: Vector2 = Vector2(0f, -9.81f)
    var timeScale: Float = 1f
    var fixedDeltaTime: Float = 1f / 60f
    var maxFixedUpdatesPerFrame: Int = 6
    
    // Scene state
    var isLoaded = false
    var isActive = false
    
    // Callbacks
    var onLoad: (Scene) -> Unit = {}
    var onUnload: (Scene) -> Unit = {}
    var onUpdate: (Float) -> Unit = {}
    var onFixedUpdate: (Float) -> Unit = {}
    var onLateUpdate: (Float) -> Unit = {}
    
    // Root objects (top-level GameObjects)
    val rootObjects: List<GameObject> get() = _rootObjects.toList()
    val allObjects: List<GameObject> get() = _allObjects.toList()
    val objectCount: Int get() = _allObjects.size
    
    // Make this the active scene
    fun activate() {
        if (Scene.current == this) return
        Scene.current?.deactivate()
        Scene.current = this
        isActive = true
        onLoad(this)
    }
    
    fun deactivate() {
        isActive = false
        onUnload(this)
        if (Scene.current == this) Scene.current = null
    }
    
    // GameObject management
    fun addGameObject(gameObject: GameObject): GameObject {
        require(gameObject._scene == null) { "GameObject already belongs to a scene" }
        _objectsToAdd.add(gameObject)
        return gameObject
    }
    
    fun createGameObject(name: String = "GameObject"): GameObject {
        val go = GameObject(name)
        return addGameObject(go)
    }
    
    fun removeGameObject(gameObject: GameObject): Boolean {
        if (gameObject._scene != this) return false
        _objectsToRemove.add(gameObject)
        return true
    }
    
    fun destroyGameObject(gameObject: GameObject) {
        if (gameObject._scene == this) {
            gameObject.destroy()
        }
    }
    
    fun dontDestroyOnLoad(gameObject: GameObject) {
        if (gameObject._scene == this && !_dontDestroyOnLoad.contains(gameObject)) {
            _dontDestroyOnLoad.add(gameObject)
        }
    }
    
    // Process pending changes
    private fun processPendingChanges() {
        for (go in _objectsToAdd) {
            go._scene = this
            _allObjects.add(go)
            if (go._parent == null) {
                _rootObjects.add(go)
            }
            go.sceneLoadRecursive()
        }
        _objectsToAdd.clear()
        
        for (go in _objectsToRemove) {
            _allObjects.remove(go)
            _rootObjects.remove(go)
            _dontDestroyOnLoad.remove(go)
            go._scene = null
            go.sceneUnloadRecursive()
        }
        _objectsToRemove.clear()
    }
    
    // Scene update loop
    fun update(deltaTime: Float) {
        processPendingChanges()
        
        val scaledDelta = deltaTime * timeScale
        
        // Update all active components
        for (go in _allObjects) {
            if (go.activeInHierarchy) {
                for (comp in go._components) {
                    comp._update(scaledDelta)
                }
            }
        }
        
        onUpdate(scaledDelta)
    }
    
    fun fixedUpdate() {
        processPendingChanges()
        
        var accumulatedTime = 0f
        var fixedUpdates = 0
        
        while (accumulatedTime < fixedDeltaTime * maxFixedUpdatesPerFrame && fixedUpdates < maxFixedUpdatesPerFrame) {
            for (go in _allObjects) {
                if (go.activeInHierarchy) {
                    for (comp in go._components) {
                        comp._fixedUpdate(fixedDeltaTime)
                    }
                }
            }
            
            onFixedUpdate(fixedDeltaTime)
            accumulatedTime += fixedDeltaTime
            fixedUpdates++
        }
    }
    
    fun lateUpdate(deltaTime: Float) {
        val scaledDelta = deltaTime * timeScale
        
        for (go in _allObjects) {
            if (go.activeInHierarchy) {
                for (comp in go._components) {
                    comp._lateUpdate(scaledDelta)
                }
            }
        }
        
        onLateUpdate(scaledDelta)
    }
    
    // Search methods
    fun findByName(name: String): GameObject? {
        for (go in _allObjects) {
            if (go.name == name) return go
        }
        return null
    }
    
    fun findByTag(tag: String): GameObject? {
        for (go in _allObjects) {
            if (go.tag == tag) return go
        }
        return null
    }
    
    fun findAllByTag(tag: String): List<GameObject> {
        return _allObjects.filter { it.tag == tag }
    }
    
    fun <T : Component> findObjectOfType(type: Class<T>): T? {
        for (go in _allObjects.toList()) {
            val comp = go.getComponent(type)
            if (comp != null) return comp
        }
        return null
    }

    fun <T : Component> findObjectsOfType(type: Class<T>): List<T> {
        val result = mutableListOf<T>()
        for (go in _allObjects.toList()) {
            result.addAll(go.getComponents(type))
        }
        return result
    }

    inline fun <reified T : Component> findObjectOfType(): T? = findObjectOfType(T::class.java)

    inline fun <reified T : Component> findObjectsOfType(): List<T> = findObjectsOfType(T::class.java)
    
    // Scene persistence
    fun getDontDestroyObjects(): List<GameObject> = _dontDestroyOnLoad.toList()
    
    /** Destroys every object in the scene and unregisters it. */
    fun dispose() {
        for (go in _allObjects.toList()) {
            go.destroy()
        }
        _allObjects.clear()
        _rootObjects.clear()
        isLoaded = false
        isActive = false
        if (current === this) current = null
    }

    fun clear() {
        for (go in _allObjects.toList()) {
            go.destroy()
        }
        _allObjects.clear()
        _rootObjects.clear()
        _objectsToAdd.clear()
        _objectsToRemove.clear()
        _dontDestroyOnLoad.clear()
    }
    
    override fun toString(): String = "Scene(name=$name, objects=${_allObjects.size}, active=$isActive)"
}

/**
 * SceneManager handles scene loading/unloading with transitions.
 */
class SceneManager {
    
    companion object {
        private var _currentScene: Scene? = null
        private var _loadingScene: Scene? = null
        private var _transition: SceneTransition? = null
        
        var onSceneChange: (Scene?, Scene?) -> Unit = { _, _ -> }
        
        val currentScene: Scene? get() = _currentScene
        val isTransitioning: Boolean get() = _transition != null
        
        fun loadScene(scene: Scene, transition: SceneTransition? = null): Boolean {
            if (_currentScene == scene) return false
            
            _loadingScene = scene
            _transition = transition
            
            if (transition != null) {
                transition.onStart(_currentScene, scene)
            } else {
                completeSceneChange()
            }
            return true
        }
        
        fun loadSceneByName(name: String, transition: SceneTransition? = null): Boolean {
            val scene = Scene.get(name)
            return scene?.let { loadScene(it, transition) } ?: false
        }
        
        private fun completeSceneChange() {
            val oldScene = _currentScene
            _currentScene?.deactivate()
            
            _loadingScene?.activate()
            _currentScene = _loadingScene
            _loadingScene = null
            
            _transition?.onComplete(oldScene, _currentScene)
            _transition = null
            
            onSceneChange(oldScene, _currentScene)
        }
        
        fun updateTransition(deltaTime: Float): Boolean {
            return _transition?.update(deltaTime) == true
        }
        
        fun createScene(name: String): Scene = Scene.create(name)
        
        fun unloadScene(scene: Scene) {
            if (_currentScene == scene) {
                _currentScene = null
            }
            scene.deactivate()
            Scene.remove(scene.name)
        }
    }
}

/**
 * Base class for scene transitions.
 */
abstract class SceneTransition {
    abstract fun onStart(from: Scene?, to: Scene)
    abstract fun update(deltaTime: Float): Boolean // Return true when complete
    abstract fun onComplete(from: Scene?, to: Scene?)
}

/**
 * Simple instant transition.
 */
class InstantTransition : SceneTransition() {
    override fun onStart(from: Scene?, to: Scene) {}
    override fun update(deltaTime: Float): Boolean = true
    override fun onComplete(from: Scene?, to: Scene?) {}
}

/**
 * Fade transition (requires UI system).
 */
class FadeTransition(
    val duration: Float = 0.5f,
    val fadeColor: com.k2dengine.math.Color = com.k2dengine.math.Color.BLACK
) : SceneTransition() {
    
    private var _timer = 0f
    private var _phase = 0 // 0 = fade out, 1 = fade in
    
    override fun onStart(from: Scene?, to: Scene) {
        _timer = 0f
        _phase = 0
        // TODO: Show fade overlay
    }
    
    override fun update(deltaTime: Float): Boolean {
        _timer += deltaTime
        if (_phase == 0) {
            if (_timer >= duration) {
                _phase = 1
                _timer = 0f
                // TODO: Switch scenes here
                return false // Not complete yet, need to fade in
            }
        } else {
            if (_timer >= duration) {
                return true // Complete
            }
        }
        return false
    }
    
    override fun onComplete(from: Scene?, to: Scene?) {
        // TODO: Hide fade overlay
    }
}
