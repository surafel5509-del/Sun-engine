package com.k2dengine

import com.badlogic.gdx.ApplicationListener
import com.k2dengine.core.Engine
import com.k2dengine.core.Game
import com.k2dengine.scene.Scene

/**
 * Main entry point for K2D Engine.
 *
 * `core` is platform independent, so it only wraps an [ApplicationListener].
 * The platform launcher (Android, desktop, ...) is responsible for creating the
 * GL surface and calling into this object.
 *
 * ```kotlin
 * initialize(K2DEngine.create(MyGame()), config)
 * ```
 */
class K2DEngine private constructor(private val game: Game) : ApplicationListener {

    override fun create() = game.create()

    override fun resize(width: Int, height: Int) = game.resize(width, height)

    override fun render() = game.render()

    override fun pause() = game.pause()

    override fun resume() = game.resume()

    override fun dispose() = game.dispose()

    /**
     * Fluent builder retained for backwards compatibility.
     */
    class Builder {
        private var _game: Game? = null

        fun setGame(game: Game): Builder {
            _game = game
            return this
        }

        /** Accepted for backwards compatibility - configuration is platform specific. */
        fun setConfig(@Suppress("UNUSED_PARAMETER") config: Any?): Builder = this

        fun build(): K2DEngine {
            val game = _game ?: throw IllegalStateException("Game must be set")
            return K2DEngine(game)
        }
    }

    companion object {
        fun create(game: Game): K2DEngine = K2DEngine(game)
    }
}

/**
 * Base game class for K2D Engine games. Implement [createScene].
 */
abstract class K2DGame : Game() {

    protected abstract fun createScene(): Scene

    protected override fun createInitialScene(): Scene = createScene()
}

/**
 * Small helper base class for quick prototypes.
 */
abstract class SimpleK2DGame : K2DGame() {
    override fun onCreate() {
        // Override for initialization
    }
}

/**
 * Engine configuration (used by desktop / tooling hosts).
 */
data class EngineConfig(
    val title: String = "K2D Engine Game",
    val width: Int = 1280,
    val height: Int = 720,
    val fullscreen: Boolean = false,
    val vsync: Boolean = true,
    val targetFPS: Int = 60,
    val useFixedTimestep: Boolean = true,
    val clearColor: com.k2dengine.math.Color = com.k2dengine.math.Color.BLACK
)

/**
 * Version info.
 */
object K2DEngineVersion {
    const val MAJOR = 1
    const val MINOR = 0
    const val PATCH = 0
    const val VERSION = "$MAJOR.$MINOR.$PATCH"
    const val NAME = "K2D Engine"
}
