plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "io.github.sonothamin.freeken"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.sonothamin.freeken"
        minSdk = 29
        targetSdk = 36
        versionCode = 3
        versionName = "0.3.0"

        // Shown under Settings, About. CI provides these; local builds say "local".
        val commit = System.getenv("GITHUB_SHA")?.take(7) ?: "local"
        val run = System.getenv("GITHUB_RUN_NUMBER") ?: "local"
        buildConfigField("String", "GIT_SHA", "\"$commit\"")
        buildConfigField("String", "CI_RUN", "\"$run\"")

        // libVLC ships every ABI; keep the APK to real phones.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        abortOnError = true
        checkDependencies = true
        htmlReport = true
        xmlReport = true
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":camera"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    // RTSP/MJPEG playback is libVLC's job, not ours.
    implementation(libs.libvlc)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
}
