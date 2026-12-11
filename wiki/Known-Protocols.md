# Known protocols

Public, reverse-engineered BLE protocols that matter for app-controlled LED headlight bulbs, plus the
cheap BLE strip/bulb families a headlight could turn out to reuse. Researched December 2026.
Status markers: ✅ verified (code or README read in a cloned repository), 🟡 snippet / unverified,
❔ inferred, ❌ false / not found (see [[Home]]).

**Method note.** GitHub repository/code search (`gh api`) plus anonymous `git clone` and reading the
source (✅), and web search (🟡). play.google.com was blocked by the session proxy.

## KVD / KLightPlus (PHYPLUS) — supported by BeamCtl

Full protocol: [docs/BLE_PROTOCOL.md](https://github.com/dev-mindz/PHYPLUS-light-controller/blob/main/docs/BLE_PROTOCOL.md)
in this repository (recovered from the KVD APK `com.spmled.lamp` and measured on real lamps). Summary:

| Item | Value | Status |
|---|---|---|
| Service | `0000ff01-0000-1000-8000-00805f9b34fb` | ✅ |
| Write | `0000ff02-…` (the app uses WRITE_NO_RESPONSE) | ✅ |
| Notify | `0000ff03-…` (enable CCCD before sending) | ✅ |
| Other services | PHYPLUS OTA `5833ff01-9b8b-5191-6142-22a4536ef123`; `FF10` read-only in FF01 | ✅ |
| Name | `KLightPlus<MAC tail>` | ✅ |
| Frame V1 (normal lamp) | `CMD LEN DATA[LEN] CRC8` | ✅ |
| Frame V2 (MAX lamp) | `60 CMD LEN DATA[LEN] CRC8` | ✅ |
| Checksum | CRC-8, poly `0xC9`, init `0x99`, no final XOR, MSB-first, over all preceding bytes | ✅ |
| Colour + brightness | `31 02 CT BR crc`; CT = mix ratio (`0x01` full white … `0xFE` full yellow), BR = brightness | ✅ |
| Examples | 6000K 100 %: `31 02 01 FE 5B`; 4300K 100 %: `31 02 80 FE E7`; 3000K 100 %: `31 02 FE FE A1` | ✅ |
| Firmware flash | on `33 01 01 2E`, off `33 01 00 E7` | ✅ |
| ACK | every frame answered on FF03 with `31 02 00 35` | ✅ |
| Off | brightness `0x00` or `0x01` (no separate off command) | ✅ |

✅ This is the PHYPLUS SDK `pwmLight` GATT layout with SPM's own frames on top (see [[BLE Chips and GATT]]).
❔ The CRC-8 framing over FF01/FF02/FF03 appears nowhere public except BeamCtl.

## Headlight-specific protocols: none found

✅ / 🟡 No public reverse-engineered protocol was found for any other car headlight or fog bulb
family (KLightPlus besides BeamCtl, Drive Light, LCSX / AI TRICOLOR, Lasfit, Auxbeam bulbs).

| Search / project | Result | Status | Link |
|---|---|---|---|
| GitHub code search: `com.spmled`, `com.dl.drivelight`, `KLightPlus`, `headlight 0000ff02`, `0000ff03... headlight` | no headlight BLE code (only unrelated "LightPlus" theme hits), 2026-12-11 | ✅ | — |
| GitHub repo search: "headlight bluetooth ble", "KLightPlus", "spmled", "drivelight ble" | zero repos; "led headlight app" returned only an Arduino RGB angel-eye project and an RC car | ✅ | [GitHub search](https://github.com/search?q=headlight+bluetooth+ble&type=repositories) |
| Web search KLightPlus / SPM LED / KVD headlight app | only BeamCtl | 🟡 | [BeamCtl](https://github.com/dev-mindz/PHYPLUS-light-controller) |
| **QStarLight** (svtorovus-ai/QStarLight) | described in search results as controlling "QStar/YOBIS PZ-05 BLE headlight controllers"; now HTTP 404, clone asks for credentials (deleted or private); Wayback Machine not tried | 🟡 | [search hit URL](https://github.com/svtorovus-ai/QStarLight) |
| BLEHeadLight (iOS id1302602894) | "controls a pair of SF300 headlight devices"; no protocol published | 🟡 | [App Store](https://apps.apple.com/us/app/id1302602894) |
| GX Bi-Color Smart Series (UXT / Auxbeam) | AI TRICOLOR app, 3000K–6500K slider; no protocol published | 🟡 | [ExtremeTerrain](https://www.extremeterrain.com/uxt-gx-bi-color-smart-series-switchback-led-headlight-bulbs-h11-h9-h8-gd002771.html) |
| 5nyper/MagicLEDPi | "Recreating the RGB Angel headlights with Arduino and iOS app": DIY, not a commercial protocol | ✅ (description only) | [GitHub](https://github.com/5nyper/MagicLEDPi) |
| General BLE bulb RE write-ups (Adafruit, urish/Medium, Wokwi, Hackaday, theseus.fi thesis, mjg59) | RGB bulbs only, no headlights or strobe | 🟡 | [Adafruit](https://learn.adafruit.com/reverse-engineering-a-bluetooth-low-energy-light-bulb/overview), [Adafruit sniffing](https://learn.adafruit.com/reverse-engineering-a-bluetooth-low-energy-light-bulb/sniff-protocol), [urish](https://urish.medium.com/reverse-engineering-a-bluetooth-lightbulb-56580fcb7546), [Wokwi](https://blog.wokwi.com/reverse-engineering-a-bluetooth-lightbulb/), [mjg59](https://mjg59.dreamwidth.org/43722.html) |
| urish/Medium generic bulb | 4 bytes `BB GG RR WW` on service `FFB0` / char `FFB2` (not a headlight) | 🟡 | [urish](https://urish.medium.com/reverse-engineering-a-bluetooth-lightbulb-56580fcb7546) |

❔ Adding other headlight families will need own APK reverse engineering or HCI snoop logs
(candidates: AI TRICOLOR, BLEHeadLight/SF300, QStar/YOBIS PZ-05, Drive Light, Lasfit), not porting
an existing project. Concrete on/off, CCT, brightness, strobe and handshake bytes for every non-KVD
headlight family are unknown. See [[Contributing Bulb Data]].

## Auxbeam AC-1200 switch panel (not a bulb)

The only public Auxbeam reverse engineering. ✅ (code/README read; decoded from the APK only:
"nothing here has been tested against a real panel").

| Item | Value |
|---|---|
| Repository | [misterbisson/auxbeam-controller](https://github.com/misterbisson/auxbeam-controller) ([PROTOCOL.md](https://github.com/misterbisson/auxbeam-controller/blob/main/PROTOCOL.md)), MIT, 2026 |
| Device | AC-1200 12-gang switch panel |
| Apps | `com.qunchen.ble.switchpanel` (Qunchen white label); also Rough Country "Switch Control" `com.qunchen.ble.another2.switchpanel` |
| Names | contain `Controller12/6/4/10/8`, `Controller`, `SwitchDevice` |
| Service | `FFF0` |
| `FFF1` | write: channel control, 5 or 7 bytes, a nibble per channel, first byte = loop count |
| `FFF2` | read + notify: state |
| `FFF4` | RGB backlight `[brightness, R, G, B]` |
| `FFFA` | pulse timing |
| `FFFF` | anti-clone CRC check |
| Write type | write without response; no PIN seen |
| Extras | ESPHome BLE-client bridge YAML |

❔ Auxbeam/Qunchen FFF0 is for switch panels; an Auxbeam bulb protocol is not covered.

## Cheap BLE light families

✅ All major cheap families use services other than BeamCtl's `0000ff01`. None uses a CRC-8: they use
fixed head/tail bytes (Triones, ELK), sum checksums (Zengge) or XOR (Govee). ❔ A headlight on any of
them would be identifiable by service UUID and would not be found by BeamCtl's FF01 scan filter.

### Overview

| Family (typical names) | Service / write / notify | Framing | CCT | Licence | Source | Status |
|---|---|---|---|---|---|---|
| Triones / Happy Lighting (`Triones:`, `LEDBlue-`, `LEDBLE-`, `QHM-`, `Dream~`) | `FFD5` / `FFD9` / `FFD0`–`FFD4` | fixed head/tail, no checksum | single warm-white channel only | flux_led LGPL-3.0; led-ble Apache-2.0 | [flux_led](https://github.com/lightinglibs/flux_led/blob/master/flux_led/protocol.py), [led-ble](https://github.com/Bluetooth-Devices/led-ble) | ✅ |
| ELK-BLEDOM / MELK / ELK-BULB | `FFF0` / `FFF3` / `FFF4` | 9 bytes `7E … EF`, no checksum | **yes** | MIT | [elkbledom](https://github.com/dave-code-ruiz/elkbledom) | ✅ |
| "LED Lamp" LEDBLE-01 | `FFE1` write | `7E FF act … FF EF` | not documented | GPL-3.0 | [ledble-ledlamp](https://github.com/8none1/ledble-ledlamp) | ✅ |
| Zengge LEDnetWF / IOTWF / IOTB | service **`FFFF`**, chars `FF01` write / `FF02` notify | 8-byte transport header + sum checksum | yes (separate WW/CW bytes) | MIT | [lednetwf_ble](https://github.com/8none1/lednetwf_ble) | ✅ |
| Magic Home BLE (older) | `FFE5`/`FFE9` (and `FFE0`/`FFE4`) | — | — | — | [led-ble const.py](https://github.com/Bluetooth-Devices/led-ble/blob/main/src/led_ble/const.py) | ✅ list / ❔ mapping |
| Govee H6xxx | service `00010203-…-1910`, char `00010203-0405-0607-0809-0a0b0c0d2b11` | 20 bytes `33 cmd …` + XOR | via cloud only | MIT | [govee_ble_lights](https://github.com/Beshelmek/govee_ble_lights) | ✅ |

### Triones / Happy Lighting / LEDENET "original"

- ✅ Write service `0000ffd5-…`, write characteristic `0000ffd9-…` (ESP32 code).
  [kakopappa/ble-light-bulb](https://github.com/kakopappa/ble-light-bulb)
- ✅ Status: write `EF 01 77` to `FFD9`, listen on `FFD4` (response starts `66`).
  [madhead/saberlight](https://github.com/madhead/saberlight/blob/master/protocols/Triones/protocol.md)

| Command | Frame | Status |
|---|---|---|
| Power on | `CC 23 33` | ✅ |
| Power off | `CC 24 33` | ✅ |
| RGB (RGB-only devices) | `56 RR GG BB AA` | ✅ |
| RGBW | `56 RR GG BB WW MM AA`, MM = `F0` colours / `0F` whites / `00` all | ✅ |
| Warm white full | `56 00 00 00 FF 0F AA` (set_white: `56 00 00 00 WW 0F AA`) | ✅ |
| Preset | `BB pattern delay 44` | ✅ |
| State query | `EF 01 77` | ✅ |
| Dream effect | `9E 00 pattern speed brightness 00 E9` | ✅ |
| Checksum | none | ✅ |

Source: flux_led `ProtocolLEDENETOriginal` / `…RGBW` ([protocol.py](https://github.com/lightinglibs/flux_led/blob/master/flux_led/protocol.py), LGPL-3.0).

- ✅ `led-ble` (Apache-2.0, used by Home Assistant's core LED BLE integration) tries write chars
  `ff01, ffd5, ffd9, ffe9, ffe5` and read chars `ff02, ffd0, ffd4, ffe0, ffe4`. Code comments: `ff01`
  = "0x97 socket - LEDnetWF010097DAB37A", `ffd4` = "Triones:B30200000459C - legacy". Models:
  `Triones:` (0x04 RGB&W), `Dream~` (0x10), `LEDBlue-` (0x15 bulb RGB/W), `LEDBLE-` (0x54), `QHM-`
  (0xE3). Govee is explicitly out of scope. Files: `const.py`, `model_db.py`, `led_ble.py`.
  [Bluetooth-Devices/led-ble](https://github.com/Bluetooth-Devices/led-ble)
- Other Triones projects: [sysofwan/ha-triones](https://github.com/sysofwan/ha-triones) (MIT),
  depau/consmart-ble-mqtt (GPL-3.0). 🟡 A Mozilla WebThings thread lists more Triones/HappyLighting RE
  resources (e.g. IlyaZaprutski/bluetooth-lamp): [Mozilla Discourse](https://discourse.mozilla.org/t/wip-adapter-for-bluetooth-happylighting-triones-bulbs/49477).
- 🟡 Retail RGB headlight kits (Lumen, AutoLEDTech RGBW) ship with Happy Lighting, so ❔ Triones is
  the most likely non-PHYPLUS family a BeamCtl user will meet, but those are RGB, not white/yellow.

### ELK-BLEDOM family

✅ Source: [dave-code-ruiz/elkbledom](https://github.com/dave-code-ruiz/elkbledom) (MIT, Home Assistant
custom component), `models.json`.

| Models | Write / notify |
|---|---|
| ELK-BTC, ELK-BTCW, ELK-BLEDOB, ELK-BLEDDM, ELK-BLEDOM, ELK-BLE, MELK-*, ELK-BULB, ELK-LAMPL, XSL-, "LED LIGHT STRIP" | write `0000fff3-…`, notify `0000fff4-…` (service FFF0) |
| LEDBLE, LEDBLE-02, LED-, JACKYLED, XROCKER | write `0000ffe1-…`, read `ffe2` or `ffe1` |
| DMRRBA-007 | Nordic UART `6e400002` / `6e400003-b5a3-f393-e0a9-e50e24dcca9e` |

| Command | Frame |
|---|---|
| Power on (ELK-BTC) | `7E 00 04 F0 00 01 FF 00 EF` |
| Power off (ELK-BTC) | `7E 00 04 00 00 00 FF 00 EF` |
| Power on (ELK-BULB / LEDBLE) | `7E 00 04 01 00 00 00 00 EF` |
| Brightness (ii 0..100) | `7E 00 01 ii 00 00 00 00 EF`; ELK-BULB variant `7E 04 01 ii FF 00 FF 00 EF` |
| **Colour temperature** (warm %, cold % 0..100) | `7E 00 05 02 WW CC 00 00 EF`; kelvin range 2700–6500 (ELK-BTC) or 1800–7000 (others) |
| RGB | `7E 00 05 03 RR GG BB 00 EF` |
| Effect | `7E 00 03 vv 03 … EF` |
| Speed | `7E 00 02 vv 00 00 00 00 EF` |
| Query | `7E 00 01 FA 00 00 00 00 EF`; reply 9 bytes `7E … EF`, power byte `0x23`/`0xF0`/`0x01` = on, `0x24`/`0x00` = off |
| Mic | `7E 04 07 01 FF FF FF 00 EF` / `…00…` |
| Handshake | some models need a handshake frame on connect (`model.get_write_uuid` handshake path) |

Many other ELK-BLEDOM libraries exist (FergusInLondon Go, b1scoito Rust, user154lt Kotlin command
util, FreekBes Web Bluetooth Unlicense): [GitHub search](https://github.com/search?q=elk-bledom&type=repositories).
🟡 The Lotus Lamp X app is commonly said to use ELK-BLEDOM firmware; not confirmed.

❔ Best template if a white/yellow headlight turns out to be ELK-BLEDOM-based: CT
`7E 00 05 02 WW CC 00 00 EF` + brightness `7E 00 01 ii 00 00 00 00 EF` + effect/strobe via
`7E 00 03 vv 03 …`. It is the only known public family with a real CCT command.

### "LED Lamp" app, LEDBLE (`LEDBLE-01-xxxx`)

✅ [8none1/ledble-ledlamp](https://github.com/8none1/ledble-ledlamp) (GPL-3.0), README/code read.

- Write characteristic `0xFFE1`; frames `7E FF <action> <data…> FF EF`.
- Brightness (action 01, 0–100): `7E FF 01 60 00 FF FF FF EF`; colour example `7E FF 05 03 FF 00 00 FF EF`.
- Shares the `LEDBLE` name prefix with Triones-type devices, which confuses the Home Assistant core
  integration: [home-assistant/core#105338](https://github.com/home-assistant/core/issues/105338#issuecomment-2010342769).

### Zengge / Magic Home BLE (`LEDnetWF`, `IOTWF`, `IOTB`)

✅ [8none1/lednetwf_ble](https://github.com/8none1/lednetwf_ble) (MIT), `protocol_docs/01_quick_reference.md`.

| Item | Value |
|---|---|
| Service | `0000ffff-…` |
| Write characteristic | `0000ff01-…` |
| Notify characteristic | `0000ff02-…` |
| Discovery | name starts with `LEDnetWF`, `IOTWF`, `IOTB`; manufacturer company ID 0x5A00–0x5AFF; newer firmware puts identity in service data (UUID 0x5A00/0x5A02) |
| Transport header (8 bytes) | `00 seq 80 00 lenHi lenLo len+1 cmdId` (cmdId 0x0A expects response, 0x0B none) + payload |
| Checksum | trailing sum checksum on payloads |
| Query | `81 8A 8B 96` |
| Power on | `3B 23 00 00 00 00 00 00 00 32 00 00 90` |
| Power off | `3B 24 00 00 00 00 00 00 00 32 00 00 91` |
| Brightness (0–100) | `3B 01 00 00 <b> 00 <b> 00 00 00 00 00 chk` |
| Colour / white | `31 R G B WW CW <mode> 0F chk` (mode `F0` RGB, `0F` white, `5A` both): separate warm/cold white channels, CCT-capable |

The same lineage (flux_led "LEDENET 8-byte") covers WiFi Magic Home. Older Magic Home BLE uses
`FFE5`/`FFE9` per led-ble's characteristic list (✅ as a list; ❔ the mapping to Magic Home).

### Govee H6xxx

✅ [Beshelmek/govee_ble_lights](https://github.com/Beshelmek/govee_ble_lights) (MIT).

- Control characteristic `00010203-0405-0607-0809-0a0b0c0d2b11`.
- 20-byte frames `33 <cmd> <payload>` padded to 19 bytes + XOR of all bytes.
- Commands POWER `0x01`, BRIGHTNESS `0x04`, COLOR `0x05`; modes MANUAL `0x02`, SCENES `0x05`,
  MIC `0x06`, SEGMENTS `0x15`. Power on per the code logic: `33 01 01 00…00 33`.
- Colour temperature in this integration goes through the Govee cloud API, not BLE.
- 🟡 chvolkmann/govee_btled documents a warm/cold-white mode whose values "cannot be set
  arbitrarily": [govee_btled](https://github.com/chvolkmann/govee_btled).

### Not verified

No source was read for: SP110E (believed FFE0/FFE1 with own 4-byte frames), BJ_LED, MohuanLED,
iLink, LEDDMX, "Dream Light" beyond led-ble's `Dream~` model, Banlanx, BRMesh. No Wireshark dissector
for any of these families was found.

## Collision notes

- ✅ **Zengge uses `FF01`/`FF02` as characteristics under service `FFFF`.** BeamCtl's service filter
  (`FF01` as a *service*) does not collide with it, but any heuristic of the form "has a
  characteristic FF01/FF02" would. Home Assistant's led-ble already tries `ff01` as a write
  characteristic.
- ❔ PHYPLUS `31 02 CT BR crc` and Zengge `31 R G B WW CW mode 0F chk` both start with `0x31`, but
  lengths, checksum and service differ: almost certainly a coincidence.
- ❔ `FFE0`/`FFE1` and `FFF0`/`FFF1–FFF4` are shared by many SDKs (TI-derived lineage, PHYPLUS
  included) and by several families above (ELK, Qunchen, LEDBLE). Never decide a family on those alone.
- Strobe: none of these families has a dedicated strobe opcode in the code read; strobe would be an
  effect/pattern ID (Triones `BB pattern delay 44`, ELK `7E 00 03 vv 03 …`). The IDs were not extracted.

## Home Assistant / ESPHome coverage

✅ Home Assistant / ESPHome have integrations for the families above (led-ble core integration,
elkbledom, ha-triones, lednetwf_ble, govee_ble_lights, the Auxbeam switch-panel ESPHome bridge), but
nothing for headlight bulbs. 🟡 No Home Assistant community, XDA or Reddit thread specifically on
headlight bulbs was found (about 5 web queries).

See also: [[BLE Chips and GATT]], [[Roadmap]].
