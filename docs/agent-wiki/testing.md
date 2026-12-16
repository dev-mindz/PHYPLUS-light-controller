# Testing

- Local check: `./gradlew testReleaseUnitTest assembleRelease` (needs SDK 35 + `local.properties`).
- Unit tests in `app/src/test/java/com/h4control/`: protocol frames (`ProtocolTest`,
  `KingtoProtocolTest`), audio (`AudioAnalyzerTest`), effects rules (see effects-and-selection.md),
  `MorseTest`, `PresetTest`, `BulbReportTest`, `PulseTest`, `SolidFadeTest`.
- Screenshots: `screens/ScreenshotTest.kt` (Robolectric + Roborazzi, demo mode) runs only with
  `-Pscreenshots`; let CI (Screenshots workflow) do it. Robolectric does not capture dialogs.
  Send the owner every screenshot you look at.
- Real hardware: the owner tests the preview APK ("BeamCtl Pre") on his phone. Kingto is untested
  on hardware.
