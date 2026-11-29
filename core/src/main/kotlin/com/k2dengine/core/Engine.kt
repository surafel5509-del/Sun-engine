package com.k2dengine.core

import com.badlogic.gdx.ApplicationListener
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.GL20
import com.k2dengine.assets.AssetManager
import com.k2dengine.audio.AudioManager
import com.k2dengine.input.InputManager
import com.k2dengine.rendering.RenderManager
import com.k2dengine.scene.Scene
import com.k2dengine.scene.SceneManager
import com.k2dengine.scripting.ScriptManager
import com.k2dengine.ui.UIManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.k2dengine.physics.PhysicsManager
import com.k2dengine.Debug

/**
 * Main engine class implementing LibGDX ApplicationListener.
 * Manages all engine systems and the main game loop.
 */
class Engine : ApplicationListener, CoroutineScope by CoroutineScope(SupervisorJob()) {
    
    companion object {
        var instance: Engine? = null
            private set
        
        /** Target frames per second */
        var targetFPS: Int = 60
        
        /** Whether to use fixed timestep for physics */
        var useFixedTimestep = true
        
        /** Maximum frame time to prevent spiral of death (seconds) */
        var maxFrameTime: Float = 0.25f
    }
    
    // Core systems
    val renderManager = RenderManager()
    val inputManager = InputManager()
    val audioManager = AudioManager()
    val assetManager = AssetManager()
    val scriptManager = ScriptManager()
    val uiManager = UIManager()
    
    // Physics (initialized later)
    var physicsManager: PhysicsManager? = null
    
    // Game state
    private var _running = false
    private var _paused = false
    private var _lastFrameTime = 0L
    private var _accumulator = 0.0
    private var _frameCount = 0L
    private var _fpsTimer = 0f
    var currentFPS = 0
    
    // Configuration
    var clearColor = com.k2dengine.math.Color.BLACK
    var vsync = true
    
    // Callbacks
    var onCreate: (Engine) -> Unit = {}
    var onResize: (Int, Int) -> Unit = { _, _ -> }
    var onPause: () -> Unit = {}
    var onResume: () -> Unit = {}
    var onDispose: () -> Unit = {}
    
    init {
        instance = this
    }
    
    // ApplicationListener implementation
    override fun create() {
        Gdx.app.log("K2DEngine", "Engine created")
        
        // Initialize systems
        renderManager.initialize()
        inputManager.initialize()
        audioManager.initialize()
        assetManager.initialize()
        scriptManager.initialize()
        uiManager.initialize()
        
        // Initialize physics
        physicsManager = PhysicsManager()
        physicsManager!!.initialize()
        
        _running = true
        _lastFrameTime = System.nanoTime()
        
        onCreate(this)
        
        // Load initial scene if set
        SceneManager.currentScene?.activate()
    }
    
    override fun resize(width: Int, height: Int) {
        renderManager.resize(width, height)
        uiManager.resize(width, height)
        onResize(width, height)
    }
    
    override fun render() {
        if (!_running) return
        
        val currentTime = System.nanoTime()
        var deltaTime = ((currentTime - _lastFrameTime) / 1_000_000_000.0).toFloat()
        _lastFrameTime = currentTime
        
        // Clamp delta time
        if (deltaTime > maxFrameTime) deltaTime = maxFrameTime
        
        // Update FPS counter
        _frameCount++
        _fpsTimer += deltaTime
        if (_fpsTimer >= 1f) {
            currentFPS = _frameCount.toInt()
            _frameCount = 0
            _fpsTimer = 0f
        }
        
        // Handle scene transitions
        if (SceneManager.isTransitioning) {
            val transitionComplete = SceneManager.updateTransition(deltaTime)
            if (transitionComplete) {
                // Transition handled in SceneManager
            }
        }
        
        if (!_paused) {
            // Update input
            inputManager.update(deltaTime)
            
            // Fixed timestep for physics
            if (useFixedTimestep && SceneManager.currentScene != null) {
                _accumulator += deltaTime
                val fixedDt = SceneManager.currentScene!!.fixedDeltaTime.toDouble()
                
                while (_accumulator >= fixedDt) {
                    SceneManager.currentScene!!.fixedUpdate()
                    physicsManager?.step(fixedDt.toFloat())
                    _accumulator -= fixedDt
                }
            }
            
            // Variable timestep updates
            SceneManager.currentScene?.update(deltaTime)
            scriptManager.update(deltaTime)
            uiManager.update(deltaTime)
            
            // Physics variable step (if not using fixed)
            if (!useFixedTimestep) {
                physicsManager?.step(deltaTime)
            }
            
            // Late updates
            SceneManager.currentScene?.lateUpdate(deltaTime)
        }
        
        // Render
        renderFrame(deltaTime)

        // Clear one-frame input edges once every system has seen them
        inputManager.endFrame()
    }
    
    private fun renderFrame(deltaTime: Float) {
        // Clear screen
        Gdx.gl.glClearColor(clearColor.r, clearColor.g, clearColor.b, clearColor.a)
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT or GL20.GL_DEPTH_BUFFER_BIT)
        
        // Render scene
        SceneManager.currentScene?.let { scene ->
            renderManager.beginFrame()
            renderManager.renderScene(scene)
            renderManager.endFrame()
        }
        
        // Render UI
        uiManager.render(deltaTime)
        
        // Render debug
        if (Debug.enabled) {
            renderManager.renderDebug()
        }
    }
    
    override fun pause() {
        _paused = true
        audioManager.pause()
        onPause()
        Gdx.app.log("K2DEngine", "Engine paused")
    }
    
    override fun resume() {
        _paused = false
        audioManager.resume()
        _lastFrameTime = System.nanoTime()
        onResume()
        Gdx.app.log("K2DEngine", "Engine resumed")
    }
    
    override fun dispose() {
        _running = false
        
        // Dispose scenes
        SceneManager.currentScene?.dispose()
        for (scene in Scene.allScenes) {
            scene.clear()
        }
        
        // Dispose systems
        uiManager.dispose()
        scriptManager.dispose()
        assetManager.dispose()
        audioManager.dispose()
        inputManager.dispose()
        physicsManager?.dispose()
        renderManager.dispose()
        
        onDispose()
        coroutineContext[Job]?.cancel()
        
        instance = null
        Gdx.app.log("K2DEngine", "Engine disposed")
    }
    
    // Engine control
    fun quit() {
        Gdx.app.exit()
    }
    
    fun pauseEngine() { _paused = true }
    fun resumeEngine() { _paused = false }
    val isPaused: Boolean get() = _paused
    val isRunning: Boolean get() = _running
    
    // Time
    val deltaTime: Float get() = Gdx.graphics.deltaTime
    val time: Double get() = System.nanoTime() / 1_000_000_000.0
    val frameCount: Long get() = _frameCount
    
    // Screen
    val screenWidth: Int get() = Gdx.graphics.width
    val screenHeight: Int get() = Gdx.graphics.height
    val screenDensity: Float get() = Gdx.graphics.density
    }

/**
 * Entry point kept for tooling that expects a `main` symbol.
 */
@Suppress("UNUSED_PARAMETER")
fun engineMain(args: Array<String>) {
    // Desktop entry point is provided by the host application.
}

/**
 * Builder for configuring and creating the Engine.
 */
class EngineBuilder(private val applicationListener: ApplicationListener) {
    
    private var _targetFPS = 60
    private var _useFixedTimestep = true
    private var _clearColor = com.k2dengine.math.Color.BLACK
    private var _vsync = true
    private var _onCreate: (Engine) -> Unit = {}
    
    fun setTargetFPS(fps: Int): EngineBuilder {
        _targetFPS = fps
        return this
    }
    
    fun setUseFixedTimestep(use: Boolean): EngineBuilder {
        _useFixedTimestep = use
        return this
    }
    
    fun setClearColor(color: com.k2dengine.math.Color): EngineBuilder {
        _clearColor = color
        return this
    }
    
    fun setVSync(enabled: Boolean): EngineBuilder {
        _vsync = enabled
        return this
    }
    
    fun setOnCreate(callback: (Engine) -> Unit): EngineBuilder {
        _onCreate = callback
        return this
    }
    
    fun build(): Engine {
        val engine = Engine()
        Engine.targetFPS = _targetFPS
        Engine.useFixedTimestep = _useFixedTimestep
        engine.clearColor = _clearColor
        engine.vsync = _vsync
        engine.onCreate = _onCreate
        return engine
    }
}

/**
 * Extension to create Engine builder from Game class.
 */
fun createEngine(game: Game): EngineBuilder = EngineBuilder(game)
