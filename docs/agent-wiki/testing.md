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
- Effect tester (`tools/effect-tester/`, see its README): the real effect code compiled to JS.
  `tools/effect-tester/tester.sh show <EFFECT> <RxC> [multi|alt|invert|sync]` prints a text timeline
  in under a second; `tester.sh dups` prints the duplicate matrix. Try new effects there before any
  APK or phone test. `./gradlew -p tools/effect-tester web` builds a one-file web page with every
  effect animated per grid. Keep effect code free of JVM-only APIs (e.g. `toSortedMap`), or the
  tester stops compiling; JVM names it already covers are in `src/jsMain/.../JsShims.kt`.
