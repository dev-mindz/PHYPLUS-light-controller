import com.android.build.api.artifact.SingleArtifact
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val prerelease = (findProperty("prerelease") as String?) == "true"
val appLabel = if (prerelease) "BeamCtl Pre" else "BeamCtl"
val versionProps = Properties().apply { rootProject.file("version.properties").inputStream().use { load(it) } }
// Preview builds of a work branch pass -PversionNameOverride / -PversionCodeOverride
// (e.g. 0.18.3 / 1803); main builds use version.properties.
val appVersionName = (findProperty("versionNameOverride") as String?) ?: versionProps.getProperty("versionName")
val appVersionCode = (findProperty("versionCodeOverride") as String?)?.toInt()
    ?: versionProps.getProperty("versionCode").toInt()

android {
    namespace = "com.h4control"
    // 37.2: Compose 1.13 (pulled in by Activity 1.13 / Lifecycle 2.11) needs at least 37.1.
    // Only the APIs the code can see; runtime behaviour follows targetSdk.
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        // Changed from com.h4control (owner's decision, 2026-12-14, before the Play Store v1.0):
        // a new app install, the old app does not update into this one. Code package stays com.h4control.
        applicationId = "com.devmindz.beamctl"
        // Branch previews (-Pprerelease=true) are called "BeamCtl Pre", so they can't be mistaken
        // for a release. Same applicationId: a preview still installs as an update over the app.
        resValue("string", "app_name", appLabel)
        buildConfigField("String", "APP_NAME", "\"$appLabel\"")
        buildConfigField("boolean", "PRERELEASE", prerelease.toString())
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
    }

    // Release signing. The key is NOT in this repo: put it at keystore/h4control.jks locally
    // (git-ignored) or let CI write it there from the KEYSTORE_BASE64 secret. The passwords come only
    // from env vars (KEYSTORE_PASSWORD, optional KEY_ALIAS / KEY_PASSWORD); there are no defaults here.
    // Without the key, release builds fall back to the debug key (fine for trying the app, but such
    // an APK cannot update the official release). Key present without a password: a clear error below.
    val releaseKey = rootProject.file("keystore/h4control.jks")
    val storePw = System.getenv("KEYSTORE_PASSWORD")?.takeIf { it.isNotEmpty() }
    signingConfigs {
        if (releaseKey.exists() && storePw != null) {
            create("h4") {
                storeFile = releaseKey
                storePassword = storePw
                keyAlias = System.getenv("KEY_ALIAS")?.takeIf { it.isNotEmpty() } ?: "androiddebugkey"
                keyPassword = System.getenv("KEY_PASSWORD")?.takeIf { it.isNotEmpty() } ?: storePw
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("h4") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                if (project.hasProperty("screenshots")) {
                    it.systemProperty("roborazzi.test.record", "true")
                    it.systemProperty("screenshots.dir", rootProject.file("docs/screenshots").absolutePath)
                    it.maxHeapSize = "2g"
                } else {
                    it.exclude("**/ScreenshotTest*") // slow, downloads Android framework jars
                }
            }
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
}

// The APK with its release name (BeamCtl-v0.21.apk, BeamCtl-pre-v0.21.3.apk) goes to
// app/build/outputs/beamctl/<variant>/. AGP's variant API has no public way to rename its own
// output (app-release.apk), so assemble also copies it from the APK artifact.
androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val apkName = "${if (prerelease) "BeamCtl-pre" else "BeamCtl"}-v$appVersionName.apk"
        val copyApk = tasks.register<Copy>("copy${name}Apk") {
            from(variant.artifacts.get(SingleArtifact.APK))
            include("*.apk")
            into(layout.buildDirectory.dir("outputs/beamctl/${variant.name}"))
            rename { apkName }
        }
        tasks.matching { it.name == "assemble$name" }.configureEach { dependsOn(copyApk) }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core:1.19.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.datastore:datastore-preferences:1.3.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    testImplementation("junit:junit:4.13.2")
    // Virtual time for FrameRecordingTest (the refactoring safety net).
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")

    // Screenshots for the README (ScreenshotTest, only with -Pscreenshots): the real app on Robolectric.
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test:core-ktx:1.7.0")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.82.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.82.0")
}

// Kotlin 2.2+: compilerOptions replaces the old android { kotlinOptions { } } block.
kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

// The release key is present but its password is not set: fail the release packaging with a clear
// message instead of silently signing with the debug key.
if (rootProject.file("keystore/h4control.jks").exists() && System.getenv("KEYSTORE_PASSWORD").isNullOrEmpty()) {
    tasks.matching { it.name.startsWith("package") && it.name.endsWith("Release") }.configureEach {
        doFirst {
            throw GradleException(
                "keystore/h4control.jks is present but KEYSTORE_PASSWORD is not set. Set the env vars " +
                    "KEYSTORE_PASSWORD (and KEY_PASSWORD if different), or remove the key to build debug-signed.",
            )
        }
    }
}
