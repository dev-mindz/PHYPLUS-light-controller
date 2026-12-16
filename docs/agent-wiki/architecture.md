# Architecture

Package `com.h4control` (never rename; applicationId must not change). Kotlin + Jetpack Compose.

## State and lifetime
- `LightController` owns all lamp state for the whole process (selection, per-lamp off set,
  running effects). `LightService` (foreground service) keeps the process alive during effects.
- `MainViewModel` is a thin UI bridge to `LightController`.
- `data/SettingsRepository` = DataStore (slots, presets, accent colour `accent_color`,
  `off_lamps`, `tipsSeen` ...). DataStore and `BeamColors` are process-wide (matters in tests).

## BLE (`ble/`)
- `LightBus`: owns every `LightConnection` and the scanner. Scan filter = service UUID `FF01`
  (PHYPLUS) or Kingto `FFD5`/`FFD0` / manufacturer `0xD707`. No device-name filter.
- `LightConnection`: one lamp; lamp kind is decided from GATT services after connecting.
- `Protocol` (PHYPLUS frames, `ProtocolTest`), `KingtoProtocol` (experimental, `KingtoProtocolTest`).
- `BulbDiagnoser` + `BulbReport`: Diagnose tab (scans every BLE device, no filter). `BleLog`: debug log.

## Effects (`effects/`)
- `Effect` enum (`EffectTypes.kt`) = the one effect list: stable names (saved in presets), tile and
  DEMO order. Each entry holds an `EffectSpec` (`EffectSpec.kt`): title, subtitle, `Glyph`,
  `ColorFlags` it is built around, `demoMs`, `blendInMs`, `usesFlashCount`, the animation `play()`
  and the duplicate `pattern()`. Built-in specs: one file each in `effects/builtin/`. New effect =
  new file + one enum line; nothing else (tiles, DEMO, duplicates, icons read the spec).
  No Android in `effects/` (planned web app reuse).
- `EffectsEngine`: runs a spec (`run` -> `spec.play(EffectRun)`), pads, Morse, emit/blend/fade.
  `effectToggles` / `musicToggles` = `ColorToggleBar` (flags + locks, `follow(ColorFlags)`).
- `Grid.kt`: sides, sweep order, `duplicateEffectOf` (via `spec.pattern`), `effectTiles` (tile order,
  duplicates last).
- `LampEffects`: detached per-lamp engines for deselected lamps.
- `CustomEffect` (block editor macros), `Morse`, `SolidFade` (0.2 s main-screen glide).

## Audio (`audio/`)
- `MusicInput` uses `android.media.audiofx.Visualizer` (session 0). Never MediaProjection.
- `AudioAnalyzer` turns frames into hits (`AudioAnalyzerTest`).

## UI (`ui/`)
- Screens: `MainScreen`, `EffectsSheet` (tabs = `SHEET_TABS` in `ui/sheet/SheetTab.kt`, each tab an object
  in its own file: preview, settings, body, scrolls, stop behaviour), `SetupScreen`
  (Settings: Lamps / Appearance / Advanced), `DebugScreen` + `DiagnoseTab`, `CustomEffectEditor`.
- Design system: `Theme.kt` (accent -> M3 dark scheme), `Design.kt` (Space/Corner tokens,
  SectionHeader, GroupCard, LocalShowHints), `Components.kt` (BeamToggleGroup), `Symbols.kt`
  (Material Symbols as ImageVectors, `Sym.X`).
- `TestRunner`: the on-device test sequence in Debug.
