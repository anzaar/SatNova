plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.altaplay.receiver"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.altaplay.receiver"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "0.2.2-preview"
        ndk { abiFilters += listOf("arm64-v8a") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("com.caverock:androidsvg-aar:1.4")
    implementation("org.videolan.android:libvlc-all:3.6.5")
}
