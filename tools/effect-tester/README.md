# Effect tester

Plays the app's real effect code without building the APK or using a phone. The Kotlin sources in
`app/src/main/java/com/h4control/effects/` (engine + every file in `builtin/`) are compiled to
JavaScript as they are; nothing is copied or re-implemented, so the tester cannot drift from the app.
Only `src/jsMain/` holds tester code: a simulator with fake lamps in virtual time, a text timeline,
and tiny JS stand-ins for the few JVM names the effect code uses (`@Volatile`, `@Synchronized`,
`System`, `ConcurrentHashMap`).

## Command line (for AI agents: cheap, no screenshots)

```
tools/effect-tester/tester.sh list                 # every effect and its default colour flags
tools/effect-tester/tester.sh dups                 # which effect looks like which, per grid
tools/effect-tester/tester.sh show WIG_WAG 2x2     # text timeline of one effect
tools/effect-tester/tester.sh show all 1x4 multi speed=0.8 ms=3000
```

Options: `RxC` grid (default 1x2), `sync`, `multi`, `alt`, `invert`, `levels` (brightness numbers),
`full` (no loop folding), `speed=0.625` (0 slow … 1 fast, app default 0.625 = 240 ms cycle),
`flashes=3`, `ms=2000`, `color=100` (0 yellow … 100 white), `brightness=100`.
Like the app, an effect starts with its own default flags (e.g. Cruise strobe = Multicolor).

```
2x2 INDEPENDENT  WIG_WAG  speed 0.625 (cycle 240 ms)
  loop of 240 ms, seen 8 times in this run:
  W-|W-  120ms
  -W|-W  120ms
  end loop (repeats until stopped)
```

One character per lamp, rows split by `|`: `-` off, `W` white, `Y` yellow, `N` in between;
lowercase = dimmed; `F` = the lamp's own firmware flash (HW FLASH). The first build takes about a
minute (Gradle downloads Kotlin/JS and node); after that a run takes well under a second.

## Web page (for people)

```
./gradlew -p tools/effect-tester web     # writes tools/effect-tester/build/web/index.html
```

One self-contained HTML file: open it in any browser (offline works, only the fonts come from
Google). Grids 1x2 … 2x4 and custom up to 6x6, Independent / Sync, Multicolor / Alternate / Invert
with locks (hold, or tap the lock icon; the app's own lock rules), speed, flashes, lamp colour and
brightness. Every effect plays side by side in tile order, duplicates for the grid greyed and last,
and a matrix shows which effect looks like which on every grid (the app's `duplicateOf`).

## Trying a new effect

Drop the effect's `.kt` file in `app/src/main/java/com/h4control/effects/builtin/` (format:
`docs/effects/EFFECT_AUTHORING.md`). The tester generates the effect list the same way the app does
(`generateEffectRegistry`: every `object X : EffectSpec(` / `LightEffect(` in `builtin/` and `modes/`,
named UPPER_SNAKE of X, sorted by `order`), so nothing else is needed. Then run
`tester.sh show <NAME> …` on a few grids, or rebuild the page. Compile errors in the effect show up
here too, in seconds instead of a full APK build.
