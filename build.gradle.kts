buildscript {
    // AGP 9 has Kotlin built in and brings its own (older) Kotlin Gradle plugin. A newer one on the
    // classpath wins; keep it on the same version as the Compose compiler plugin below.
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0") }
}

plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
