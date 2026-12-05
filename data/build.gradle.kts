plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.example.zbcardemo.data"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 34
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

    buildFeatures {
        // 生成 BuildConfig，用于在 debug 构建下启用假数据源
        buildConfig = true
    }
}

dependencies {
    // data 实现 domain 契约，并聚合 network / utils 能力
    api(project(":domain"))
    api(project(":network"))
    implementation(project(":utils"))

    implementation(libs.gson)
    implementation(libs.androidx.core.ktx)
}
