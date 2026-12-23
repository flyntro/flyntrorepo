import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

val ks = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.flyntro.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "com.flyntro.app"
        minSdk = 26
        targetSdk = 37
        // CI (Google Play workflow) passes -PversionCode / -PversionName; local builds keep these fixed values
        versionCode = providers.gradleProperty("versionCode").map { it.toInt() }.getOrElse(100)
        versionName = providers.gradleProperty("versionName").getOrElse("1.0.4")
    }
    signingConfigs {
        create("release") {
            if (ks.isNotEmpty()) {
                storeFile = rootProject.file(ks.getProperty("storeFile"))
                storePassword = ks.getProperty("storePassword")
                keyAlias = ks.getProperty("keyAlias")
                keyPassword = ks.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (ks.isNotEmpty()) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }
    buildTypes.create("play") {   // the bundle for Google Play (bundlePlay, used by the release workflow); the app is only distributed through Google Play
        initWith(buildTypes.getByName("release"))
        matchingFallbacks += listOf("release")
    }
    buildTypes.create("emu") {   // only for tests on an Android emulator (tests/README.md): the release code talking to the local Firebase emulators; never uploaded
        initWith(buildTypes.getByName("release"))
        matchingFallbacks += listOf("release")
        signingConfig = signingConfigs.getByName("debug")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    androidResources { noCompress += listOf("png") }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")

    implementation(platform("com.google.firebase:firebase-bom:35.2.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-messaging")   // notifications while the app is closed (sent by the photos Worker)
    implementation("com.google.firebase:firebase-appcheck-playintegrity")   // App Check: only the real app (from Google Play) may use the database once enforced
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")

    implementation("com.google.android.gms:play-services-location:21.4.0")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")

    implementation("com.google.android.play:app-update-ktx:2.1.0")   // update from Google Play inside the app (data/Updates.kt)
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.fragment:fragment-ktx:1.9.1")
}

android.testOptions.unitTests.isReturnDefaultValues = true
android.testOptions.unitTests.isIncludeAndroidResources = true   // (Robolectric: the merged manifest lists the Firebase components)
dependencies {
    testImplementation("junit:junit:4.13.2")
    // FlyEmulatorTest: the Android FLY + chat code against the Firebase emulators, together with the web app's code (runs only when they are up)
    testImplementation("org.robolectric:robolectric:4.18.1")
}
tasks.withType<Test>().configureEach {
    maxParallelForks = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(1, 4)   // test classes next to each other (one after the other: 20 minutes)
    // FlyEmulatorTest runs only when FLYNTRO_PEER points to the web peer script (../tests/webpeer.mjs, see tests/README.md);
    // ROBOLECTRIC_DEPS = a folder that holds android-all-instrumented-*.jar (no download)
    val peer = System.getenv("FLYNTRO_PEER")
    if (peer == null) exclude("**/FlyEmulatorTest*") else environment("FLYNTRO_PEER", peer)
    System.getenv("ROBOLECTRIC_DEPS")?.let { systemProperty("robolectric.offline", "true"); systemProperty("robolectric.dependency.dir", it) }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
