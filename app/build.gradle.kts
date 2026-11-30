plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.attendx.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.attendx.app.code" // own ID: installs next to the chair version
        minSdk = 30
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    // View Binding (used on the Sign in screen)
    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.constraintlayout)
    implementation(libs.recyclerview)

    // OpenStreetMap, same library as the Map lab (no API key needed)
    implementation(libs.osmdroid)

    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
