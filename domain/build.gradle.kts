plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.example.zbcardemo.domain"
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
}

dependencies {
    // 领域层仅依赖响应式类型抽象，不感知 Android / 网络 / 存储实现
    api(libs.rxjava2)

    implementation(libs.androidx.core.ktx)

    // 领域层是纯 JVM 代码，用例可用普通单测覆盖（无需 Robolectric/Instrumentation）
    testImplementation(libs.junit)
}
