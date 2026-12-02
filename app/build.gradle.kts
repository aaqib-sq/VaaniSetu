plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.aaqib.vaanisetu"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.aaqib.vaanisetu"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        create("ciDebug") {
            storeFile = rootProject.file(System.getenv("VAANISETU_KEYSTORE_PATH") ?: "app/vaanisetu-debug.keystore")
            storePassword = System.getenv("VAANISETU_KEYSTORE_PASSWORD") ?: "vaanisetu"
            keyAlias = System.getenv("VAANISETU_KEY_ALIAS") ?: "vaanisetu"
            keyPassword = System.getenv("VAANISETU_KEY_PASSWORD") ?: "vaanisetu"
        }
    }

    buildTypes {
        debug {
            // Stable keystore na mile to build FAIL karo — default debug key
            // se chup-chaap sign karke galat-signature APK kabhi mat banao.
            val keystoreFile = rootProject.file(System.getenv("VAANISETU_KEYSTORE_PATH") ?: "app/vaanisetu-debug.keystore")
            if (!keystoreFile.exists()) {
                throw org.gradle.api.GradleException(
                    "Stable debug keystore nahi mila: $keystoreFile — CI Decode step ya secret check karo."
                )
            }
            signingConfig = signingConfigs.getByName("ciDebug")
        }
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    testImplementation("junit:junit:4.13.2")
}
