package com.k2dengine.input

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.math.Vector2
import com.k2dengine.math.Vector2 as K2DVector2
import kotlin.math.abs

/**
 * Centralised input handling: keyboard, mouse, touch and (optionally) gamepads.
 *
 * The manager installs itself as the LibGDX [InputProcessor] on [initialize] so
 * key/mouse state can be polled from anywhere in the game loop.
 */
class InputManager : InputProcessor {

    companion object {
        /** Highest keycode libGDX supports. */
        private const val KEY_COUNT = 256
    }

    private val _keysPressed = BooleanArray(KEY_COUNT)
    private val _keysJustPressed = BooleanArray(KEY_COUNT)
    private val _keysJustReleased = BooleanArray(KEY_COUNT)

    private val _mousePressed = BooleanArray(5)
    private val _mouseJustPressed = BooleanArray(5)
    private val _mouseJustReleased = BooleanArray(5)

    private var _mouseX = 0f
    private var _mouseY = 0f
    private var _mouseDeltaX = 0f
    private var _mouseDeltaY = 0f
    private var _scrollAmount = 0f
    private var _lastMouseX = 0f
    private var _lastMouseY = 0f

    private val _touchStates = mutableMapOf<Int, TouchState>()
    private val _gamepads = mutableMapOf<Int, GamepadState>()

    private val _actionMaps = mutableMapOf<String, InputAction>()
    private val _axisMaps = mutableMapOf<String, InputAxis>()

    private var _initialized = false
    private var _previousProcessor: InputProcessor? = null

    /** Current mouse position in screen coordinates. */
    val mousePosition: K2DVector2 get() = K2DVector2(_mouseX, _mouseY)

    val mouseX: Float get() = _mouseX
    val mouseY: Float get() = _mouseY
    val mouseDelta: K2DVector2 get() = K2DVector2(_mouseDeltaX, _mouseDeltaY)
    val scroll: Float get() = _scrollAmount

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    fun initialize() {
        if (_initialized) return
        _previousProcessor = Gdx.input.inputProcessor
        Gdx.input.inputProcessor = this
        _initialized = true
        pollGamepads()
    }

    fun update(deltaTime: Float) {
        _mouseDeltaX = _mouseX - _lastMouseX
        _mouseDeltaY = _mouseY - _lastMouseY
        _lastMouseX = _mouseX
        _lastMouseY = _mouseY

        _scrollAmount = 0f

        // Actions / axes
        for (action in _actionMaps.values) action.update()
        for (axis in _axisMaps.values) axis.update()
    }

    /** Clears per-frame edge state. Called by the engine at the end of a frame. */
    fun endFrame() {
        _keysJustPressed.fill(false)
        _keysJustReleased.fill(false)
        _mouseJustPressed.fill(false)
        _mouseJustReleased.fill(false)
    }

    fun dispose() {
        if (_initialized) {
            if (Gdx.input.inputProcessor === this) {
                Gdx.input.inputProcessor = _previousProcessor
            }
            _initialized = false
        }
        _keysPressed.fill(false)
        _touchStates.clear()
    }

    // ------------------------------------------------------------------
    // Keyboard
    // ------------------------------------------------------------------

    fun isKeyPressed(keycode: Int): Boolean =
        keycode in 0 until KEY_COUNT && _keysPressed[keycode]

    fun isKeyJustPressed(keycode: Int): Boolean =
        keycode in 0 until KEY_COUNT && _keysJustPressed[keycode]

    fun isKeyJustReleased(keycode: Int): Boolean =
        keycode in 0 until KEY_COUNT && _keysJustReleased[keycode]

    fun isAnyKeyPressed(): Boolean = _keysPressed.any { it }

    fun getPressedKeys(): List<Int> = _keysPressed.indices.filter { _keysPressed[it] }

    // ------------------------------------------------------------------
    // Mouse
    // ------------------------------------------------------------------

    fun isMousePressed(button: Int = Input.Buttons.LEFT): Boolean =
        button in _mousePressed.indices && _mousePressed[button]

    fun isMouseJustPressed(button: Int = Input.Buttons.LEFT): Boolean =
        button in _mouseJustPressed.indices && _mouseJustPressed[button]

    fun isMouseJustReleased(button: Int = Input.Buttons.LEFT): Boolean =
        button in _mouseJustReleased.indices && _mouseJustReleased[button]

    fun getMouseX(): Float = _mouseX

    fun getMouseY(): Float = _mouseY

    fun setCursorVisible(visible: Boolean) {
        Gdx.input.isCursorCatched = !visible
    }

    fun setCursorLocked(locked: Boolean) {
        Gdx.input.isCursorCatched = locked
    }

    fun showKeyboard() {
        Gdx.input.setOnscreenKeyboardVisible(true)
    }

    fun hideKeyboard() {
        Gdx.input.setOnscreenKeyboardVisible(false)
    }

    // ------------------------------------------------------------------
    // Touch
    // ------------------------------------------------------------------

    fun getTouchCount(): Int = _touchStates.size

    fun isTouched(pointer: Int = 0): Boolean = _touchStates[pointer]?.isDown == true

    fun isTouched(): Boolean = _touchStates.values.any { it.isDown }

    fun getTouch(pointer: Int = 0): TouchState? = _touchStates[pointer]

    fun getAllTouches(): List<TouchState> = _touchStates.values.toList()

    fun getTouchPosition(pointer: Int = 0): K2DVector2? =
        _touchStates[pointer]?.let { K2DVector2(it.position.x, it.position.y) }

    fun getTouchDelta(pointer: Int = 0): K2DVector2? =
        _touchStates[pointer]?.let { K2DVector2(it.delta.x, it.delta.y) }

    // ------------------------------------------------------------------
    // Gamepads
    // ------------------------------------------------------------------

    /**
     * Registers a gamepad slot. Physical controller support lives in the
     * `gdx-controllers` extension; this manager exposes the state that such an
     * extension (or a custom driver) feeds in.
     */
    fun registerGamepad(index: Int): GamepadState =
        _gamepads.getOrPut(index) { GamepadState(index) }

    fun pollGamepads() {
        // Nothing to poll without a controller backend.
    }

    fun getGamepad(index: Int): GamepadState? = _gamepads[index]

    fun getConnectedGamepads(): List<GamepadState> = _gamepads.values.filter { it.connected }

    fun isGamepadConnected(index: Int): Boolean = _gamepads[index]?.connected == true

    /** Rumble hint for a connected gamepad (no-op without a controller backend). */
    fun vibrate(gamepadIndex: Int, duration: Float, strength: Float = 1f) {
        _gamepads[gamepadIndex]?.vibration = duration to strength
    }

    // ------------------------------------------------------------------
    // Actions / axes
    // ------------------------------------------------------------------

    fun addAction(name: String, action: InputAction) {
        _actionMaps[name] = action
    }

    fun removeAction(name: String) {
        _actionMaps.remove(name)
    }

    fun getAction(name: String): InputAction? = _actionMaps[name]

    fun isActionPressed(name: String): Boolean = _actionMaps[name]?.isPressed == true

    fun isActionJustPressed(name: String): Boolean = _actionMaps[name]?.isJustPressed == true

    fun isActionJustReleased(name: String): Boolean = _actionMaps[name]?.isJustReleased == true

    fun addAxis(name: String, axis: InputAxis) {
        _axisMaps[name] = axis
    }

    fun getAxis(name: String): Float = _axisMaps[name]?.value ?: 0f

    fun getAxisRaw(name: String): Float = _axisMaps[name]?.rawValue ?: 0f

    // ------------------------------------------------------------------
    // InputProcessor
    // ------------------------------------------------------------------

    override fun keyDown(keycode: Int): Boolean {
        if (keycode in 0 until KEY_COUNT) {
            if (!_keysPressed[keycode]) _keysJustPressed[keycode] = true
            _keysPressed[keycode] = true
        }
        return false
    }

    override fun keyUp(keycode: Int): Boolean {
        if (keycode in 0 until KEY_COUNT) {
            _keysPressed[keycode] = false
            _keysJustReleased[keycode] = true
        }
        return false
    }

    override fun keyTyped(character: Char): Boolean = false

    override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        _mouseX = screenX.toFloat()
        _mouseY = screenY.toFloat()

        val state = _touchStates.getOrPut(pointer) { TouchState(pointer) }
        state.isDown = true
        state.justDown = true
        state.position.set(screenX.toFloat(), screenY.toFloat())
        state.startPosition.set(screenX.toFloat(), screenY.toFloat())
        state.delta.set(0f, 0f)

        if (button in _mousePressed.indices) {
            _mousePressed[button] = true
            _mouseJustPressed[button] = true
        }
        return false
    }

    override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        val state = _touchStates[pointer]
        if (state != null) {
            state.isDown = false
            state.justUp = true
            state.position.set(screenX.toFloat(), screenY.toFloat())
        }
        if (button in _mousePressed.indices) {
            _mousePressed[button] = false
            _mouseJustReleased[button] = true
        }
        return false
    }

    override fun touchCancelled(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean =
        touchUp(screenX, screenY, pointer, button)

    override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
        _mouseX = screenX.toFloat()
        _mouseY = screenY.toFloat()
        _touchStates[pointer]?.let { state ->
            state.delta.set(
                screenX.toFloat() - state.position.x,
                screenY.toFloat() - state.position.y
            )
            state.position.set(screenX.toFloat(), screenY.toFloat())
        }
        return false
    }

    override fun mouseMoved(screenX: Int, screenY: Int): Boolean {
        _mouseX = screenX.toFloat()
        _mouseY = screenY.toFloat()
        return false
    }

    override fun scrolled(amountX: Float, amountY: Float): Boolean {
        _scrollAmount = amountY
        return false
    }
}

/**
 * State of a single touch pointer.
 */
class TouchState(val pointer: Int = 0) {
    val position = Vector2()
    val startPosition = Vector2()
    val delta = Vector2()
    var isDown = false
    var justDown = false
    var justUp = false
}

/**
 * State of a connected gamepad.
 */
class GamepadState(val index: Int) {
    var connected = true
    var vibration: Pair<Float, Float>? = null
    val buttonStates = mutableMapOf<Int, Boolean>()
    val axisValues = mutableMapOf<Int, Float>()

    fun setButton(button: Int, pressed: Boolean) {
        buttonStates[button] = pressed
    }

    fun setAxis(axis: Int, value: Float) {
        axisValues[axis] = value
    }

    fun isButtonPressed(button: Int): Boolean = buttonStates[button] == true

    fun getAxis(axis: Int): Float = axisValues[axis] ?: 0f

    fun getLeftStickX(): Float = getAxis(0)

    fun getLeftStickY(): Float = getAxis(1)

    fun getRightStickX(): Float = getAxis(2)

    fun getRightStickY(): Float = getAxis(3)
}

/**
 * A named action bound to one or more keys/buttons.
 */
class InputAction(vararg keycodes: Int) {
    private val _keycodes = keycodes.toMutableList()

    var isPressed = false
        private set
    var isJustPressed = false
        private set
    var isJustReleased = false
        private set

    fun addKey(keycode: Int) {
        _keycodes.add(keycode)
    }

    internal fun update() {
        val input = com.k2dengine.core.Engine.instance?.inputManager
        if (input == null) {
            isPressed = false
            isJustPressed = false
            isJustReleased = false
            return
        }
        isPressed = _keycodes.any { input.isKeyPressed(it) }
        isJustPressed = _keycodes.any { input.isKeyJustPressed(it) }
        isJustReleased = _keycodes.any { input.isKeyJustReleased(it) }
    }
}

/**
 * A named analog axis bound to a pair of keys.
 */
class InputAxis(
    private val negativeKey: Int,
    private val positiveKey: Int,
    var deadZone: Float = 0.1f
) {
    var value = 0f
        private set
    var rawValue = 0f
        private set

    internal fun update() {
        val input = com.k2dengine.core.Engine.instance?.inputManager
        if (input == null) {
            rawValue = 0f
            value = 0f
            return
        }
        var v = 0f
        if (input.isKeyPressed(negativeKey)) v -= 1f
        if (input.isKeyPressed(positiveKey)) v += 1f
        rawValue = v
        value = if (abs(v) < deadZone) 0f else v
    }
}

/**
 * LibGDX key codes with readable names, mirroring [Input.Keys].
 */
object Keys {
    const val ANY_KEY = Input.Keys.ANY_KEY
    const val NUM_0 = Input.Keys.NUM_0
    const val NUM_1 = Input.Keys.NUM_1
    const val NUM_2 = Input.Keys.NUM_2
    const val NUM_3 = Input.Keys.NUM_3
    const val NUM_4 = Input.Keys.NUM_4
    const val NUM_5 = Input.Keys.NUM_5
    const val NUM_6 = Input.Keys.NUM_6
    const val NUM_7 = Input.Keys.NUM_7
    const val NUM_8 = Input.Keys.NUM_8
    const val NUM_9 = Input.Keys.NUM_9
    const val A = Input.Keys.A
    const val B = Input.Keys.B
    const val C = Input.Keys.C
    const val D = Input.Keys.D
    const val E = Input.Keys.E
    const val F = Input.Keys.F
    const val G = Input.Keys.G
    const val H = Input.Keys.H
    const val I = Input.Keys.I
    const val J = Input.Keys.J
    const val K = Input.Keys.K
    const val L = Input.Keys.L
    const val M = Input.Keys.M
    const val N = Input.Keys.N
    const val O = Input.Keys.O
    const val P = Input.Keys.P
    const val Q = Input.Keys.Q
    const val R = Input.Keys.R
    const val S = Input.Keys.S
    const val T = Input.Keys.T
    const val U = Input.Keys.U
    const val V = Input.Keys.V
    const val W = Input.Keys.W
    const val X = Input.Keys.X
    const val Y = Input.Keys.Y
    const val Z = Input.Keys.Z
    const val SPACE = Input.Keys.SPACE
    const val TAB = Input.Keys.TAB
    const val ENTER = Input.Keys.ENTER
    const val ESCAPE = Input.Keys.ESCAPE
    const val BACKSPACE = Input.Keys.BACKSPACE
    const val DELETE = Input.Keys.FORWARD_DEL
    const val SHIFT_LEFT = Input.Keys.SHIFT_LEFT
    const val SHIFT_RIGHT = Input.Keys.SHIFT_RIGHT
    const val CTRL_LEFT = Input.Keys.CONTROL_LEFT
    const val CTRL_RIGHT = Input.Keys.CONTROL_RIGHT
    const val ALT_LEFT = Input.Keys.ALT_LEFT
    const val ALT_RIGHT = Input.Keys.ALT_RIGHT
    const val UP = Input.Keys.UP
    const val DOWN = Input.Keys.DOWN
    const val LEFT = Input.Keys.LEFT
    const val RIGHT = Input.Keys.RIGHT
    const val HOME = Input.Keys.HOME
    const val END = Input.Keys.END
    const val PAGE_UP = Input.Keys.PAGE_UP
    const val PAGE_DOWN = Input.Keys.PAGE_DOWN
    const val F1 = Input.Keys.F1
    const val F2 = Input.Keys.F2
    const val F3 = Input.Keys.F3
    const val F4 = Input.Keys.F4
    const val F5 = Input.Keys.F5
    const val F6 = Input.Keys.F6
    const val F7 = Input.Keys.F7
    const val F8 = Input.Keys.F8
    const val F9 = Input.Keys.F9
    const val F10 = Input.Keys.F10
    const val F11 = Input.Keys.F11
    const val F12 = Input.Keys.F12
    const val BACK = Input.Keys.BACK
    const val MENU = Input.Keys.MENU
    const val VOLUME_UP = Input.Keys.VOLUME_UP
    const val VOLUME_DOWN = Input.Keys.VOLUME_DOWN
}
