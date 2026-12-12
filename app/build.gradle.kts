plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.ticked"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.ticked"
        minSdk = 29
        targetSdk = 36
        versionCode = 10201
        versionName = "1.2.1"
        // Optional Dropbox backup: the app key of a Dropbox "App folder" app, read at build time. It is a public id
        // (PKCE needs no secret), but builds from this source carry none, so they show no Dropbox option.
        val dropboxKey = (System.getenv("TICKED_DROPBOX_APP_KEY") ?: "").trim()
        if (!dropboxKey.matches(Regex("[a-z0-9]*"))) throw GradleException("TICKED_DROPBOX_APP_KEY looks wrong")
        buildConfigField("String", "DROPBOX_APP_KEY", "\"$dropboxKey\"")
    }

    // The published release is signed with a key that never enters the repo: its path and password come from the
    // environment at build time. Without them, release builds fall back to the local debug key.
    val releaseKeystore = System.getenv("TICKED_KEYSTORE")?.takeIf { it.isNotBlank() }
    if (releaseKeystore != null && System.getenv("TICKED_KEYSTORE_PASSWORD").isNullOrBlank()) {
        throw GradleException("TICKED_KEYSTORE is set but TICKED_KEYSTORE_PASSWORD is empty")
    }
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storeType = "pkcs12"
                storePassword = System.getenv("TICKED_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("TICKED_KEY_ALIAS") ?: "ticked"
                keyPassword = System.getenv("TICKED_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // -PidSuffix=.sample installs a second copy beside the real one, for screenshots with sample data.
            (project.findProperty("idSuffix") as String?)?.let { applicationIdSuffix = it }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (releaseKeystore != null) "release" else "debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf("-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.11.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    // 1.5.0-alpha18 is the last release with the public Expressive API (MaterialExpressiveTheme, MotionScheme)
    // that still builds against SDK 36; 1.4.0 stable hides it, and later ones need SDK 37 and AGP 9.1.
    implementation("androidx.compose.material3:material3:1.5.0-alpha18")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("sh.calvin.reorderable:reorderable:2.5.1")
    implementation("androidx.work:work-runtime-ktx:2.10.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
