plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.aibokey.keyboard"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.aibokey.keyboard"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val releaseApiUrl = (project.findProperty("aibokeyApiUrl") as String?)
            ?: "https://api.aibokey.example"
        buildConfigField("String", "API_BASE_URL", "\"$releaseApiUrl\"")

        val googleWebClientId = (project.findProperty("aibokeyGoogleWebClientId") as String?) ?: ""
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
    }

    signingConfigs {
        create("release") {
            val storePath = System.getenv("AIBOKEY_KEYSTORE")
                ?: (project.findProperty("aibokeyKeystore") as String?)
            val storePass = System.getenv("AIBOKEY_KEYSTORE_PASSWORD")
                ?: (project.findProperty("aibokeyKeystorePassword") as String?)
            val keyAliasValue = System.getenv("AIBOKEY_KEY_ALIAS")
                ?: (project.findProperty("aibokeyKeyAlias") as String?)
            val keyPass = System.getenv("AIBOKEY_KEY_PASSWORD")
                ?: (project.findProperty("aibokeyKeyPassword") as String?)
            if (!storePath.isNullOrBlank() && !storePass.isNullOrBlank() &&
                !keyAliasValue.isNullOrBlank() && !keyPass.isNullOrBlank()
            ) {
                storeFile = file(storePath)
                storePassword = storePass
                keyAlias = keyAliasValue
                keyPassword = keyPass
            }
        }
    }

    buildTypes {
        debug {
            val debugApiUrl = (project.findProperty("aibokeyDebugApiUrl") as String?)
                ?: "http://10.0.2.2:8000"
            buildConfigField("String", "API_BASE_URL", "\"$debugApiUrl\"")
            val debugClientId = (project.findProperty("aibokeyGoogleWebClientId") as String?) ?: ""
            buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$debugClientId\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val appId = variant.applicationId.get()
        if (appId.startsWith("com.example.")) {
            throw GradleException("Release builds must not use com.example.* applicationId (got $appId).")
        }
    }
}

tasks.register("checkReleaseConfig") {
    doLast {
        val apiUrl = (project.findProperty("aibokeyApiUrl") as String?) ?: "https://api.aibokey.example"
        if (!apiUrl.startsWith("https://") || apiUrl.contains(".example")) {
            throw GradleException(
                "Release API URL must be a real https:// host (set -PaibokeyApiUrl=...). Got: $apiUrl",
            )
        }
        val clientId = (project.findProperty("aibokeyGoogleWebClientId") as String?) ?: ""
        if (clientId.isBlank()) {
            throw GradleException("Release builds require -PaibokeyGoogleWebClientId=...")
        }
    }
}

tasks.matching { it.name.contains("Release") && (it.name.startsWith("assemble") || it.name.startsWith("bundle")) }
    .configureEach { dependsOn("checkReleaseConfig") }

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.customview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)

    implementation(libs.mlkit.text.latin)
    implementation(libs.mlkit.text.japanese)
    implementation(libs.mlkit.text.korean)
    implementation(libs.mlkit.text.chinese)
    implementation(libs.mlkit.text.devanagari)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play)
    implementation(libs.google.id)
    implementation(libs.billing.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.androidx.datastore.preferences.core)

    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.uiautomator)
}
