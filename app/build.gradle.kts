import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use(::load)
    }
}

android {
    namespace = "id.voca.audio"
    compileSdk = 36
    ndkVersion = "29.0.14206865" // sama dengan :engine, supaya AGP bisa strip .so (libc++_shared dan libengine)

    defaultConfig {
        applicationId = "app.project.kel2"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "2.0.0"
        manifestPlaceholders["vocaLabel"] = "@string/app_name"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // D-078: V2 hanya 64-bit. Library Sherpa 32-bit tidak ikut dipaketkan.
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            // keystore.properties hanya ada di mesin yang menandatangani rilis dan tidak pernah di-commit.
            // Berkas yang ada tapi tidak lengkap menghentikan build dengan pesan jelas, bukan menghasilkan
            // paket tanpa tanda tangan secara diam-diam.
            val requiredKeys = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
            val missingKeys = requiredKeys.filter { keystoreProperties.getProperty(it).isNullOrBlank() }
            require(missingKeys.isEmpty()) {
                "keystore.properties tidak lengkap, kunci yang kosong: ${missingKeys.joinToString()}. " +
                    "Lihat keystore.properties.example."
            }
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // Paket uji opsional menjaga data aplikasi terpasang selama tes perangkat.
            if (providers.gradleProperty("isolatedTest").isPresent) {
                applicationIdSuffix = ".v2test"
                versionNameSuffix = "-preview"
                manifestPlaceholders["vocaLabel"] = "VOCA V2 Preview"
            }
        }
        release {
            optimization {
                enable = true
            }
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    androidResources {
        // Qualifier resource Indonesia adalah "in" (kode lama), bukan "id": filter "id" membuang values-in.
        localeFilters += listOf("in", "en")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        // Skema Room yang diekspor dipakai MigrationTestHelper di tes instrumented.
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }

    packaging {
        jniLibs {
            useLegacyPackaging = false
            pickFirsts += "**/libonnxruntime.so"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

// room-testing butuh kotlinx-serialization 1.8+, tetapi BOM dari dependency tes lain menariknya ke 1.7.3
// sehingga MigrationTestHelper gagal dengan AbstractMethodError. Hanya berlaku di classpath tes instrumented.
configurations.matching { it.name.contains("AndroidTest") }.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlinx" && requested.name.startsWith("kotlinx-serialization")) {
            useVersion("1.8.1")
        }
    }
}

dependencies {
    implementation(project(":dsp"))
    implementation(project(":engine"))
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar", "*.jar"))))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)

    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.androidx.datastore.preferences)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
