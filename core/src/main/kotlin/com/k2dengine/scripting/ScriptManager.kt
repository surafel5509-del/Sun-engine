package com.k2dengine.scripting

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.k2dengine.core.Component
import com.k2dengine.core.GameObject
import kotlinx.coroutines.*
import java.util.concurrent.ConcurrentHashMap
import com.k2dengine.core.Engine
import com.k2dengine.scene.SceneManager

/**
 * Scripting system using Kotlin coroutines for game logic.
 * Provides Behaviour base class with lifecycle methods and coroutine support.
 */
class ScriptManager : CoroutineScope by CoroutineScope(SupervisorJob()) {
    
    private val _behaviours = ConcurrentHashMap<String, Behaviour>()
    private val _updateCoroutines = mutableListOf<Job>()
    private val _fixedUpdateCoroutines = mutableListOf<Job>()
    private val _lateUpdateCoroutines = mutableListOf<Job>()
    
    // Time
    val time: Double get() = Gdx.graphics.getDeltaTime() * 1000 // milliseconds
    val deltaTime: Float get() = Gdx.graphics.deltaTime
    val unscaledDeltaTime: Float get() = Gdx.graphics.rawDeltaTime
    val frameCount: Long get() = Gdx.graphics.frameId
    
    fun initialize() {
        // Register built-in behaviours
    }
    
    fun update(deltaTime: Float) {
        // Clean up completed coroutines
        _updateCoroutines.removeAll { !it.isActive }
        _fixedUpdateCoroutines.removeAll { !it.isActive }
        _lateUpdateCoroutines.removeAll { !it.isActive }
    }
    
    fun dispose() {
        // Cancel all coroutines
        for (job in _updateCoroutines) job.cancel()
        for (job in _fixedUpdateCoroutines) job.cancel()
        for (job in _lateUpdateCoroutines) job.cancel()
        
        _updateCoroutines.clear()
        _fixedUpdateCoroutines.clear()
        _lateUpdateCoroutines.clear()
        _behaviours.clear()
        
        coroutineContext[Job]?.cancel()
    }
    
    // Coroutine helpers for behaviours
    fun startCoroutine(block: suspend CoroutineScope.() -> Unit): Job {
        return launch { block() }
    }
    
    fun startFixedCoroutine(block: suspend CoroutineScope.() -> Unit): Job {
        return launch(Dispatchers.Default) { block() }
    }
    
    fun waitForSeconds(seconds: Float): suspend CoroutineScope.() -> Unit = suspendCoroutine { cont ->
        launch {
            delay((seconds * 1000).toLong())
            cont.resume(Unit)
        }
    }
    
    fun waitForFrames(frames: Int): suspend CoroutineScope.() -> Unit = suspendCoroutine { cont ->
        launch {
            repeat(frames) { yield() }
            cont.resume(Unit)
        }
    }
    
    fun waitUntil(predicate: () -> Boolean): suspend CoroutineScope.() -> Unit = suspendCoroutine { cont ->
        launch {
            while (!predicate()) yield()
            cont.resume(Unit)
        }
    }
    
    fun waitWhile(predicate: () -> Boolean): suspend CoroutineScope.() -> Unit = suspendCoroutine { cont ->
        launch {
            while (predicate()) yield()
            cont.resume(Unit)
        }
    }
    
    // Tweening coroutines
    fun tweenFloat(
        from: Float, to: Float, duration: Float,
        easing: Easing = Easing.Linear,
        onUpdate: (Float) -> Unit
    ): Job = launch {
        var elapsed = 0f
        while (elapsed < duration) {
            val t = (elapsed / duration).coerceIn(0f, 1f)
            val easedT = easing.apply(t)
            val value = from + (to - from) * easedT
            onUpdate(value)
            elapsed += deltaTime
            yield()
        }
        onUpdate(to)
    }
    
    fun tweenVector2(
        from: com.k2dengine.math.Vector2, to: com.k2dengine.math.Vector2, duration: Float,
        easing: Easing = Easing.Linear,
        onUpdate: (com.k2dengine.math.Vector2) -> Unit
    ): Job = launch {
        var elapsed = 0f
        while (elapsed < duration) {
            val t = (elapsed / duration).coerceIn(0f, 1f)
            val easedT = easing.apply(t)
            val value = from.lerped(to, easedT)
            onUpdate(value)
            elapsed += deltaTime
            yield()
        }
        onUpdate(to)
    }
    
    fun tweenColor(
        from: com.k2dengine.math.Color, to: com.k2dengine.math.Color, duration: Float,
        easing: Easing = Easing.Linear,
        onUpdate: (com.k2dengine.math.Color) -> Unit
    ): Job = launch {
        var elapsed = 0f
        while (elapsed < duration) {
            val t = (elapsed / duration).coerceIn(0f, 1f)
            val easedT = easing.apply(t)
            val value = from.lerped(to, easedT)
            onUpdate(value)
            elapsed += deltaTime
            yield()
        }
        onUpdate(to)
    }
}

/**
 * Base class for scripted behaviours.
 * Similar to MonoBehaviour in Unity but using Kotlin coroutines.
 */
abstract class Behaviour : Component() {
    
    // Coroutine management
    private val _coroutines = mutableListOf<Job>()
    private var _enabled = true
    
    override var enabled: Boolean
        get() = _enabled
        set(value) {
            if (_enabled != value) {
                _enabled = value
                if (value) onEnable() else onDisable()
            }
        }
    
    // Lifecycle - override these
    protected open fun onAwake() {}
    protected open fun onStart() {}
    protected open fun onUpdate(deltaTime: Float) {}
    protected open fun onFixedUpdate(fixedDeltaTime: Float) {}
    protected open fun onLateUpdate(deltaTime: Float) {}
    protected open fun onEnable() {}
    protected open fun onDisable() {}
    protected open fun onDestroy() {
        stopAllCoroutines()
    }
    protected open fun onCollisionEnter(other: com.k2dengine.physics.Collider) {}
    protected open fun onCollisionExit(other: com.k2dengine.physics.Collider) {}
    protected open fun onTriggerEnter(other: com.k2dengine.physics.Collider) {}
    protected open fun onTriggerExit(other: com.k2dengine.physics.Collider) {}
    
    // Coroutine methods
    protected fun startCoroutine(block: suspend CoroutineScope.() -> Unit): Job {
        val job = Engine.instance?.scriptManager?.startCoroutine(block) ?: 
            kotlinx.coroutines.GlobalScope.launch { block() }
        _coroutines.add(job)
        job.invokeOnCompletion { _coroutines.remove(job) }
        return job
    }
    
    protected fun startFixedCoroutine(block: suspend CoroutineScope.() -> Unit): Job {
        val job = Engine.instance?.scriptManager?.startFixedCoroutine(block) ?: 
            kotlinx.coroutines.GlobalScope.launch(Dispatchers.Default) { block() }
        _coroutines.add(job)
        job.invokeOnCompletion { _coroutines.remove(job) }
        return job
    }
    
    protected fun stopCoroutine(job: Job) {
        job.cancel()
        _coroutines.remove(job)
    }
    
    protected fun stopAllCoroutines() {
        for (job in _coroutines) job.cancel()
        _coroutines.clear()
    }
    
    // Wait helpers
    protected suspend fun waitForSeconds(seconds: Float) {
        delay((seconds * 1000).toLong())
    }
    
    protected suspend fun waitForFrames(frames: Int) {
        repeat(frames) { yield() }
    }
    
    protected suspend fun waitUntil(predicate: () -> Boolean) {
        while (!predicate()) yield()
    }
    
    protected suspend fun waitWhile(predicate: () -> Boolean) {
        while (predicate()) yield()
    }
    
    protected suspend fun waitForEndOfFrame(): Unit = yield()
    
    protected suspend fun waitForFixedUpdate(): Unit = yield()
    
    // Tweening
    protected fun tweenFloat(
        from: Float, to: Float, duration: Float,
        easing: Easing = Easing.Linear,
        onUpdate: (Float) -> Unit
    ): Job = Engine.instance?.scriptManager?.tweenFloat(from, to, duration, easing, onUpdate) 
        ?: kotlinx.coroutines.GlobalScope.launch { /* fallback */ }
    
    protected fun tweenVector2(
        from: com.k2dengine.math.Vector2, to: com.k2dengine.math.Vector2, duration: Float,
        easing: Easing = Easing.Linear,
        onUpdate: (com.k2dengine.math.Vector2) -> Unit
    ): Job = Engine.instance?.scriptManager?.tweenVector2(from, to, duration, easing, onUpdate)
        ?: kotlinx.coroutines.GlobalScope.launch { /* fallback */ }
    
    protected fun tweenColor(
        from: com.k2dengine.math.Color, to: com.k2dengine.math.Color, duration: Float,
        easing: Easing = Easing.Linear,
        onUpdate: (com.k2dengine.math.Color) -> Unit
    ): Job = Engine.instance?.scriptManager?.tweenColor(from, to, duration, easing, onUpdate)
        ?: kotlinx.coroutines.GlobalScope.launch { /* fallback */ }
    
    // Utility
    protected fun findGameObject(name: String): GameObject? = GameObject.find(name)
    protected fun findGameObjectsWithTag(tag: String): List<GameObject> = GameObject.findObjectsOfType<Component>().map { it.gameObject }.distinct()
    
    protected fun instantiate(prefab: GameObject, position: com.k2dengine.math.Vector2 = com.k2dengine.math.Vector2.ZERO): GameObject {
        val go = GameObject(prefab.name)
        go.transform.position.set(position)
        // Copy components from prefab
        for (comp in prefab.components) {
            // TODO: Implement component copying
        }
        return go
    }
    
    protected fun destroy(obj: GameObject, delay: Float = 0f) {
        if (delay > 0f) {
            startCoroutine { waitForSeconds(delay); obj.destroy() }
        } else {
            obj.destroy()
        }
    }
    
    protected fun destroyComponent(comp: Component, delay: Float = 0f) {
        if (delay > 0f) {
            startCoroutine { waitForSeconds(delay); comp.gameObject.removeComponent(comp::class.java) }
        } else {
            comp.gameObject.removeComponent(comp::class.java)
        }
    }
    
    // Input shortcuts
    protected val input: com.k2dengine.input.InputManager get() = Engine.instance!!.inputManager
    protected val physics: com.k2dengine.physics.PhysicsManager get() = Engine.instance!!.physicsManager!!
    protected val audio: com.k2dengine.audio.AudioManager get() = Engine.instance!!.audioManager
    protected val assets: com.k2dengine.assets.AssetManager get() = Engine.instance!!.assetManager
    
    // Time shortcuts
    protected val time: Float get() = Engine.instance!!.scriptManager.time.toFloat()
    protected val deltaTime: Float get() = Engine.instance!!.scriptManager.deltaTime
    protected val fixedDeltaTime: Float get() = SceneManager.currentScene?.fixedDeltaTime ?: (1f / 60f)
}

/**
 * Easing functions for tweening.
 */
sealed class Easing {
    abstract fun apply(t: Float): Float
    
    object Linear : Easing() { override fun apply(t: Float) = t }
    object EaseInQuad : Easing() { override fun apply(t: Float) = t * t }
    object EaseOutQuad : Easing() { override fun apply(t: Float) = 1f - (1f - t) * (1f - t) }
    object EaseInOutQuad : Easing() { override fun apply(t: Float) = if (t < 0.5f) 2f * t * t else 1f - (-2f * t + 2f).pow(2) / 2f }
    object EaseInCubic : Easing() { override fun apply(t: Float) = t * t * t }
    object EaseOutCubic : Easing() { override fun apply(t: Float) = 1f - (1f - t).pow(3) }
    object EaseInOutCubic : Easing() { override fun apply(t: Float) = if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3) / 2f }
    object EaseInQuart : Easing() { override fun apply(t: Float) = t * t * t * t }
    object EaseOutQuart : Easing() { override fun apply(t: Float) = 1f - (1f - t).pow(4) }
    object EaseInOutQuart : Easing() { override fun apply(t: Float) = if (t < 0.5f) 8f * t * t * t * t else 1f - (-2f * t + 2f).pow(4) / 2f }
    object EaseInSine : Easing() { override fun apply(t: Float) = 1f - cos(t * PI / 2f) }
    object EaseOutSine : Easing() { override fun apply(t: Float) = sin(t * PI / 2f) }
    object EaseInOutSine : Easing() { override fun apply(t: Float) = -(cos(PI * t) - 1f) / 2f }
    object EaseInExpo : Easing() { override fun apply(t: Float) = if (t == 0f) 0f else 2f.pow(10f * (t - 1f)) }
    object EaseOutExpo : Easing() { override fun apply(t: Float) = if (t == 1f) 1f else 1f - 2f.pow(-10f * t) }
    object EaseInOutExpo : Easing() { override fun apply(t: Float) = when {
        t == 0f -> 0f
        t == 1f -> 1f
        t < 0.5f -> 2f.pow(20f * t - 10f) / 2f
        else -> (2f - 2f.pow(-20f * t + 10f)) / 2f
    } }
    object EaseInCirc : Easing() { override fun apply(t: Float) = 1f - sqrt(1f - t * t) }
    object EaseOutCirc : Easing() { override fun apply(t: Float) = sqrt(1f - (t - 1f).pow(2)) }
    object EaseInOutCirc : Easing() { override fun apply(t: Float) = if (t < 0.5f) (1f - sqrt(1f - (2f * t).pow(2))) / 2f else (sqrt(1f - (-2f * t + 2f).pow(2)) + 1f) / 2f }
    object EaseInBack : Easing() { override fun apply(t: Float) = 2.70158f * t * t * t - 1.70158f * t * t }
    object EaseOutBack : Easing() { override fun apply(t: Float) = 1f + 2.70158f * (t - 1f).pow(3) + 1.70158f * (t - 1f).pow(2) }
    object EaseInOutBack : Easing() { override fun apply(t: Float) = if (t < 0.5f) (2f * t).pow(2) * (3.5949095f * 2f * t - 2.5949095f) / 2f else (2f * t - 2f).pow(2) * (3.5949095f * (2f * t - 2f) + 2.5949095f) / 2f + 1f }
    object EaseOutBounce : Easing() { 
        override fun apply(t: Float) = when {
            t < 1f / 2.75f -> 7.5625f * t * t
            t < 2f / 2.75f -> 7.5625f * (t - 1.5f / 2.75f) * (t - 1.5f / 2.75f) + 0.75f
            t < 2.5f / 2.75f -> 7.5625f * (t - 2.25f / 2.75f) * (t - 2.25f / 2.75f) + 0.9375f
            else -> 7.5625f * (t - 2.625f / 2.75f) * (t - 2.625f / 2.75f) + 0.984375f
        }
    }
    object EaseInBounce : Easing() { override fun apply(t: Float) = 1f - EaseOutBounce.apply(1f - t) }
    object EaseInOutBounce : Easing() { override fun apply(t: Float) = if (t < 0.5f) EaseInBounce.apply(2f * t) / 2f else EaseOutBounce.apply(2f * t - 1f) / 2f + 0.5f }
    object EaseOutElastic : Easing() { 
        override fun apply(t: Float) = when {
            t == 0f -> 0f
            t == 1f -> 1f
            else -> 2f.pow(-10f * t) * sin((t * 10f - 0.75f) * 2f * PI / 0.75f) + 1f
        }
    }
    object EaseInElastic : Easing() { override fun apply(t: Float) = 1f - EaseOutElastic.apply(1f - t) }
    object EaseInOutElastic : Easing() { override fun apply(t: Float) = if (t < 0.5f) EaseInElastic.apply(2f * t) / 2f else EaseOutElastic.apply(2f * t - 1f) / 2f + 0.5f }
}

/**
 * Coroutine extensions for game logic.
 */
suspend fun CoroutineScope.sequence(vararg actions: suspend () -> Unit) {
    for (action in actions) action()
}

suspend fun CoroutineScope.parallel(vararg actions: suspend () -> Unit) = coroutineScope {
    actions.map { launch { it() } }.forEach { it.join() }
}

suspend fun CoroutineScope.race(vararg actions: suspend () -> Unit) = coroutineScope {
    val deferred = actions.map { async { it() } }
    val result = select<Unit> { deferred.map { it.onCompletion { } }.toTypedArray() }
    for (d in deferred) if (!d.isCompleted) d.cancel()
}

suspend fun CoroutineScope.repeat(times: Int, action: suspend (Int) -> Unit) {
    for (i in 0 until times) action(i)
}

suspend fun CoroutineScope.until(predicate: () -> Boolean, action: suspend () -> Unit) {
    while (!predicate()) action()
}

suspend fun CoroutineScope.whileTrue(predicate: () -> Boolean, action: suspend () -> Unit) {
    while (predicate()) action()
}

/**
 * Example behaviour demonstrating the scripting system.
 */
class ExampleBehaviour : Behaviour() {
    
    private var _moveSpeed = 5f
    private var _rotateSpeed = 90f
    
    override fun onStart() {
        // Start a coroutine that moves the object
        startCoroutine {
            while (isActive) {
                // Move in a circle
                val radius = 3f
                val angle = time * _rotateSpeed * PI / 180f
                transform.position.x = cos(angle) * radius
                transform.position.y = sin(angle) * radius
                waitForEndOfFrame()
            }
        }
        
        // Another coroutine for color pulsing
        startCoroutine {
            val spriteRenderer = getComponent<com.k2dengine.rendering.SpriteRenderer>()
            while (isActive) {
                // Pulse color
                tweenColor(
                    com.k2dengine.math.Color.WHITE,
                    com.k2dengine.math.Color.RED,
                    1f,
                    Easing.EaseInOutSine
                ) { color -> spriteRenderer.color = color }
                waitForSeconds(1f)
                tweenColor(
                    com.k2dengine.math.Color.RED,
                    com.k2dengine.math.Color.WHITE,
                    1f,
                    Easing.EaseInOutSine
                ) { color -> spriteRenderer.color = color }
                waitForSeconds(1f)
            }
        }
    }
    
    override fun onUpdate(deltaTime: Float) {
        // Handle input
        if (input.isKeyPressed(com.k2dengine.input.Keys.SPACE)) {
            transform.position.y += _moveSpeed * deltaTime
        }
    }
    
    override fun onCollisionEnter(other: com.k2dengine.physics.Collider) {
        // Bounce
        startCoroutine {
            tweenVector2(
                transform.position,
                transform.position + com.k2dengine.math.Vector2.UP * 2f,
                0.2f,
                Easing.EaseOutQuad
            ) { pos -> transform.position = pos }
        }
    }
}
