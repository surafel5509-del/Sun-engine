package com.k2dengine.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Color as GdxColor
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.glutils.ShapeRenderer
import com.badlogic.gdx.math.Vector2 as GdxVector2
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.scenes.scene2d.ui.Skin
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener
import com.badlogic.gdx.scenes.scene2d.InputEvent
import com.k2dengine.math.Color
import com.k2dengine.math.Rect
import com.k2dengine.math.Vector2
import com.k2dengine.rendering.RenderManager
import kotlinx.coroutines.channels.Channel
import kotlin.math.max
import kotlinx.coroutines.channels.ReceiveChannel
import com.k2dengine.core.Engine
import com.k2dengine.Debug

/**
 * UI system using LibGDX Scene2D for immediate and retained mode UI.
 */
class UIManager {
    
    private var _stage: Stage? = null
    private var _skin: Skin? = null
    private var _rootTable: Table? = null
    private var _spriteBatch: SpriteBatch? = null
    private var _shapeRenderer: ShapeRenderer? = null
    private var _defaultFont: BitmapFont? = null
    
    // Immediate mode UI state
    private var _immediateMode = false
    private val _immediateWidgets = mutableListOf<UIWidget>()
    private var _layoutRect = Rect(0f, 0f, 0f, 0f)
    private var _currentWidget: UIWidget? = null
    
    // Input
    private var _lastMousePos = Vector2(0f, 0f)
    private var _hoveredWidget: UIWidget? = null
    private var _focusedWidget: UIWidget? = null
    
    // Events
    internal val _uiEventChannel = Channel<UIEvent>(100)
    val uiEvents: ReceiveChannel<UIEvent> = _uiEventChannel
    
    // Style
    var defaultFont: BitmapFont? = null
        set(value) {
            field = value
            _defaultFont = value
        }
    
    var defaultFontScale = 1f
    var defaultFontColor = Color.WHITE
    
    fun initialize() {
        _spriteBatch = SpriteBatch()
        _shapeRenderer = ShapeRenderer()
        _stage = Stage()
        _rootTable = Table().apply { setFillParent(true) }
        _stage!!.addActor(_rootTable!!)
        
        // Create default skin
        createDefaultSkin()
        
        // Set input processor (will be chained with game input)
        // Gdx.input.inputProcessor = _stage  // Don't override game input
    }
    
    private fun createDefaultSkin() {
        _skin = Skin()
        
        // Create default font if not set
        if (_defaultFont == null) {
            _defaultFont = BitmapFont()
            _defaultFont!!.getData().setScale(defaultFontScale)
        }
        
        _skin!!.add("default-font", _defaultFont!!, BitmapFont::class.java)
        
        // Default styles
        _skin!!.add("white", RenderManager.whiteTexture)
    }
    
    fun resize(width: Int, height: Int) {
        _stage?.viewport?.update(width, height, true)
    }
    
    fun update(deltaTime: Float) {
        // Update stage
        _stage?.act(deltaTime)
        
        // Update immediate mode widgets
        if (_immediateMode) {
            for (widget in _immediateWidgets) {
                widget.update(deltaTime)
            }
        }
        
        // Handle input for immediate mode
        handleImmediateInput()
    }
    
    fun render(deltaTime: Float) {
        // Render stage (retained mode)
        _stage?.draw()
        
        // Render immediate mode widgets
        if (_immediateMode) {
            _spriteBatch!!.begin()
            for (widget in _immediateWidgets) {
                widget.draw(_spriteBatch!!)
            }
            _spriteBatch!!.end()
            
            // Debug bounds
            if (Debug.enabled) {
                _shapeRenderer!!.setProjectionMatrix(_stage!!.camera.combined)
                _shapeRenderer!!.begin(ShapeRenderer.ShapeType.Line)
                for (widget in _immediateWidgets) {
                    if (widget.showDebugBounds) {
                        val bounds = widget.bounds
                        _shapeRenderer!!.setColor(GdxColor.GREEN)
                        _shapeRenderer!!.rect(bounds.x, bounds.y, bounds.width, bounds.height)
                    }
                }
                _shapeRenderer!!.end()
            }
        }
    }
    
    fun dispose() {
        _stage?.dispose()
        _skin?.dispose()
        _spriteBatch?.dispose()
        _shapeRenderer?.dispose()
        _defaultFont?.dispose()
        _uiEventChannel.close()
    }
    
    // ========================================================================
    // Retained Mode (Scene2D)
    // ========================================================================
    
    val stage: Stage get() = _stage!!
    val skin: Skin get() = _skin!!
    val rootTable: Table get() = _rootTable!!
    
    fun addActor(actor: com.badlogic.gdx.scenes.scene2d.Actor) {
        _stage!!.addActor(actor)
    }
    
    fun removeActor(actor: com.badlogic.gdx.scenes.scene2d.Actor) {
        actor.remove()
    }
    
    fun clear() {
        _stage?.clear()
        _rootTable?.clear()
    }
    
    // ========================================================================
    // Immediate Mode UI
    // ========================================================================
    
    fun beginImmediate(layoutRect: Rect = Rect(0f, 0f, Gdx.graphics.width.toFloat(), Gdx.graphics.height.toFloat())) {
        _immediateMode = true
        _layoutRect = layoutRect
        _immediateWidgets.clear()
        _currentWidget = null
    }
    
    fun endImmediate() {
        _immediateMode = false
        _immediateWidgets.clear()
        _currentWidget = null
    }
    
    private fun addWidget(widget: UIWidget): UIWidget {
        _immediateWidgets.add(widget)
        _currentWidget = widget
        return widget
    }
    
    // Layout helpers
    fun area(rect: Rect): UILayoutScope = UILayoutScope(this, rect)
    
    fun horizontal(rect: Rect? = null, spacing: Float = 0f, padding: Float = 0f): UILayoutScope {
        val r = rect ?: nextHorizontalRect()
        return UILayoutScope(this, r, LayoutDirection.Horizontal, spacing, padding)
    }
    
    fun vertical(rect: Rect? = null, spacing: Float = 0f, padding: Float = 0f): UILayoutScope {
        val r = rect ?: nextVerticalRect()
        return UILayoutScope(this, r, LayoutDirection.Vertical, spacing, padding)
    }
    
    private fun nextHorizontalRect(): Rect {
        // Simple layout - stack horizontally
        return Rect(_layoutRect.x, _layoutRect.y, 100f, 30f)
    }
    
    private fun nextVerticalRect(): Rect {
        return Rect(_layoutRect.x, _layoutRect.y, 100f, 30f)
    }
    
    // Widgets
    @Suppress("UNUSED_PARAMETER")
    fun label(text: String, style: LabelStyle = LabelStyle()): UIWidget {
        return addWidget(UILabel(text, style))
    }
    
    @Suppress("UNUSED_PARAMETER")
    fun button(text: String, style: ButtonStyle = ButtonStyle(), onClick: (() -> Unit)? = null): UIWidget {
        val btn = UIButton(text, style)
        onClick?.let { btn.onClickHandler = it }
        return addWidget(btn)
    }
    
    @Suppress("UNUSED_PARAMETER")
    fun toggle(text: String, isOn: Boolean, style: ToggleStyle = ToggleStyle(), onChange: ((Boolean) -> Unit)? = null): UIWidget {
        val tgl = UIToggle(text, isOn, style)
        onChange?.let { tgl.onChange = it }
        return addWidget(tgl)
    }
    
    @Suppress("UNUSED_PARAMETER")
    fun slider(value: Float, min: Float = 0f, max: Float = 1f, style: SliderStyle = SliderStyle(), onChange: ((Float) -> Unit)? = null): UIWidget {
        val sld = UISlider(value, min, max, style)
        onChange?.let { sld.onChange = it }
        return addWidget(sld)
    }
    
    @Suppress("UNUSED_PARAMETER")
    fun textField(text: String, style: TextFieldStyle = TextFieldStyle(), onChange: ((String) -> Unit)? = null): UIWidget {
        val tf = UITextField(text, style)
        onChange?.let { tf.onChange = it }
        return addWidget(tf)
    }
    
    @Suppress("UNUSED_PARAMETER")
    fun progressBar(value: Float, min: Float = 0f, max: Float = 1f, style: ProgressBarStyle = ProgressBarStyle()): UIWidget {
        return addWidget(UIProgressBar(value, min, max, style))
    }
    
    @Suppress("UNUSED_PARAMETER")
    fun image(texture: com.k2dengine.rendering.Texture, style: ImageStyle = ImageStyle()): UIWidget {
        return addWidget(UIImage(texture, style))
    }
    
    @Suppress("UNUSED_PARAMETER")
    fun box(style: BoxStyle = BoxStyle(), content: (UILayoutScope) -> Unit): UIWidget {
        val box = UIBox(style)
        val prevRect = _layoutRect
        _layoutRect = box.contentRect
        content(UILayoutScope(this, box.contentRect))
        _layoutRect = prevRect
        return addWidget(box)
    }
    
    @Suppress("UNUSED_PARAMETER")
    fun scrollView(rect: Rect? = null, style: ScrollViewStyle = ScrollViewStyle(), content: (UILayoutScope) -> Unit): UIWidget {
        val scroll = UIScrollView(rect ?: _layoutRect, style)
        val prevRect = _layoutRect
        _layoutRect = scroll.contentRect
        content(UILayoutScope(this, scroll.contentRect))
        _layoutRect = prevRect
        return addWidget(scroll)
    }
    
    // Spacing
    fun space(amount: Float) {
        // Add invisible widget for spacing
        addWidget(UISpace(amount))
    }
    
    fun flexibleSpace() {
        addWidget(UIFlexibleSpace())
    }
    
    // Input handling for immediate mode
    private fun handleImmediateInput() {
        val mousePos = Vector2(Gdx.input.x.toFloat(), Gdx.graphics.height - Gdx.input.y.toFloat())
        _lastMousePos = mousePos
        
        // Find hovered widget
        var newHovered: UIWidget? = null
        for (widget in _immediateWidgets.reversed()) {
            if (widget.bounds.contains(mousePos) && widget.enabled) {
                newHovered = widget
                break
            }
        }
        
        if (newHovered != _hoveredWidget) {
            _hoveredWidget?.onHoverExit()
            _hoveredWidget = newHovered
            _hoveredWidget?.onHoverEnter()
        }
        
        // Click handling
        if (Gdx.input.justTouched()) {
            _hoveredWidget?.onClick()
            _focusedWidget = _hoveredWidget
        }
        
        if (Gdx.input.isButtonPressed(0)) {
            _focusedWidget?.onDrag(mousePos - _lastMousePos)
        } else {
            _focusedWidget = null
        }
    }
}

/**
 * Base UI widget.
 */
abstract class UIWidget(
    var bounds: com.k2dengine.math.Rect = com.k2dengine.math.Rect.ZERO,
    var enabled: Boolean = true,
    var visible: Boolean = true,
    var showDebugBounds: Boolean = false
) {
    /** Optional click callback (equivalent to overriding [onClick]). */
    var onClickHandler: (() -> Unit)? = null

    open fun onClick() {
        onClickHandler?.invoke()
    }

    open fun onHoverEnter() {}

    open fun onHoverExit() {}

    open fun onDrag(delta: com.k2dengine.math.Vector2) {}

    abstract fun update(deltaTime: Float)
    abstract fun draw(batch: com.badlogic.gdx.graphics.g2d.SpriteBatch)
    
    fun contains(point: com.k2dengine.math.Vector2): Boolean = bounds.contains(point)
}

/**
 * Layout scope for immediate mode.
 */
class UILayoutScope(
    private val manager: UIManager,
    val rect: com.k2dengine.math.Rect,
    val direction: LayoutDirection = LayoutDirection.Vertical,
    val spacing: Float = 0f,
    val padding: Float = 0f
) {
    private var _currentPos = Vector2(rect.x + padding, rect.y + rect.height - padding)
    private var _maxSize = Vector2(0f, 0f)
    
    val contentRect: com.k2dengine.math.Rect
        get() = com.k2dengine.math.Rect(
            rect.x + padding, rect.y + padding,
            rect.width - padding * 2, rect.height - padding * 2
        )
    
    fun nextRect(size: Vector2): com.k2dengine.math.Rect {
        val r = when (direction) {
            LayoutDirection.Horizontal -> com.k2dengine.math.Rect(_currentPos.x, _currentPos.y - size.y, size.x, size.y)
            LayoutDirection.Vertical -> com.k2dengine.math.Rect(_currentPos.x, _currentPos.y - size.y, size.x, size.y)
            LayoutDirection.Grid -> com.k2dengine.math.Rect(_currentPos.x, _currentPos.y - size.y, size.x, size.y)
        }
        
        _maxSize.x = max(_maxSize.x, _currentPos.x + size.x)
        _maxSize.y = max(_maxSize.y, rect.height - _currentPos.y + size.y)
        
        when (direction) {
            LayoutDirection.Horizontal -> _currentPos.x += size.x + spacing
            LayoutDirection.Vertical -> _currentPos.y -= size.y + spacing
            LayoutDirection.Grid -> { /* TODO */ }
        }
        
        return r
    }
    
    // Delegate to manager
    fun label(text: String, style: LabelStyle = LabelStyle()) = manager.label(text, style).apply { bounds = nextRect(Vector2(100f, 30f)) }
    fun button(text: String, style: ButtonStyle = ButtonStyle(), onClick: (() -> Unit)? = null) = manager.button(text, style, onClick).apply { bounds = nextRect(Vector2(100f, 30f)) }
    fun toggle(text: String, isOn: Boolean, style: ToggleStyle = ToggleStyle(), onChange: ((Boolean) -> Unit)? = null) = manager.toggle(text, isOn, style, onChange).apply { bounds = nextRect(Vector2(100f, 30f)) }
    fun slider(value: Float, min: Float = 0f, max: Float = 1f, style: SliderStyle = SliderStyle(), onChange: ((Float) -> Unit)? = null) = manager.slider(value, min, max, style, onChange).apply { bounds = nextRect(Vector2(200f, 30f)) }
    fun textField(text: String, style: TextFieldStyle = TextFieldStyle(), onChange: ((String) -> Unit)? = null) = manager.textField(text, style, onChange).apply { bounds = nextRect(Vector2(200f, 30f)) }
    fun progressBar(value: Float, min: Float = 0f, max: Float = 1f, style: ProgressBarStyle = ProgressBarStyle()) = manager.progressBar(value, min, max, style).apply { bounds = nextRect(Vector2(200f, 30f)) }
    fun image(texture: com.k2dengine.rendering.Texture, style: ImageStyle = ImageStyle()) = manager.image(texture, style).apply { bounds = nextRect(Vector2(64f, 64f)) }
    fun space(amount: Float) = manager.space(amount)
    fun flexibleSpace() = manager.flexibleSpace()
}

/**
 * Layout direction.
 */
enum class LayoutDirection { Horizontal, Vertical, Grid }

// ============================================================================
// Concrete Widgets
// ============================================================================

class UILabel(
    text: String,
    val style: LabelStyle
) : UIWidget() {
    
    var text: String = text
    val glyphLayout = GlyphLayout()
    
    init {
        val font = style.font ?: Engine.instance?.uiManager?.defaultFont ?: BitmapFont()
        glyphLayout.setText(font, text)
        bounds = com.k2dengine.math.Rect(0f, 0f, glyphLayout.width, glyphLayout.height)
    }
    
    override fun update(deltaTime: Float) {}
    
    override fun draw(batch: SpriteBatch) {
        if (!visible) return
        val font = style.font ?: Engine.instance?.uiManager?.defaultFont ?: BitmapFont()
        font.color = style.color.toGdx()
        font.draw(batch, text, bounds.x, bounds.y + glyphLayout.height)
    }
}

data class LabelStyle(
    var font: BitmapFont? = null,
    var color: Color = Color.WHITE,
    var alignment: Int = com.badlogic.gdx.utils.Align.left
)

class UIButton(
    text: String,
    val style: ButtonStyle
) : UIWidget() {
    
    var text: String = text
    var pressed = false
    val glyphLayout = GlyphLayout()
    
    init {
        val font = style.font ?: Engine.instance?.uiManager?.defaultFont ?: BitmapFont()
        glyphLayout.setText(font, text)
        bounds = com.k2dengine.math.Rect(0f, 0f, max(glyphLayout.width + 20f, 80f), max(glyphLayout.height + 10f, 30f))
    }
    
    override fun onClick() {
        if (!enabled) return
        pressed = true
        onClickHandler?.invoke()
    }

    override fun update(deltaTime: Float) {
        if (!Gdx.input.isButtonPressed(0)) pressed = false
    }

    override fun draw(batch: SpriteBatch) {
        if (!visible) return
        
        val font = style.font ?: Engine.instance?.uiManager?.defaultFont ?: BitmapFont()
        val color = if (pressed) style.pressedColor else if (bounds.contains(Engine.instance?.inputManager?.mousePosition!!)) style.hoverColor else style.normalColor
        
        // Draw background
        // TODO: Draw button background
        
        // Draw text
        font.color = color.toGdx()
        font.draw(batch, text, bounds.x + (bounds.width - glyphLayout.width) * 0.5f, bounds.y + bounds.height * 0.5f + glyphLayout.height * 0.5f)
    }
}

data class ButtonStyle(
    var font: BitmapFont? = null,
    var normalColor: Color = Color.WHITE,
    var hoverColor: Color = Color.YELLOW,
    var pressedColor: Color = Color.CYAN,
    var disabledColor: Color = Color.GRAY
)

class UIToggle(
    text: String,
    var isOn: Boolean,
    val style: ToggleStyle
) : UIWidget() {
    
    var text: String = text
    var onChange: ((Boolean) -> Unit)? = null
    val glyphLayout = GlyphLayout()
    
    init {
        val font = style.font ?: Engine.instance?.uiManager?.defaultFont ?: BitmapFont()
        glyphLayout.setText(font, text)
        bounds = com.k2dengine.math.Rect(0f, 0f, glyphLayout.width + 40f, max(glyphLayout.height + 10f, 30f))
    }
    
    override fun onClick() {
        isOn = !isOn
        onChange?.invoke(isOn)
        Engine.instance?.uiManager?._uiEventChannel?.trySend(UIEvent.ToggleChanged(this, isOn))
    }
    
    override fun update(deltaTime: Float) {}
    
    override fun draw(batch: SpriteBatch) {
        if (!visible) return
        val font = style.font ?: Engine.instance?.uiManager?.defaultFont ?: BitmapFont()
        val color = if (isOn) style.onColor else style.offColor
        font.color = color.toGdx()
        
        // Draw toggle background
        // TODO
        
        // Draw text
        font.draw(batch, text, bounds.x + 30f, bounds.y + bounds.height * 0.5f + glyphLayout.height * 0.5f)
    }
}

data class ToggleStyle(
    var font: BitmapFont? = null,
    var onColor: Color = Color.GREEN,
    var offColor: Color = Color.WHITE
)

class UISlider(
    var value: Float,
    val min: Float,
    val max: Float,
    val style: SliderStyle
) : UIWidget() {
    
    var onChange: ((Float) -> Unit)? = null
    private var _dragging = false
    
    init {
        bounds = com.k2dengine.math.Rect(0f, 0f, 200f, 30f)
        value = value.coerceIn(min, max)
    }
    
    override fun onDrag(delta: Vector2) {
        if (bounds.contains(Engine.instance?.inputManager?.mousePosition!!)) {
            _dragging = true
        }
        if (_dragging) {
            val t = ((Engine.instance?.inputManager?.mousePosition!!.x - bounds.x) / bounds.width).coerceIn(0f, 1f)
            value = min + (max - min) * t
            onChange?.invoke(value)
        }
    }
    
    override fun update(deltaTime: Float) {
        if (!Gdx.input.isButtonPressed(0)) _dragging = false
    }
    
    override fun draw(batch: SpriteBatch) {
        if (!visible) return
        // Draw track and thumb
        // TODO
    }
}

data class SliderStyle(
    var trackColor: Color = Color.GRAY,
    var thumbColor: Color = Color.WHITE,
    var trackHeight: Float = 4f,
    var thumbSize: Float = 16f
)

class UITextField(
    var text: String,
    val style: TextFieldStyle
) : UIWidget() {
    
    var onChange: ((String) -> Unit)? = null
    private var _focused = false
    private var _cursorPos = text.length
    
    init {
        bounds = com.k2dengine.math.Rect(0f, 0f, 200f, 30f)
    }
    
    override fun onClick() {
        _focused = true
        Gdx.input.getTextInput(object : com.badlogic.gdx.Input.TextInputListener {
            override fun input(text: String) {
                this@UITextField.text = text
                onChange?.invoke(text)
                _focused = false
            }
            override fun canceled() { _focused = false }
        }, "", text, "")
    }
    
    override fun update(deltaTime: Float) {}
    
    override fun draw(batch: SpriteBatch) {
        if (!visible) return
        val font = style.font ?: Engine.instance?.uiManager?.defaultFont ?: BitmapFont()
        font.color = style.color.toGdx()
        
        // Draw background
        // TODO
        
        // Draw text
        font.draw(batch, text, bounds.x + 5f, bounds.y + bounds.height * 0.5f + 5f)
        
        // Draw cursor
        if (_focused) {
            // TODO
        }
    }
}

data class TextFieldStyle(
    var font: BitmapFont? = null,
    var color: Color = Color.WHITE,
    var backgroundColor: Color = Color.DARK_GRAY,
    var cursorColor: Color = Color.WHITE
)

class UIProgressBar(
    var value: Float,
    val min: Float,
    val max: Float,
    val style: ProgressBarStyle
) : UIWidget() {
    
    init {
        bounds = com.k2dengine.math.Rect(0f, 0f, 200f, 20f)
        value = value.coerceIn(min, max)
    }
    
    override fun update(deltaTime: Float) {}
    
    override fun draw(batch: SpriteBatch) {
        if (!visible) return
        val t = (value - min) / (max - min)
        // Draw background and fill
        // TODO
    }
}

data class ProgressBarStyle(
    var backgroundColor: Color = Color.DARK_GRAY,
    var fillColor: Color = Color.GREEN,
    var borderColor: Color = Color.WHITE
)

class UIImage(
    val texture: com.k2dengine.rendering.Texture,
    val style: ImageStyle
) : UIWidget() {
    
    init {
        bounds = com.k2dengine.math.Rect(0f, 0f, texture.width.toFloat(), texture.height.toFloat())
    }
    
    override fun update(deltaTime: Float) {}
    
    override fun draw(batch: SpriteBatch) {
        if (!visible) return
        batch.draw(texture.gdxTexture, bounds.x, bounds.y, bounds.width, bounds.height)
    }
}

data class ImageStyle(
    var tint: Color = Color.WHITE,
    var scale: Float = 1f
)

class UIBox(
    val style: BoxStyle
) : UIWidget() {
    
    val contentRect: com.k2dengine.math.Rect
        get() = com.k2dengine.math.Rect(
            bounds.x + style.padding, bounds.y + style.padding,
            bounds.width - style.padding * 2, bounds.height - style.padding * 2
        )
    
    override fun update(deltaTime: Float) {}
    
    override fun draw(batch: SpriteBatch) {
        if (!visible) return
        // Draw box background
        // TODO
    }
}

data class BoxStyle(
    var backgroundColor: Color = Color.DARK_GRAY,
    var borderColor: Color = Color.WHITE,
    var borderWidth: Float = 1f,
    var padding: Float = 5f,
    var cornerRadius: Float = 0f
)

class UIScrollView(
    rect: com.k2dengine.math.Rect,
    val style: ScrollViewStyle
) : UIWidget(rect) {
    
    var scrollPosition = Vector2(0f, 0f)
    val contentRect: com.k2dengine.math.Rect
        get() = com.k2dengine.math.Rect(0f, 0f, bounds.width, bounds.height * 2) // Virtual content size
    
    override fun update(deltaTime: Float) {
        // Handle scroll input
    }
    
    override fun draw(batch: SpriteBatch) {
        if (!visible) return
        // Draw scroll view with clipping
        // TODO
    }
}

data class ScrollViewStyle(
    var backgroundColor: Color = Color.TRANSPARENT,
    var scrollbarColor: Color = Color.GRAY,
    var scrollbarWidth: Float = 8f
)

class UISpace(val amount: Float) : UIWidget() {
    override fun update(deltaTime: Float) {}
    override fun draw(batch: SpriteBatch) {}
}

class UIFlexibleSpace : UIWidget() {
    override fun update(deltaTime: Float) {}
    override fun draw(batch: SpriteBatch) {}
}

// ============================================================================
// UI Events
// ============================================================================

sealed class UIEvent {
    data class Click(val widget: UIWidget) : UIEvent()
    data class HoverEnter(val widget: UIWidget) : UIEvent()
    data class HoverExit(val widget: UIWidget) : UIEvent()
    data class ToggleChanged(val widget: UIToggle, val isOn: Boolean) : UIEvent()
    data class SliderChanged(val widget: UISlider, val value: Float) : UIEvent()
    data class TextChanged(val widget: UITextField, val text: String) : UIEvent()
    data class FocusGained(val widget: UIWidget) : UIEvent()
    data class FocusLost(val widget: UIWidget) : UIEvent()
}
