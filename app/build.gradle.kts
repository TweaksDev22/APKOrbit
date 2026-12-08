import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// AGP 9 has Kotlin built in: applying org.jetbrains.kotlin.android here is an error.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
    }
}

android {
    namespace = "com.apkorbit.store"
    compileSdk = 37
    // Compose 1.13.1 (compose-bom 2026.12.00) requires compileSdk >= 37.1.
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.apkorbit.store"
        minSdk = 26
        targetSdk = 36
        versionCode = 38
        versionName = "0.21.0"
    }

    // One stable key for every build, so each new APK installs over the last one.
    // signing/ is not in git: keep a copy of it safe.
    val signingFile = rootProject.file("signing/apkorbit.keystore")
    signingConfigs {
        if (signingFile.exists()) {
            create("stable") {
                storeFile = signingFile
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        debug {
            signingConfigs.findByName("stable")?.let { signingConfig = it }
        }
        // The build to install: not debuggable, so Android runs it at full speed (debug builds
        // of Compose are several times slower). R8 removes unused code and resources only: no
        // optimization or renaming (0.16.0 with full R8 broke on phones; see proguard-rules.pro).
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("stable") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    // Only the languages APKOrbit is translated into; drops unused library translations.
    androidResources {
        localeFilters += listOf("en", "ar", "fr", "tr", "es")
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(libs.gplayapi)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.androidx.core.ktx)
    // Installs the baseline profiles (ours and the libraries') on sideloaded installs, where
    // Play's cloud profiles never arrive: faster first launch and smoother first scrolls.
    implementation(libs.androidx.profileinstaller)
    // Fold and hinge positions for foldable phones.
    implementation(libs.androidx.window)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.work)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.zxing.core)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}
