import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

// Load signing credentials safely from gitignored keystore.properties or environment variables
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
  if (keystorePropsFile.exists()) {
    keystorePropsFile.inputStream().use { load(it) }
  }
}

android {
  namespace = "com.playlite.player"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.playlite.player"
    minSdk = 24
    targetSdk = 36
    versionCode = 7
    versionName = "4.0.1"

    // Only keep Spanish and English resources to keep APK lightweight
    androidResources {
      localeFilters += listOf("es", "en")
    }
  }

  signingConfigs {
    create("release") {
      val ksPath = System.getenv("PLAYLITE_KEYSTORE_FILE")
        ?: keystoreProps.getProperty("storeFile")
      val ksFile = ksPath?.let { rootProject.file(it) }
      if (ksFile != null && ksFile.exists()) {
        storeFile = ksFile
        storePassword = System.getenv("PLAYLITE_KEYSTORE_PASSWORD")
          ?: keystoreProps.getProperty("storePassword")
        keyAlias = System.getenv("PLAYLITE_KEY_ALIAS")
          ?: keystoreProps.getProperty("keyAlias")
        keyPassword = System.getenv("PLAYLITE_KEY_PASSWORD")
          ?: keystoreProps.getProperty("keyPassword")
      }
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      // Release APK ships ARM ABIs (modern & low-resource ARM phones) to stay compact
      ndk {
        abiFilters += listOf("arm64-v8a", "armeabi-v7a")
      }
      proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro"
      )
      val releaseSigning = signingConfigs.getByName("release")
      if (releaseSigning.storeFile != null) {
        signingConfig = releaseSigning
      }
    }
    debug {
      isMinifyEnabled = false
      // Debug APK includes x86_64 so it runs fast on PC Android Emulator with KVM
      ndk {
        abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
      }
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1,DEPENDENCIES,LICENSE*,NOTICE*}"
    }
  }
}

kotlin {
  compilerOptions {
    jvmTarget.set(JvmTarget.JVM_17)
  }
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)

  // Core Android & Lifecycle
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.activity.compose)

  // Compose Material 3 (lightweight, zero heavy icon bundle)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  debugImplementation(libs.androidx.compose.ui.tooling)

  // Media3 + NextLib FFmpeg Decoder (all video & audio formats + HLS/DASH online streams)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.exoplayer.hls)
  implementation(libs.androidx.media3.exoplayer.dash)
  implementation(libs.androidx.media3.session)
  implementation(libs.androidx.media3.ui)
  implementation(libs.androidx.media3.common)
  implementation(libs.nextlib.media3ext)

  // Unit Tests
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}
