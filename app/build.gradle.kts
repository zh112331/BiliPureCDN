plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.bilipurecdn"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.bilipurecdn"
        minSdk = 29
        targetSdk = 35
        versionCode = 105
        versionName = "1.3.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Release signing is driven entirely by environment variables so the same keystore
        // (and therefore the same certificate) is used for local builds and CI. Never commit
        // the keystore itself; supply it through secrets or a local file outside the repo.
        //
        //   BILIPURE_KEYSTORE_PATH       absolute path to the .p12/.jks
        //   BILIPURE_KEYSTORE_PASSWORD   store password
        //   BILIPURE_KEY_ALIAS           key alias (default: bilipure)
        //   BILIPURE_KEY_PASSWORD        key password (default: store password)
        create("release") {
            val ksPath = System.getenv("BILIPURE_KEYSTORE_PATH")
            if (!ksPath.isNullOrBlank()) {
                storeFile = file(ksPath)
                storePassword = System.getenv("BILIPURE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("BILIPURE_KEY_ALIAS") ?: "bilipure"
                keyPassword = System.getenv("BILIPURE_KEY_PASSWORD")
                    ?: System.getenv("BILIPURE_KEYSTORE_PASSWORD")
            }
            // v1 is unnecessary at minSdk 29; v2+v3 keeps modern devices happy while
            // staying installable on everything this module supports.
            enableV1Signing = false
            enableV2Signing = true
            enableV3Signing = true
            enableV4Signing = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Fall back to the debug key when no release keystore is supplied, so a bare
            // `gradle assembleRelease` still produces something installable.
            signingConfig = if (!System.getenv("BILIPURE_KEYSTORE_PATH").isNullOrBlank()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
        debug {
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

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    compileOnly("io.github.libxposed:api:102.0.0")

    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
}
