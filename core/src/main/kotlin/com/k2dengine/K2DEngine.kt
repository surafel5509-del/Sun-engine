package com.k2dengine

import com.badlogic.gdx.ApplicationListener
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.k2dengine.core.Engine
import com.k2dengine.core.Game
import com.k2dengine.scene.Scene

/**
 * Main entry point for K2D Engine.
 * Provides builder pattern for configuration.
 */
class K2DEngine private constructor(
    private val game: Game,
    private val config: AndroidApplicationConfiguration?
) : ApplicationListener {
    
    override fun create() {
        game.create()
    }
    
    override fun resize(width: Int, height: Int) {
        game.resize(width, height)
    }
    
    override fun render() {
        game.render()
    }
    
    override fun pause() {
        game.pause()
    }
    
    override fun resume() {
        game.resume()
    }
    
    override fun dispose() {
        game.dispose()
    }
    
    class Builder(private val context: Any) {
        private var _game: Game? = null
        private var _config: AndroidApplicationConfiguration? = null
        
        fun setGame(game: Game): Builder {
            _game = game
            return this
        }
        
        fun setConfig(config: AndroidApplicationConfiguration): Builder {
            _config = config
            return this
        }
        
        fun build(): K2DEngine {
            val game = _game ?: throw IllegalStateException("Game must be set")
            val config = _config
            return K2DEngine(game, config)
        }
    }
}

/**
 * Base game class for K2D Engine.
 */
abstract class K2DGame : Game() {
    
    protected abstract fun createScene(): Scene
    
    override fun createInitialScene(): Scene {
        return createScene().also { it.activate() }
    }
}

/**
 * Simple game template.
 */
abstract class SimpleK2DGame : K2DGame() {
    
    override fun onCreate() {
        // Override for initialization
    }
}

/**
 * Engine configuration.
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