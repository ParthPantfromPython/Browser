plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "app.swaphub.calculator"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.swaphub.calculator"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "2.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
