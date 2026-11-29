package com.k2dengine.core

import com.badlogic.gdx.ApplicationListener
import com.k2dengine.scene.Scene
import com.k2dengine.scene.SceneManager

/**
 * Base class for user games. Extend this and override methods to create your game.
 */
abstract class Game : ApplicationListener {
    
    protected lateinit var engine: Engine
    
    /** Called once when the game is first created */
    protected open fun onCreate() {}
    
    /** Called when the game window is resized */
    protected open fun onResize(width: Int, height: Int) {}
    
    /** Called when the game is paused */
    protected open fun onPause() {}
    
    /** Called when the game is resumed */
    protected open fun onResume() {}
    
    /** Called when the game is being disposed */
    protected open fun onDispose() {}
    
    /** Called every frame for game logic updates */
    protected open fun onUpdate(deltaTime: Float) {}
    
    /** Called every fixed timestep for physics updates */
    protected open fun onFixedUpdate(fixedDeltaTime: Float) {}
    
    /** Called after all updates, before rendering */
    protected open fun onLateUpdate(deltaTime: Float) {}
    
    /** Called every frame for custom rendering */
    protected open fun onRender(deltaTime: Float) {}
    
    /** Create and return the initial scene */
    protected abstract fun createInitialScene(): Scene
    
    // ApplicationListener delegation
    override fun create() {
        engine = createEngine(this)
            .setOnCreate { eng ->
                val initialScene = createInitialScene()
                if (SceneManager.currentScene !== initialScene) {
                    SceneManager.loadScene(initialScene)
                }
                onCreate()
            }
            .setOnUpdate { dt -> onUpdate(dt) }
            .setOnFixedUpdate { dt -> onFixedUpdate(dt) }
            .setOnLateUpdate { dt -> onLateUpdate(dt) }
            .setOnRender { dt -> onRender(dt) }
            .build()

        // Boot the engine: initializes every system on the render thread and
        // fires onCreate, which loads the first scene. Without this the engine
        // stays in its stopped state and nothing is ever drawn.
        engine.create()
    }
    
    override fun resize(width: Int, height: Int) {
        engine.resize(width, height)
        onResize(width, height)
    }
    
    override fun render() {
        engine.render()
    }
    
    override fun pause() {
        engine.pause()
        onPause()
    }
    
    override fun resume() {
        engine.resume()
        onResume()
    }
    
    override fun dispose() {
        engine.dispose()
        onDispose()
    }
}

/**
 * Simple game implementation for quick prototyping.
 */
open class SimpleGame : Game() {
    
    override fun createInitialScene(): Scene {
        return Scene("MainScene").apply { activate() }
    }
}
