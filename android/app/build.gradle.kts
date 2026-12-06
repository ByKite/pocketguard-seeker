plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.pocketguard_seeker"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.pocketguard_seeker"
        minSdk = 26
        targetSdk = 37
        versionCode = 5
        versionName = "1.4.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val releaseStorePath = (project.findProperty("POCKETGUARD_STORE_FILE") as String?)
        ?: System.getenv("POCKETGUARD_STORE_FILE")
    val releaseStorePassword = (project.findProperty("POCKETGUARD_STORE_PASSWORD") as String?)
        ?: System.getenv("POCKETGUARD_STORE_PASSWORD")
    val releaseKeyAlias = (project.findProperty("POCKETGUARD_KEY_ALIAS") as String?)
        ?: System.getenv("POCKETGUARD_KEY_ALIAS")
    val releaseKeyPassword = (project.findProperty("POCKETGUARD_KEY_PASSWORD") as String?)
        ?: System.getenv("POCKETGUARD_KEY_PASSWORD")
    val hasReleaseKeystore = !releaseStorePath.isNullOrBlank() &&
        file(releaseStorePath).exists() &&
        !releaseStorePassword.isNullOrBlank() &&
        !releaseKeyAlias.isNullOrBlank() &&
        !releaseKeyPassword.isNullOrBlank()
    val requireReleaseSigning = (project.findProperty("REQUIRE_RELEASE_SIGNING") as String?
        ?: System.getenv("REQUIRE_RELEASE_SIGNING")) == "1"
    if (requireReleaseSigning && !hasReleaseKeystore) {
        throw GradleException("REQUIRE_RELEASE_SIGNING=1 but release keystore credentials are missing or keystore file does not exist: $releaseStorePath")
    }

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = file(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.multimult)
    implementation(libs.mwa.clientlib.ktx)
    implementation(libs.okhttp)
    implementation(libs.seeker.connect)
    implementation(libs.seeker.connect.compose)
    implementation(libs.zxing.core)
    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
