plugins {
    id("com.android.application")
}

android {
    namespace = "vn.vietflipkey"
    compileSdk = 35

    defaultConfig {
        applicationId = "vn.vietflipkey"
        minSdk = 31
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Ký bằng khoá debug để build release cài được ngay
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        encoding = "UTF-8"
    }
}
