# K2D Engine

A professional 2D game engine built with Kotlin and LibGDX for Android.

## Features

- **Core Architecture**: GameObject/Component system with Scene management
- **Rendering**: SpriteBatch-based 2D rendering with Camera, Sprite, Texture, TextureAtlas support
- **Physics**: Box2D integration with Colliders (Box, Circle, Polygon, Edge) and RigidBody
- **Input**: Keyboard, Mouse, Touch, Gamepad with gesture detection
- **Audio**: Music and Sound effects with 3D positional audio support
- **Assets**: Async loading with caching, reference counting, and preloading
- **UI**: Immediate and retained mode UI (Scene2D) with layout system
- **Scripting**: Kotlin coroutines-based Behaviour system with tweening and easing
- **Scene Management**: Scene transitions, DontDestroyOnLoad, multi-scene support

## Project Structure

```
K2DEngine/
├── core/                 # Core engine module (pure Kotlin)
│   └── src/main/kotlin/com/k2dengine/
│       ├── core/         # GameObject, Component, Engine, Game
│       ├── math/         # Vector2, Rect, Color, Matrix3, Transform
│       ├── rendering/    # Camera, Sprite, SpriteRenderer, RenderBatch, RenderManager
│       ├── physics/      # PhysicsManager, Colliders, RigidBody, Joints
│       ├── input/        # InputManager, Touch, Gamepad, Gestures
│       ├── audio/        # AudioManager, Music, Sound, AudioSource
│       ├── assets/       # AssetManager, Loaders, Caching
│       ├── scene/        # Scene, SceneManager, Transitions
│       ├── ui/           # UIManager, Widgets, Layout
│       ├── scripting/    # ScriptManager, Behaviour, Coroutines
│       └── game/         # Example game
├── android/              # Android launcher module
│   └── src/main/
│       ├── java/com/k2dengine/android/K2DAndroidLauncher.kt
│       ├── AndroidManifest.xml
│       └── res/
├── build.gradle.kts      # Root build script
├── gradle/libs.versions.toml  # Dependency & plugin versions
└── .github/workflows/android.yml  # CI: builds and publishes the APK
```

## Requirements

- JDK 17+
- Android SDK 21+ (for Android builds)
- Gradle 8.5+

## Building

The project ships with a Gradle wrapper (Gradle 8.7), so no local Gradle install
is required:

```bash
# Build debug APK      -> android/build/outputs/apk/debug/
./gradlew :android:assembleDebug

# Build release APK    -> android/build/outputs/apk/release/
./gradlew :android:assembleRelease

# Build Play bundle    -> android/build/outputs/bundle/release/
./gradlew :android:bundleRelease

# Build the core module only
./gradlew :core:build
```

The APK is produced for all four ABIs (armeabi-v7a, arm64-v8a, x86, x86_64) with
the libGDX, Box2D and FreeType native libraries bundled. libGDX ships those as
`natives-<abi>` JARs, which the Android Gradle Plugin does not package by itself,
so `android/build.gradle.kts` extracts them into `build/generated/jniLibs` and
registers that folder as a `jniLibs` source (`syncJniLibs` task).

## Status

The engine and the bundled demo game are verified end-to-end on a real Android
device image in CI (`Emulator smoke test` job): the app launches, the engine
starts, the render loop produces frames, the framebuffer contains the rendered
scene and Box2D simulates the scene (13 dynamic bodies, the player lands on the
ground). Every release on the GitHub Releases page is built from a commit that
passed that test.

## CI: building the APK on GitHub Actions

`.github/workflows/android.yml` builds the APK on every push, on pull requests
and on tags, and uploads the results as workflow artifacts.

| Trigger | Result |
| --- | --- |
| push to any branch / pull request | debug APK, release APK and release AAB uploaded as the `k2d-engine-apk-<version>` artifact |
| tag `v*` | same artifacts **plus** a GitHub Release with the APKs attached |
| push with `[smoke]` in the message, PR, tag or manual run | **Emulator smoke test**: boots an Android 30 x86_64 emulator, installs the debug APK, launches the game and verifies it actually renders |
| manual run (Actions → Android APK → Run workflow) | choose `debug`, `release` or `both`; optionally publish a GitHub Release |

### Emulator smoke test

The `Emulator smoke test` job is the safety net against runtime regressions. It
installs the freshly built APK on a headless emulator and fails the build unless
all of the following hold:

- the APK contains the native libraries (`lib/<abi>/libgdx.so`, …)
- the launcher activity starts and the app stays in the foreground
- `logcat` shows `K2DEngine: Engine created` and no `FATAL EXCEPTION`
- the render loop advances (`K2DEngine: frame=… fps=…` lines)
- the engine's own framebuffer readback reports real content
  (`K2DEngine: framebuffer sample: nonBlack=…% colors=…`)

Every run uploads a screenshot, the full logcat and the emulator logs as the
`emulator-smoke-<run>` artifact, and failures are posted back as commit comments.

Downloading a build:

1. Open **Actions → Android APK → <run>**
2. Scroll to **Artifacts** and download `k2d-engine-apk-<version>`
3. Install the APK (`adb install K2DEngine-<version>-debug.apk`)

Release builds are signed with the debug key unless release signing is
configured. To sign properly, add these repository secrets
(**Settings → Secrets and variables → Actions**):

| Secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | `base64 -w0 release.jks` |
| `ANDROID_KEYSTORE_PASSWORD` | keystore password |
| `ANDROID_KEY_ALIAS` | key alias |
| `ANDROID_KEY_PASSWORD` | key password |

Locally you can instead create `keystore.properties` in the repository root:

```properties
storeFile=/absolute/path/to/release.jks
storePassword=…
keyAlias=…
keyPassword=…
```

`keystore.properties` and `*.jks` are git-ignored.

To publish a release without pushing a tag, run the workflow manually with
**create_release** enabled. Add `[report-apk]` to a commit message to have the
build post the APK details (package id, SDK levels, ABIs, size) back as a commit
comment.

## Quick Start

### 1. Create a Game

```kotlin
class MyGame : K2DGame() {
    
    override fun createScene(): Scene {
        val scene = Scene("MainScene")
        
        // Create player
        val player = GameObject("Player").apply {
            transform.setPosition(100f, 100f)
            transform.setScale(64f, 64f)
            
            addComponent(SpriteRenderer()).apply {
                sprite = Sprite(assets.loadTexture("player.png").get())
            }
            
            addComponent(BoxCollider()).apply {
                size.set(64f, 64f)
            }
            
            addComponent(RigidBody()).apply {
                bodyType = BodyDef.BodyType.DynamicBody
                fixedRotation = true
            }
            
            addComponent(PlayerController())
        }
        
        scene.addGameObject(player)
        return scene
    }
}
```

### 2. Create a Behaviour

```kotlin
class PlayerController : Behaviour() {
    
    private val speed = 200f
    private val jumpForce = 400f
    private var grounded = false
    
    override fun onFixedUpdate(deltaTime: Float) {
        val input = Engine.instance?.inputManager ?: return
        val body = getComponent<RigidBody>() ?: return
        
        // Movement
        var moveX = 0f
        if (input.isKeyPressed(Keys.A)) moveX -= 1f
        if (input.isKeyPressed(Keys.D)) moveX += 1f
        
        if (moveX != 0f) {
            body.addForce(Vector2(moveX * speed, 0f))
        }
        
        // Jump
        if (input.isKeyJustPressed(Keys.SPACE) && grounded) {
            body.addForce(Vector2(0f, jumpForce))
            grounded = false
        }
    }
    
    override fun onCollisionEnter(other: Collider) {
        if (other.gameObject.tag == "Ground") grounded = true
    }
    
    override fun onCollisionExit(other: Collider) {
        if (other.gameObject.tag == "Ground") grounded = false
    }
}
```

### 3. Android Launcher

```kotlin
class MainActivity : K2DAndroidLauncher() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val config = AndroidApplicationConfiguration().apply {
            useImmersiveMode = true
            useWakelock = true
        }
        initialize(MyGame(), config)
    }
}
```

## Core Systems

### GameObject & Component

```kotlin
// Create GameObject
val go = GameObject("Enemy", "Enemy", 1)

// Add components
val sprite = go.addComponent(SpriteRenderer())
val physics = go.addComponent(RigidBody())
val collider = go.addComponent(BoxCollider())

// Get components
val sprite = go.getComponent<SpriteRenderer>()
val allColliders = go.getComponents<Collider>()

// Hierarchy
val child = go.createChild("Gun")
child.transform.setPosition(10f, 0f)
```

### Rendering

```kotlin
// Camera
val camera = Camera(800f, 600f)
camera.position.set(400f, 300f)
camera.zoom = 1f

// Sprite
val texture = assets.loadTexture("sprite.png").get()
val sprite = Sprite(texture)
sprite.setPosition(100f, 100f)
sprite.setScale(2f, 2f)
sprite.setColor(Color.RED)

// SpriteRenderer component
val renderer = gameObject.addComponent(SpriteRenderer())
renderer.sprite = sprite
renderer.sortingLayer = 1
renderer.sortingOrder = 0
```

### Physics

```kotlin
// RigidBody
val body = gameObject.addComponent(RigidBody())
body.bodyType = BodyDef.BodyType.DynamicBody
body.mass = 1f
body.fixedRotation = true
body.addForce(Vector2(100f, 0f))

// Colliders
val box = gameObject.addComponent(BoxCollider())
box.size.set(64f, 64f)
box.density = 1f
box.friction = 0.3f

val circle = gameObject.addComponent(CircleCollider())
circle.radius = 32f

// Queries
val hits = physics.rayCast(Vector2(0f, 0f), Vector2(100f, 0f))
val fixtures = physics.queryPoint(Vector2(100f, 100f))
```

### Input

```kotlin
val input = Engine.instance.inputManager

// Keyboard
if (input.isKeyPressed(Keys.SPACE)) { jump() }
if (input.isKeyJustPressed(Keys.ESCAPE)) { pause() }

// Mouse/Touch
val worldPos = camera.screenToWorld(input.mousePosition)
if (input.isMouseJustPressed()) { shoot(worldPos) }

// Gamepad
val gamepad = input.getGamepad(0)
if (gamepad?.isPressed(GamepadButtons.A) == true) { jump() }
val stick = gamepad?.leftStick

// Actions
val jumpAction = InputAction().apply { addKey(Keys.SPACE); addGamepadButton(0, GamepadButtons.A) }
input.addAction("jump", jumpAction)
if (input.isActionJustPressed("jump")) { jump() }
```

### Audio

```kotlin
val audio = Engine.instance.audioManager

// Music
audio.playMusic("music/bgm.ogg", loop = true, fadeIn = 1f)
audio.setMusicVolume("music/bgm.ogg", 0.5f)

// Sound Effects
val soundId = audio.playSound("sfx/jump.ogg", volume = 1f, pitch = 1.2f)
audio.playSound3D("sfx/explosion.ogg", listenerPos, sourcePos, maxDistance = 10f)

// AudioSource component
val source = gameObject.addComponent(AudioSource())
source.clip = AudioClip.sound("sfx/coin.ogg")
source.playOnAwake = true
source.spatialBlend = 1f // 3D audio
```

### Assets

```kotlin
val assets = Engine.instance.assetManager

// Sync loading
val texture = assets.loadTexture("player.png").get()
val atlas = assets.loadTextureAtlas("sprites.atlas").get()
val font = assets.loadFont("font.ttf", 24).get()

// Async loading
assets.loadTextureAsync("enemy.png") { handle ->
    val sprite = Sprite(handle.get())
    // Use sprite
}

// Preloading
assets.preload(listOf(
    PreloadAsset(AssetType.Texture, "player.png"),
    PreloadAsset(AssetType.TextureAtlas, "enemies.atlas"),
    PreloadAsset(AssetType.Sound, "sfx/jump.ogg"),
    PreloadAsset(AssetType.Music, "music/level1.ogg")
))

// Reference counting
assets.retain("texture:player.png")
assets.release("texture:player.png")
assets.unloadUnused()
```

### UI

```kotlin
val ui = Engine.instance.uiManager

// Immediate mode
ui.beginImmediate()
ui.area(Rect(50f, 50f, 300f, 400f)) {
    ui.label("Score: 1000")
    ui.space(10f)
    ui.button("Jump") { player.jump() }
    ui.space(10f)
    ui.horizontal {
        ui.label("Volume")
        ui.slider(0.5f) { vol -> audio.masterVolume = vol }
    }
}
ui.endImmediate()

// Retained mode (Scene2D)
val button = com.badlogic.gdx.scenes.scene2d.ui.TextButton("Start", ui.skin)
button.addListener(object : ClickListener() {
    override fun clicked(event: InputEvent, x: Float, y: Float) {
        startGame()
    }
})
ui.stage.addActor(button)
```

### Scripting (Coroutines)

```kotlin
class EnemyAI : Behaviour() {
    
    override fun onStart() {
        // Patrol coroutine
        startCoroutine {
            while (isActive) {
                // Move to point A
                tweenVector2(transform.position, Vector2(100f, 100f), 2f, Easing.EaseInOutQuad) { pos ->
                    transform.position = pos
                }
                waitForSeconds(1f)
                
                // Move to point B
                tweenVector2(transform.position, Vector2(500f, 100f), 2f, Easing.EaseInOutQuad) { pos ->
                    transform.position = pos
                }
                waitForSeconds(1f)
            }
        }
        
        // Attack coroutine
        startCoroutine {
            while (isActive) {
                waitUntil { playerInRange() }
                attack()
                waitForSeconds(2f) // Cooldown
            }
        }
    }
    
    private fun playerInRange(): Boolean {
        return transform.position.distanceTo(player.transform.position) < 5f
    }
    
    private fun attack() {
        // Shoot projectile
        startCoroutine {
            val projectile = instantiate(projectilePrefab, transform.position)
            tweenVector2(projectile.transform.position, player.transform.position, 0.5f, Easing.EaseOutQuad) { pos ->
                projectile.transform.position = pos
            }
            waitForSeconds(0.5f)
            destroy(projectile)
        }
    }
}
```

## Architecture

### Engine Loop

```
Engine.render()
  ├── InputManager.update()
  ├── Scene.fixedUpdate() (fixed timestep)
  │   ├── PhysicsManager.step()
  │   └── Component.onFixedUpdate()
  ├── Scene.update() (variable timestep)
  │   ├── ScriptManager.update()
  │   ├── UIManager.update()
  │   └── Component.onUpdate()
  ├── Scene.lateUpdate()
  │   └── Component.onLateUpdate()
  └── RenderManager.render()
      ├── RenderManager.beginFrame()
      ├── RenderManager.renderScene()
      ├── RenderManager.endFrame()
      └── UIManager.render()
```

### Component Lifecycle

```
GameObject.addComponent()
  └── Component.onAwake()          // Once when added
       └── Component.onStart()     // Once before first update
            └── Component.onUpdate()      // Every frame
            └── Component.onFixedUpdate() // Every physics step
            └── Component.onLateUpdate()  // After all updates
            └── Component.onEnable()      // When enabled
            └── Component.onDisable()     // When disabled
            └── Component.onDestroy()     // When GameObject destroyed
```

## License

MIT License - See LICENSE file for details.

## Contributing

1. Fork the repository
2. Create a feature branch
3. Commit your changes
4. Push to the branch
5. Create a Pull Request

## Support

- Documentation: [Wiki](https://github.com/yourusername/K2DEngine/wiki)
- Issues: [GitHub Issues](https://github.com/yourusername/K2DEngine/issues)
- Discussions: [GitHub Discussions](https://github.com/yourusername/K2DEngine/discussions)