import com.android.build.api.artifact.SingleArtifact
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val prerelease = (findProperty("prerelease") as String?) == "true"
// -Pupdater=false leaves out the in-app updater with its internet and install permissions: for Google
// Play, which does not allow an app to update itself.
val updater = (findProperty("updater") as String?) != "false"
val profileBuild = (findProperty("profileBuild") as String?) == "true"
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
        buildConfigField("boolean", "UPDATER", updater.toString())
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
            // -PprofileBuild=true: unshrunk, readable names, no profile. Only for recording
            // src/main/baseline-prof.txt (docs/BASELINE_PROFILE.md), never to ship.
            isMinifyEnabled = !profileBuild
            isShrinkResources = !profileBuild
            // Android compiles what the profile lists into native code on the phone. The libraries' own
            // lists made that 11 MB; baseline-prof.txt has only our start and main screen, and Android
            // adds what each phone really uses. Same start time, 3 MB less (docs/BASELINE_PROFILE.md).
            baselineProfile { ignoreFromAllExternalDependencies = true }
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
                    // Robolectric: slow, downloads Android framework jars.
                    it.exclude("**/ScreenshotTest*", "**/MusicSwitchTest*", "**/UpdaterTest*")
                }
            }
        }
    }
    androidResources {
        // The app is English only: leave out the libraries' texts in ~80 other languages.
        localeFilters += "en"
    }
    packaging {
        // Code stored as is: Android 9+ runs it straight from the APK. Compressed, the phone kept a second,
        // unpacked copy next to it. The APK is 1.5 MB bigger, the installed app 1.7 MB smaller.
        dex { useLegacyPackaging = false }
        resources {
            // Never read by the app: Kotlin metadata for reflection, the coroutines debugger, library
            // version stamps, and copies of the Apache licence (one copy stays in, annotation's).
            excludes += listOf(
                "**/*.kotlin_builtins",
                "DebugProbesKt.bin",
                "META-INF/*.version",
                "META-INF/androidx/collection/**",
                "META-INF/androidx/lifecycle/**",
                "META-INF/androidx/datastore/datastore-core-okio/**",
                "META-INF/androidx/datastore/datastore-preferences-proto/**",
            )
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
}

// Effect registry: drop-in effects. Every `object X : EffectSpec(...)` or `object X : LightEffect(...)`
// in effects/builtin/ and effects/modes/ becomes an entry of the generated enum `Effect`
// (build/generated/effects/Effect.kt), named X in UPPER_SNAKE and sorted by its `order = N`
// argument (default 500), then by name. So a new effect is ONE new file and nothing else; see
// docs/effects/EFFECT_AUTHORING.md. Plain text scan (no KSP): fast and no extra dependency.
abstract class GenerateEffectRegistry : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val effectSources: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    private data class Entry(val name: String, val ref: String, val order: Int, val file: String)

    @TaskAction
    fun generate() {
        val head = Regex("""(?m)^[ \t]*(?:internal[ \t]+|public[ \t]+)?object[ \t]+(\w+)[ \t]*:[ \t]*(?:EffectSpec|LightEffect)[ \t]*\(""")
        val entries = effectSources.files.filter { it.extension == "kt" }.sortedBy { it.path }.flatMap { f ->
            val text = f.readText()
            val pkg = Regex("""(?m)^package[ \t]+([\w.]+)""").find(text)?.groupValues?.get(1)
                ?: throw GradleException("${f.name}: no package line")
            head.findAll(text).map { m ->
                val args = constructorArgs(text, m.range.last + 1)
                val order = Regex("""(?<![\w.])order[ \t]*=[ \t]*(-?[\d_]+)""").find(args)?.groupValues?.get(1)
                    ?.replace("_", "")?.toInt() ?: 500
                val obj = m.groupValues[1]
                val name = obj.replace(Regex("([a-z0-9])([A-Z])"), "$1_$2")
                    .replace(Regex("([A-Z])([A-Z][a-z])"), "$1_$2").uppercase()
                Entry(name, "$pkg.$obj", order, f.name)
            }.toList()
        }
        if (entries.isEmpty()) throw GradleException("generateEffectRegistry: no effects found")
        entries.groupBy { it.name }.filterValues { it.size > 1 }.forEach { (n, list) ->
            throw GradleException("Two effects are both called $n: ${list.joinToString { it.file }}. Rename one object.")
        }
        val sorted = entries.sortedWith(compareBy<Entry> { it.order }.thenBy { it.name })
        val out = outputDir.get().asFile.resolve("com/h4control/effects")
        out.deleteRecursively()
        out.mkdirs()
        out.resolve("Effect.kt").writeText(buildString {
            appendLine("// GENERATED by the Gradle task generateEffectRegistry from effects/builtin and effects/modes.")
            appendLine("// Do not edit: add or change an effect file instead (docs/effects/EFFECT_AUTHORING.md).")
            appendLine("package com.h4control.effects")
            appendLine()
            appendLine("/**")
            appendLine(" * Every effect, by its stable name (presets save the name: never rename an effect object).")
            appendLine(" * Order = [EffectSpec.order]: the tile order on the Effects tab and the DEMO's order.")
            appendLine(" */")
            appendLine("enum class Effect(val spec: EffectSpec) {")
            sorted.forEachIndexed { i, e ->
                appendLine("    ${e.name}(${e.ref})${if (i == sorted.lastIndex) ";" else ","}")
            }
            appendLine()
            appendLine("    val title: String get() = spec.title")
            appendLine("    val subtitle: String get() = spec.subtitle")
            appendLine()
            appendLine("    /** A built-in tile on the Effects tab (not Custom / Music / Morse). */")
            appendLine("    val builtIn: Boolean get() = spec.tile")
            appendLine()
            appendLine("    fun title(count: Int) = spec.title(count)")
            appendLine("    fun subtitle(count: Int) = spec.subtitle(count)")
            appendLine("}")
        })
    }

    /** The text between the "(" before [from] and its matching ")", skipping string literals. */
    private fun constructorArgs(text: String, from: Int): String {
        var depth = 1
        var i = from
        var inString = false
        while (i < text.length && depth > 0) {
            val c = text[i]
            when {
                inString && c == '\\' -> i++
                c == '"' -> inString = !inString
                !inString && c == '(' -> depth++
                !inString && c == ')' -> depth--
            }
            i++
        }
        return text.substring(from, (i - 1).coerceAtLeast(from))
    }
}

val effectRegistry = tasks.register<GenerateEffectRegistry>("generateEffectRegistry") {
    effectSources.from(
        fileTree("src/main/java/com/h4control/effects/builtin"),
        fileTree("src/main/java/com/h4control/effects/modes"),
    )
    outputDir.set(layout.buildDirectory.dir("generated/effects"))
}

// The APK with its release name (BeamCtl-v0.21.apk, BeamCtl-pre-v0.21.3.apk) goes to
// app/build/outputs/beamctl/<variant>/. AGP's variant API has no public way to rename its own
// output (app-release.apk), so assemble also copies it from the APK artifact.
androidComponents {
    onVariants { variant ->
        variant.sources.kotlin?.addGeneratedSourceDirectory(effectRegistry, GenerateEffectRegistry::outputDir)
        if (updater) variant.sources.manifests.addStaticManifestFile("src/updater/AndroidManifest.xml")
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
    // Android's own org.json is an empty shell in plain unit tests.
    testImplementation("org.json:json:20250517")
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
