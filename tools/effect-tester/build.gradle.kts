// Effect tester: compiles the app's own effect code (app/src/main/java/com/h4control/effects/**)
// to JavaScript, so effects can be played in a browser or checked as a text timeline in node,
// without building the APK. Nothing here is copied from the app: the sources are read in place.
plugins {
    kotlin("multiplatform") version "2.5.0"
}

val appSrc = rootDir.resolve("../../app/src/main/java")

// Effect files to try without putting them in the app: -Pinbox=<folder> (or EFFECT_INBOX),
// default tools/effect-tester/inbox/ (git-ignored). A file with the same name as one in
// effects/builtin/ replaces that effect here.
val inbox: File = ((findProperty("inbox") as String?) ?: System.getenv("EFFECT_INBOX"))
    ?.let { file(it) } ?: file("inbox")
val inboxFiles: List<File> = inbox.listFiles { f -> f.isFile && f.extension == "kt" }?.sortedBy { it.name } ?: emptyList()

// The app sources the tester compiles, picked from app/ on every build (never edited here).
val appEffects = tasks.register<Sync>("syncAppEffects") {
    from(appSrc) {
        include("com/h4control/effects/**", "com/h4control/audio/AudioAnalyzer.kt", "com/h4control/util/Enums.kt")
        exclude("com/h4control/effects/LampEffects.kt") // per-lamp engines: not needed here
        inboxFiles.forEach { exclude("com/h4control/effects/builtin/${it.name}") }
    }
    from(inboxFiles) { into("com/h4control/effects/inbox") }
    into(layout.buildDirectory.dir("appSrc"))
}

// The Effect enum is generated from the effect files, as the app does (app/build.gradle.kts,
// GenerateEffectRegistry). Same scan, same names, same order: keep the two in step.
fun effectRegistry(files: List<File>): String {
    val head = Regex("""(?m)^[ \t]*(?:internal[ \t]+|public[ \t]+)?object[ \t]+(\w+)[ \t]*:[ \t]*(?:EffectSpec|LightEffect)[ \t]*\(""")
    val entries = files.filter { it.extension == "kt" }.sortedBy { it.path }.flatMap { f ->
        val text = f.readText()
        val pkg = Regex("""(?m)^package[ \t]+([\w.]+)""").find(text)!!.groupValues[1]
        head.findAll(text).map { m ->
            val args = constructorArgs(text, m.range.last + 1)
            val order = Regex("""(?<![\w.])order[ \t]*=[ \t]*(-?[\d_]+)""").find(args)?.groupValues?.get(1)
                ?.replace("_", "")?.toInt() ?: 500
            val obj = m.groupValues[1]
            val name = obj.replace(Regex("([a-z0-9])([A-Z])"), "$1_$2").replace(Regex("([A-Z])([A-Z][a-z])"), "$1_$2").uppercase()
            Triple(name, "$pkg.$obj", order)
        }.toList()
    }.sortedWith(compareBy<Triple<String, String, Int>> { it.third }.thenBy { it.first })
    return buildString {
        appendLine("// GENERATED for the effect tester, like the app's generateEffectRegistry.")
        appendLine("package com.h4control.effects")
        appendLine("enum class Effect(val spec: EffectSpec) {")
        entries.forEachIndexed { i, e -> appendLine("    ${e.first}(${e.second})${if (i == entries.lastIndex) ";" else ","}") }
        appendLine("    val title: String get() = spec.title")
        appendLine("    val subtitle: String get() = spec.subtitle")
        appendLine("    val builtIn: Boolean get() = spec.tile")
        appendLine("    fun title(count: Int) = spec.title(count)")
        appendLine("    fun subtitle(count: Int) = spec.subtitle(count)")
        appendLine("}")
    }
}

/** Text from [from] up to the ")" that closes the constructor call (skips strings). */
fun constructorArgs(text: String, from: Int): String {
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

val effectRegistryTask = tasks.register("generateEffectRegistry") {
    val src = files(appSrc.resolve("com/h4control/effects/builtin"), appSrc.resolve("com/h4control/effects/modes"))
    val inboxNames = inboxFiles.map { it.name }.toSet()
    val inboxList = inboxFiles
    val out = layout.buildDirectory.dir("generatedEffects")
    inputs.files(src, inboxList); inputs.property("inbox", inbox.path); outputs.dir(out)
    doLast {
        val dir = out.get().asFile.resolve("com/h4control/effects").apply { deleteRecursively(); mkdirs() }
        val app = src.asFileTree.files.filter { it.name !in inboxNames || it.parentFile.name == "modes" }
        dir.resolve("Effect.kt").writeText(effectRegistry(app + inboxList))
        // Which entries came from the inbox (the page and tester.sh mark them).
        val names = effectRegistry(inboxList.toList()).lines().mapNotNull { Regex("""^    (\w+)\(""").find(it)?.groupValues?.get(1) }
        dir.resolve("Inbox.kt").writeText(
            "// GENERATED: effects from the tester's inbox folder.\npackage com.h4control.effects\n" +
                "val INBOX_EFFECTS: Set<String> = setOf(${names.joinToString { "\"$it\"" }})\n"
        )
    }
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
            kotlin.srcDir(effectRegistryTask)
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
