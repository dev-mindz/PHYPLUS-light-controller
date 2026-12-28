# Testing

- Local check: `./gradlew testReleaseUnitTest assembleRelease` (needs SDK platform 37.2, build-tools 36
  and `local.properties`).
- Unit tests in `app/src/test/java/com/h4control/`: protocol frames (`ProtocolTest`,
  `KingtoProtocolTest`), audio (`AudioAnalyzerTest`), effects rules (see effects-and-selection.md),
  `BleLogTest` (also: no PIN or address in the log), `LampHandshakeTest` (MAX, PIN, full scan list), `MorseTest`, `PresetTest`, `BulbReportTest`, `PulseTest`, `SolidFadeTest`.
- `FrameRecordingTest` = golden fingerprint of every frame (refactoring net). It skips effects that
  are not in `golden.txt` (also in the DEMO, via `Demo.only`), so a drop-in effect needs no new
  recording. `EffectConformanceTest` = the gate for drop-ins: every tile on 1x1..3x3, both modes,
  each toggle, 3 speeds, partial selection; no throw, lights something, 0..100, >= 30 ms per lamp,
  clean stop, name rules, look-alike detection (Chase = Wig-wag on 1x2).
- Screenshots: `screens/ScreenshotTest.kt` (Robolectric + Roborazzi, demo mode) runs only with
  `-Pscreenshots`; let CI (Screenshots workflow) do it. `shot(name)` renders dark and light (`light/<name>.png`). Robolectric does not capture dialogs.
  A text field in a dialog keeps Robolectric busy forever (AppNotIdle) unless it has a fixed width: test the
  screen with `setContent` and a fake callback instead of opening the rename dialog.
  Send the owner every screenshot you look at.
- `MusicSwitchTest` (Robolectric, fake Visualizer / mic, real `LightController`): music mode on / off / source in
  quick succession. Runs with the screenshots (`-Pscreenshots`, Screenshots workflow).
- `AppReleaseTest` (plain) and `UpdaterTest` (Robolectric, fake GitHub, with `-Pscreenshots`): the in-app updater.
  The wavy progress bar never idles: stop `mainClock` around it. The APK check itself needs a real Android.
- Real hardware: the owner tests the preview APK ("BeamCtl Pre"; from `dev` a public pre-release, from other branches a draft: GitHub login needed) on his phone. Kingto is untested
  on hardware.
- Effect tester (`tools/effect-tester/`, see its README): the real effect code compiled to JS.
  `tools/effect-tester/tester.sh show <EFFECT> <RxC> [multi|alt|invert|bg|sync]` prints a text timeline
  in under a second; `tester.sh dups` prints the duplicate matrix. Try new effects there before any
  APK or phone test: Gemini's files go in an inbox folder (default `tools/effect-tester/inbox/`,
  `EFFECT_INBOX=<dir>`), never straight into builtin/; `tester.sh check` lists crashes and look-alikes.
  Owner's inbox: C:\Claude\BeamCtl\effects-inbox (laptop), `test-inbox.cmd` builds + opens the page there. `./gradlew -p tools/effect-tester web` builds a one-file web page with every
  effect animated per grid. Keep effect code free of JVM-only APIs (e.g. `toSortedMap`), or the
  tester stops compiling; JVM names it already covers are in `src/jsMain/.../JsShims.kt`.
- CI: Preview tests and builds every push to dev and work branches that touches the app or the Gradle files;
  a failure stops the test APK. Build does the same on main and for pull requests from forks only.
