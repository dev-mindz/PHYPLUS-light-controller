# Testing

- Local check: `./gradlew testReleaseUnitTest assembleRelease` (needs SDK 35 + `local.properties`).
- Unit tests in `app/src/test/java/com/h4control/`: protocol frames (`ProtocolTest`,
  `KingtoProtocolTest`), audio (`AudioAnalyzerTest`), effects rules (see effects-and-selection.md),
  `MorseTest`, `PresetTest`, `BulbReportTest`, `PulseTest`, `SolidFadeTest`.
- `FrameRecordingTest` = golden fingerprint of every frame (refactoring net). It skips effects that
  are not in `golden.txt` (also in the DEMO, via `Demo.only`), so a drop-in effect needs no new
  recording. `EffectConformanceTest` = the gate for drop-ins: every tile on 1x1..3x3, both modes,
  each toggle, 3 speeds, partial selection; no throw, lights something, 0..100, >= 30 ms per lamp,
  clean stop, name rules, look-alike detection (Chase = Wig-wag on 1x2).
- Screenshots: `screens/ScreenshotTest.kt` (Robolectric + Roborazzi, demo mode) runs only with
  `-Pscreenshots`; let CI (Screenshots workflow) do it. Robolectric does not capture dialogs.
  Send the owner every screenshot you look at.
- Real hardware: the owner tests the preview APK ("BeamCtl Pre") on his phone. Kingto is untested
  on hardware.
