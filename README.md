# BeamCtl
### Install

[<img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="54">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/dev-mindz/PHYPLUS-light-controller)

**With [Obtainium](https://github.com/ImranR98/Obtainium)** (gets every new release automatically): tap the
button above on your phone. Obtainium adds the app from this repository's Releases page and notifies you
of updates.

**By hand:** download the latest `BeamCtl-v*.apk` from the [Releases](../../releases) page, open it on your phone and
allow "install unknown apps". Android 8 or newer; Bluetooth, notification and (for music mode) audio permission.

**Updates from the app itself** (0.22 and newer): BeamCtl looks for a new version when you open it, at most once a
day and never in the background. You can also tap "Check for updates" at the bottom of Settings. It downloads the new
version and opens Android's installer; the first time, Android asks you to allow BeamCtl to install apps. Your lamps
and settings stay.
- **Check fails?** A VPN or ad blocker (AdGuard, for example) can block it. Pause it for a moment and check again.
- **Test versions** (a switch in the same place, off by default) also offers builds that are still being tested. Things
  can break and you can lose your lamps, presets and custom effects. Going back to an older version means
  uninstalling the app, which deletes all of that.

Coming from 0.21 or older? 0.22 installs as a new app, once: see the notes on the [Releases](../../releases) page.

## Demo

<a href="docs/media/beamctl-showcase.mp4"><img src="docs/media/beamctl-showcase.gif" width="300" alt="BeamCtl demo: presets, effects, drum pads, music mode, Morse and landscape"></a>
<a href="docs/media/beamctl-car.mp4"><img src="docs/media/beamctl-car-portrait.gif" width="300" alt="BeamCtl controlling the lights in a real car"></a>

Full video (61 s, recorded in the app's demo mode): [`beamctl-showcase.mp4`](docs/media/beamctl-showcase.mp4)

In a real car (31 s): [`beamctl-car.mp4`](docs/media/beamctl-car.mp4)

## About

Android app (Kotlin, Jetpack Compose, Material 3) to control LED headlight bulbs with the PHYPLUS BLE chip
(H1, H3, H4, H7, H8 …, sold as KLightPlus / SPM LED / KVD)
over Bluetooth Low Energy. Replaces the original "KVD" app (`com.spmled.lamp`). The protocol was
recovered from that APK and then measured on real lamps: see [`docs/BLE_PROTOCOL.md`](docs/BLE_PROTOCOL.md).

Research on other app-controlled white/yellow bulbs, apps, chips and protocols: see the
[wiki](../../wiki) (sources in [`wiki/`](wiki/)).

Current version: see `version.properties`. What changed per version: [`CHANGELOG.md`](CHANGELOG.md).

### Kingto lamps (experimental)

A second family of bulbs (Shenzhen Kingto, controlled by the DRIVELIGHT and AI Tricolor apps) uses a
different chip and protocol (service `FFD5`). BeamCtl recognises these lamps by their services when it
connects and speaks their protocol: white/yellow mix, brightness, on/off and the lamp's built-in flash, so
the effects and music mode work on them too. A lamp locked with a 4-digit code gets its own PIN in setup
(PIN button; default `1234`). This protocol was recovered from the vendor APKs only and has
**not been tested on a real lamp yet**: see [`docs/BLE_PROTOCOL_KINGTO.md`](docs/BLE_PROTOCOL_KINGTO.md).
Test reports (the debug log) are very welcome. **Before you post a log in public:** versions after 0.22 hide the lamp's
PIN and Bluetooth address; in a log from 0.22 or older, remove the lines with `K PIN` or `K CHANGE PIN` and every
address (`AA:BB:CC:DD:EE:FF`) yourself.

Which bulbs this probably covers: bulbs controlled by the **DRIVELIGHT**, **AI Tricolor** or **LightsUp**
(lightsup.pro) apps. All three speak this same protocol (two share one code base, LightsUp was checked with a
fake lamp). Auxbeam (auxbeam.com) bulbs are said to use the AI Tricolor app, so they will most likely work too.
Not confirmed on real hardware yet.

## Screenshots

| Main | Effects | Pads |
|---|---|---|
| <img src="docs/screenshots/main.png" width="250" alt="Main screen"> | <img src="docs/screenshots/effects.png" width="250" alt="Effects"> | <img src="docs/screenshots/pads.png" width="250" alt="Pads"> |

| Music mode | Morse code | Connect lamps |
|---|---|---|
| <img src="docs/screenshots/music.png" width="250" alt="Music mode"> | <img src="docs/screenshots/morse.png" width="250" alt="Morse code"> | <img src="docs/screenshots/connect.png" width="250" alt="BLE and grid setup"> |

| Accent color setting | Main screen, blue accent | Updates |
|---|---|---|
| <img src="docs/screenshots/accent.png" width="250" alt="Accent color setting"> | <img src="docs/screenshots/main-accent.png" width="250" alt="Main screen with a blue accent"> | <img src="docs/screenshots/updates.png" width="250" alt="Updates in Settings"> |

| Light mode: main screen | Light mode: effects | Light mode: music |
|---|---|---|
| <img src="docs/screenshots/light/main.png" width="250" alt="Main screen in light mode"> | <img src="docs/screenshots/light/effects.png" width="250" alt="Effects in light mode"> | <img src="docs/screenshots/light/music.png" width="250" alt="Music mode in light mode"> |

Generated from the real app in demo mode (two simulated lamps) by `ScreenshotTest`.

## Features

**Main screen**
- Grid of lamps (1x2, 2x2, 1x4 or custom), with connection status and brightness per lamp.
- Color temperature 6000K / 4300K / 3000K, or hold for a slider with any shade between white and yellow.
- Brightness 100 / 75 / 50 / 25 %, or hold for a slider.
- Four user presets (P1–P4): hold to save an exact copy of the current state (on/off, colour and brightness
  per light, which effect, music mode or Morse text runs on which lamp and the effect settings), tap to bring it
  all back on all its lamps, whatever is selected.
  The buttons show dice pips; the tapped preset lights up in its colour and blinks along with its effect.
- Per-lamp selection; power on/off for the selected lamps (none selected = all), lock (hold the lock icon 3 s; Effects stays shut, power keeps working), triple-tap = panic reset to normal light.

**Effects** (tap = on/off, hold = only while pressed)
- Wig-wag, N× strobe, Stack, Sweep, Checker, Center out, Top / bottom, Crossfire,
  Cruise strobe, Halogen glow, Dual tone, Turbo ramp, Pulse, Color shift, Rapid strobe, Random flash,
  Chase, firmware flash (HW flash), and DEMO: a showcase that loops through every colour, brightness and effect.
- 24 themed effects, each with its own movement: Heartbeat, Afterglow, Roulette, Coin attract, Giant shadow,
  Endless tunnel, Station boot, Birthday blow, Arc start, Redline shift, Self destruct, Panic to calm, Warp jump,
  BBQ whoosh, Sonar ping, Second date, Robot blink, Thunderstorm, Hail barrage, Glitch, Dying tube,
  Campfire, Firefly drift and In love glow. Multicolor on gives each its two-colour look, off the lamps' own colour.
- Per light or synced, adjustable flash count (1–10), speed.
- MULTICOLOR (every flash swaps white/yellow), ALTERNATE (every round swaps colour), INVERT. Picking an
  effect sets them to what it is built around (Cruise strobe and Dual tone: Multicolor); hold a toggle
  to lock it, then it keeps its value whatever you pick.
- BACKGROUND: between flashes the lamps glow in the opposite colour instead of going dark, at 1–50 % of their current
  brightness (slider, 10 % by default). Works with every effect that goes dark, except HW flash.
- Preview and toggles stay in view while you scroll; flashes, per light / synced, speed and background fold away behind an
  arrow (phone upright).
- Effects that look exactly like another one on your grid are greyed out and move to the end.
- Effects follow each lamp's live colour and brightness; smooth start and stop.
- Effects run only on the lamps selected on the main screen; deselected lamps keep their own effect,
  so different lamps can run different effects. On bigger grids Sweep and Pulse move over every single lamp.
- **Custom effects**: building blocks (FLASH / ON / OFF / WAIT / COLOR) for all, left, right, inner, outer,
  top, bottom or one lamp.
  Saved on the phone and kept across updates.

**Pads**
- MPC-style pads laid out like your grid, filling the screen, multi-touch. Lamps on by default and a pad
  switches its lamp off; INVERT reverses that. STROBE: holding a pad strobes that lamp (speed slider).

**Music mode**
- Source: PHONE AUDIO (everything the phone plays, Spotify included, over Bluetooth/aux/speaker; uses the
  Android Visualizer) or MIC.
- Bass flash, Bass pulse and Glow (soft light that lifts on the kick, never dark) use all lamps together.
- Beat chase (every kick one lamp on), Beat roulette (a random lamp, all of them on a hard kick) and Level meter
  move over the lamps.
- Bass + hats (kick yellow, hi-hat white), Hat sparkle (bass on one side, quick white ticks on the other) and Split.
- Double hit (a hard kick flashes two or three times), Drop (dims slowly in the break, strobes when the bass comes
  back) and Color fade (always lit, from yellow to white with the treble).
- Auto mix plays all of these in a random order, another one every 32 kicks, and shows which one is on.
- Sensitivity and sync delay (0–500 ms, to match the Bluetooth latency of a car radio).
- The sliders fold away behind an arrow under the toggles (phone upright).
- Its own MULTICOLOR / ALTERNATE / INVERT / BACKGROUND, separate from the effects (like the pads), with the same
  follow-the-mode and hold-to-lock (Bass + hats: Multicolor = kick yellow, hi-hat white).

**Morse code**
- One-tap SOS button (tap again to stop), or type your own text (letters, digits, common punctuation);
  characters Morse does not know turn red.
- Lights off button: the lamps stay dark between sends so you can count the flashes; Stop effects
  turns them back on.
- All lamps flash it together in their own colour; the current letter is highlighted while sending.
- Speed 5–30 words per minute, repeat or send once. Text, speed and repeat are remembered;
  presets can store a Morse message too.

**Setup & debug**
- Scan for service `FF01` and Kingto lamps (or "Show all"), stable list, sort by signal, Blink to identify a lamp,
  drag to swap lamps, names per slot.
- Material 3 design, light and dark (Settings: follow the phone, light or dark): 8 dp spacing grid, M3 type scale, app bars and components, Material Symbols (Rounded) icons. Pick the accent color in Settings: amber (default), eight other presets or any
  custom color (hue / saturation / brightness, or type its color code). Lamp colors on screen always stay true.
- Updates from the app itself, at the bottom of Settings: looks on GitHub for a newer version when you open the app, at
  most once a day (can be turned off) or with "Check for updates", shows what is new, downloads the APK, checks it and
  opens Android's installer. "Test versions" also offers the public builds of `dev`, after a warning.
- Debug mode: live BLE log (TX/RX/CONN/ERR), raw hex console, speed test, test sequence with report,
  crash log, everything shareable as a text file.
- Diagnose a bulb (debug screen, Diagnose tab): scans every Bluetooth device, reads the advertisement and
  the full GATT table of the one you tap (read-only, nothing is written), shows which lamp family it
  matches (PHYPLUS, Kingto, other known families or unknown) and shares the report as text or JSON.

BeamCtl uses the internet only for those updates: it asks GitHub for the list of releases and downloads the APK, without
sending anything about you or your lamps (GitHub sees an IP address, like every website). No ads, no tracking, no account.

Effects and music keep running with the screen off (foreground service with STOP in the notification).

## Build

```
export ANDROID_HOME=/path/to/android-sdk   # platform 37.2 + build-tools 36, JDK 17+
./gradlew testReleaseUnitTest assembleRelease
# → app/build/outputs/beamctl/release/BeamCtl-v<versionName>.apk (signed with keystore/h4control.jks)
```

`-Pupdater=false` leaves out the in-app updater with its internet and install permissions (for Google Play, which does not
allow an app to update itself). Releases only contain the APK. The app bundle for Google Play is made by hand:

```
./gradlew bundleRelease -Pupdater=false
# → app/build/outputs/bundle/release/app-release.aab
```

minSdk 26 (Android 8), target SDK 36, compile SDK 37.2.

## Structure (`app/src/main/java/com/h4control/`)

| Path | What |
|---|---|
| `ble/Protocol.kt` | Frames + CRC-8 (poly `0xC9`, init `0x99`), decoder for the log |
| `ble/LightConnection.kt` | One GATT link: connect, CCCD, ACK flow control (max 2 frames in flight), "latest wins" colour frames, auto-reconnect |
| `ble/PhyplusDriver.kt`, `ble/KingtoDriver.kt` | What differs per lamp family (behind `LampDriver`): characteristics, handshake, colour frames, notifications |
| `ble/LightBus.kt` | All links + scanner, Blink, synced firmware flash |
| `ble/BleLog.kt` | Ring-buffer log and per-lamp statistics |
| `data/SettingsRepository.kt` | DataStore: grid, MAC → slot, names, colour/brightness, presets, custom effects |
| `data/Models.kt`, `data/Preset.kt` | Slots, app config, and the text format presets are saved as |
| `effects/EffectsEngine.kt` | Runs effects, pads and Morse (coroutines); music and custom loops in `MusicLoop.kt`, `CustomLoop.kt` |
| `effects/EffectSpec.kt`, `builtin/` | One file per effect (tile text, icon, colour flags, order, animation); the build generates the `Effect` list from that folder |
| `effects/LightEffect.kt` | The drop-in effect API: a new effect is one file, see [docs/effects/EFFECT_AUTHORING.md](docs/effects/EFFECT_AUTHORING.md) |
| `effects/Grid.kt` | Lamp geometry: left / right, sweep order, wave offsets, effects that look alike on small grids |
| `effects/CustomEffect.kt` | Model and storage format of custom effects |
| `audio/AudioAnalyzer.kt` | Bass / hi-hat / level + beat detection with auto gain (pure Kotlin, unit-tested) |
| `audio/MusicInput.kt` | Audio input: Visualizer (phone output) or AudioRecord (mic) |
| `service/LightService.kt` | Foreground service (`connectedDevice` + `microphone`) while an effect runs |
| `LightController.kt` | Glue: state, 50 ms slider throttle, restore/panic |
| `PresetManager.kt`, `EffectPrefs.kt`, `DebugTools.kt` | Presets; saved Music / Morse / speed settings (own DataStore); raw console, rate test, log header |
| `TestRunner.kt` | Test sequence on the debug screen |
| `update/` | In-app updater: list of releases, download, check of the APK, notification |
| `ui/` | Main screen, effect editor, setup, debug screen (one file per tab) |
| `ui/sheet/` | Effects sheet: one file per tab (Effects, Pads, Music, Morse), each a `SheetTab` listed in `SheetTab.kt`, plus shared parts |

Tests (`app/src/test/`): `ProtocolTest` (frames against the constants in the original app) and
`AudioAnalyzerTest` (kick/hi-hat detection on synthetic audio).

## Measured on real lamps

- Every frame is acknowledged (`31 02 00 35`); ~45 frames/s per lamp with connection priority HIGH.
- Brightness bytes `0x00` and `0x01` both switch the lamp fully off.
- Firmware flash `33 01 01` / `33 01 00` works.
- These lamps are not "MAX" lamps (the `0x60` queries are rejected).

Details and test reports: `docs/BLE_PROTOCOL.md` §7.

## Releases & updates

- `version.properties` holds the version of `main`. Work branches leave it alone; their preview APKs are
  numbered automatically (0.18.1, 0.18.2 …). Merging into `main` bumps it to the next version (0.19).
  versionCode = major*10000 + minor*100 + patch, so every build has a higher number than the one before.
- When `main` gets a `versionName` that has no release yet, `.github/workflows/release.yml` runs the tests,
  builds and signs the APK and publishes it on the Releases page (tag `v<versionName>`) with the notes
  from `CHANGELOG.md`. It can also be started by hand from the Actions tab.
- Work happens on feature branches. Finished branches are merged into `dev`, where everything is tested
  together; `main` only gets a tested `dev` and is what the Releases page publishes. Every push to a
  feature branch or `dev` builds a signed test APK named "BeamCtl Pre" (`BeamCtl-pre-v*.apk`,
  `.github/workflows/preview.yml`). Builds of `dev` are public pre-releases on the Releases page; builds of
  other branches are draft releases that only maintainers see. The newest 3 per branch are kept. A test
  build installs over BeamCtl 0.22 and newer.
- The signing key is **not** in this repository. CI reads it from the repository secrets `KEYSTORE_BASE64`
  (the `.jks` file, base64-encoded) and `KEYSTORE_PASSWORD` (required), plus optional `KEY_ALIAS` and
  `KEY_PASSWORD`. For a local signed build put the key at `keystore/h4control.jks` (git-ignored) and set
  the same env vars. The build file has no default passwords.
- Building without the key works too: the APK is then signed with your debug key. It runs fine, but it
  cannot update an official release (Android requires the same key); uninstall first.

## Disclaimer

Independent project, not affiliated with the lamp manufacturers. The protocol notes describe how the lamps
communicate, for interoperability; no code or assets from the original app are included.

## License

BeamCtl is licensed under the [GNU General Public License v3.0](LICENSE). The vendored agent skills in
`.claude/skills/` keep their own MIT licenses.
