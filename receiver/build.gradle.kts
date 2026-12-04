plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.altaplay.receiver"
    compileSdk = 35
    defaultConfig {
        // Keep the proven internal package identity for Vestel Accessibility compatibility.
        applicationId = "com.satnova.tvhome.tvbridge"
        minSdk = 26
        targetSdk = 35
        versionCode = 20
        versionName = "0.3.2-preview"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
