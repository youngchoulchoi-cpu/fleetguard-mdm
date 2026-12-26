plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.fleetguard.controller"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.fleetguard.controller"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = "1.0.${System.getenv("VERSION_CODE") ?: "0"}"
    }

    // 서명 정보는 소스/리포에 두지 않고 환경변수(GitHub Secrets)에서만 읽는다.
    val ksPass = System.getenv("SIGNING_STORE_PASSWORD")
    val ksFile = rootProject.file("fleetguard.jks")
    val useFixedSigning = ksPass != null && ksFile.exists()

    signingConfigs {
        if (useFixedSigning) create("fixed") {
            storeFile = ksFile
            storePassword = ksPass
            keyAlias = System.getenv("SIGNING_KEY_ALIAS") ?: "fleetguard"
            keyPassword = System.getenv("SIGNING_KEY_PASSWORD") ?: ksPass
        }
    }

    buildTypes {
        debug {
            if (useFixedSigning) signingConfig = signingConfigs.getByName("fixed")
        }
        release {
            if (useFixedSigning) signingConfig = signingConfigs.getByName("fixed")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    implementation(project(":shared"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
