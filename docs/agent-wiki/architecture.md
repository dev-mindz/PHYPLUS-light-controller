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
- `EffectsEngine`: `Effect` enum, grid order, `duplicateOf` (see effects-and-selection.md).
- `LampEffects`: detached per-lamp engines for deselected lamps.
- `CustomEffect` (block editor macros), `Morse`, `SolidFade` (0.2 s main-screen glide).

## Audio (`audio/`)
- `MusicInput` uses `android.media.audiofx.Visualizer` (session 0). Never MediaProjection.
- `AudioAnalyzer` turns frames into hits (`AudioAnalyzerTest`).

## UI (`ui/`)
- Screens: `MainScreen`, `EffectsSheet` (Effects / Music / Pads / Morse tabs), `SetupScreen`
  (Settings: Lamps / Appearance / Advanced), `DebugScreen` + `DiagnoseTab`, `CustomEffectEditor`.
- Design system: `Theme.kt` (accent -> M3 dark scheme), `Design.kt` (Space/Corner tokens,
  SectionHeader, GroupCard, LocalShowHints), `Components.kt` (BeamToggleGroup), `Symbols.kt`
  (Material Symbols as ImageVectors, `Sym.X`).
- `TestRunner`: the on-device test sequence in Debug.
