plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// CI sets GITHUB_RUN_NUMBER, so every build gets a higher versionCode and installs over the last one.
// versionName is the release version CI works out (APP_VERSION); local builds use appVersion.
val runNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "io.github.alreadynoob.pocketscreen"
    compileSdk = 35
    defaultConfig {
        applicationId = "io.github.alreadynoob.pocketscreen"
        minSdk = 26
        targetSdk = 35
        versionCode = runNumber
        versionName = System.getenv("APP_VERSION") ?: project.property("appVersion").toString()
    }
    // Fixed signing key, so every build has the same signature and installs over the old one.
    // It is committed on purpose and is not a secret.
    signingConfigs {
        create("pocket") {
            storeFile = file("pocketscreen.jks")
            storePassword = "pocketscreen"
            keyAlias = "pocketscreen"
            keyPassword = "pocketscreen"
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("pocket") }
    }
    buildFeatures {
        compose = true
        aidl = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.4")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}
