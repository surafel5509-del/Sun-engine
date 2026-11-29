import org.gradle.api.artifacts.Configuration
import org.gradle.api.tasks.Sync
import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

/**
 * Release signing.
 *
 * CI provides the keystore through environment variables (see
 * `.github/workflows/android.yml`). Locally you can drop a `keystore.properties`
 * file in the repository root:
 *
 * ```
 * storeFile=/absolute/path/to/release.jks
 * storePassword=...
 * keyAlias=...
 * keyPassword=...
 * ```
 *
 * When no keystore is configured the release build falls back to the debug
 * signing key so that CI still produces an installable APK.
 */
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        FileInputStream(keystorePropertiesFile).use { load(it) }
    }
}

val releaseStoreFile: String? =
    System.getenv("KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
        ?: keystoreProperties.getProperty("storeFile")?.takeIf { it.isNotBlank() }

val releaseStorePassword: String? =
    System.getenv("KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
        ?: keystoreProperties.getProperty("storePassword")?.takeIf { it.isNotBlank() }

val releaseKeyAlias: String? =
    System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() }
        ?: keystoreProperties.getProperty("keyAlias")?.takeIf { it.isNotBlank() }

val releaseKeyPassword: String? =
    System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() }
        ?: keystoreProperties.getProperty("keyPassword")?.takeIf { it.isNotBlank() }

val hasReleaseSigning = releaseStoreFile != null &&
    releaseStorePassword != null &&
    releaseKeyAlias != null &&
    releaseKeyPassword != null

// Allow CI to stamp builds: -PversionCode=… -PversionName=…
val appVersionCode: Int = (project.findProperty("versionCode") as String?)?.toIntOrNull() ?: 1
val appVersionName: String = (project.findProperty("versionName") as String?) ?: "1.0.0"

// ---------------------------------------------------------------------------
// Native libraries (.so)
//
// libGDX publishes the Android native libraries as `natives-<abi>` JAR
// artifacts. Android Gradle Plugin only packages .so files that live in an
// AAR's jni/ folder or in a jniLibs source directory - plain JAR contents are
// ignored - so we extract them into build/generated/jniLibs and register that
// folder as a jniLibs source. Without this the app crashes on startup with
// "UnsatisfiedLinkError: dlopen failed: library \"libgdx.so\" not found".
// ---------------------------------------------------------------------------
val androidAbis = listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
val gdxVersion = libs.versions.gdx.get()

val natives: Configuration by configurations.creating

dependencies {
    androidAbis.forEach { abi ->
        add(natives.name, "com.badlogicgames.gdx:gdx-platform:$gdxVersion:natives-$abi")
        add(natives.name, "com.badlogicgames.gdx:gdx-box2d-platform:$gdxVersion:natives-$abi")
        add(natives.name, "com.badlogicgames.gdx:gdx-freetype-platform:$gdxVersion:natives-$abi")
    }
}

val jniLibsDir = layout.buildDirectory.dir("generated/jniLibs")

val syncJniLibs = tasks.register<Sync>("syncJniLibs") {
    description = "Extracts libGDX native libraries into a jniLibs folder."
    into(jniLibsDir)
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    androidAbis.forEach { abi ->
        // Exact suffix match: "natives-x86" must not also match "natives-x86_64"
        val classifier = "-natives-$abi.jar"
        from(natives.filter { it.name.endsWith(classifier) }.map { zipTree(it) }) {
            include("**/*.so")
            eachFile { path = "$abi/${file.name}" }
            includeEmptyDirs = false
        }
    }
}

tasks.named("preBuild") { dependsOn(syncJniLibs) }

// Make sure the natives are on disk before AGP merges them into the APK
tasks.matching { it.name.startsWith("merge") && it.name.contains("NativeLibs") }
    .configureEach { dependsOn(syncJniLibs) }

android {
    namespace = "com.k2dengine.android"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.k2dengine.game"
        minSdk = 21
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            isDebuggable = true
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        getByName("release") {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                // Unsigned release builds cannot be installed on a device, so fall
                // back to the debug key when no release keystore is available.
                signingConfigs.getByName("debug")
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi"
        )
    }

    sourceSets["main"].jniLibs.srcDir(jniLibsDir)

    packaging {
        resources {
            excludes += listOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/license.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/notice.txt",
                "META-INF/*.kotlin_module"
            )
        }
        jniLibs {
            useLegacyPackaging = true
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(project(":core"))

    // LibGDX core + Android backend (the AAR also ships the .so files for every ABI)
    implementation(libs.gdx)
    implementation(libs.gdx.box2d)
    implementation(libs.gdx.freetype)
    implementation("com.badlogicgames.gdx:gdx-backend-android:${libs.versions.gdx.get()}")

    // AndroidX
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity.ktx)
}
