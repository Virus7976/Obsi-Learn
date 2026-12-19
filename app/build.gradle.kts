plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "app.obsilearn"
    compileSdk = 36
    buildToolsVersion = "36.1.0"

    defaultConfig {
        applicationId = "app.obsilearn"
        minSdk = 26
        targetSdk = 36
        versionCode = 68
        versionName = "0.49.0"
        // The speech library ships native code for each phone chip. These three cover phones and the test phone.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }

    // The release key never lives in the repo. GitHub passes it in through secrets (see
    // .github/workflows/release.yml). Without it the build falls back to the debug key,
    // which installs fine but is a different key on every machine.
    val keystorePath = System.getenv("KEYSTORE_FILE")
    if (keystorePath != null) {
        signingConfigs {
            create("sideload") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS") ?: "obsilearn"
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("sideload") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // The on-phone AI engine is large. Phones are arm64; the x86_64 copy only serves emulators.
        jniLibs.excludes += "lib/x86_64/liblitertlm_jni.so"
        // Compressed in the APK, so the download is smaller. The phone unpacks it once, at install.
        jniLibs.useLegacyPackaging = true
    }
}

// The phone speech engine's x86 copies (about 60 MB) only serve the emulator. Release builds leave them out.
androidComponents {
    onVariants(selector().withBuildType("release")) { v ->
        v.packaging.jniLibs.excludes.add("lib/x86_64/libsherpa-onnx-jni.so")
        v.packaging.jniLibs.excludes.add("lib/x86/libsherpa-onnx-jni.so")
        v.packaging.jniLibs.excludes.add("lib/x86/libonnxruntime.so")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.addAll(
            "-opt-in=kotlin.RequiresOptIn",
            "-opt-in=androidx.compose.ui.text.ExperimentalTextApi",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
            "-opt-in=androidx.compose.animation.ExperimentalAnimationApi",
            "-opt-in=androidx.compose.ui.ExperimentalComposeUiApi",
        )
    }
}

dependencies {
    implementation(project(":core"))
    val composeBom = platform("androidx.compose:compose-bom:2026.02.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3:1.5.0-alpha14")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.graphics:graphics-shapes:1.0.1")

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.documentfile:documentfile:1.1.0")

    implementation("androidx.media3:media3-session:1.8.0")
    implementation("androidx.media3:media3-common:1.8.0")
    implementation("androidx.media3:media3-exoplayer:1.8.0")
    implementation("androidx.media3:media3-ui:1.8.0")

    // Keeps only the sound of a video, for audio-only saves.
    implementation("androidx.media3:media3-transformer:1.8.0")
    // Speech to text on the phone, offline (Apache 2.0). JNA is how it calls its native library.
    // Speech to text on the phone. From github.com/k2-fsa/sherpa-onnx releases (Apache 2.0); not on Maven Central.
    implementation(files("libs/sherpa-onnx-static-link-onnxruntime-2.0.1.aar"))
    // Windows and NAS shared folders (SMB 2 and 3).
    // It uses the crypto library the installers bring already, not a second copy.
    // Reads where each picture sits on a PDF page, so the text view can show the real pictures (Apache 2.0).
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("eu.agno3.jcifs:jcifs-ng:2.1.10") { exclude(group = "org.bouncycastle") }
    // Sign in with Google, for Google Drive.
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    // installers: Shizuku, and wireless ADB (libadb-android) for installing updates without the system prompt
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("com.github.MuntashirAkon:libadb-android:3.1.1")
    implementation("com.github.MuntashirAkon:sun-security-android:1.1")
    implementation("org.conscrypt:conscrypt-android:2.5.3")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    implementation("io.coil-kt.coil3:coil-compose:3.3.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.3.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}

// The release notes in docs/releases go into the app, so Settings > What's new shows them with no network.
val releaseNotes = tasks.register<Sync>("releaseNotes") {
    from(rootProject.file("docs/releases")) { include("*.md") }
    into(layout.buildDirectory.dir("generated/releaseNotes/releases"))
}
android.sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/releaseNotes"))
tasks.named("preBuild") { dependsOn(releaseNotes) }
