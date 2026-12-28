# Contributing to BeamCtl

BeamCtl is a small personal project, but bug reports and ideas are welcome.

## Reporting a bug or idea

Open an [issue](../../issues/new/choose) and pick **Bug report** or **Feature request**.
For bugs, the app version (Settings > About), your phone, the lamp type and the log from the
Debug screen help the most.

Issues are public. Versions after 0.22 hide the lamp's PIN and Bluetooth address in the log. In a log or crash
report from 0.22 or older, first remove the lines with `K PIN` or `K CHANGE PIN` and every address (`AA:BB:CC:DD:EE:FF`).

## Code changes

1. Fork the repo and branch from `dev` (`fix/<topic>` or `feature/<topic>`).
2. Keep the change small and focused on one thing.
3. Run `./gradlew testReleaseUnitTest assembleRelease`; `ProtocolTest` must keep passing.
4. Add a line to `CHANGELOG.md` under `## Unreleased`.
5. Open a pull request against `dev`. `main` only receives releases.

Rules for the code:

- UI is Jetpack Compose with Material 3 (Expressive) components only.
- All text in the repo (UI, code, comments, docs, commits) is in English.
- Do not change the code package `com.h4control` or the applicationId `com.devmindz.beamctl`. The id was
  changed once, for 0.22; another change would again stop installed apps from updating.
- Protocol changes: update `docs/BLE_PROTOCOL.md` and add frames to `ProtocolTest`.
- Never commit signing keys (`keystore/`, `*.jks`).

Questions? Open an issue.
