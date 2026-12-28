# Architecture

Code package `com.h4control` (never rename). applicationId `com.devmindz.beamctl`: changed once from
`com.h4control` (owner, 2026-12-14, first release 0.22), must not change again. Kotlin + Jetpack Compose.

## State and lifetime
- `LightController` owns all lamp state for the whole process (selection, per-lamp off set,
  running effects). `LightService` (foreground service) keeps the process alive during effects.
- `MainViewModel` is a thin UI bridge to `LightController`.
- `data/SettingsRepository` = DataStore (slots, presets, accent colour `accent_color`,
  `off_lamps`, `tipsSeen` ...). DataStore and `BeamColors` are process-wide (matters in tests).
  Both stores use `resetWhenDamaged`: an unreadable file goes back to the defaults.

## BLE (`ble/`)
- `LightBus`: owns every `LightConnection` and the scanner. Scan filter = service UUID `FF01`
  (PHYPLUS) or Kingto `FFD5`/`FFD0` / manufacturer `0xD707`. No device-name filter.
- `LightConnection`: one lamp; lamp kind is decided from GATT services after connecting.
  `LightBus` listens for Bluetooth on/off: on = every link retries at once (not after its 1-15 s wait).
- `Protocol` (PHYPLUS frames, `ProtocolTest`), `KingtoProtocol` (experimental, `KingtoProtocolTest`).
- `BulbDiagnoser` + `BulbReport`: Diagnose tab (scans every BLE device, no filter). `BleLog`: debug log.
- `LogPrivacy.kt`: no lamp PIN, full address or line break from a device name in any text people share (log, crash, test
  report). New log lines go through `BleLog`; use `shortMac` / `logHex` where text is built outside it. The Diagnose report keeps the address.
- MAX lamps are stored per address and re-checked on each connection (`PhyplusDriver.startHandshake`); scan lists hold
  `MAX_FOUND` devices.

## Effects (`effects/`)
- `Effect` enum = the one effect list: stable names (saved in presets), tile and DEMO order. It is
  GENERATED (Gradle task `generateEffectRegistry` in `app/build.gradle.kts`, output
  `app/build/generated/effects/.../Effect.kt`) from every `object X : EffectSpec(` / `LightEffect(`
  in `effects/builtin/` and `effects/modes/`: entry = UPPER_SNAKE(X), sorted by the literal
  `order = N` arg (default 500), then name. Ranges per kind of effect: `docs/effects/EFFECT_AUTHORING.md` §4.
  DEMO 900, app modes (Custom/Music/Morse, `modes/AppModes.kt`) 1000+.
- Each entry holds an `EffectSpec` (`EffectSpec.kt`): title, subtitle, `Glyph`, `ColorFlags`,
  `order`, `demoMs`, `blendInMs`, `usesFlashCount`, the animation `play()` and the duplicate
  `pattern()`. New effect = ONE new file in `effects/builtin/`, nothing else.
- Removing an effect: delete its file, then map its old name in `Preset.decode`, or presets saved with
  it fall back to solid light. Double tap was removed 2026-12-23 (owner: N× strobe with 2 flashes
  covers it, do not add it back); its presets load as `TRIPLE_STROBE` with 2 flashes.
- Drop-in effects (owner 2026-12-16, "effects factory"; written by an outside AI from
  `docs/effects/EFFECT_AUTHORING.md`) extend `LightEffect` (`LightEffect.kt`) and only see `Lights`
  (lamps, halves, path, rings, half/flash/flashCount, on/off/paint/wait/forever). Their `pattern()`
  is derived by playing them on a simulated clock (`samplePattern`), so they never describe
  themselves twice. A drop-in that throws shows steady light instead of crashing the app.
  Synced (owner 12-16: all lamps must do the same): a drop-in then sees ONE lamp on 1x1 and `Lights`
  copies every call to all real lamps; EffectConformanceTest checks every lamp gets the same frames.
  The 18 older built-ins still use the engine directly. Examples: `Chase.kt`, `RandomFlash.kt`.
  Owner's inbox for new effect files: `C:\Claude\BeamCtl\effects-inbox` on his laptop.
  No Android or `java.*` in `effects/` (the web effect tester compiles it with Kotlin/JS).
- `EffectsEngine`: runs a spec (`run` -> `spec.play(EffectRun)`), pads, Morse, emit/blend/fade.
  `effectToggles` / `musicToggles` = `ColorToggleBar` (flags + locks, `follow(ColorFlags)`).
- `Grid.kt`: sides, sweep order, `duplicateEffectOf` (via `spec.pattern`), `effectTiles` (tile order,
  duplicates last).
- `LampEffects`: detached per-lamp engines for deselected lamps.
- `CustomEffect` (block editor macros), `Morse`, `SolidFade` (0.2 s main-screen glide).

## Audio (`audio/`)
- `MusicInput` uses `android.media.audiofx.Visualizer` (session 0). Never MediaProjection.
- `AudioAnalyzer` turns frames into hits (`AudioAnalyzerTest`); `KickTracker` adds hard kicks, breaks and drops
  (`KickTrackerTest`: made-up songs, thresholds not tuned on real music yet).
- `MusicMode` = tile order; a removed mode needs a replacement in `MusicMode.ofName` (saved by name). Auto mix
  picks from `mixModes`, `EffectsEngine.musicPlaying` says which one plays (`MusicModesTest`).
- Capture and effect belong together: music mode on = one `MusicInput.capture`. The collector in
  `LightController.init` ends a capture nobody uses, but never while a start still waits
  (`EffectsEngine.startsWaiting`) and only that one capture (`music.stop(only)`), so a quick off / on survives.

## In-app updater (`update/`, `ui/UpdateSection.kt`)
- `Updater` (in `H4App`, own DataStore `updates`): state, check, download, clean-up. `AppRelease.kt` reads GitHub's list
  of releases: `v0.22` = release, `preview-dev-v0.22.3` = test version; versionCode comes from the tag with the
  workflows' sum, so changing tags or that sum breaks updates of installed apps. `ApkCheck` = SHA-256, app id, key, version.
- Owner 2026-12-26: checks only when the app is opened, at most once a day, never in the background. `Later` = quiet until
  the next version. Android's installer (ACTION_VIEW, FileProvider) does the installing and asks for the permission.
  `MainActivity.installUpdate` stops a running effect first, so the lamps do not stay dark when the app closes.
- A VPN or ad blocker can block api.github.com (seen with AdGuard, 2026-12-27); the no-connection text says so.
- The installer opens by itself only while the app is on screen (`Updater.downloaded` has no replay).
- `-Pupdater=false` (`BuildConfig.UPDATER`, `src/updater/AndroidManifest.xml`) leaves it out, permissions too: for the Google
  Play `.aab`, built by hand (see README, Build). Releases only contain the APK (owner 2026-12-27).
- Never checks in demo mode (`bus.demo`), so tests stay offline.

## UI (`ui/`)
- Screens: `MainScreen`, `EffectsSheet` (tabs = `SHEET_TABS` in `ui/sheet/SheetTab.kt`, each tab an object
  in its own file: preview, settings, body, scrolls, stop behaviour), `SetupScreen`
  (Settings: Lamps / Appearance / Advanced / Updates), `DebugScreen` + `DiagnoseTab`, `CustomEffectEditor`.
- Design system: `Theme.kt` (accent -> M3 dark scheme), `Design.kt` (Space/Corner tokens,
  SectionHeader, GroupCard, LocalShowHints), `Components.kt` (BeamToggleGroup), `Symbols.kt`
  (Material Symbols as ImageVectors, `Sym.X`).
- `TestRunner`: the on-device test sequence in Debug.
