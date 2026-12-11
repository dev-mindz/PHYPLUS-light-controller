# Instructions for Claude

BeamCtl: Android app (Kotlin/Compose) for LED headlight bulbs with the PHYPLUS BLE chip (H1, H3,
H4, H7, H8 … sold as KLightPlus / SPM LED / KVD). The code package stays `com.h4control` and the
applicationId must never change (installed apps could not update). Protocol: `docs/BLE_PROTOCOL.md`.
The owner talks Dutch; reply in Dutch in chat. Everything in the repo (app UI text, code,
comments, README, CHANGELOG, docs, commit messages) is in English.

## Branches (owner's rule)
- Never commit or push to `main` directly. Work on a branch (`feature/<topic>` or `fix/<topic>`),
  push the branch, and only merge into `main` when the owner says so.
- Every push to a branch makes a signed test APK: pre-release `preview-<branch>` on the Releases page
  (Preview workflow). Point the owner there to test before merging.
- After the owner approves: merge the branch into `main` (fast-forward or merge commit) and push `main`;
  that triggers the real release.

## Every release
This repository is PUBLIC. The signing key is not in it and must never be committed
(`keystore/`, `*.jks` are git-ignored). Never print, log or paste the key or its base64.
1. Bump `versionCode` (+1, never reuse) and `versionName` in `version.properties`.
2. Add the release to `CHANGELOG.md` under `## <versionName>`.
3. Check locally: `./gradlew testReleaseUnitTest assembleRelease` (debug-signed without the key).
4. On the branch: commit and push; test with the preview APK. After the owner's go: merge into
   and push `main` (do not push tags: the cloud session may not, and the workflow makes
   the tag). The Release workflow sees the new versionName, builds the APK, signs it with the
   `KEYSTORE_BASE64` secret and publishes it on the Releases page.
   Tell the owner to download it from there (a locally built APK is NOT signed with the release key
   and cannot update the installed app).

## Screenshots (README)
- `app/src/test/.../screens/ScreenshotTest.kt` renders the real app in demo mode (Robolectric +
  Roborazzi, fake lamps). It only runs with `-Pscreenshots`; locally Maven Central may rate-limit
  the Robolectric jar, so let CI do it.
- The Screenshots workflow runs on every push that touches the app, the screens test or the version
  (any branch), force-pushes the PNGs to the `screenshots` branch and commits them to the work
  branch itself. No owner approval needed (owner's decision): the README must never show an outdated
  app. After a push, `git pull --rebase` before the next push (the bot may have added a commit).
- Look at the new screenshots after each run (`git fetch origin screenshots`) to catch broken renders.
- New screen or changed flow: update the test so the README stays accurate.
- Show the owner every screenshot you look at while testing (send the PNG files in chat), not
  only the ones meant for the README, and not only a description of them.

## Decisions already made
- Scanner filters on service UUID `FF01` only. Do NOT add a device-name filter: names differ per
  manufacturer while the chip/service stays the same.
- Protocol frames are covered by `ProtocolTest`; keep it passing. Audio detection: `AudioAnalyzerTest`.
- Music mode "phone audio" uses `android.media.audiofx.Visualizer` (session 0). Do NOT go back to
  MediaProjection / AudioPlaybackCapture: Spotify blocks it and the cast prompt blocks screen recording.
- Keep the feature list in `README.md` current.

## Build environment (cloud session)
- Needs Android SDK platform 35 + build-tools 35 (`sdkmanager`, host `dl.google.com`) and
  `local.properties` with `sdk.dir=...`.
