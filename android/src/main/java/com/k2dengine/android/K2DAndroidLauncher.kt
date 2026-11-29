package com.k2dengine.android

import android.os.Bundle
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.k2dengine.Debug
import com.k2dengine.K2DEngine
import com.k2dengine.game.ExampleGame

/**
 * Android entry point. Starts the engine with the bundled example game.
 */
class K2DAndroidLauncher : AndroidApplication() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Core has no generated BuildConfig, so the host forwards its own flag.
        Debug.enabled = BuildConfig.DEBUG

        // Conservative defaults: GLES 2.0 and no MSAA, so the surface is
        // created on every device and emulator (GLES3/4x MSAA can fail).
        val config = AndroidApplicationConfiguration().apply {
            useGL30 = false
            useImmersiveMode = true
            useWakelock = true
            useAccelerometer = false
            useCompass = false
            numSamples = 0
            r = 8
            g = 8
            b = 8
            a = 8
            depth = 16
            stencil = 0
        }

        val engine = K2DEngine.Builder()
            .setGame(ExampleGame())
            .build()

        initialize(engine, config)
    }
}
