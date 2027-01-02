import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The signing key lives outside the repository. Set these to build a release APK.
val keyFile: String? = System.getenv("HAFAZAN_KEYSTORE")

android {
    namespace = "hafazan.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.hafazan.daily"
        minSdk = 26
        targetSdk = 36
        versionCode = 16
        versionName = "1.3.0"
    }
    signingConfigs {
        if (keyFile != null) create("release") {
            storeFile = file(keyFile)
            storePassword = System.getenv("HAFAZAN_KEYSTORE_PASSWORD")
            keyAlias = "hafazan"
            keyPassword = System.getenv("HAFAZAN_KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false // the tests run the same, unshrunk code
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true }
    lint { fatal += "NewApi" } // stops a release build that would crash on an older Android
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all { it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL; it.maxHeapSize = "3g"; it.maxParallelForks = 2; it.systemProperty("robolectric.graphicsMode", "NATIVE"); it.systemProperty("shots", System.getenv("SHOTS") ?: "") }
    }
}
kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }

dependencies {
    implementation(project(":core"))
    implementation(platform("androidx.compose:compose-bom:2025.10.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.media3:media3-exoplayer:1.8.0")
    implementation("androidx.media3:media3-session:1.8.0")
    implementation("androidx.work:work-runtime-ktx:2.10.5")
    testImplementation(platform("androidx.compose:compose-bom:2025.10.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.test.espresso:espresso-core:3.7.0")
    testImplementation("androidx.work:work-testing:2.10.5")
    testImplementation("androidx.media3:media3-test-utils-robolectric:1.8.0")
    testImplementation("junit:junit:4.13.2")
}
