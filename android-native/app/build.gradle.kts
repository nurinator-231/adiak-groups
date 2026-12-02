import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// The URL and the anon key are public on purpose (the same values ship in
// assets/js/shared/config.js). The service_role key must never be here.
val supabaseUrl: String = (project.findProperty("adiak.supabaseUrl") as String?)
    ?: "https://epenklutnevjvgpsjehp.supabase.co"
val supabaseKey: String = (project.findProperty("adiak.supabaseKey") as String?)
    ?: "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImVwZW5rbHV0bmV2anZncHNqZWhwIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTE1MzkwMDEsImV4cCI6MjEwNzExNTAwMX0.1-p4pyec2_NTpCb3W7FG0q-DI5KxNzpmR16Msn9VLJo"

android {
    namespace = "az.adiak.teammaker.mobile"
    compileSdk = 36

    defaultConfig {
        applicationId = "az.adiak.teammaker.mobile"
        minSdk = 24
        targetSdk = 36
        versionCode = 2
        versionName = "2.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_KEY", "\"$supabaseKey\"")
    }

    // Release signing only from the environment (CI secrets, same keystore as the Capacitor app):
    // ADIAK_KEYSTORE (path), ADIAK_KEYSTORE_PASSWORD, ADIAK_KEY_ALIAS, ADIAK_KEY_PASSWORD. Nothing is stored in the repo;
    // without ADIAK_KEYSTORE the release build is unsigned.
    val releaseKeystore: String? = System.getenv("ADIAK_KEYSTORE")
    signingConfigs {
        create("release") {
            if (releaseKeystore != null) {
                storeFile = file(releaseKeystore)
                storePassword = System.getenv("ADIAK_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ADIAK_KEY_ALIAS")
                keyPassword = System.getenv("ADIAK_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            if (releaseKeystore != null) signingConfig = signingConfigs.getByName("release")
            // R8 stays off until a minified build has been checked on a device (kotlinx.serialization keep rules)
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // minSdk 24 + java.time (points history, notification ages) needs desugaring.
        isCoreLibraryDesugaringEnabled = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/INDEX.LIST")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.android)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.ktor.client.core)
    androidTestImplementation(libs.androidx.junit)
}
