package com.k2dengine.scripting

import com.badlogic.gdx.Gdx
import com.k2dengine.core.Component
import com.k2dengine.core.Engine
import com.k2dengine.core.GameObject
import com.k2dengine.math.Color
import com.k2dengine.math.Vector2
import com.k2dengine.scene.SceneManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.yield
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Scripting system using Kotlin coroutines for game logic.
 * Provides the [Behaviour] base class, tweening helpers and coroutine utilities.
 */
class ScriptManager : CoroutineScope by CoroutineScope(SupervisorJob()) {

    private val _behaviours = ConcurrentHashMap<String, Behaviour>()
    private var _initialized = false

    private val _startNanos = System.nanoTime()

    /** Milliseconds since the script manager was created. */
    val time: Double get() = (System.nanoTime() - _startNanos) / 1_000_000.0

    /** Seconds elapsed during the last frame. */
    val deltaTime: Float get() = Gdx.graphics.deltaTime

    val unscaledDeltaTime: Float get() = Gdx.graphics.rawDeltaTime

    val frameCount: Long get() = Gdx.graphics.frameId

    fun initialize() {
        _initialized = true
    }

    fun update(deltaTime: Float) {
        if (!_initialized) return
        for (behaviour in _behaviours.values.toList()) {
            behaviour.update(deltaTime)
        }
    }

    fun fixedUpdate(fixedDeltaTime: Float) {
        if (!_initialized) return
        for (behaviour in _behaviours.values.toList()) {
            behaviour.fixedUpdate(fixedDeltaTime)
        }
    }

    fun lateUpdate(deltaTime: Float) {
        if (!_initialized) return
        for (behaviour in _behaviours.values.toList()) {
            behaviour.lateUpdate(deltaTime)
        }
    }

    fun register(behaviour: Behaviour) {
        _behaviours[behaviour.behaviourId] = behaviour
    }

    fun unregister(behaviour: Behaviour) {
        _behaviours.remove(behaviour.behaviourId)
    }

    fun dispose() {
        for (behaviour in _behaviours.values.toList()) {
            behaviour.onDestroyInternal()
        }
        _behaviours.clear()
        coroutineContext[Job]?.cancel()
        _initialized = false
    }

    // ------------------------------------------------------------------
    // Coroutines
    // ------------------------------------------------------------------

    fun startCoroutine(block: suspend CoroutineScope.() -> Unit): Job = launch { block() }

    fun startFixedCoroutine(block: suspend CoroutineScope.() -> Unit): Job =
        launch(Dispatchers.Default) { block() }

    // ------------------------------------------------------------------
    // Tweens
    // ------------------------------------------------------------------

    fun tweenFloat(
        from: Float,
        to: Float,
        duration: Float,
        easing: Easing = Easing.Linear,
        onUpdate: (Float) -> Unit
    ): Job = launch {
        if (duration <= 0f) {
            onUpdate(to)
            return@launch
        }
        var elapsed = 0f
        while (elapsed < duration) {
            val t = (elapsed / duration).coerceIn(0f, 1f)
            onUpdate(from + (to - from) * easing.apply(t))
            yield()
            elapsed += Gdx.graphics.deltaTime
        }
        onUpdate(to)
    }

    fun tweenVector2(
        from: Vector2,
        to: Vector2,
        duration: Float,
        easing: Easing = Easing.Linear,
        onUpdate: (Vector2) -> Unit
    ): Job = launch {
        val start = from.copy()
        val target = to.copy()
        tweenFloat(0f, 1f, duration, easing) { t ->
            onUpdate(Vector2(start.x + (target.x - start.x) * t, start.y + (target.y - start.y) * t))
        }.join()
    }

    fun tweenColor(
        from: Color,
        to: Color,
        duration: Float,
        easing: Easing = Easing.Linear,
        onUpdate: (Color) -> Unit
    ): Job = launch {
        val start = Color(from.r, from.g, from.b, from.a)
        val target = Color(to.r, to.g, to.b, to.a)
        tweenFloat(0f, 1f, duration, easing) { t ->
            onUpdate(
                Color(
                    start.r + (target.r - start.r) * t,
                    start.g + (target.g - start.g) * t,
                    start.b + (target.b - start.b) * t,
                    start.a + (target.a - start.a) * t
                )
            )
        }.join()
    }
}

/**
 * Base class for scripted behaviours - the Kotlin-coroutine counterpart of a
 * Unity `MonoBehaviour`.
 */
abstract class Behaviour : Component() {

    /** Unique id used by [ScriptManager]. */
    val behaviourId: String = java.util.UUID.randomUUID().toString()

    private val _coroutines = mutableListOf<Job>()

    // --------------------------------------------------------------
    // Physics callbacks (invoked by the physics/scene layer)
    // --------------------------------------------------------------

    open fun onCollisionEnter(other: com.k2dengine.physics.Collider) {}
    open fun onCollisionExit(other: com.k2dengine.physics.Collider) {}
    open fun onTriggerEnter(other: com.k2dengine.physics.Collider) {}
    open fun onTriggerExit(other: com.k2dengine.physics.Collider) {}

    override fun onDestroy() {
        super.onDestroy()
        stopAllCoroutines()
    }

    internal fun onDestroyInternal() {
        onDestroy()
    }

    // Called by ScriptManager
    internal fun update(deltaTime: Float) = _update(deltaTime)
    internal fun fixedUpdate(fixedDeltaTime: Float) = _fixedUpdate(fixedDeltaTime)
    internal fun lateUpdate(deltaTime: Float) = _lateUpdate(deltaTime)

    // --------------------------------------------------------------
    // Coroutines
    // --------------------------------------------------------------

    fun startCoroutine(block: suspend CoroutineScope.() -> Unit): Job {
        val job = launch { block() }
        _coroutines.add(job)
        job.invokeOnCompletion { _coroutines.remove(job) }
        return job
    }

    fun startFixedCoroutine(block: suspend CoroutineScope.() -> Unit): Job {
        val job = launch(Dispatchers.Default) { block() }
        _coroutines.add(job)
        job.invokeOnCompletion { _coroutines.remove(job) }
        return job
    }

    fun stopCoroutine(job: Job) {
        job.cancel()
        _coroutines.remove(job)
    }

    fun stopAllCoroutines() {
        for (job in _coroutines.toList()) job.cancel()
        _coroutines.clear()
    }

    // --------------------------------------------------------------
    // Wait helpers
    // --------------------------------------------------------------

    suspend fun waitForSeconds(seconds: Float) {
        delay((seconds * 1000f).toLong())
    }

    suspend fun waitForFrames(frames: Int) {
        repeat(frames) { yield() }
    }

    suspend fun waitUntil(predicate: () -> Boolean) {
        while (!predicate()) yield()
    }

    suspend fun waitWhile(predicate: () -> Boolean) {
        while (predicate()) yield()
    }

    suspend fun waitForEndOfFrame(): Unit = yield()

    suspend fun waitForFixedUpdate(): Unit = yield()

    // --------------------------------------------------------------
    // Tweens
    // --------------------------------------------------------------

    fun tweenFloat(
        from: Float,
        to: Float,
        duration: Float,
        easing: Easing = Easing.Linear,
        onUpdate: (Float) -> Unit
    ): Job = startCoroutine {
        if (duration <= 0f) {
            onUpdate(to)
            return@startCoroutine
        }
        var elapsed = 0f
        while (elapsed < duration) {
            val t = (elapsed / duration).coerceIn(0f, 1f)
            onUpdate(from + (to - from) * easing.apply(t))
            yield()
            elapsed += Gdx.graphics.deltaTime
        }
        onUpdate(to)
    }

    fun tweenVector2(
        from: Vector2,
        to: Vector2,
        duration: Float,
        easing: Easing = Easing.Linear,
        onUpdate: (Vector2) -> Unit
    ): Job {
        val start = from.copy()
        val target = to.copy()
        return tweenFloat(0f, 1f, duration, easing) { t ->
            onUpdate(Vector2(start.x + (target.x - start.x) * t, start.y + (target.y - start.y) * t))
        }
    }

    fun tweenColor(
        from: Color,
        to: Color,
        duration: Float,
        easing: Easing = Easing.Linear,
        onUpdate: (Color) -> Unit
    ): Job {
        val start = Color(from.r, from.g, from.b, from.a)
        val target = Color(to.r, to.g, to.b, to.a)
        return tweenFloat(0f, 1f, duration, easing) { t ->
            onUpdate(
                Color(
                    start.r + (target.r - start.r) * t,
                    start.g + (target.g - start.g) * t,
                    start.b + (target.b - start.b) * t,
                    start.a + (target.a - start.a) * t
                )
            )
        }
    }

    // --------------------------------------------------------------
    // Utility
    // --------------------------------------------------------------

    fun findGameObject(name: String): GameObject? = GameObject.find(name)

    fun findGameObjectsWithTag(tag: String): List<GameObject> =
        GameObject.findObjectsOfType<Component>()
            .filter { it.gameObject.tag == tag }
            .map { it.gameObject }
            .distinct()

    fun instantiate(prefab: GameObject, position: Vector2 = Vector2.ZERO): GameObject {
        val go = GameObject(prefab.name, prefab.tag, prefab.layer)
        go.transform.position.set(position)
        return go
    }

    fun destroy(obj: GameObject, delay: Float = 0f) {
        if (delay > 0f) {
            startCoroutine {
                waitForSeconds(delay)
                obj.destroy()
            }
        } else {
            obj.destroy()
        }
    }

    fun destroyComponent(comp: Component, delay: Float = 0f) {
        if (delay > 0f) {
            startCoroutine {
                waitForSeconds(delay)
                comp.gameObject.removeComponent(comp)
            }
        } else {
            comp.gameObject.removeComponent(comp)
        }
    }

    // --------------------------------------------------------------
    // Shortcuts
    // --------------------------------------------------------------

    val input: com.k2dengine.input.InputManager get() = Engine.instance!!.inputManager
    val physics: com.k2dengine.physics.PhysicsManager get() = Engine.instance!!.physicsManager!!
    val audio: com.k2dengine.audio.AudioManager get() = Engine.instance!!.audioManager
    val assets: com.k2dengine.assets.AssetManager get() = Engine.instance!!.assetManager

    val time: Float get() = Engine.instance!!.scriptManager.time.toFloat() / 1000f
    val frameDeltaTime: Float get() = Engine.instance!!.scriptManager.deltaTime
    val fixedDeltaTime: Float get() = SceneManager.currentScene?.fixedDeltaTime ?: (1f / 60f)
}

/**
 * Easing functions for tweening.
 */
sealed class Easing {
    abstract fun apply(t: Float): Float

    object Linear : Easing() { override fun apply(t: Float) = t }
    object EaseInQuad : Easing() { override fun apply(t: Float) = t * t }
    object EaseOutQuad : Easing() { override fun apply(t: Float) = 1f - (1f - t) * (1f - t) }
    object EaseInOutQuad : Easing() {
        override fun apply(t: Float) =
            if (t < 0.5f) 2f * t * t else 1f - (-2f * t + 2f).pow(2) / 2f
    }
    object EaseInCubic : Easing() { override fun apply(t: Float) = t * t * t }
    object EaseOutCubic : Easing() { override fun apply(t: Float) = 1f - (1f - t).pow(3) }
    object EaseInOutCubic : Easing() {
        override fun apply(t: Float) =
            if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3) / 2f
    }
    object EaseInQuart : Easing() { override fun apply(t: Float) = t * t * t * t }
    object EaseOutQuart : Easing() { override fun apply(t: Float) = 1f - (1f - t).pow(4) }
    object EaseInOutQuart : Easing() {
        override fun apply(t: Float) =
            if (t < 0.5f) 8f * t * t * t * t else 1f - (-2f * t + 2f).pow(4) / 2f
    }
    object EaseInSine : Easing() { override fun apply(t: Float) = 1f - cos(t * PI.toFloat() / 2f) }
    object EaseOutSine : Easing() { override fun apply(t: Float) = sin(t * PI.toFloat() / 2f) }
    object EaseInOutSine : Easing() {
        override fun apply(t: Float) = -(cos(PI.toFloat() * t) - 1f) / 2f
    }
    object EaseInExpo : Easing() {
        override fun apply(t: Float) = if (t == 0f) 0f else 2f.pow(10f * (t - 1f))
    }
    object EaseOutExpo : Easing() {
        override fun apply(t: Float) = if (t == 1f) 1f else 1f - 2f.pow(-10f * t)
    }
    object EaseInOutExpo : Easing() {
        override fun apply(t: Float) = when {
            t == 0f -> 0f
            t == 1f -> 1f
            t < 0.5f -> 2f.pow(20f * t - 10f) / 2f
            else -> (2f - 2f.pow(-20f * t + 10f)) / 2f
        }
    }
    object EaseInCirc : Easing() {
        override fun apply(t: Float) = 1f - sqrt((1f - t * t).coerceAtLeast(0f))
    }
    object EaseOutCirc : Easing() {
        override fun apply(t: Float) = sqrt((1f - (t - 1f).pow(2)).coerceAtLeast(0f))
    }
    object EaseInOutCirc : Easing() {
        override fun apply(t: Float) = if (t < 0.5f) {
            (1f - sqrt((1f - (2f * t).pow(2)).coerceAtLeast(0f))) / 2f
        } else {
            (sqrt((1f - (-2f * t + 2f).pow(2)).coerceAtLeast(0f)) + 1f) / 2f
        }
    }
    object EaseInBack : Easing() {
        override fun apply(t: Float) = 2.70158f * t * t * t - 1.70158f * t * t
    }
    object EaseOutBack : Easing() {
        override fun apply(t: Float) =
            1f + 2.70158f * (t - 1f).pow(3) + 1.70158f * (t - 1f).pow(2)
    }
    object EaseInOutBack : Easing() {
        override fun apply(t: Float) = if (t < 0.5f) {
            (2f * t).pow(2) * (3.5949095f * 2f * t - 2.5949095f) / 2f
        } else {
            (2f * t - 2f).pow(2) * (3.5949095f * (2f * t - 2f) + 2.5949095f) / 2f + 1f
        }
    }
    object EaseOutBounce : Easing() {
        override fun apply(t: Float) = when {
            t < 1f / 2.75f -> 7.5625f * t * t
            t < 2f / 2.75f -> 7.5625f * (t - 1.5f / 2.75f) * (t - 1.5f / 2.75f) + 0.75f
            t < 2.5f / 2.75f -> 7.5625f * (t - 2.25f / 2.75f) * (t - 2.25f / 2.75f) + 0.9375f
            else -> 7.5625f * (t - 2.625f / 2.75f) * (t - 2.625f / 2.75f) + 0.984375f
        }
    }
    object EaseInBounce : Easing() {
        override fun apply(t: Float) = 1f - EaseOutBounce.apply(1f - t)
    }
    object EaseInOutBounce : Easing() {
        override fun apply(t: Float) =
            if (t < 0.5f) EaseInBounce.apply(2f * t) / 2f
            else EaseOutBounce.apply(2f * t - 1f) / 2f + 0.5f
    }
    object EaseOutElastic : Easing() {
        override fun apply(t: Float) = when {
            t == 0f -> 0f
            t == 1f -> 1f
            else -> 2f.pow(-10f * t) * sin((t * 10f - 0.75f) * 2f * PI.toFloat() / 0.75f) + 1f
        }
    }
    object EaseInElastic : Easing() {
        override fun apply(t: Float) = 1f - EaseOutElastic.apply(1f - t)
    }
    object EaseInOutElastic : Easing() {
        override fun apply(t: Float) =
            if (t < 0.5f) EaseInElastic.apply(2f * t) / 2f
            else EaseOutElastic.apply(2f * t - 1f) / 2f + 0.5f
    }
}

// ----------------------------------------------------------------------
// Coroutine helpers
// ----------------------------------------------------------------------

suspend fun CoroutineScope.sequence(vararg actions: suspend () -> Unit) {
    for (action in actions) action()
}

suspend fun CoroutineScope.parallel(vararg actions: suspend () -> Unit) = coroutineScope {
    actions.map { launch { it() } }.forEach { it.join() }
}

suspend fun CoroutineScope.race(vararg actions: suspend () -> Unit) = coroutineScope {
    val deferred = actions.map { async { it() } }
    try {
        select<Unit> { deferred.forEach { d -> d.onAwait { } } }
    } catch (_: CancellationException) {
        // ignore
    }
    deferred.forEach { if (!it.isCompleted) it.cancel() }
}

suspend fun CoroutineScope.repeatTimes(times: Int, action: suspend (Int) -> Unit) {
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
        startCoroutine {
            while (isActive) {
                val radius = 3f
                val angle = time * _rotateSpeed * PI.toFloat() / 180f
                transform.position.x = cos(angle) * radius
                transform.position.y = sin(angle) * radius
                waitForEndOfFrame()
            }
        }

        startCoroutine {
            val spriteRenderer = getComponent<com.k2dengine.rendering.SpriteRenderer>()
            while (isActive) {
                tweenColor(Color.WHITE, Color.RED, 1f, Easing.EaseInOutSine) { color ->
                    spriteRenderer?.color = color
                }
                waitForSeconds(1f)
                tweenColor(Color.RED, Color.WHITE, 1f, Easing.EaseInOutSine) { color ->
                    spriteRenderer?.color = color
                }
                waitForSeconds(1f)
            }
        }
    }

    override fun onUpdate(deltaTime: Float) {
        if (input.isKeyPressed(com.k2dengine.input.Keys.SPACE)) {
            transform.position.y += _moveSpeed * deltaTime
        }
    }

    override fun onCollisionEnter(other: com.k2dengine.physics.Collider) {
        startCoroutine {
            tweenVector2(
                transform.position,
                transform.position + Vector2.UP * 2f,
                0.2f,
                Easing.EaseOutQuad
            ) { pos -> transform.position.set(pos) }
        }
    }
}
