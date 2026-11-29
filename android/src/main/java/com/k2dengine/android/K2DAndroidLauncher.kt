package com.k2dengine.android

import android.os.Bundle
import com.badlogic.gdx.backends.android.AndroidApplication
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration
import com.k2dengine.Debug
import com.k2dengine.K2DEngine
import com.k2dengine.game.ExampleGame

class K2DAndroidLauncher : AndroidApplication() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Core is a plain JVM module and has no BuildConfig, so the host app
        // forwards its own debug flag to the engine.
        Debug.enabled = BuildConfig.DEBUG

        
        val config = AndroidApplicationConfiguration().apply {
            useImmersiveMode = true
            useWakelock = true
            numSamples = 2 // MSAA
            r = 8
            g = 8
            b = 8
            a = 8
            depth = 16
            stencil = 8
            preferGL30 = true
            useGL30 = true
        }
        
        val engine = K2DEngine.Builder(this)
            .setGame(ExampleGame())
            .setConfig(config)
            .build()
        
        initialize(engine, config)
    }
}