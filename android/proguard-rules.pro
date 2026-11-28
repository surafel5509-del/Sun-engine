# K2D Engine ProGuard Rules

# Keep LibGDX classes
-keep class com.badlogic.gdx.** { *; }
-keep interface com.badlogic.gdx.** { *; }

# Keep Box2D classes
-keep class com.badlogic.gdx.physics.box2d.** { *; }
-keep interface com.badlogic.gdx.physics.box2d.** { *; }

# Keep K2D Engine classes
-keep class com.k2dengine.** { *; }
-keep interface com.k2dengine.** { *; }

# Keep Kotlin coroutines
-keep class kotlinx.coroutines.** { *; }
-keep interface kotlinx.coroutines.** { *; }

# Keep Gson
-keep class com.google.gson.** { *; }
-keep interface com.google.gson.** { *; }

# Keep SLF4J
-keep class org.slf4j.** { *; }
-keep interface org.slf4j.** { *; }

# Keep annotations
-keepattributes *Annotation*
-keepattributes Signature
-keepattributes EnclosingMethod

# Keep native methods
-keepclasseswithmembernames class * {
    native <methods>;
}

# Keep JNI classes
-keep class com.badlogic.gdx.backends.android.AndroidGraphics { *; }
-keep class com.badlogic.gdx.backends.android.AndroidAudio { *; }
-keep class com.badlogic.gdx.backends.android.AndroidFileHandle { *; }
-keep class com.badlogic.gdx.backends.android.AndroidInput { *; }
-keep class com.badlogic.gdx.backends.android.AndroidNet { *; }
-keep class com.badlogic.gdx.backends.android.AndroidApplication { *; }
-keep class com.badlogic.gdx.backends.android.AndroidApplicationConfiguration { *; }

# Keep FreeType
-keep class com.badlogic.gdx.graphics.g2d.freetype.** { *; }

# Don't warn about missing classes
-dontwarn com.badlogic.gdx.**
-dontwarn kotlinx.coroutines.**
-dontwarn com.google.gson.**
-dontwarn org.slf4j.**