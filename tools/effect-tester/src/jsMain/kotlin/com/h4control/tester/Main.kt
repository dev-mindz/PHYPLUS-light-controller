package com.h4control.tester

/**
 * Node command line (tools/effect-tester/tester.sh). Does nothing in the browser.
 *
 *   list                               every effect, its flags
 *   dups                               which effect looks like which, per grid (the app's duplicate check)
 *   show <EFFECT|all> [grid] [opts…]   text timeline (see [timeline])
 *
 * grid: 1x2 (default), 2x2, 1x4, 2x3, any RxC.
 * opts: sync multi alt invert levels full(no loop folding) speed=0.625 flashes=3 ms=2000 color=100 brightness=100
 */
fun main() {
    val argv: Array<String> = js("(typeof process !== 'undefined' && process.argv) ? process.argv.slice(2) : []").unsafeCast<Array<String>>()
    if (js("typeof window !== 'undefined'") as Boolean) return
    if (argv.isEmpty()) return // loaded as a library (web page, require()); tester.sh prints the usage
    when (argv[0]) {
        "list" -> effects().forEach {
            val fl = listOfNotNull("multicolor".takeIf { _ -> it.multicolor }, "alternate".takeIf { _ -> it.alternate }, "invert".takeIf { _ -> it.invert })
            println("${it.name.padEnd(16)} ${it.title.padEnd(14)} ${it.subtitle}" + if (fl.isEmpty()) "" else "  [default ${fl.joinToString("+")}]")
        }
        "dups" -> println(dupsTable())
        "show" -> show(argv.drop(1))
        else -> println(USAGE)
    }
}

private const val USAGE = """usage: tester.sh list | dups | show <EFFECT|all> [RxC] [sync] [multi] [alt] [invert] [levels] [full] [speed=0.625] [flashes=3] [ms=2000] [color=100] [brightness=100]"""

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
            speed = opt("speed")?.toDouble() ?: 0.625,
            flashes = opt("flashes")?.toInt() ?: 3,
            color = opt("color")?.toDouble() ?: 100.0,
            brightness = opt("brightness")?.toDouble() ?: 100.0,
            durationMs = opt("ms")?.toInt() ?: 2_000,
        )
        println(timeline(n, o, "levels" in a, "full" !in a))
    }
}
