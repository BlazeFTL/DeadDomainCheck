plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
}

// Version comes from version.txt (MAJOR.MINOR.PATCH). The GitHub workflow bumps it.
val appVersion: String =
  providers
    .fileContents(rootProject.layout.projectDirectory.file("version.txt"))
    .asText
    .map { it.trim() }
    .getOrElse("1.0.0")
val versionParts = appVersion.split(".").map { it.toIntOrNull() ?: 0 }
val appVersionCode =
  versionParts.getOrElse(0) { 1 } * 10000 +
    versionParts.getOrElse(1) { 0 } * 100 +
    versionParts.getOrElse(2) { 0 }

// -PminifyApk=true turns on R8, resource shrinking and PNG crunching for release builds.
val minifyApk: Boolean =
  providers.gradleProperty("minifyApk").map { it.toBoolean() }.getOrElse(false)

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.domchecker.qvykrm"
    minSdk = 24
    targetSdk = 36
    versionCode = appVersionCode
    versionName = appVersion
  }

  // One committed key signs every build (debug and release), so updates always install over each other.
  signingConfigs {
    create("shared") {
      storeFile = rootProject.file("debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = minifyApk
      isShrinkResources = minifyApk
      isCrunchPngs = minifyApk
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("shared")
    }
    debug {
      signingConfig = signingConfigs.getByName("shared")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  lint {
    checkReleaseBuilds = false
    abortOnError = false
  }

  packaging {
    resources {
      excludes +=
        setOf("/META-INF/{AL2.0,LGPL2.1}", "DebugProbesKt.bin", "kotlin-tooling-metadata.json")
    }
  }

  dependenciesInfo {
    includeInApk = false
    includeInBundle = false
  }
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.okhttp)
  debugImplementation(libs.androidx.compose.ui.tooling)
}
