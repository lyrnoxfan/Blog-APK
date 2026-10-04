plugins {
    id("com.android.application")
}

android {
    namespace = "com.lyrnox.blog"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.lyrnox.blog"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "1.1.3"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
        debug {
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
