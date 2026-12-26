plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.gnshield.reminder"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.gnshield.reminder"
        minSdk = 29
        targetSdk = 36
        versionCode = 2
        versionName = "1.1"
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
