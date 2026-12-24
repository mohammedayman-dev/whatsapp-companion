import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

val detectedGithubRepo: String = runCatching {
    val output = providers.exec {
        workingDir = rootProject.projectDir
        commandLine("git", "remote", "get-url", "origin")
        isIgnoreExitValue = true
    }.standardOutput.asText.get().trim()

    if (output.contains("github.com", ignoreCase = true)) {
        output
            .replace(Regex("^https?://github\\.com/"), "")
            .replace(Regex("^git@github\\.com:"), "")
            .removeSuffix(".git")
            .trim('/')
    } else ""
}.getOrDefault("")

val wuppGithubRepo: String = (
    (project.findProperty("WUPP_GITHUB_REPO") as? String)?.takeIf { detectedGithubRepo.isBlank() && it.contains("/") }
        ?: detectedGithubRepo.ifBlank {
            (project.findProperty("WUPP_GITHUB_REPO") as? String).orEmpty().ifBlank { "hanzalaramz/Wupp" }
        }
    ).replace("\"", "")

val wuppVersionCode: Int = (
    System.getenv("WUPP_VERSION_CODE")
        ?: (project.findProperty("WUPP_VERSION_CODE") as? String)
    )?.toIntOrNull() ?: 1

val wuppVersionName: String = (
    System.getenv("WUPP_VERSION_NAME")
        ?: (project.findProperty("WUPP_VERSION_NAME") as? String)
    )?.trim()?.removePrefix("v")?.takeIf { it.isNotBlank() } ?: "1.0.0"

val signingPropsFile = rootProject.file("signing.properties")
val signingProps = Properties().apply {
    if (signingPropsFile.exists()) {
        signingPropsFile.inputStream().use { load(it) }
    }
}
// CI signs from environment variables so the keystore and its password live in the
// repository's encrypted secrets, never in a file that could be committed.
val envStoreFile: String? = System.getenv("WUPP_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
val envStorePassword: String? = System.getenv("WUPP_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
val envKeyAlias: String? = System.getenv("WUPP_KEY_ALIAS")?.takeIf { it.isNotBlank() }
val envKeyPassword: String? = System.getenv("WUPP_KEY_PASSWORD")?.takeIf { it.isNotBlank() }

val releaseStoreFile = (envStoreFile ?: signingProps.getProperty("storeFile"))
    ?.let { rootProject.file(it) }
val releaseStorePassword: String? = envStorePassword ?: signingProps.getProperty("storePassword")
val releaseKeyAlias: String? = envKeyAlias ?: signingProps.getProperty("keyAlias")
val releaseKeyPassword: String? = envKeyPassword ?: signingProps.getProperty("keyPassword")
val hasLocalSigningKey: Boolean = releaseStoreFile?.exists() == true

android {
    namespace = "com.wa.beastclient"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.mohammed.wuppbuild"
        minSdk = 26
        // Play Protect warns about apps whose target is more than two Android versions behind
        // the phone ("built for an older version of Android"). Keep this within two of the latest.
        targetSdk = 36
        versionCode = wuppVersionCode * 10
        versionName = wuppVersionName

        buildConfigField("String", "GITHUB_REPO", "\"$wuppGithubRepo\"")

        ksp {
            arg("room.schemaLocation", "$projectDir/schemas")
            arg("room.generateKotlin", "true")
        }
    }

    signingConfigs {
        if (hasLocalSigningKey) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    // One APK per phone generation plus a universal fallback. The engine is cross-compiled
    // for all three ABIs in CI; x86_64 exists for the emulator smoke test.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    buildTypes {
        // View Once mode (native Android companion linking) is experimental: WhatsApp rejects it
        // with error 516 on some accounts. Only debug/test builds offer it; release builds don't.
        debug {
            buildConfigField("boolean", "ANDROID_COMPANION_MODE", "true")
        }
        release {
            buildConfigField("boolean", "ANDROID_COMPANION_MODE", "false")
            // Off on purpose, as the second step of the startup-crash work. With R8 full mode
            // already off, this leaves the release bytecode as close to the compiled source as
            // the build can get, so the phone's verifier has nothing rewritten to reject. It
            // costs install size and is a step back from a shipped-quality build: the way back
            // is keep rules, one setting at a time, once a build is confirmed to open.
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasLocalSigningKey) {
                signingConfig = signingConfigs.getByName("release")
            }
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

    testOptions {
        unitTests {
            // Robolectric + Roborazzi screenshot tests need real resources (translations).
            isIncludeAndroidResources = true
            all {
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                // Screenshots are only written with -Proborazzi.record=true.
                it.systemProperty(
                    "roborazzi.test.record",
                    (project.findProperty("roborazzi.record") as? String) ?: "false"
                )
            }
        }
    }

    packaging {
        jniLibs {
            // Keep the engine .so uncompressed and page-aligned: no copy at install and a
            // faster first start, at the cost of a slightly larger download.
            useLegacyPackaging = false
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

androidComponents {
    val abiCodes = mapOf(
        "armeabi-v7a" to 1,
        "arm64-v8a" to 2,
        "x86_64" to 3
    )
    onVariants { variant ->
        val suffix = if (variant.buildType == "debug") "-debug" else ""
        variant.outputs.forEach { output ->
            val abiFilter = output.filters.find {
                it.filterType == com.android.build.api.variant.FilterConfiguration.FilterType.ABI
            }?.identifier
            val abiOffset = abiFilter?.let { abiCodes[it] } ?: 0
            output.versionCode.set((wuppVersionCode * 10) + abiOffset)
            val abiLabel = abiFilter ?: "universal"
            (output as? com.android.build.api.variant.impl.VariantOutputImpl)
                ?.outputFileName
                ?.set("Wupp-${wuppVersionName}-${abiLabel}${suffix}.apk")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {

    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3:1.6.0-alpha01")
    implementation("com.materialkolor:material-kolor-material3:6.1.0")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")

    // Home-screen widget (Glance).
    implementation("androidx.glance:glance-appwidget:1.2.0")
    implementation("androidx.glance:glance-material3:1.2.0")

    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.core:core-telecom:1.1.0")
    implementation("androidx.graphics:graphics-shapes:1.1.0")
    implementation("androidx.emoji2:emoji2-emojipicker:1.7.0")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")
    // Installs the baseline profile (src/main/baseline-prof.txt plus the profiles AndroidX
    // libraries ship) on sideloaded installs. Without it, a GitHub APK runs uncompiled
    // after every update until Android gets around to compiling it in the background.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-service:2.11.0")
    implementation("androidx.navigation3:navigation3-runtime:1.2.0")
    implementation("androidx.navigation3:navigation3-ui:1.2.0")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    implementation("androidx.room:room-paging:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    implementation("androidx.paging:paging-runtime:3.3.2")
    implementation("androidx.paging:paging-compose:3.3.2")

    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-common:1.11.1")
    implementation("androidx.media3:media3-transformer:1.11.1")
    implementation("androidx.media3:media3-ui-compose:1.11.1")
    implementation("androidx.media3:media3-ui-compose-material3:1.11.1")

    // In-app camera (photo + video). Apache 2.0, from AndroidX.
    implementation("androidx.camera:camera-core:1.7.0")
    implementation("androidx.camera:camera-camera2:1.7.0")
    implementation("androidx.camera:camera-lifecycle:1.7.0")
    implementation("androidx.camera:camera-video:1.7.0")
    implementation("androidx.camera:camera-view:1.7.0")

    implementation("me.saket.telephoto:zoomable-image-coil3:0.19.0")
    implementation("sh.calvin.reorderable:reorderable:3.1.0")

    implementation("com.airbnb.android:lottie-compose:6.4.0")
    // On-device translation for message text. No network, no API key, models download on demand.
    implementation("com.google.mlkit:translate:17.0.3")
    // On-device language detection: a message is translated from its own language, not the phone's.
    implementation("com.google.mlkit:language-id:17.0.6")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-gif:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
    implementation("com.google.zxing:core:3.5.3")
    implementation("io.github.kyant0:backdrop:2.0.2")
    implementation("io.github.kyant0:shapes:1.2.1")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.80.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.80.0")
    testImplementation(platform("androidx.compose:compose-bom:2026.11.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
