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
        consumerProguardFiles("consumer-rules.pro")

        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=c++_shared")
                if (providers.gradleProperty("profileCallbacks").isPresent) {
                    arguments += "-DENGINE_PROFILE_CALLBACKS=ON"
                }
            }
        }
        ndk {
            // D-078: V2 hanya 64-bit. libc++_shared 32-bit dari NDK beralignment 0x1000 dan tidak bisa disusun ulang.
            abiFilters += listOf("arm64-v8a", "x86_64")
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
    // Pembangkit vektor emas paritas membaca implementasi acuan Kotlin.
    testImplementation(project(":dsp"))
    androidTestImplementation(libs.androidx.junit)
    // Tes perangkat membandingkan pengukur analisis native dengan acuan Kotlin.
    androidTestImplementation(project(":dsp"))
    // Dipakai hanya untuk menarik androidx.test:runner (AndroidJUnitRunner); entri katalog yang sudah ada di :app.
    androidTestImplementation(libs.androidx.test.runner)
}
