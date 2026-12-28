# Kingto lamps – BLE protocol (recovered from the APKs, NOT tested on hardware)

Second lamp family, made by Shenzhen Kingto Electronics. Controlled by two vendor apps that are the
same code base (`com.fl.light`, BLE library `com.clj.fastble`), only re-skinned:

| App | Package | Version analysed | Notes |
|---|---|---|---|
| DRIVELIGHT | `com.dl.drivelight` | 1.2.6 | older variant; verifies the challenge answer |
| AI Tricolor | `com.lcsx.light` | 1.2.1 | newer variant; more lamp names, extra modes, broadcast mode |

Classes: `utils/a` (DRIVELIGHT, "BleOperateFLTool"), `utils/e` + `utils/b` (AI Tricolor),
`service/BluetoothScanFLService` + `service/a` (scanning), `ui/fragment/DimmingFragment` /
`r0/a` (dimming UI), `ui/activity/PwdFLActivity` (PIN).

Implementation: `app/src/main/java/com/h4control/ble/KingtoProtocol.kt`, tests in `KingtoProtocolTest`.

## 1. GATT

| Role | Service | Characteristic |
|---|---|---|
| Write | `0000ffd5-…` | `0000ffd9-…` (the app writes without splitting; write type from the characteristic) |
| Notify | `0000ffd0-…` | `0000ffd4-…` |
| Notify (lamps named `D36_…`, AI Tricolor only) | `0000ffe0-…` | `0000ffe1-…` |

DRIVELIGHT drops the connection when the lamp has a service whose UUID contains `ff12` (some other product).

## 2. Finding the lamps

The vendor apps scan without a filter and pick lamps by name:
- DRIVELIGHT: name contains `QStar~`.
- AI Tricolor: name contains `QStar~`, `Lcsx`, `Ka0` or `D36_`, **and** the raw advertisement must start with
  the flags `02 01 06` and contain either manufacturer data with company bytes `07 D7` (id `0xD707`) or
  `4C 00` (Apple id, ignored by BeamCtl: far too common), or a complete local name starting with `QS` / `Lc`.

BeamCtl does not filter on names (names differ per seller). The filtered scan also accepts service `FFD5`
or `FFD0` and manufacturer id `0xD707`. It is not known whether the lamps put a service UUID in their
advertisement; if they do not show up, "Show all" finds them. The lamp kind is decided after connecting:
service `FF01` = PHYPLUS, service `FFD5` = Kingto.

## 3. Frames

No CRC: every frame has a fixed length with a start byte and an end byte.

| Frame | Bytes | Meaning |
|---|---|---|
| Power | `DD 23 33` / `DD 24 33` | on / off |
| Dim | `56 Y W BR MODE 00 AA` | Y = yellow %, W = 100 − Y (white %), BR = brightness 5..100 %, MODE see below |
| RGB (music mode) | `78 R G B L F0 EE` | L = level (0..19), bit 7 set when not 0. Only used by the vendor mic mode |
| Mic mode | `01 F0 32 01 00 18` / `01 0F 32 01 00 18` | music mode on / off (then RGB frames follow) |
| Query state | `EF 01 77` | lamp answers `66 ?? 23|24 …` (byte 2: 0x23 = on, 0x24 = off) |
| Query settings | `C5 F0 5C` | lamp answers 12 bytes `2F … X … ` where byte 8 = 1 means "PIN required" |
| Challenge | `FB <16 bytes 1..90> FA` | lamp answers `F9 <16 bytes> F8` |
| PIN login | `CF d1 d2 d3 d4 FC` | one digit per byte, default PIN `1234`; answer `A0 F0 …` = OK, `A0 xx …` = wrong |
| Change PIN | `DF o1 o2 o3 o4 n1 n2 n3 n4 FD` | old PIN, new PIN |
| PIN required on/off | `F2 00 00 00 00 00 00 00 X 00 00 2F` | X = 1 / 0 |

Other replies the app reacts to (meaning not clear from the code): `70 F0 …`, `B0 F0|EE|xx …`.

### MODE byte of the dim frame
| MODE | Vendor UI |
|---|---|
| 0 | steady light (all sliders and presets) |
| 1 | flash, white preset row ("flash_w" icon) |
| 2 | flash, yellow preset row ("flash_y" icon) |
| 3 | flash, mixed white/yellow row ("flash_yy" icon) |
| 6 | **SOS** (AI Tricolor only): the 25 % tile of the brightness row is relabelled "SOS" in red and sends MODE 6 instead of 25 % |

Vendor presets (yellow %): white 0, yellow 100, mix 50; brightness 100 / 75 / 50.
Weather: Sunny 0, Rain 67, Foggy 100, Snow 82. Road: City 20, Road 33, Expressway 0, Ghat 50.
AI Tricolor adds +20 to Y (max 100) when BR ≤ 50 and Y ≥ 50 (visual correction); BeamCtl does not.
AI Tricolor also has a row "DRL" / "Close": DRL sets brightness 10 % (MODE 0); Close toggles all lamps
on/off with the power frames `DD 23 33` / `DD 24 33`. Its colour row "W/Y" (MODE 3, flash_yy icon) is the
same flash as the third DRIVELIGHT row.

## 4. Connection flow

DRIVELIGHT:
1. Connect; enable notify on FFD0/FFD4.
2. On notify success: send the challenge with 16 fresh random bytes (1..90). Repeat every 1 s; after
   3 tries without answer, disconnect.
3. On `F9 … F8`: the app compares the 16 bytes with AES-128-ECB(key in the APK, challenge). If they differ
   it disconnects. This only checks that the *lamp* is genuine; the lamp does not check the app.
4. 50 ms later `EF 01 77`, 300 ms later `C5 F0 5C`.
5. Settings answer with byte 8 = 1 → 500 ms later send the stored PIN (`CF …`, default `1234`).
6. `A0 xx` with xx ≠ F0 → the app asks the user for the PIN.

AI Tricolor: same, but sends `EF 01 77` / `C5 F0 5C` straight after notify success, does not verify the
challenge answer, and sends the fixed challenge `FB 02 05 05 10 08 23 01 02 00 05 55 22 01 12 13 14 FA`
to all lamps every 15 s.

BeamCtl: steps 1–2 and 4–6 like DRIVELIGHT (PIN stored per lamp, entered in setup; default `1234`), but never disconnects on a missing or "wrong" challenge answer
(no AES key needed), plus the 15 s keep-alive of AI Tricolor. Writes at most one frame per 30 ms (the vendor
apps use 20–50 ms; these lamps send no ACKs, so there is no flow control like on PHYPLUS). A PIN request gets one
answer at a time and at most 5 per connection. The debug log shows PIN frames as `CF ** …`.

Brightness 0 in BeamCtl = `DD 24 33` (power off); the next non-zero brightness sends `DD 23 33` first.
The firmware flash (HW FLASH effect) maps to MODE 1/2/3 depending on the colour.

## 5. Broadcast lamps (not supported)

AI Tricolor does not connect to lamps named `AIStar…` or `TRI…`. It sends their commands as a BLE
*advertisement* from the phone instead: service UUID `FFD5`, manufacturer data id `0x4567` (17767) with the
same command bytes, non-connectable, at most once per second. BeamCtl does not do this (yet).

Caveats found in the code (AI Tricolor 1.2.1):
- Its scanner explicitly *skips* devices whose name contains `AIStar` or `TRI`, so these lamps never get
  into its device list in this version: the broadcast path looks like unused leftover code.
- The advertisement has no lamp address: every broadcast lamp in range would react to it.
- It also puts the phone's own name in the advertisement; with a long phone name the 31-byte limit is
  exceeded and Android refuses to advertise. It never stops an advertisement before starting the next.

## 6. Not known / to check on a real lamp

- Whether the lamps accept commands at all without the challenge or PIN step.
- What the advertisement contains (service UUIDs? manufacturer data?), so the filtered scan can find them.
- Whether `56` with MODE 1–3 really is the built-in flash, and how fast it flashes.
- How many frames per second a lamp handles.

## 7. LightsUp app (`pro.lightsup.lightsup_app` 1.0.0)

A third app for these lamps, written in Flutter (`flutter_blue_plus`, obfuscated Dart). Only its strings could
be read (the Dart 3.13 snapshot format is not supported by the blutter decompiler yet):
- Same UUIDs `FFD0`/`FFD4`/`FFD5`/`FFD9` and name `QSTAR`; no `FF01`, so it does not control PHYPLUS lamps.
- A lock feature: "LOCKING / UNLOCKING", "CODE ON (1234)", "UNLOCKED (code 1234, not required)",
  "LOCKED BY ANOTHER CODE", "no answer to lock command", "unlock failed", "code change failed",
  "bulb(s) already linked by the phone". Most likely it uses the PIN frames (`F2` PIN required, `DF` change PIN)
  to bind a lamp to the owner's code. That is why BeamCtl lets the user enter a PIN per lamp.
- "RUNS WITHOUT PHONE", "NO PHONE = SIMPLE BLINK ONLY": probably the built-in flash modes 1–3.
- Other labels: STROBE COLOR, BULB STROBE, HOLD STROBE, FLASH THE CAR, COLOR TEMP, LIGHTS ON/OFF,
  RIGHT LOW / RIGHT FOG. Unknown purpose: the string `LightsUp-QSTAR-2026`.

### Captured LightsUp traffic (fake lamp in nRF Connect, 2026-12-11)

The owner ran a fake lamp (GATT server FFD5/FFD9 + FFD0/FFD4, name `QStar~TEST`) and logged what LightsUp writes.
All writes are *write without response* to FFD9.

- Dim: `56 Y W BR 00 03 AA`, e.g. `56 2D 37 41 00 03 AA` (Y 45 %, W 55 %, 65 %). Y + W = 100 as in DRIVELIGHT, but
  LightsUp puts **`03` in byte 5** where DRIVELIGHT/AI Tricolor always send `00`. Meaning unknown (transition speed?);
  BeamCtl keeps `00` like the original apps. Brightness went down to `0A` (10 %). Frames are often sent 2–3 times.
- Flash: `DD 23 33`, `56 14 50 64 01 00 AA` (MODE 1, byte 5 = `00`), `DD 24 33` in the same millisecond.
- Strobe: only power frames, `DD 23 33` / `DD 24 33` alternating every 50–400 ms, then `DD 23 33` + the old dim frame.
  So the lamp keeps its dim setting while off; BeamCtl now also skips an unchanged dim frame after power on.
- Code login: `CF 01 02 03 04 FC` (1234) twice, then **`CF 07 01 02 09 FC` (code 7129)**, about 0.7 s apart. Without an
  answer the app shows "no answer to code login" and "LOCKED BY ANOTHER CODE". So LightsUp tries the default and then
  its own code. Where 7129 comes from (fixed, per phone, or derived from the lamp, e.g. `LightsUp-QSTAR-2026` + MAC)
  is not known yet.
- Connect (second capture): notify on → `C5 F0 5C` → ~0.7 s → `EF 01 77` → ~0.7 s → code logins (`CF …`),
  each ~0.7 s apart, **without waiting** for the settings answer. LightsUp sends **no challenge** (`FB … FA`).
- The "own" code is not fixed: 7129 in the first session, 3231 in the second (same phone, same fake lamp). It is
  stored by the app (sent first at connect) and probably regenerated when the user presses the lock button. So a lamp
  locked by LightsUp has a code only that phone knows; BeamCtl needs it in the PIN field. Third capture: when the fake lamp answered a
  `CF 01 02 03 04 FC` login with `A0 F0 00 00`, LightsUp sent `F2 00 00 00 00 00 00 00 01 00 00 2F` right after
  (PIN required on), the same frame as in DRIVELIGHT. Its own code was 2793 that time.
- DEMO effect (532 frames in ~40 s):
  - Strobes with power frames `DD 23 33` / `DD 24 33`, usually 49 ms apart (one connection interval of 48.75 ms);
    several frames are often packed into the same connection event.
  - Alternates the built-in modes `56 0A 5A 64 01 00 AA` / `… 02 …` / `… 03 …` (byte 5 = `00`) with power frames.
  - "Fade" part: `56 00 64 00 00 00 AA` and `56 00 64 64 00 00 AA` alternating every 250–450 ms, i.e. brightness
    **0** in a dim frame (the vendor apps never go below 5). Whether the lamp then fades by itself or jumps is unknown.
  - Ends with `DD 23 33` + `56 0A 5A 64 00 03 AA`: the normal UI frame again uses byte 5 = `03`, effect frames use
    `00`. Byte 5 may be a transition/fade time (03 = smooth for the UI, 00 = instant for effects); unconfirmed.

