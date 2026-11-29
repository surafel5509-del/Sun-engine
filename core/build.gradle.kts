plugins {
    alias(libs.plugins.kotlin.jvm)
}

group = "com.k2dengine"
version = "1.0.0-SNAPSHOT"

dependencies {
    // LibGDX core
    implementation(libs.gdx)

    // Box2D physics
    implementation(libs.gdx.box2d)

    // FreeType font support
    implementation(libs.gdx.freetype)

    // Kotlin stdlib
    implementation(libs.kotlin.stdlib)

    // Coroutines for async/scripting
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    // Logging
    implementation(libs.slf4j.api)

    // JSON for data-driven content
    implementation(libs.gson)

    // Testing
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.mockito.core)
    testImplementation(libs.mockito.kotlin)
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-Xjvm-default=all",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi"
        )
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}
