buildscript {
    // AGP 9 has Kotlin built in and brings its own (older) Kotlin Gradle plugin. A newer one on the
    // classpath wins. The Compose compiler plugin comes from the classpath too (same version), so
    // Gradle does not have to look up its plugin marker (that lookup failed now and then on CI).
    repositories { google(); mavenCentral() }
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
        classpath("org.jetbrains.kotlin:compose-compiler-gradle-plugin:2.5.0")
    }
}

plugins {
    id("com.android.application") version "9.5.3" apply false
}
