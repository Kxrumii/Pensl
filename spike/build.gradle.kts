// SPIKE sekali pakai (V2.0, Tahap 0). Bukan kode produk: dipakai untuk mengukur graf efek real-time
// di HP uji. Hasilnya dicatat di vault, lalu modul ini diganti modul :engine yang sebenarnya.
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "id.voca.spike"
    compileSdk = 36
    ndkVersion = "29.0.14206865"

    defaultConfig {
        applicationId = "app.project.kel2.spike"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "spike"

        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=c++_shared")
            }
        }
        ndk {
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
}
