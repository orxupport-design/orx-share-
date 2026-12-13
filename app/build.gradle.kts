import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.orx.share"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.orx.share"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
    }

    // A fixed signing key, so every new build installs OVER the old one (no need to uninstall first).
    // The key file is rebuilt from orx-debug.keystore.b64 by the build workflow.
    signingConfigs {
        getByName("debug") {
            val ks = file("orx-debug.keystore")
            if (ks.exists()) {
                storeFile = ks
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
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
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("com.google.android.gms:play-services-nearby:19.3.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
}

// The JISR logo picture is kept as text (jisr_logo.png.b64) so it can travel through the update files.
// This step turns it back into a real PNG before every build.
val decodeJisrLogo by tasks.registering {
    val source = file("jisr_logo.png.b64")
    val target = file("src/main/res/drawable-nodpi/jisr_logo.png")
    inputs.file(source)
    outputs.file(target)
    doLast {
        target.parentFile.mkdirs()
        target.writeBytes(Base64.getMimeDecoder().decode(source.readText()))
    }
}
tasks.named("preBuild") { dependsOn(decodeJisrLogo) }
