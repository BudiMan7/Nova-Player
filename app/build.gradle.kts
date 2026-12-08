plugins {
    id("com.android.application")
}

android {
    namespace = "app.nova.player"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.nova.player"
        minSdk = 23
        targetSdk = 36
        versionCode = 1
        versionName = "0.0.1-poc"
    }

    buildTypes {
        release {
            isMinifyEnabled = false // enabled in the optimization phase, with a keep rule ready
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.2.21")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
}
