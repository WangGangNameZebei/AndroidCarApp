plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.zbcardemo"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.example.zbcardemo.car"
        minSdk = 34
        targetSdk = 36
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

    // 原生页真车续航：CarPropertyManager 读 VHAL（android.car 是平台可选库，不打包进 APK）
    useLibrary("android.car")
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(project(":utils"))
    implementation(libs.androidx.app.automotive)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.drawerlayout)
    implementation(libs.brvah)
    implementation(libs.material)
    implementation(libs.osmdroid.android)
    implementation(libs.rxjava2)
    implementation(libs.rxandroid)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}