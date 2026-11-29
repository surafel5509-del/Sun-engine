package com.k2dengine.game

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color as GdxColor
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.k2dengine.K2DGame
import com.k2dengine.core.GameObject
import com.k2dengine.math.Color
import com.k2dengine.math.Rect
import com.k2dengine.math.Vector2
import com.k2dengine.physics.BoxCollider
import com.k2dengine.physics.CircleCollider
import com.k2dengine.physics.RigidBody
import com.k2dengine.rendering.Camera
import com.k2dengine.rendering.Sprite
import com.k2dengine.rendering.SpriteRenderer
import com.k2dengine.rendering.Texture as K2DTexture
import com.k2dengine.scene.Scene
import com.k2dengine.scripting.Behaviour
import com.k2dengine.ui.UIManager
import com.k2dengine.core.Engine
import com.k2dengine.scene.SceneManager
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.*

/**
 * Example game demonstrating all engine systems.
 */
class ExampleGame : K2DGame() {
    
    private var _player: GameObject? = null
    private var _camera: Camera? = null
    private var _font: BitmapFont? = null
    
    override fun onCreate() {
        // Deep blue-grey clear colour instead of pure black
        Engine.instance?.clearColor = Color(0.07f, 0.09f, 0.14f, 1f)
    }
    
    override fun createScene(): Scene {
        val scene = Scene("DemoScene")
        
        // Setup camera
        _camera = Camera(Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat()).apply {
            position.set(Gdx.graphics.width * 0.5f, Gdx.graphics.height * 0.5f)
        }
        scene.camera = _camera
        
        // Create font
        _font = BitmapFont()
        _font!!.getData().setScale(2f)
        _font!!.color = GdxColor.WHITE
        
        // Create ground
        createGround(scene)
        
        // Create platforms
        createPlatforms(scene)
        
        // Create player
        _player = createPlayer(scene)
        
        // Create some physics objects
        createPhysicsObjects(scene)
        
        // Create UI
        createUI()
        
        // Make the demo visible immediately
        Engine.instance?.renderManager?.useCamera(_camera!!)
        
        // Add behaviour to scene
        val controller = GameObject("InputController").apply {
            addComponent(PlayerController())
        }
        scene.addGameObject(controller)
        
        return scene
    }
    
    private fun createGround(scene: Scene) {
        val screenW = Gdx.graphics.width.toFloat()
        val ground = GameObject("Ground").apply {
            transform.setPosition(0f, 0f)
            transform.setScale(screenW, 80f)
            val renderer = addComponent(SpriteRenderer()).apply {
                sprite = createColoredSprite(Color.GREEN)
            }
            addComponent(BoxCollider()).apply {
                size.set(screenW, 80f)
                isTrigger = false
            }
            addComponent(RigidBody()).apply {
                bodyType = com.badlogic.gdx.physics.box2d.BodyDef.BodyType.StaticBody
            }
        }
        scene.addGameObject(ground)
    }
    
    private fun createPlatforms(scene: Scene) {
        val cx = Gdx.graphics.width * 0.5f
        val positions = listOf(
            Vector2(cx - 450f, 260f),
            Vector2(cx + 250f, 380f),
            Vector2(cx - 250f, 500f),
            Vector2(cx + 450f, 620f),
            Vector2(cx, 740f)
        )
        
        for ((i, pos) in positions.withIndex()) {
            val platform = GameObject("Platform_$i").apply {
                transform.setPosition(pos)
                transform.setScale(240f, 36f)
                val renderer = addComponent(SpriteRenderer()).apply {
                    sprite = createColoredSprite(Color.BLUE)
                }
                addComponent(BoxCollider()).apply {
                    size.set(240f, 36f)
                }
                addComponent(RigidBody()).apply {
                    bodyType = com.badlogic.gdx.physics.box2d.BodyDef.BodyType.StaticBody
                }
            }
            scene.addGameObject(platform)
        }
    }
    
    private fun createPlayer(scene: Scene): GameObject {
        val player = GameObject("Player").apply {
            transform.setPosition(Gdx.graphics.width * 0.5f - 30f, 200f)
            transform.setScale(60f, 60f)
            tag = "Player"
            
            val renderer = addComponent(SpriteRenderer()).apply {
                sprite = createColoredSprite(Color.RED)
            }
            
            val collider = addComponent(BoxCollider()).apply {
                size.set(60f, 60f)
                friction = 0.5f
                restitution = 0f
            }
            
            val rigidBody = addComponent(RigidBody()).apply {
                bodyType = com.badlogic.gdx.physics.box2d.BodyDef.BodyType.DynamicBody
                fixedRotation = true
                linearDamping = 1f
                mass = 1f
            }
            
            addComponent(PlayerMovement())
        }
        scene.addGameObject(player)
        return player
    }
    
    private fun createPhysicsObjects(scene: Scene) {
        // Create some falling boxes
        val cx = Gdx.graphics.width * 0.5f
        for (i in 0..10) {
            val box = GameObject("Box_$i").apply {
                transform.setPosition(cx + (Math.random() * 500 - 250).toFloat(), 900f + i * 45f)
                transform.setScale(52f, 52f)
                
                val renderer = addComponent(SpriteRenderer()).apply {
                    sprite = createColoredSprite(Color.hsv((Math.random() * 360).toFloat(), 0.8f, 0.95f))
                }
                
                addComponent(BoxCollider()).apply {
                    size.set(52f, 52f)
                    density = 1f
                    friction = 0.3f
                    restitution = 0.2f
                }
                
                addComponent(RigidBody()).apply {
                    bodyType = com.badlogic.gdx.physics.box2d.BodyDef.BodyType.DynamicBody
                    mass = 1f
                }
            }
            scene.addGameObject(box)
        }
        
        // Create a circle
        val ball = GameObject("Ball").apply {
            transform.setPosition(cx - 380f, 420f)
            transform.setScale(56f, 56f)
            
            val renderer = addComponent(SpriteRenderer()).apply {
                sprite = createColoredSprite(Color.YELLOW)
            }
            
            addComponent(CircleCollider()).apply {
                radius = 28f
                density = 0.5f
                restitution = 0.8f
            }
            
            addComponent(RigidBody()).apply {
                bodyType = com.badlogic.gdx.physics.box2d.BodyDef.BodyType.DynamicBody
                mass = 0.5f
            }
        }
        scene.addGameObject(ball)
    }
    
    private fun createUI() {
        val uiManager = Engine.instance?.uiManager
        uiManager?.defaultFont = _font
    }
    
    private fun createColoredSprite(color: Color): Sprite {
        val pixmap = Pixmap(1, 1, Pixmap.Format.RGBA8888)
        pixmap.setColor(color.r, color.g, color.b, color.a)
        pixmap.fill()
        val texture = Texture(pixmap)
        pixmap.dispose()
        return Sprite(K2DTexture(texture))
    }
    
    override fun onRender(deltaTime: Float) {
        // HUD: drawn inside the engine's open sprite batch
        val batch = Engine.instance?.renderManager?.spriteBatch?.batch ?: return
        val font = _font ?: return
        val top = Gdx.graphics.height - 16f
        font.draw(batch, "K2D Engine ${Engine.instance?.currentFPS} FPS", 16f, top)
        font.draw(batch, "Objects: ${SceneManager.currentScene?.objectCount ?: 0}", 16f, top - 26f)
        _player?.let { p ->
            font.draw(batch, "Player: ${p.transform.position.x.toInt()}, ${p.transform.position.y.toInt()}", 16f, top - 52f)
        }
        font.draw(batch, "A/D move   Space jump   Click spawn   C clear", 16f, 34f)
    }
}

/**
 * Player movement behaviour.
 */
class PlayerMovement : Behaviour() {
    
    private val _moveSpeed = 300f
    private val _jumpForce = 500f
    private var _grounded = false
    private var _jumpRequested = false
    
    override fun onFixedUpdate(fixedDeltaTime: Float) {
        val input = Engine.instance?.inputManager ?: return
        val rigidBody = getComponent<com.k2dengine.physics.RigidBody>() ?: return
        
        // Horizontal movement
        var moveX = 0f
        if (input.isKeyPressed(com.k2dengine.input.Keys.A) || input.isKeyPressed(com.k2dengine.input.Keys.LEFT)) moveX -= 1f
        if (input.isKeyPressed(com.k2dengine.input.Keys.D) || input.isKeyPressed(com.k2dengine.input.Keys.RIGHT)) moveX += 1f
        
        if (moveX != 0f) {
            rigidBody.addForce(Vector2(moveX * _moveSpeed, 0f))
        }
        
        // Jump
        if (_jumpRequested && _grounded) {
            rigidBody.addForce(Vector2(0f, _jumpForce))
            _jumpRequested = false
            _grounded = false
        }
    }
    
    override fun onUpdate(deltaTime: Float) {
        val input = Engine.instance?.inputManager ?: return
        
        if (input.isKeyJustPressed(com.k2dengine.input.Keys.SPACE) || input.isKeyJustPressed(com.k2dengine.input.Keys.UP)) {
            _jumpRequested = true
        }
    }
    
    override fun onCollisionEnter(other: com.k2dengine.physics.Collider) {
        // Simplified ground check
        if (other.gameObject.name == "Ground" || other.gameObject.name.startsWith("Platform")) {
            _grounded = true
        }
    }
    
    override fun onCollisionExit(other: com.k2dengine.physics.Collider) {
        if (other.gameObject.name == "Ground" || other.gameObject.name.startsWith("Platform")) {
            _grounded = false
        }
    }
}

/**
 * Player controller for input handling.
 */
class PlayerController : Behaviour() {
    
    override fun onUpdate(deltaTime: Float) {
        val input = Engine.instance?.inputManager ?: return
        val scene = com.k2dengine.scene.SceneManager.currentScene ?: return
        
        // Toggle physics debug
        if (input.isKeyJustPressed(com.k2dengine.input.Keys.F1)) {
            Engine.instance?.renderManager?.renderDebugShapes = !Engine.instance?.renderManager?.renderDebugShapes!!
        }
        
        // Spawn object on click
        if (input.isMouseJustPressed()) {
            val mousePos = input.mousePosition
            val worldPos = Engine.instance?.renderManager?.mainCamera?.screenToWorld(mousePos) ?: mousePos
            
            val obj = GameObject("Spawned_${System.currentTimeMillis()}").apply {
                transform.setPosition(worldPos)
                transform.setScale(30f, 30f)
                
                val renderer = addComponent(com.k2dengine.rendering.SpriteRenderer()).apply {
                    sprite = createRandomSprite()
                }
                
                addComponent(com.k2dengine.physics.BoxCollider()).apply {
                    size.set(30f, 30f)
                    density = 1f
                }
                
                addComponent(com.k2dengine.physics.RigidBody()).apply {
                    bodyType = com.badlogic.gdx.physics.box2d.BodyDef.BodyType.DynamicBody
                }
            }
            scene.addGameObject(obj)
        }
        
        // Clear objects with C
        if (input.isKeyJustPressed(com.k2dengine.input.Keys.C)) {
            for (go in scene.allObjects.toList()) {
                if (go.name.startsWith("Spawned") || go.name.startsWith("Box")) {
                    go.destroy()
                }
            }
        }
    }
    
    private fun createRandomSprite(): com.k2dengine.rendering.Sprite {
        val pixmap = com.badlogic.gdx.graphics.Pixmap(1, 1, com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888)
        val hue = (Math.random() * 360).toFloat()
        val color = com.k2dengine.math.Color.hsv(hue, 0.8f, 0.9f)
        pixmap.setColor(color.r, color.g, color.b, color.a)
        pixmap.fill()
        val texture = com.badlogic.gdx.graphics.Texture(pixmap)
        pixmap.dispose()
        return com.k2dengine.rendering.Sprite(com.k2dengine.rendering.Texture(texture))
    }
}

/**
 * Rotating behaviour for demo objects.
 */
class RotatingBehaviour : Behaviour() {
    
    var speed = 90f // degrees per second
    
    override fun onUpdate(deltaTime: Float) {
        transform.rotateDeg(speed * deltaTime)
    }
}

/**
 * Sin wave movement behaviour.
 */
class SinWaveBehaviour : Behaviour() {
    
    var amplitude = 100f
    var frequency = 1f
    var axis: Axis = Axis.X
    
    private var _startPos = Vector2(0f, 0f)
    private var _time = 0f
    
    enum class Axis { X, Y }
    
    override fun onStart() {
        _startPos = transform.position.copy()
    }
    
    override fun onUpdate(deltaTime: Float) {
        _time += deltaTime
        val offset = sin(_time * frequency * 2f * PI.toFloat()) * amplitude
        
        when (axis) {
            Axis.X -> transform.position.x = _startPos.x + offset
            Axis.Y -> transform.position.y = _startPos.y + offset
        }
    }
}

/**
 * Camera follow behaviour.
 */
class CameraFollowBehaviour : Behaviour() {
    
    var target: GameObject? = null
    var lerpSpeed = 5f
    var offset = Vector2(0f, 0f)
    
    override fun onLateUpdate(deltaTime: Float) {
        target?.let { t ->
            val camera = Engine.instance?.renderManager?.mainCamera
            camera?.follow(t.transform.worldPosition + offset, lerpSpeed * deltaTime)
        }
    }
}
