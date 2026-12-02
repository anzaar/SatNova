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
        versionCode = 7
        versionName = "0.3.0-preview"
    }
    buildTypes {
        getByName("debug") {
            // Install beside earlier builds even when their signing certificate differs.
            applicationIdSuffix = ".preview"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("com.caverock:androidsvg-aar:1.4")
}
