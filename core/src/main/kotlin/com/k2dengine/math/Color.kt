package com.k2dengine.math

import com.badlogic.gdx.graphics.Color as GdxColor
import kotlin.math.roundToInt
import kotlin.math.min
import kotlin.math.max
import kotlin.math.*

/**
 * Color representation with RGBA components (0-1 range) and utility functions.
 */
data class Color(
    var r: Float = 1f,
    var g: Float = 1f,
    var b: Float = 1f,
    var a: Float = 1f
) {
    
    companion object {
        // Factory getters: Color is mutable (data class with var channels), so a
        // shared instance would be corrupted by any `color.r = ...`.
        val WHITE: Color get() = Color(1f, 1f, 1f, 1f)
        val BLACK: Color get() = Color(0f, 0f, 0f, 1f)
        val TRANSPARENT: Color get() = Color(0f, 0f, 0f, 0f)
        val RED: Color get() = Color(1f, 0f, 0f, 1f)
        val GREEN: Color get() = Color(0f, 1f, 0f, 1f)
        val BLUE: Color get() = Color(0f, 0f, 1f, 1f)
        val YELLOW: Color get() = Color(1f, 1f, 0f, 1f)
        val CYAN: Color get() = Color(0f, 1f, 1f, 1f)
        val MAGENTA: Color get() = Color(1f, 0f, 1f, 1f)
        val GRAY: Color get() = Color(0.5f, 0.5f, 0.5f, 1f)
        val LIGHT_GRAY: Color get() = Color(0.75f, 0.75f, 0.75f, 1f)
        val DARK_GRAY: Color get() = Color(0.25f, 0.25f, 0.25f, 1f)
        val ORANGE: Color get() = Color(1f, 0.65f, 0f, 1f)
        val PINK: Color get() = Color(1f, 0.75f, 0.8f, 1f)
        val PURPLE: Color get() = Color(0.5f, 0f, 0.5f, 1f)
        val BROWN: Color get() = Color(0.6f, 0.4f, 0.2f, 1f)
    }
        
        fun fromHex(hex: String): Color {
            var cleanHex = hex.replace("#", "")
            if (cleanHex.length == 6) cleanHex += "FF"
            val value = cleanHex.toLong(16)
            return Color(
                ((value shr 24) and 0xFFL).toFloat() / 255f,
                ((value shr 16) and 0xFFL).toFloat() / 255f,
                ((value shr 8) and 0xFFL).toFloat() / 255f,
                (value and 0xFFL).toFloat() / 255f
            )
        }
        
        fun fromRgb(r: Int, g: Int, b: Int, a: Int = 255): Color = Color(
            r / 255f, g / 255f, b / 255f, a / 255f
        )
        
        fun hsv(h: Float, s: Float, v: Float, a: Float = 1f): Color {
            val c = v * s
            val x = c * (1 - abs((h / 60f) % 2 - 1))
            val m = v - c
            return when {
                h < 60 -> Color(c + m, x + m, m, a)
                h < 120 -> Color(x + m, c + m, m, a)
                h < 180 -> Color(m, c + m, x + m, a)
                h < 240 -> Color(m, x + m, c + m, a)
                h < 300 -> Color(x + m, m, c + m, a)
                else -> Color(c + m, m, x + m, a)
            }
        }
    }
    
    constructor(c: Color) : this(c.r, c.g, c.b, c.a)
    constructor(gdx: GdxColor) : this(gdx.r, gdx.g, gdx.b, gdx.a)
    constructor(hex: String) : this(fromHex(hex))
    constructor(rgb: Int, a: Float = 1f) : this(
        ((rgb shr 16) and 0xFF) / 255f,
        ((rgb shr 8) and 0xFF) / 255f,
        (rgb and 0xFF) / 255f,
        a
    )
    
    // Properties
    val rgba8888: Int get() = 
        (r * 255).roundToInt() shl 24 or
        (g * 255).roundToInt() shl 16 or
        (b * 255).roundToInt() shl 8 or
        (a * 255).roundToInt()
    
    val argb8888: Int get() = 
        (a * 255).roundToInt() shl 24 or
        (r * 255).roundToInt() shl 16 or
        (g * 255).roundToInt() shl 8 or
        (b * 255).roundToInt()
    
    val rgb: Int get() = 
        (r * 255).roundToInt() shl 16 or
        (g * 255).roundToInt() shl 8 or
        (b * 255).roundToInt()
    
    // Conversion
    fun toGdx(): GdxColor = GdxColor(r, g, b, a)
    fun copy(): Color = Color(this)
    
    // Mutating
    fun set(r: Float, g: Float, b: Float, a: Float = this.a): Color {
        this.r = r; this.g = g; this.b = b; this.a = a
        return this
    }
    fun set(other: Color): Color { r = other.r; g = other.g; b = other.b; a = other.a; return this }
    fun setHex(hex: String): Color { val c = fromHex(hex); r = c.r; g = c.g; b = c.b; a = c.a; return this }
    
    // Clamping
    fun clamp(): Color {
        r = r.coerceIn(0f, 1f)
        g = g.coerceIn(0f, 1f)
        b = b.coerceIn(0f, 1f)
        a = a.coerceIn(0f, 1f)
        return this
    }
    
    // Lerp
    fun lerp(target: Color, t: Float): Color {
        val clampedT = t.coerceIn(0f, 1f)
        r += (target.r - r) * clampedT
        g += (target.g - g) * clampedT
        b += (target.b - b) * clampedT
        a += (target.a - a) * clampedT
        return this
    }
    fun lerped(target: Color, t: Float): Color = copy().lerp(target, t)
    
    // Operations
    fun mul(scalar: Float): Color { r *= scalar; g *= scalar; b *= scalar; a *= scalar; return this }
    fun mul(other: Color): Color { r *= other.r; g *= other.g; b *= other.b; a *= other.a; return this }
    fun multiplied(scalar: Float): Color = copy().mul(scalar)
    fun multiplied(other: Color): Color = copy().mul(other)
    
    fun add(other: Color): Color { r += other.r; g += other.g; b += other.b; a += other.a; return clamp() }
    fun added(other: Color): Color = copy().add(other)
    
    // Premultiplied alpha
    fun toPremultiplied(): Color = Color(r * a, g * a, b * a, a)
    fun fromPremultiplied(): Color = if (a > 0f) Color(r / a, g / a, b / a, a) else Color(0f, 0f, 0f, 0f)
    
    // Grayscale
    val luminance: Float get() = 0.2126f * r + 0.7152f * g + 0.0722f * b
    fun toGrayscale(): Color = Color(luminance, luminance, luminance, a)
    
    override fun toString(): String = String.format("#%02X%02X%02X%02X", 
        (r * 255).roundToInt(), (g * 255).roundToInt(), (b * 255).roundToInt(), (a * 255).roundToInt())
}
