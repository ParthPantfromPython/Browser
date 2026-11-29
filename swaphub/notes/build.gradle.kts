plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "app.swaphub.notes"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.swaphub.notes"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "1.2"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
