package com.h4control.tester

/**
 * Node command line (tools/effect-tester/tester.sh). Does nothing in the browser.
 *
 *   list                               every effect, its flags
 *   dups                               which effect looks like which, per grid (the app's duplicate check)
 *   show <EFFECT|all> [grid] [opts…]   text timeline (see [timeline])
 *   check [EFFECT]                     run inbox effects (or the given one) on every grid, mode and
 *                                      colour toggle: crashes, effects that never light, look-alikes
 *
 * grid: 1x2 (default), 2x2, 1x4, 2x3, any RxC.
 * opts: sync multi alt invert bg bg=10 levels full(no loop folding) speed=0.625 flashes=3 ms=2000 color=100 brightness=100
 */
fun main() {
    val argv: Array<String> = js("(typeof process !== 'undefined' && process.argv) ? process.argv.slice(2) : []").unsafeCast<Array<String>>()
    if (js("typeof window !== 'undefined'") as Boolean) return
    if (argv.isEmpty()) return // loaded as a library (web page, require()); tester.sh prints the usage
    when (argv[0]) {
        "list" -> effects().forEach {
            val fl = listOfNotNull("multicolor".takeIf { _ -> it.multicolor }, "alternate".takeIf { _ -> it.alternate }, "invert".takeIf { _ -> it.invert }, "background".takeIf { _ -> it.background })
            println("${it.name.padEnd(16)} ${it.title.padEnd(14)} ${it.subtitle}" + (if (fl.isEmpty()) "" else "  [default ${fl.joinToString("+")}]") + if (it.inbox) "  (INBOX)" else "")
        }
        "dups" -> println(dupsTable())
        "show" -> show(argv.drop(1))
        "check" -> check(argv.drop(1).firstOrNull())
        else -> println(USAGE)
    }
}

private const val USAGE = """usage: tester.sh list | dups | check [EFFECT] | show <EFFECT|all> [RxC] [sync] [multi] [alt] [invert] [bg] [bg=10] [levels] [full] [speed=0.625] [flashes=3] [ms=2000] [color=100] [brightness=100]"""

val GRIDS = listOf(1 to 2, 2 to 1, 2 to 2, 1 to 4, 2 to 3, 3 to 2, 2 to 4)

/** Effect x grid: "." = unique there, otherwise the earlier effect it looks exactly like. */
@OptIn(ExperimentalJsExport::class)
@JsExport
fun dupsTable(): String {
    val sb = StringBuilder()
    for (sync in listOf(false, true)) {
        sb.append(if (sync) "SYNC mode\n" else "INDEPENDENT mode\n")
        sb.append("".padEnd(16)).append(GRIDS.joinToString("") { (r, c) -> "${r}x$c".padEnd(14) }).append('\n')
        for (e in effects()) {
            sb.append(e.name.padEnd(16))
            for ((r, c) in GRIDS) sb.append(duplicateOf(e.name, r, c, sync).ifEmpty { "." }.padEnd(14))
            sb.append('\n')
        }
        sb.append('\n')
    }
    return sb.toString().trimEnd()
}

private fun show(a: List<String>) {
    if (a.isEmpty()) { println(USAGE); return }
    val grid = a.drop(1).firstOrNull { Regex("""\d+x\d+""").matches(it) }?.split("x")?.map { it.toInt() } ?: listOf(1, 2)
    fun opt(k: String) = a.firstOrNull { it.startsWith("$k=") }?.substringAfter('=')
    val names = if (a[0].equals("all", true)) effects().map { it.name } else listOf(a[0].uppercase())
    for (n in names) {
        val info = effects().firstOrNull { it.name == n } ?: run { println("unknown effect $n (see: tester.sh list)"); return }
        // Like the app: picking the effect switches the toggles to its own flags; options on the
        // command line switch them on on top of that.
        val o = SimOptions(
            rows = grid[0], cols = grid[1], sync = "sync" in a,
            multicolor = "multi" in a || (info.multicolor && "alt" !in a),
            alternate = "alt" in a || (info.alternate && "multi" !in a),
            invert = "invert" in a || info.invert,
            background = "bg" in a || opt("bg") != null || info.background,
            backgroundLevel = opt("bg")?.toInt() ?: com.h4control.effects.DEFAULT_BACKGROUND,
            speed = opt("speed")?.toDouble() ?: 0.625,
            flashes = opt("flashes")?.toInt() ?: 3,
            color = opt("color")?.toDouble() ?: 100.0,
            brightness = opt("brightness")?.toDouble() ?: 100.0,
            durationMs = opt("ms")?.toInt() ?: 2_000,
        )
        println(timeline(n, o, "levels" in a, "full" !in a))
    }
}

private fun check(only: String?) {
    val names = only?.let { listOf(it.uppercase()) } ?: effects().filter { it.inbox }.map { it.name }
    if (names.isEmpty()) { println("inbox is empty: nothing to check (tester.sh check <EFFECT> checks one app effect)"); return }
    val flagSets = listOf(Triple(false, false, false), Triple(true, false, false), Triple(false, true, false), Triple(false, false, true))
    for (n in names) {
        val problems = ArrayList<String>()
        val looks = ArrayList<String>()
        for ((r, c) in GRIDS + listOf(1 to 1, 3 to 3)) for (sync in listOf(false, true)) for ((m, a, i) in flagSets) {
            val o = SimOptions(r, c, sync, m, a, i, durationMs = 4_000)
            val f = simulate(n, o)
            val where = "${r}x$c ${if (sync) "sync" else "indep"}${if (m) " multi" else ""}${if (a) " alt" else ""}${if (i) " invert" else ""}"
            lastError().takeIf { it.isNotEmpty() }?.let { problems += "$where: crashed: $it" }
            var lit = false
            var k = 0
            while (k < f.size) { if (f[k + 1] >= 0 && f[k + 3] > 0.0) lit = true; k += 4 }
            if (!lit && !i) problems += "$where: never lights a lamp"
            if (!m && !a && !i) duplicateOf(n, r, c, sync).takeIf { it.isNotEmpty() }?.let { looks += "${r}x$c ${if (sync) "sync" else "indep"} = $it" }
        }
        println("$n: " + if (problems.isEmpty()) "OK on every grid, mode and toggle" else "${problems.size} problem(s)")
        problems.distinct().take(12).forEach { println("  $it") }
        if (looks.isNotEmpty()) println("  looks the same as: " + looks.joinToString(", "))
    }
}
