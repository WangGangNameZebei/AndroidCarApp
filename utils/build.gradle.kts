plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.example.zbcardemo.utils"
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
    api(libs.mmkv)
    implementation(libs.androidx.core.ktx)
    // 地图工具（瓦片源 / 坐标转换）编译期依赖；运行期由使用方（:mobile / :automotive）提供
    compileOnly(libs.osmdroid.android)
}
