plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.trafficcctv.app"
    compileSdk = 35

    packaging {
        jniLibs {
            excludes += "**/*.so"
        }
    }

    defaultConfig {
        applicationId = "com.trafficcctv.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 14
        versionName = "1.7.2"
    }

    buildTypes {
        release {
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

    kotlinOptions {
        jvmTarget = "17"
    }
}
