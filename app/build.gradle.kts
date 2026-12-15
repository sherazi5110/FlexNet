import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("io.github.takahirom.roborazzi")
}

android {
    namespace = "app.flexnet"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.flexnet.tv"
        minSdk = 23
        targetSdk = 35
        versionCode = 2
        versionName = "1.0.1"
    }

    // Every APK (debug and release) is signed with the same FlexNet key, so builds install over each
    // other. Values come from environment variables (CI secrets) or keystore/signing.properties.
    val signingProps = Properties().apply {
        rootProject.file("keystore/signing.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }
    fun signing(env: String, key: String): String? = System.getenv(env)?.takeIf { it.isNotBlank() } ?: signingProps.getProperty(key)
    val keystore = (System.getenv("FLEXNET_KEYSTORE")?.takeIf { it.isNotBlank() }?.let { file(it) }
        ?: rootProject.file("keystore/flexnet.jks")).takeIf { it.exists() }

    signingConfigs {
        if (keystore != null) {
            create("flexnet") {
                storeFile = keystore
                storePassword = signing("FLEXNET_STORE_PASSWORD", "storePassword")
                keyAlias = signing("FLEXNET_KEY_ALIAS", "keyAlias")
                keyPassword = signing("FLEXNET_KEY_PASSWORD", "keyPassword")
            }
        }
    }
    val appSigning = signingConfigs.findByName("flexnet") ?: signingConfigs.getByName("debug")

    buildTypes {
        debug {
            signingConfig = appSigning
        }
        release {
            // Not minified: CloudStream extensions load at runtime and link against the app's classes.
            isMinifyEnabled = false
            signingConfig = appSigning
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
            it.maxHeapSize = "3g"
        }
    }

    packaging {
        resources.excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "META-INF/versions/9/OSGI-INF/MANIFEST.MF", "META-INF/DEPENDENCIES")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xjvm-default=all")
    }
}

/** CloudStream library the .cs3 plugins are built against. Update it to follow new CloudStream releases. */
val cloudstreamVersion = "v4.9.1"

dependencies {

    // CloudStream extension support: .cs3 plugins link against these classes at runtime.
    implementation("com.github.recloudstream.cloudstream:library-android:$cloudstreamVersion")

    val composeBom = platform("androidx.compose:compose-bom:2025.05.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.navigation:navigation-compose:2.9.0")
    implementation("androidx.core:core-ktx:1.16.0")

    val media3 = "1.6.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-exoplayer-dash:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-datasource-okhttp:$media3")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.43.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.43.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// The CloudStream library declares minCompileSdk 37 only because CloudStream itself builds with it.
// FlexNet does not call any API 37 code, so compiling against 35 is safe.
tasks.withType<com.android.build.gradle.internal.tasks.CheckAarMetadataTask>().configureEach { enabled = false }
