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

Options: `RxC` grid (default 1x2), `sync`, `multi`, `alt`, `invert`, `bg` or `bg=10` (background, %), `levels` (brightness numbers),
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
Google). Grids 1x2 … 2x4 and custom up to 6x6, Independent / Sync, Multicolor / Alternate / Invert / Background
with locks (hold, or tap the lock icon; the app's own lock rules), speed, flashes, lamp colour and
brightness. Every effect plays side by side in tile order, duplicates for the grid greyed and last,
and a matrix shows which effect looks like which on every grid (the app's `duplicateOf`).

## Trying a new effect (inbox)

New effect files do not have to go into the app to be tried. Put the `.kt` files (format:
`docs/effects/EFFECT_AUTHORING.md`) in an inbox folder; the tester compiles them with the app's
effects and lists them first, marked INBOX. A file with the same name as one in `effects/builtin/`
replaces that effect in the tester. Nothing in `app/` changes.

- Default inbox: `tools/effect-tester/inbox/` (git-ignored). Another folder: `-Pinbox=<folder>`
  for Gradle or `EFFECT_INBOX=<folder>` for `tester.sh`.
- `tester.sh check` runs every inbox effect on every grid, mode and colour toggle and lists crashes,
  effects that never light a lamp, and which grids make it look like an existing effect.
- Windows: double-click `test-inbox.cmd` (inbox = the `effects-inbox` folder next to the repository
  folder, or pass a folder). It builds the page and opens it; a file that does not compile stops the
  build with the file and line. Needs a JDK (the same one that builds the app).
- A crashing effect gets a red tile on the page and an ERROR line in the timeline; in the app the
  lamps would show their own light instead.

When an effect is good, move its file to `app/src/main/java/com/h4control/effects/builtin/`: the app
picks it up the same way (`generateEffectRegistry`).
