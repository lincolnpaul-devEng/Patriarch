import java.util.Properties

val secretsPropertiesFile = rootProject.file("secrets.properties")
val secretsProperties = Properties()
if (secretsPropertiesFile.exists()) {
    secretsProperties.load(secretsPropertiesFile.inputStream())
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.appdistribution)
}

android {
    namespace = "com.campus.network"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.campus.network"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "1.0.9"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        buildConfigField("String", "STREAM_API_KEY", "\"${secretsProperties.getProperty("STREAM_API_KEY", "")}\"")
        // STREAM_SECRET_KEY intentionally NOT shipped: server secrets must never be in a client APK.
        buildConfigField("String", "EXPECTED_SIGNATURE_SHA256", "\"${secretsProperties.getProperty("RELEASE_SIGNATURE_SHA256", "")}\"")
        buildConfigField("String", "SUPABASE_URL", "\"${secretsProperties.getProperty("SUPABASE_URL", "")}\"")
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${secretsProperties.getProperty("SUPABASE_ANON_KEY", "")}\"")
        buildConfigField("String", "GOOGLE_MAPS_API_KEY", "\"${secretsProperties.getProperty("GOOGLE_MAPS_API_KEY", "")}\"")
        manifestPlaceholders["GOOGLE_MAPS_API_KEY"] = secretsProperties.getProperty("GOOGLE_MAPS_API_KEY", "")
        manifestPlaceholders["ARCORE_API_KEY"] = secretsProperties.getProperty("GOOGLE_MAPS_API_KEY", "")
        val mapboxToken = secretsProperties.getProperty("MAPBOX_ACCESS_TOKEN", "")
        buildConfigField("String", "MAPBOX_ACCESS_TOKEN", "\"$mapboxToken\"")
        resValue("string", "mapbox_access_token", mapboxToken)
        buildConfigField("String", "GOOGLE_CLIENT_ID_ANDROID", "\"${secretsProperties.getProperty("GOOGLE_CLIENT_ID_ANDROID", "")}\"")
        buildConfigField("String", "GOOGLE_CLIENT_ID_WEB", "\"${secretsProperties.getProperty("GOOGLE_CLIENT_ID_WEB", "")}\"")
        buildConfigField("String", "APP_UPDATE_MANIFEST_URL", "\"https://modified-silo-476908-b3.web.app/version.json\"")
        buildConfigField("String", "APP_UPDATE_APK_URL", "\"https://github.com/lincolnpaul-devEng/Patriarch/releases/download/latest-apk/campus.apk\"")

    }

    signingConfigs {
        create("release") {
            storeFile = file("release-key.jks")
            storePassword = "campusnetwork"
            keyAlias = "campus"
            keyPassword = "campusnetwork"
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            isJniDebuggable = false
            ndk {
                debugSymbolLevel = "NONE"
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            firebaseAppDistribution {
                appId = System.getenv("FIREBASE_APP_ID")
                    ?: (secretsProperties.getProperty("FIREBASE_APP_ID").takeIf { !it.isNullOrBlank() }
                        ?: "1:273384584177:android:bab0f98fc4c756cae38a50")
                artifactType = "APK"
                releaseNotesFile = "${rootProject.projectDir}/release-notes.txt"
                groups = "testers"
            }
        }
        debug {
            isMinifyEnabled = false
            firebaseAppDistribution {
                appId = System.getenv("FIREBASE_APP_ID")
                    ?: (secretsProperties.getProperty("FIREBASE_APP_ID").takeIf { !it.isNullOrBlank() }
                        ?: "1:273384584177:android:bab0f98fc4c756cae38a50")
                artifactType = "APK"
                releaseNotesFile = "${rootProject.projectDir}/release-notes.txt"
                groups = "testers"
            }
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

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.11"
    }

    lint {
        lintConfig = file("lint.xml")
        abortOnError = true
        checkDependencies = true
        warningsAsErrors = false
        htmlReport = true
        xmlReport = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*",
                "/META-INF/DEPENDENCIES",
                "DebugProbesKt.bin"
            )
        }
        jniLibs {
            useLegacyPackaging = true
            pickFirsts += listOf("**/libc++_shared.so")
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:security"))
    implementation(project(":core:database"))
    implementation(libs.androidx.room.runtime)
    implementation(project(":core:network"))
    implementation(project(":core:data"))
    implementation(project(":core:ui"))
    implementation(libs.stream.chat.client)

    implementation(project(":feature:map"))
    implementation(project(":feature:channels"))
    implementation(project(":feature:messages"))
    implementation(project(":feature:hub"))
    implementation(project(":feature:profile"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.emoji2.bundled)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.rive.android) {
        exclude(group = "androidx.lifecycle")
    }
    implementation(libs.play.services.auth)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.firebase.messaging)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.mapbox.maps.android)
    implementation(libs.mapbox.navigation.android)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation("androidx.compose.ui:ui-test-manifest:1.7.5")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4:1.7.5")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.test.espresso:espresso-accessibility:3.6.1")
}
