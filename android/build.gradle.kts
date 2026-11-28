plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android") version "2.0.0"
    id("com.github.ben-manes.versions") version "0.53.0"
}

android {
    namespace = "com.k2dengine.android"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.k2dengine.game"
        minSdk = 21
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            isDebuggable = true
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-Xopt-in=kotlin.RequiresOptIn",
            "-Xopt-in=kotlinx.coroutines.ExperimentalCoroutinesApi"
        )
    }

    packagingOptions {
        resources {
            excludes += listOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/license.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/notice.txt",
                "META-INF/ASL2.0"
            )
        }
        jniLibs {
            useLegacyPackaging = true
        }
    }
}

dependencies {
    implementation(project(":core"))
    
    // LibGDX Android backend
    implementation("com.badlogicgames.gdx:gdx-backend-android:1.13.0")
    implementation("com.badlogicgames.gdx:gdx-box2d-platform:1.13.0:natives-armeabi-v7a")
    implementation("com.badlogicgames.gdx:gdx-box2d-platform:1.13.0:natives-arm64-v8a")
    implementation("com.badlogicgames.gdx:gdx-box2d-platform:1.13.0:natives-x86")
    implementation("com.badlogicgames.gdx:gdx-box2d-platform:1.13.0:natives-x86_64")
    implementation("com.badlogicgames.gdx:gdx-freetype-platform:1.13.0:natives-armeabi-v7a")
    implementation("com.badlogicgames.gdx:gdx-freetype-platform:1.13.0:natives-arm64-v8a")
    implementation("com.badlogicgames.gdx:gdx-freetype-platform:1.13.0:natives-x86")
    implementation("com.badlogicgames.gdx:gdx-freetype-platform:1.13.0:natives-x86_64")
    
    // AndroidX
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.activity:activity-ktx:1.9.0")
}