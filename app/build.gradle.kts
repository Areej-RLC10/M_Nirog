import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.isFile) f.inputStream().use(::load)
}
val debugBaseUrl = (providers.gradleProperty("MNIROG_BASE_URL").orNull
    ?: localProps.getProperty("mnirog.baseUrl")
    ?: "http://localhost:8085").trim().trimEnd('/')
val releaseBaseUrl = (providers.gradleProperty("MNIROG_RELEASE_BASE_URL").orNull
    ?: localProps.getProperty("mnirog.releaseBaseUrl")
    ?: "https://api.mnirog.com").trim().trimEnd('/')

android {
    namespace = "com.example.m_nirog"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.m_nirog"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    flavorDimensions += "appRole"
    productFlavors {
        create("patient") {
            dimension = "appRole"
            applicationId = "com.example.m_nirog"
            resValue("string", "app_name", "M-Nirog")
            buildConfigField("Boolean", "IS_STAFF_APP", "false")
        }
        create("staff") {
            dimension = "appRole"
            applicationId = "com.example.m_nirog.staff"
            versionNameSuffix = "-staff"
            resValue("string", "app_name", "M-Nirog Staff")
            buildConfigField("Boolean", "IS_STAFF_APP", "true")
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "BASE_URL", "\"$debugBaseUrl\"")
        }
        release {
            buildConfigField("String", "BASE_URL", "\"$releaseBaseUrl\"")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation("androidx.navigation:navigation-compose:2.8.9")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    "staffImplementation"("com.google.mlkit:barcode-scanning:17.3.0")
    "staffImplementation"("androidx.camera:camera-core:1.4.2")
    "staffImplementation"("androidx.camera:camera-camera2:1.4.2")
    "staffImplementation"("androidx.camera:camera-lifecycle:1.4.2")
    "staffImplementation"("androidx.camera:camera-view:1.4.2")
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    testImplementation(libs.junit)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("org.json:json:20240303")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

val hasStaffGoogleServices = layout.projectDirectory.file("src/staff/google-services.json").asFile.exists()
tasks.configureEach {
    if (name.contains("Staff", ignoreCase = true) && name.endsWith("GoogleServices")) {
        enabled = hasStaffGoogleServices
    }
}
