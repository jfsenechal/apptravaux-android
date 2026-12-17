import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// The API URLs are read from local.properties. A Gradle property (-Ptravaux.api.url.debug=...) wins over it.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun apiUrl(name: String): String? =
    providers.gradleProperty(name).orNull ?: localProperties.getProperty(name)

// 10.0.2.2 is the development machine seen from the emulator.
val debugApiUrl = apiUrl("travaux.api.url.debug") ?: "http://10.0.2.2:8000/api/v1/"
val releaseApiUrl = apiUrl("travaux.api.url.release").orEmpty()

android {
    namespace = "be.marche.travaux"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "be.marche.travaux"
        minSdk = 36
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_URL", "\"$debugApiUrl\"")
        }
        release {
            buildConfigField("String", "API_URL", "\"$releaseApiUrl\"")
            optimization {
                enable = true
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
    }
}

// The PIN and the token travel with the requests: never ship a release that is not on HTTPS.
val checkReleaseApiUrl = tasks.register("checkReleaseApiUrl") {
    val url = releaseApiUrl
    doLast {
        if (!url.startsWith("https://") || !url.endsWith("/")) {
            throw GradleException(
                "Set travaux.api.url.release in local.properties, for example https://example.com/api/v1/ " +
                    "(HTTPS, with a final slash). Current value: \"$url\"",
            )
        }
    }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(checkReleaseApiUrl) }

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
