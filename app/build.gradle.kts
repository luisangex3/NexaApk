plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.nexa.browser"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.nexa.browser"
        minSdk = 26
        targetSdk = 36
        versionCode = 22
        versionName = "0.18.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    implementation("org.jsoup:jsoup:1.24.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.webkit:webkit:1.18.0")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.11.1")
    implementation("androidx.media3:media3-database:1.11.1")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20260814")
}


// Live external-page smoke tests must not reuse Gradle's cached test results.
// Their inputs are intentionally tied to the CI environment switch.
val runLiveMediaTests = providers.environmentVariable("NEXA_LIVE_MEDIA_TESTS")
    .map { it.equals("true", ignoreCase = true) }
    .orElse(false)

tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    inputs.property("nexaLiveMediaTestsEnabled", runLiveMediaTests)
    outputs.upToDateWhen { !runLiveMediaTests.get() }
    outputs.cacheIf("Live media tests must check the current public pages") {
        !runLiveMediaTests.get()
    }
    testLogging {
        showStandardStreams = runLiveMediaTests.get()
        events("failed", "skipped")
    }
}
