plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.example.zbcardemo.network"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 34
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("consumer-rules.pro")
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
}

dependencies {
    // 网络核心能力对外透出，供 data 层直接使用
    api(libs.retrofit)
    api(libs.retrofit.adapter.rxjava2)
    api(libs.retrofit.converter.gson)
    api(libs.okhttp)
    api(libs.okhttp.logging.interceptor)
    api(libs.rxjava2)
    api(libs.rxandroid)
    api(libs.gson)

    implementation(libs.androidx.core.ktx)
}
