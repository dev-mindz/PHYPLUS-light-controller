// Effect tester: compiles the app's own effect code (app/src/main/java/com/h4control/effects/**)
// to JavaScript, so effects can be played in a browser or checked as a text timeline in node,
// without building the APK. Nothing here is copied from the app: the sources are read in place.
plugins {
    kotlin("multiplatform") version "2.5.0"
}

val appSrc = rootDir.resolve("../../app/src/main/java")

// The app sources the tester compiles, picked from app/ on every build (never edited here).
val appEffects = tasks.register<Sync>("syncAppEffects") {
    from(appSrc) {
        include("com/h4control/effects/**", "com/h4control/audio/AudioAnalyzer.kt", "com/h4control/util/Enums.kt")
        exclude("com/h4control/effects/LampEffects.kt") // per-lamp engines: not needed here
    }
    into(layout.buildDirectory.dir("appSrc"))
}

kotlin {
    js {
        outputModuleName.set("effect-tester")
        nodejs()
        binaries.executable()
    }
    sourceSets {
        jsMain {
            kotlin.srcDir(appEffects)
            dependencies {
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
            }
        }
    }
}

// web/index.html with the compiled effect code inlined: build/web/index.html, one file that works
// offline (open it in a browser) and can be published as is.
tasks.register("web") {
    dependsOn("jsProductionExecutableCompileSync")
    val js = layout.buildDirectory.dir("compileSync/js/main/productionExecutable/kotlin")
    val page = file("web/index.html")
    val out = layout.buildDirectory.file("web/index.html")
    inputs.dir(js); inputs.file(page); outputs.file(out)
    doLast {
        // UMD modules: in dependency order each one registers itself on globalThis.
        val order = listOf(
            "kotlin-kotlin-stdlib", "kotlin_org_jetbrains_kotlin_kotlin_dom_api_compat", "kotlinx-atomicfu",
            "kotlinx-coroutines-core", "kotlinx-coroutines-test", "effect-tester",
        )
        val code = order.joinToString("\n") { n ->
            js.get().file("$n.js").asFile.readText()
                .replace(Regex("//# sourceMappingURL=.*"), "")
                .replace("</script", "<\\/script")
        }
        out.get().asFile.apply { parentFile.mkdirs() }.writeText(page.readText().replace("/*EFFECT_TESTER_JS*/", code))
    }
}
