plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "app.nubi.phone"
    compileSdk = 37
    defaultConfig {
        applicationId = "app.nubi.phone"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
        // Phones, and the emulator on a PC. Each adds about 18 MB for iroh.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    buildFeatures { compose = true }
    // iroh's desktop libraries, of no use on a phone.
    packaging { resources.excludes += listOf("win32-*/**", "linux-*/**", "darwin-*/**") }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.fragment:fragment:1.9.2")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.camera:camera-camera2:1.7.0")
    implementation("androidx.camera:camera-lifecycle:1.7.0")
    implementation("androidx.camera:camera-view:1.7.0")
    implementation("com.google.zxing:core:3.6.0")
    implementation("computer.iroh:iroh-android:2.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    testImplementation("junit:junit:4.13.2")
}
