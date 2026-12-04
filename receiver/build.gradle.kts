plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.altaplay.receiver"
    compileSdk = 35
    defaultConfig {
        // v0.5.12's working HDMI bridge package is retained internally because
        // the Vestel firmware appears to apply package-specific Accessibility policy.
        // The user-facing app label and AltaPlay branding remain unchanged.
        applicationId = "com.satnova.tvhome.tvbridge"
        minSdk = 26
        targetSdk = 35
        versionCode = 21
        versionName = "0.3.3-preview"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
