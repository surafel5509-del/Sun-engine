plugins {
    id("org.jetbrains.kotlin.jvm") version "2.0.0"
    id("com.github.ben-manes.versions") version "0.53.0"
}

group = "com.k2dengine"
version = "1.0.0-SNAPSHOT"

repositories {
    mavenCentral()
    maven { url = uri("https://oss.sonatype.org/content/repositories/snapshots/") }
}

dependencies {
    // LibGDX core
    implementation("com.badlogicgames.gdx:gdx:1.13.0")
    
    // Box2D physics
    implementation("com.badlogicgames.gdx:gdx-box2d:1.13.0")
    
    // FreeType font support
    implementation("com.badlogicgames.gdx:gdx-freetype:1.13.0")
    
    // Kotlin stdlib
    implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk8:2.0.0")
    
    // Coroutines for async/scripting
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    
    // Logging
    implementation("org.slf4j:slf4j-api:2.0.13")
    
    // JSON for data-driven content
    implementation("com.google.code.gson:gson:2.10.1")
    
    // Testing
    testImplementation("org.jetbrains.kotlin:kotlin-test:2.0.0")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit:2.0.0")
    testImplementation("org.mockito:mockito-core:5.11.0")
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.1.0")
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-Xopt-in=kotlin.RequiresOptIn",
            "-Xopt-in=kotlinx.coroutines.ExperimentalCoroutinesApi"
        )
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}