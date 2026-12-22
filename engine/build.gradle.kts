// Modul mesin audio V2: graf node real-time (Oboe) dan renderer offline dengan satu kode render.
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "id.voca.engine"
    compileSdk = 36
    ndkVersion = "29.0.14206865"

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=c++_shared")
            }
        }
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildFeatures {
        prefab = true
    }
}

dependencies {
    implementation(libs.oboe)
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    // Dipakai hanya untuk menarik androidx.test:runner (AndroidJUnitRunner); entri katalog yang sudah ada di :app.
    androidTestImplementation(libs.androidx.espresso.core)
}
