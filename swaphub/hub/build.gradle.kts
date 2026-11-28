plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "app.swaphub.manager"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.swaphub.manager"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "SUPABASE_URL", "\"https://lpynccsiitfhpqlbbxnf.supabase.co\"")
        buildConfigField("String", "SUPABASE_KEY", "\"sb_publishable_fo67VmtcDzQ0xCppsYrROg_zxO3Pw7X\"")
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
