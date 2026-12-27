# Instructions for Claude

BeamCtl: Android app (Kotlin/Compose) for LED headlight bulbs with the PHYPLUS BLE chip (H1, H3,
H4, H7, H8 … sold as KLightPlus / SPM LED / KVD). The code package stays `com.h4control`; the
applicationId is `com.devmindz.beamctl` (changed once on the owner's request, 2026-12-14) and must not
change again (installed apps could not update). Protocol: `docs/BLE_PROTOCOL.md`.
The owner talks Dutch; reply in Dutch in chat. Everything in the repo (app UI text, code,
comments, README, CHANGELOG, docs, commit messages) is in English.

## Branches (owner's rule)
- `main` = released versions only. `dev` = integration branch where finished work of all chats comes
  together and is tested as a whole. Never commit or push to `main` directly.
- Several chats work at the same time, each on its own branch (`feature/<topic>`, `fix/<topic>`, or a
  `claude/...` branch). Start a new branch from the latest `dev` (or merge `dev` into it before
  merging back).
- When the owner says a branch is done: merge it into `dev` and push `dev`. Keep both sides in
  `## Unreleased` of the CHANGELOG and in the README feature list; let the Screenshots workflow
  regenerate the PNGs instead of resolving image conflicts.
- When the owner says `dev` is tested: bump the version (see Versions) on `dev`, merge `dev` into
  `main` and push `main`; that triggers the real release. Then merge `main` back into `dev`.
- Every push to any branch other than `main` (feature branches and `dev`) makes a signed test APK
  (Preview workflow, newest 3 per branch are kept). A `dev` build is a public pre-release, tag
  `preview-dev-v<version>`, never "Latest". A build of any other branch is a draft release
  `preview-<branch>`, only visible when signed in with write access. These builds are named
  "BeamCtl Pre" (launcher, title; file `BeamCtl-pre-v<version>.apk`, gradle `-Pprerelease=true`);
  only builds from main are called "BeamCtl". The newest `dev` pre-release is the one to test everything together.

## Versions (owner's rule)
- On a work branch, do NOT touch `version.properties`: it holds main's version (e.g. 0.18).
  Write changes in `CHANGELOG.md` under `## Unreleased`.
- The Preview workflow numbers every branch build from one shared counter: 0.18.1, 0.18.2 …
  (versionCode major*10000 + minor*100 + N, e.g. 1803).
  It cannot see builds made on a laptop: put the highest one in `local_build` in `preview.yml`, otherwise
  the in-app updater does not offer the next `dev` build to a phone that has it.
- Only when merging into main (after the owner's go): bump `version.properties` to the next version
  (0.19 / versionCode 1900 = major*10000 + minor*100) and rename `## Unreleased` to `## 0.19`.

## Every release
This repository is PUBLIC. The signing key is not in it and must never be committed
(`keystore/`, `*.jks` are git-ignored). Never print, log or paste the key or its base64.
1. Check locally: `./gradlew testReleaseUnitTest assembleRelease` (debug-signed without the key).
2. On the branch: commit and push; the owner tests the preview APK, then it goes into `dev`.
3. After the owner's go for `dev`: bump the version and the CHANGELOG heading (see Versions) on
   `dev`, merge `dev` into `main` and push `main` (do not push tags: the cloud session may not, and the workflow makes the tag).
   The Release workflow sees the new versionName, builds the APK, signs it with the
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

## Token and context rules (owner's rule)
- Gradle: always run with `--quiet` or `--console=plain`. On failure read only the last ~30 lines
  of the error output (e.g. `./gradlew --console=plain testReleaseUnitTest 2>&1 | tail -30`).
- `adb logcat`: always filter on the app tag or `*:E` (e.g. `adb logcat -d -s H4BLE LightConnection` or
  `adb logcat -d *:E`). Never dump unfiltered logs.
- Never search or read `build/`, `.gradle/`, `.idea/`, `captures/`, `keystore/` or big binary/asset
  folders (`docs/media/`, APKs, MP4 files). PNGs only when checking screenshots (see Screenshots),
  never by searching through them. The list is in `.claudeignore`; `.claude/settings.json` denies reading them.

## Decisions already made
- Scanner filters on service UUID `FF01` (PHYPLUS) and, for Kingto lamps, service `FFD5`/`FFD0` or
  manufacturer id `0xD707`. Do NOT add a device-name filter: names differ per manufacturer while the
  chip/service stays the same. The lamp kind is decided from the GATT services after connecting.
- Kingto lamps (DRIVELIGHT / AI Tricolor): `docs/BLE_PROTOCOL_KINGTO.md`, frames in `KingtoProtocolTest`.
  Recovered from the APKs only; the owner has no such lamp, so keep it marked experimental.
- Protocol frames are covered by `ProtocolTest`; keep it passing. Audio detection: `AudioAnalyzerTest`.
- Music mode "phone audio" uses `android.media.audiofx.Visualizer` (session 0). Do NOT go back to
  MediaProjection / AudioPlaybackCapture: Spotify blocks it and the cast prompt blocks screen recording.
- Every color lives in `ui/Theme.kt` with a dark and a light value; screens only use `MaterialTheme.colorScheme` or
  `H4`, so new UI works in both themes by itself. `ThemeColorsTest` fails on a loose color; `ScreenshotTest.shot`
  renders every screen in both. Look at the light picture too (`docs/screenshots/light/` on the `screenshots` branch).
- Keep the feature list in `README.md` current.

## Agent wiki and skills
- Start every task by reading `docs/agent-wiki/index.md` and the pages that bear on it. After a
  change to code, behaviour or an owner decision, update the wiki in the same commit and append a
  line to `docs/agent-wiki/log.md` (skill `llm-wiki`). `wiki/` is the public GitHub wiki, not this.
- Vendored skills in `.claude/skills/`: `material-3`, `llm-wiki` and a selection of mattpocock
  skills (`grill-with-docs`, `grilling`, `domain-modeling`, `codebase-design`, `diagnosing-bugs`,
  `tdd`, `pr`, `retro`; see `MATTPOCOCK-SOURCE.md`), and the `ponytail` core skill (smallest
  complete change; no hooks). The owner chose NOT to use gstack, pstack or elephant-goldfish-model.

## Build environment (cloud session)
- Needs Android SDK platform 37.2 + build-tools 36 (`sdkmanager`, host `dl.google.com`) and
  `local.properties` with `sdk.dir=...`.
