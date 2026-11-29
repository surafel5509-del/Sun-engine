package com.k2dengine

/**
 * Global debug switches for the engine.
 *
 * Core is a plain JVM module, so it has no generated `BuildConfig`. The Android
 * launcher (or any host application) sets [enabled] at startup, e.g.
 *
 * ```
 * Debug.enabled = BuildConfig.DEBUG
 * ```
 */
object Debug {

    /** When true, the engine renders debug overlays and extra diagnostics. */
    @Volatile
    var enabled: Boolean = false

    /** Name of the engine, used in log tags. */
    const val TAG: String = "K2DEngine"
}
