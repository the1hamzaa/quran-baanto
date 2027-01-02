import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  // alias(libs.plugins.roborazzi)
  alias(libs.plugins.google.services)
}

val envProps = Properties().apply {
  val envFile = rootProject.file(".env")
  if (envFile.exists()) {
    envFile.inputStream().use { load(it) }
  }
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "quran.baanto"
    minSdk = 24
    targetSdk = 36
    versionCode = 10
    versionName = "4.2.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    val admobAppId = envProps.getProperty("ADMOB_APP_ID", "ca-app-pub-3940256099942544~3347511713")
    val defaultRewardedId = envProps.getProperty("ADMOB_REWARDED_AD_UNIT_ID", "ca-app-pub-3940256099942544/5224354917")
    val admobRoomRewardedId = envProps.getProperty("ADMOB_ROOM_REWARDED_AD_UNIT_ID", defaultRewardedId)
    val admobFreezeRewardedId = envProps.getProperty("ADMOB_FREEZE_REWARDED_AD_UNIT_ID", defaultRewardedId)
    val firebaseProjectId = envProps.getProperty("FIREBASE_PROJECT_ID", "quran-baanto")
    val firebaseProjectNumber = envProps.getProperty("FIREBASE_PROJECT_NUMBER", "895060640103")
    val firebaseAppId = envProps.getProperty("FIREBASE_APP_ID", "1:895060640103:android:c4576140c2b29ffb662fc2")
    val firebaseStorageBucket = envProps.getProperty("FIREBASE_STORAGE_BUCKET", "quran-baanto.firebasestorage.app")
    val firebaseApiKey = envProps.getProperty("FIREBASE_API_KEY", "AIzaSyC6z77kNhAhRU8uw0RkNopdt5KWcH0smf8")
    // The Quran Baanto server (Cloudflare). Staging for testers; release builds set SERVER_URL to production.
    val serverUrl = envProps.getProperty("SERVER_URL", System.getenv("SERVER_URL") ?: "https://quran-baanto-staging.hambasy.workers.dev")

    manifestPlaceholders["ADMOB_APP_ID"] = admobAppId

    buildConfigField("String", "ADMOB_APP_ID", "\"$admobAppId\"")
    buildConfigField("String", "ADMOB_REWARDED_AD_UNIT_ID", "\"$defaultRewardedId\"")
    buildConfigField("String", "ADMOB_ROOM_REWARDED_AD_UNIT_ID", "\"$admobRoomRewardedId\"")
    buildConfigField("String", "ADMOB_FREEZE_REWARDED_AD_UNIT_ID", "\"$admobFreezeRewardedId\"")
    buildConfigField("String", "FIREBASE_PROJECT_ID", "\"$firebaseProjectId\"")
    buildConfigField("String", "FIREBASE_PROJECT_NUMBER", "\"$firebaseProjectNumber\"")
    buildConfigField("String", "FIREBASE_APP_ID", "\"$firebaseAppId\"")
    buildConfigField("String", "FIREBASE_STORAGE_BUCKET", "\"$firebaseStorageBucket\"")
    buildConfigField("String", "FIREBASE_API_KEY", "\"$firebaseApiKey\"")
    buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
  }

  // Release signing (upload key). Values come from environment variables, or from a
  // keystore.properties file kept OUTSIDE git (see RELEASE.md). There is deliberately
  // NO fallback to the debug key or default passwords: Play rejects debug-signed bundles.
  val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
  }
  fun signingValue(name: String): String? =
    System.getenv(name)?.takeIf { it.isNotBlank() } ?: keystoreProps.getProperty(name)?.takeIf { it.isNotBlank() }

  val releaseKeystorePath = signingValue("KEYSTORE_PATH")
  val releaseSigningReady = releaseKeystorePath != null &&
    file(releaseKeystorePath).exists() &&
    signingValue("STORE_PASSWORD") != null &&
    signingValue("KEY_ALIAS") != null &&
    signingValue("KEY_PASSWORD") != null

  signingConfigs {
    create("release") {
      if (releaseSigningReady) {
        storeFile = file(releaseKeystorePath!!)
        storePassword = signingValue("STORE_PASSWORD")
        keyAlias = signingValue("KEY_ALIAS")
        keyPassword = signingValue("KEY_PASSWORD")
      }
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      if (releaseSigningReady) {
        signingConfig = signingConfigs.getByName("release")
      }
    }
    debug { }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      // ScreenshotSweepTest: write the screen images (Roborazzi without its Gradle plugin).
      all { it.systemProperty("roborazzi.test.record", "true") }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Room writes its database schema here on every build; commit app/schemas/ so future
// migrations can be checked against the real previous schema.
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

// Fail release builds early instead of silently producing a bundle Play will reject
// (debug-signed) or one that only ever shows Google's test ads (earns nothing).
val releaseProblems: List<String> = buildList {
  val ksPath = System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
    ?: Properties().apply {
      rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }.getProperty("KEYSTORE_PATH")
  if (ksPath == null || !file(ksPath).exists()) {
    add("Upload keystore not found. Set KEYSTORE_PATH, STORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD (env vars or keystore.properties). See RELEASE.md.")
  }
  val testPrefix = "ca-app-pub-3940256099942544"
  listOf("ADMOB_APP_ID", "ADMOB_ROOM_REWARDED_AD_UNIT_ID", "ADMOB_FREEZE_REWARDED_AD_UNIT_ID").forEach { key ->
    val v = envProps.getProperty(key)
      ?: if (key == "ADMOB_APP_ID") null else envProps.getProperty("ADMOB_REWARDED_AD_UNIT_ID")
    if (v == null || v.startsWith(testPrefix)) {
      add("$key is missing or still Google's TEST id. Put your real AdMob id in .env before a release build.")
    }
  }
}

tasks.configureEach {
  if (name == "preReleaseBuild") {
    val problems = releaseProblems
    doFirst {
      if (problems.isNotEmpty()) {
        throw GradleException("Release build blocked:\n - " + problems.joinToString("\n - "))
      }
    }
  }
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.core.splashscreen)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // Rooms and circles live on the Quran Baanto server; Firebase is only sign-in and push delivery.
  implementation(libs.firebase.messaging)
  implementation(libs.okhttp)

  // Uncomment ALL FOUR of the following dependencies together to use Firebase Auth and Google
  // Sign-In via Credential Manager:
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.zxing.core)
  implementation(libs.google.ump)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.play.services.code.scanner)
  implementation(libs.play.services.ads) {
    exclude(group = "androidx.privacysandbox.ads", module = "ads-adservices")
    exclude(group = "androidx.privacysandbox.ads", module = "ads-adservices-java")
  }
  // implementation(libs.moshi.kotlin)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  // testImplementation(libs.roborazzi.junit.rule)
  // androidTestImplementation(platform(libs.androidx.compose.bom))
  // androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  // androidTestImplementation(libs.androidx.espresso.core)
  // androidTestImplementation(libs.androidx.junit)
  // androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
