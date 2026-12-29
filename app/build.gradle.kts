plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.hebi.talksullae"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.hebi.talksullae"
        buildConfigField("boolean", "FIREBASE_CONFIGURED", file("google-services.json").exists().toString())
        buildConfigField("boolean", "DEMO_MODE_ENABLED", "false")
        buildConfigField("boolean", "INVITE_WEB_ENABLED",
            providers.gradleProperty("talksullaeVerifiedInviteLinks").orElse("false").get().toBooleanStrict().toString())
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "0.6.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        val keyFile = System.getenv("TALK_PLAY_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
        val hasStorePassword = !System.getenv("TALK_PLAY_STORE_PASSWORD").isNullOrBlank()
        val keyAlias = System.getenv("TALK_PLAY_KEY_ALIAS")?.takeIf { it.isNotBlank() }
        val hasKeyPassword = !System.getenv("TALK_PLAY_KEY_PASSWORD").isNullOrBlank()
        if (keyFile != null && hasStorePassword && keyAlias != null && hasKeyPassword) {
            create("talkPlayUpload") {
                storeFile = file(keyFile)
                storePassword = System.getenv("TALK_PLAY_STORE_PASSWORD")
                this.keyAlias = keyAlias
                keyPassword = System.getenv("TALK_PLAY_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            buildConfigField(
                "boolean", "DEMO_MODE_ENABLED",
                providers.gradleProperty("talksullaeDemoMode")
                    .orElse("false").get().toBooleanStrict().toString()
            )
        }
        getByName("release") {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            if (signingConfigs.names.contains("talkPlayUpload")) {
                signingConfig = signingConfigs.getByName("talkPlayUpload")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation("com.google.android.play:app-update:2.1.0")
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation(platform("com.google.firebase:firebase-bom:34.19.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-appcheck-playintegrity")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-functions")
    implementation("com.google.firebase:firebase-messaging")
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.10.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Firebase is activated only after a project-specific config is supplied outside Git.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}
