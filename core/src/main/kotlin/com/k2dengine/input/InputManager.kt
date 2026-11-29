package com.k2dengine.input

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.input.GestureDetector
import com.k2dengine.math.Vector2
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlin.math.*

/**
 * Central input management system.
 * Handles keyboard, mouse, touch, gamepad, and gesture input.
 */
class InputManager : InputProcessor, GestureDetector.GestureListener {
    
    // Keyboard state
    private val _keysPressed = BooleanArray(Input.Keys.KEYCODE_COUNT)
    private val _keysJustPressed = BooleanArray(Input.Keys.KEYCODE_COUNT)
    private val _keysJustReleased = BooleanArray(Input.Keys.KEYCODE_COUNT)
    
    // Mouse/Touch state
    private val _mousePressed = BooleanArray(3) // Left, Right, Middle
    private val _mouseJustPressed = BooleanArray(3)
    private val _mouseJustReleased = BooleanArray(3)
    private var _mouseX = 0f
    private var _mouseY = 0f
    private var _mouseDeltaX = 0f
    private var _mouseDeltaY = 0f
    private var _scrollX = 0f
    private var _scrollY = 0f
    
    // Touch state (multi-touch)
    private val _touchStates = mutableMapOf<Int, TouchState>()
    private var _primaryTouchId = -1
    
    // Gamepad state
    private val _gamepads = mutableMapOf<Int, GamepadState>()
    
    // Gesture detection
    private var _gestureDetector: GestureDetector? = null
    private val _gestureEvents = Channel<GestureEvent>(100)
    val gestureEvents: ReceiveChannel<GestureEvent> = _gestureEvents
    
    // Input mapping
    private val _actionMaps = mutableMapOf<String, InputAction>()
    private val _axisMaps = mutableMapOf<String, InputAxis>()
    
    // Callbacks
    var onKeyDown: (Int) -> Unit = {}
    var onKeyUp: (Int) -> Unit = {}
    var onKeyTyped: (Char) -> Unit = {}
    var onMouseDown: (Int, Float, Float) -> Unit = { _, _, _ -> }
    var onMouseUp: (Int, Float, Float) -> Unit = { _, _, _ -> }
    var onMouseMove: (Float, Float) -> Unit = { _, _ -> }
    var onScroll: (Float, Float) -> Unit = { _, _ -> }
    var onTouchDown: (Int, Float, Float, Int) -> Unit = { _, _, _, _ -> }
    var onTouchUp: (Int, Float, Float, Int) -> Unit = { _, _, _, _ -> }
    var onTouchDragged: (Int, Float, Float, Int) -> Unit = { _, _, _, _ -> }
    
    fun initialize() {
        Gdx.input.inputProcessor = this
        _gestureDetector = GestureDetector(this)
        Gdx.input.setInputProcessor(_gestureDetector!!)
        
        // Poll gamepads
        for (i in 0 until 4) {
            if (Gdx.input.isPeripheralAvailable(Input.Peripheral.HardwareController)) {
                _gamepads[i] = GamepadState(i)
            }
        }
    }
    
    fun update(deltaTime: Float) {
        // Clear frame-only states
        _keysJustPressed.fill(false)
        _keysJustReleased.fill(false)
        _mouseJustPressed.fill(false)
        _mouseJustReleased.fill(false)
        _scrollX = 0f
        _scrollY = 0f
        _mouseDeltaX = 0f
        _mouseDeltaY = 0f
        
        // Update gamepads
        for (gamepad in _gamepads.values) {
            gamepad.update()
        }
        
        // Update touch states
        for (touch in _touchStates.values) {
            touch.update(deltaTime)
        }
    }
    
    fun dispose() {
        Gdx.input.inputProcessor = null
        _gestureEvents.close()
    }
    
    // Keyboard queries
    fun isKeyPressed(keycode: Int): Boolean = _keysPressed[keycode]
    fun isKeyJustPressed(keycode: Int): Boolean = _keysJustPressed[keycode]
    fun isKeyJustReleased(keycode: Int): Boolean = _keysJustReleased[keycode]
    
    fun isAnyKeyPressed(): Boolean = _keysPressed.any { it }
    
    fun getPressedKeys(): List<Int> = _keysPressed.indices.filter { _keysPressed[it] }
    
    // Mouse queries
    fun isMousePressed(button: Int = Input.Buttons.LEFT): Boolean = _mousePressed[button]
    fun isMouseJustPressed(button: Int = Input.Buttons.LEFT): Boolean = _mouseJustPressed[button]
    fun isMouseJustReleased(button: Int = Input.Buttons.LEFT): Boolean = _mouseJustReleased[button]
    
    val mousePosition: Vector2 get() = Vector2(_mouseX, _mouseY)
    val mouseDelta: Vector2 get() = Vector2(_mouseDeltaX, _mouseDeltaY)
    val scrollDelta: Vector2 get() = Vector2(_scrollX, _scrollY)
    
    fun getMouseX(): Float = _mouseX
    fun getMouseY(): Float = _mouseY
    
    // Touch queries
    fun getTouchCount(): Int = _touchStates.size
    fun isTouched(pointer: Int = 0): Boolean = _touchStates[pointer]?.isDown == true
    fun getTouch(pointer: Int = 0): TouchState? = _touchStates[pointer]
    fun getAllTouches(): List<TouchState> = _touchStates.values.toList()
    
    fun getTouchPosition(pointer: Int = 0): Vector2? = _touchStates[pointer]?.position
    fun getTouchDelta(pointer: Int = 0): Vector2? = _touchStates[pointer]?.delta
    
    // Gamepad queries
    fun getGamepad(index: Int): GamepadState? = _gamepads[index]
    fun getConnectedGamepads(): List<GamepadState> = _gamepads.values.filter { it.connected }.toList()
    fun isGamepadConnected(index: Int): Boolean = _gamepads[index]?.connected == true
    
    // Input mapping
    fun addAction(name: String, action: InputAction) {
        _actionMaps[name] = action
    }
    
    fun removeAction(name: String) {
        _actionMaps.remove(name)
    }
    
    fun getAction(name: String): InputAction? = _actionMaps[name]
    
    fun isActionPressed(name: String): Boolean = _actionMaps[name]?.isPressed() == true
    fun isActionJustPressed(name: String): Boolean = _actionMaps[name]?.isJustPressed() == true
    fun isActionJustReleased(name: String): Boolean = _actionMaps[name]?.isJustReleased() == true
    
    fun addAxis(name: String, axis: InputAxis) {
        _axisMaps[name] = axis
    }
    
    fun getAxis(name: String): Float = _axisMaps[name]?.getValue() ?: 0f
    fun getAxisRaw(name: String): Float = _axisMaps[name]?.getValueRaw() ?: 0f
    
    // Vibration
    fun vibrate(gamepadIndex: Int, duration: Float, strength: Float = 1f) {
        _gamepads[gamepadIndex]?.vibrate(duration, strength)
    }
    
    fun vibrateController(controllerIndex: Int, leftMotor: Float, rightMotor: Float, duration: Float) {
        _gamepads[controllerIndex]?.vibrate(leftMotor, rightMotor, duration)
    }
    
    // Cursor
    fun setCursorVisible(visible: Boolean) {
        // Not directly supported in LibGDX, would need platform-specific code
    }
    
    fun setCursorLocked(locked: Boolean) {
        Gdx.input.cursorCatched = locked
    }
    
    // Text input
    fun showKeyboard() { Gdx.input.getTextInput(object : com.badlogic.gdx.Input.TextInputListener {
        override fun input(text: String) {}
        override fun canceled() {}
    }, "", "", "") }
    
    // InputProcessor implementation
    override fun keyDown(keycode: Int): Boolean {
        if (!_keysPressed[keycode]) {
            _keysPressed[keycode] = true
            _keysJustPressed[keycode] = true
        }
        onKeyDown(keycode)
        return false // Allow further processing
    }
    
    override fun keyUp(keycode: Int): Boolean {
        if (_keysPressed[keycode]) {
            _keysPressed[keycode] = false
            _keysJustReleased[keycode] = true
        }
        onKeyUp(keycode)
        return false
    }
    
    override fun keyTyped(character: Char): Boolean {
        onKeyTyped(character)
        return false
    }
    
    override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        val x = screenX.toFloat()
        val y = screenY.toFloat()
        
        // Mouse
        if (pointer == 0 && button < 3) {
            if (!_mousePressed[button]) {
                _mousePressed[button] = true
                _mouseJustPressed[button] = true
            }
            _mouseX = x
            _mouseY = y
            onMouseDown(button, x, y)
        }
        
        // Touch
        val touchState = TouchState(pointer, x, y)
        _touchStates[pointer] = touchState
        if (_primaryTouchId == -1) _primaryTouchId = pointer
        
        onTouchDown(pointer, x, y, button)
        return false
    }
    
    override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        val x = screenX.toFloat()
        val y = screenY.toFloat()
        
        // Mouse
        if (pointer == 0 && button < 3) {
            if (_mousePressed[button]) {
                _mousePressed[button] = false
                _mouseJustReleased[button] = true
            }
            _mouseX = x
            _mouseY = y
            onMouseUp(button, x, y)
        }
        
        // Touch
        _touchStates[pointer]?.release(x, y)
        if (_primaryTouchId == pointer) {
            _primaryTouchId = _touchStates.keys.firstOrNull() ?: -1
        }
        
        onTouchUp(pointer, x, y, button)
        return false
    }
    
    override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
        val x = screenX.toFloat()
        val y = screenY.toFloat()
        
        // Mouse
        if (pointer == 0) {
            _mouseDeltaX = x - _mouseX
            _mouseDeltaY = y - _mouseY
            _mouseX = x
            _mouseY = y
            onMouseMove(x, y)
        }
        
        // Touch
        _touchStates[pointer]?.move(x, y)
        onTouchDragged(pointer, x, y, 0)
        return false
    }
    
    override fun mouseMoved(screenX: Int, screenY: Int): Boolean {
        _mouseX = screenX.toFloat()
        _mouseY = screenY.toFloat()
        onMouseMove(_mouseX, _mouseY)
        return false
    }
    
    override fun scrolled(amountX: Float, amountY: Float): Boolean {
        _scrollX = amountX
        _scrollY = amountY
        onScroll(amountX, amountY)
        return false
    }
    
    // GestureDetector.GestureListener implementation
    override fun touchDown(x: Float, y: Float, pointer: Int, button: Int): Boolean = false
    override fun tap(x: Float, y: Float, count: Int, button: Int): Boolean {
        _gestureEvents.trySend(GestureEvent.Tap(x, y, count))
        return false
    }
    override fun longPress(x: Float, y: Float): Boolean {
        _gestureEvents.trySend(GestureEvent.LongPress(x, y))
        return false
    }
    override fun fling(velocityX: Float, velocityY: Float, button: Int): Boolean {
        _gestureEvents.trySend(GestureEvent.Fling(velocityX, velocityY))
        return false
    }
    override fun pan(x: Float, y: Float, deltaX: Float, deltaY: Float): Boolean {
        _gestureEvents.trySend(GestureEvent.Pan(x, y, deltaX, deltaY))
        return false
    }
    override fun panStop(x: Float, y: Float, pointer: Int, button: Int): Boolean {
        _gestureEvents.trySend(GestureEvent.PanStop(x, y))
        return false
    }
    override fun zoom(initialDistance: Float, distance: Float): Boolean {
        _gestureEvents.trySend(GestureEvent.Zoom(initialDistance, distance))
        return false
    }
    override fun pinch(initialPointer1: com.badlogic.gdx.math.Vector2, initialPointer2: com.badlogic.gdx.math.Vector2, 
                       pointer1: com.badlogic.gdx.math.Vector2, pointer2: com.badlogic.gdx.math.Vector2): Boolean {
        _gestureEvents.trySend(GestureEvent.Pinch(
            Vector2(initialPointer1.x, initialPointer1.y),
            Vector2(initialPointer2.x, initialPointer2.y),
            Vector2(pointer1.x, pointer1.y),
            Vector2(pointer2.x, pointer2.y)
        ))
        return false
    }
    override fun pinchStop(): Boolean {
        _gestureEvents.trySend(GestureEvent.PinchStop)
        return false
    }
}

/**
 * Touch state for a single pointer.
 */
class TouchState(
    val pointerId: Int,
    startX: Float,
    startY: Float
) {
    var position = Vector2(startX, startY)
    var startPosition = Vector2(startX, startY)
    var previousPosition = Vector2(startX, startY)
    var delta = Vector2.ZERO
    var isDown = true
    var isDragging = false
    var timeDown = 0f
    var tapCount = 0
    var lastTapTime = 0f
    
    fun move(x: Float, y: Float) {
        previousPosition.set(position)
        position.set(x, y)
        delta.set(position).sub(previousPosition)
        isDragging = true
    }
    
    fun release(x: Float, y: Float) {
        position.set(x, y)
        isDown = false
    }
    
    fun update(deltaTime: Float) {
        if (isDown) timeDown += deltaTime
    }
    
    val dragDistance: Float get() = position.distanceTo(startPosition)
}

/**
 * Gamepad state.
 */
class GamepadState(val index: Int) {
    private val _buttons = BooleanArray(16)
    private val _buttonsPrev = BooleanArray(16)
    private val _axes = FloatArray(6)
    var connected = false
    
    fun update() {
        _buttonsPrev.copyFrom(_buttons)
        connected = com.badlogic.gdx.Gdx.input.isPeripheralAvailable(com.badlogic.gdx.Input.Peripheral.HardwareController)
        
        if (connected) {
            for (i in 0..15) {
                _buttons[i] = com.badlogic.gdx.Gdx.input.isButtonPressed(index, i)
            }
            for (i in 0..5) {
                _axes[i] = com.badlogic.gdx.Gdx.input.getAxis(index, i)
            }
        }
    }
    
    fun isPressed(button: Int): Boolean = connected && _buttons[button]
    fun isJustPressed(button: Int): Boolean = connected && _buttons[button] && !_buttonsPrev[button]
    fun isJustReleased(button: Int): Boolean = connected && !_buttons[button] && _buttonsPrev[button]
    
    fun getAxis(axis: Int): Float = if (connected) _axes[axis] else 0f
    
    val leftStick: Vector2 get() = Vector2(getAxis(0), getAxis(1))
    val rightStick: Vector2 get() = Vector2(getAxis(2), getAxis(3))
    val leftTrigger: Float get() = getAxis(4)
    val rightTrigger: Float get() = getAxis(5)
    
    fun vibrate(duration: Float, strength: Float) {
        if (connected) {
            com.badlogic.gdx.Gdx.input.vibrate(index, (duration * 1000).toLong())
        }
    }
    
    fun vibrate(leftMotor: Float, rightMotor: Float, duration: Float) {
        if (connected) {
            // LibGDX doesn't support dual motor vibration directly
            vibrate(duration, max(leftMotor, rightMotor))
        }
    }
}

/**
 * Input action (button-like).
 */
class InputAction {
    private val _keys = mutableSetOf<Int>()
    private val _mouseButtons = mutableSetOf<Int>()
    private val _gamepadButtons = mutableMapOf<Int, Int>() // gamepadIndex -> button
    
    fun addKey(keycode: Int) { _keys.add(keycode) }
    fun addMouseButton(button: Int) { _mouseButtons.add(button) }
    fun addGamepadButton(gamepadIndex: Int, button: Int) { _gamepadButtons[gamepadIndex] = button }
    
    fun isPressed(): Boolean {
        val im = InputManager.getInstance()
        return _keys.any { im.isKeyPressed(it) } ||
               _mouseButtons.any { im.isMousePressed(it) } ||
               _gamepadButtons.any { (idx, btn) -> im.getGamepad(idx)?.isPressed(btn) == true }
    }
    
    fun isJustPressed(): Boolean {
        val im = InputManager.getInstance()
        return _keys.any { im.isKeyJustPressed(it) } ||
               _mouseButtons.any { im.isMouseJustPressed(it) } ||
               _gamepadButtons.any { (idx, btn) -> im.getGamepad(idx)?.isJustPressed(btn) == true }
    }
    
    fun isJustReleased(): Boolean {
        val im = InputManager.getInstance()
        return _keys.any { im.isKeyJustReleased(it) } ||
               _mouseButtons.any { im.isMouseJustReleased(it) } ||
               _gamepadButtons.any { (idx, btn) -> im.getGamepad(idx)?.isJustReleased(btn) == true }
    }
}

/**
 * Input axis (analog-like).
 */
class InputAxis {
    private val _positiveKeys = mutableSetOf<Int>()
    private val _negativeKeys = mutableSetOf<Int>()
    private var _gamepadAxis: Pair<Int, Int>? = null // (gamepadIndex, axis)
    private var _mouseAxis: Boolean = false
    var gravity = 3f
    var sensitivity = 3f
    var snap = false
    var invert = false
    var deadZone = 0.1f
    
    fun addPositiveKey(keycode: Int) { _positiveKeys.add(keycode) }
    fun addNegativeKey(keycode: Int) { _negativeKeys.add(keycode) }
    fun setGamepadAxis(gamepadIndex: Int, axis: Int) { _gamepadAxis = gamepadIndex to axis }
    fun setMouseAxis(enabled: Boolean) { _mouseAxis = enabled }
    
    fun getValue(): Float {
        val im = InputManager.getInstance()
        var value = 0f
        
        // Keys
        for (key in _positiveKeys) if (im.isKeyPressed(key)) value += 1f
        for (key in _negativeKeys) if (im.isKeyPressed(key)) value -= 1f
        
        // Gamepad
        _gamepadAxis?.let { (idx, axis) ->
            im.getGamepad(idx)?.let { value += it.getAxis(axis) }
        }
        
        // Mouse (for relative input)
        if (_mouseAxis) {
            value += im.mouseDelta.x * 0.01f // Scale as needed
        }
        
        // Apply deadzone
        if (abs(value) < deadZone) value = 0f
        if (invert) value = -value
        return value.coerceIn(-1f, 1f)
    }
    
    fun getValueRaw(): Float {
        // Without gravity/smoothing
        return getValue()
    }
}

/**
 * Gesture events.
 */
sealed class GestureEvent {
    data class Tap(val x: Float, val y: Float, val count: Int) : GestureEvent()
    data class LongPress(val x: Float, val y: Float) : GestureEvent()
    data class Fling(val velocityX: Float, val velocityY: Float) : GestureEvent()
    data class Pan(val x: Float, val y: Float, val deltaX: Float, val deltaY: Float) : GestureEvent()
    data class PanStop(val x: Float, val y: Float) : GestureEvent()
    data class Zoom(val initialDistance: Float, val distance: Float) : GestureEvent()
    data class Pinch(
        val initialPointer1: Vector2, val initialPointer2: Vector2,
        val pointer1: Vector2, val pointer2: Vector2
    ) : GestureEvent()
    object PinchStop : GestureEvent()
}

/**
 * Extension to get InputManager instance.
 */
fun InputManager.getInstance(): InputManager = Engine.instance?.inputManager 
    ?: throw IllegalStateException("Engine not initialized")

/**
 * Key code constants for convenience.
 */
object Keys {
    val A = com.badlogic.gdx.Input.Keys.A
    val B = com.badlogic.gdx.Input.Keys.B
    val C = com.badlogic.gdx.Input.Keys.C
    val D = com.badlogic.gdx.Input.Keys.D
    val E = com.badlogic.gdx.Input.Keys.E
    val F = com.badlogic.gdx.Input.Keys.F
    val G = com.badlogic.gdx.Input.Keys.G
    val H = com.badlogic.gdx.Input.Keys.H
    val I = com.badlogic.gdx.Input.Keys.I
    val J = com.badlogic.gdx.Input.Keys.J
    val K = com.badlogic.gdx.Input.Keys.K
    val L = com.badlogic.gdx.Input.Keys.L
    val M = com.badlogic.gdx.Input.Keys.M
    val N = com.badlogic.gdx.Input.Keys.N
    val O = com.badlogic.gdx.Input.Keys.O
    val P = com.badlogic.gdx.Input.Keys.P
    val Q = com.badlogic.gdx.Input.Keys.Q
    val R = com.badlogic.gdx.Input.Keys.R
    val S = com.badlogic.gdx.Input.Keys.S
    val T = com.badlogic.gdx.Input.Keys.T
    val U = com.badlogic.gdx.Input.Keys.U
    val V = com.badlogic.gdx.Input.Keys.V
    val W = com.badlogic.gdx.Input.Keys.W
    val X = com.badlogic.gdx.Input.Keys.X
    val Y = com.badlogic.gdx.Input.Keys.Y
    val Z = com.badlogic.gdx.Input.Keys.Z
    
    val LEFT = com.badlogic.gdx.Input.Keys.LEFT
    val RIGHT = com.badlogic.gdx.Input.Keys.RIGHT
    val UP = com.badlogic.gdx.Input.Keys.UP
    val DOWN = com.badlogic.gdx.Input.Keys.DOWN
    val SPACE = com.badlogic.gdx.Input.Keys.SPACE
    val ENTER = com.badlogic.gdx.Input.Keys.ENTER
    val ESCAPE = com.badlogic.gdx.Input.Keys.ESCAPE
    val SHIFT_LEFT = com.badlogic.gdx.Input.Keys.SHIFT_LEFT
    val SHIFT_RIGHT = com.badlogic.gdx.Input.Keys.SHIFT_RIGHT
    val CTRL_LEFT = com.badlogic.gdx.Input.Keys.CONTROL_LEFT
    val CTRL_RIGHT = com.badlogic.gdx.Input.Keys.CONTROL_RIGHT
    val ALT_LEFT = com.badlogic.gdx.Input.Keys.ALT_LEFT
    val ALT_RIGHT = com.badlogic.gdx.Input.Keys.ALT_RIGHT
    val TAB = com.badlogic.gdx.Input.Keys.TAB
    val BACKSPACE = com.badlogic.gdx.Input.Keys.BACKSPACE
    val DELETE = com.badlogic.gdx.Input.Keys.FORWARD_DEL
    val HOME = com.badlogic.gdx.Input.Keys.HOME
    val END = com.badlogic.gdx.Input.Keys.END
    val PAGE_UP = com.badlogic.gdx.Input.Keys.PAGE_UP
    val PAGE_DOWN = com.badlogic.gdx.Input.Keys.PAGE_DOWN
    
    val F1 = com.badlogic.gdx.Input.Keys.F1
    val F2 = com.badlogic.gdx.Input.Keys.F2
    val F3 = com.badlogic.gdx.Input.Keys.F3
    val F4 = com.badlogic.gdx.Input.Keys.F4
    val F5 = com.badlogic.gdx.Input.Keys.F5
    val F6 = com.badlogic.gdx.Input.Keys.F6
    val F7 = com.badlogic.gdx.Input.Keys.F7
    val F8 = com.badlogic.gdx.Input.Keys.F8
    val F9 = com.badlogic.gdx.Input.Keys.F9
    val F10 = com.badlogic.gdx.Input.Keys.F10
    val F11 = com.badlogic.gdx.Input.Keys.F11
    val F12 = com.badlogic.gdx.Input.Keys.F12
    
    val NUM_0 = com.badlogic.gdx.Input.Keys.NUM_0
    val NUM_1 = com.badlogic.gdx.Input.Keys.NUM_1
    val NUM_2 = com.badlogic.gdx.Input.Keys.NUM_2
    val NUM_3 = com.badlogic.gdx.Input.Keys.NUM_3
    val NUM_4 = com.badlogic.gdx.Input.Keys.NUM_4
    val NUM_5 = com.badlogic.gdx.Input.Keys.NUM_5
    val NUM_6 = com.badlogic.gdx.Input.Keys.NUM_6
    val NUM_7 = com.badlogic.gdx.Input.Keys.NUM_7
    val NUM_8 = com.badlogic.gdx.Input.Keys.NUM_8
    val NUM_9 = com.badlogic.gdx.Input.Keys.NUM_9
}

/**
 * Mouse button constants.
 */
object MouseButtons {
    val LEFT = com.badlogic.gdx.Input.Buttons.LEFT
    val RIGHT = com.badlogic.gdx.Input.Buttons.RIGHT
    val MIDDLE = com.badlogic.gdx.Input.Buttons.MIDDLE
}

/**
 * Gamepad button constants.
 */
object GamepadButtons {
    val A = 0
    val B = 1
    val X = 2
    val Y = 3
    val LB = 4
    val RB = 5
    val BACK = 6
    val START = 7
    val LEFT_STICK = 8
    val RIGHT_STICK = 9
    val DPAD_UP = 10
    val DPAD_DOWN = 11
    val DPAD_LEFT = 12
    val DPAD_RIGHT = 13
    // 14, 15 reserved
}

/**
 * Gamepad axis constants.
 */
object GamepadAxes {
    val LEFT_X = 0
    val LEFT_Y = 1
    val RIGHT_X = 2
    val RIGHT_Y = 3
    val TRIGGER_LEFT = 4
    val TRIGGER_RIGHT = 5
}
