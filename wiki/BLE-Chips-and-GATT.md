# BLE chips and GATT layouts

Which BLE chips and SDK default GATT layouts app-controlled headlight bulbs are likely to use, and
how to recognise a chip family from a GATT dump. Researched December 2026. Status markers:
✅ verified (source code read), 🟡 snippet / unverified, ❔ inferred, ❌ false / not found (see [[Home]]).

**Method note.** The strongest findings come from reading vendor SDK source code directly: the
PHYPLUS PHY62XX SDK 3.1.1 as mirrored in pvvx's repositories, JieLi `fw-AC63_BT_SDK`, and Telink
code in pvvx/ATC_MiThermometer. fccid.io was not reachable, so no FCC internal photos were inspected.
Several chip families were not checked within budget; they are listed under gaps, not filled from memory.

## PHYPLUS PHY62xx

### KLightPlus bulbs run the SDK `pwmLight` example

✅ Both GATT services on KLightPlus bulbs come straight from the PHYPLUS SDK. `5833ff01-…` is the
SDK OTA service, and `FF01` / `FF02` / `FF10` is the GATT service of the SDK's `pwmLight` example
(internally called the "wrist" service). The bulb firmware is almost certainly a lightly modified
PHYPLUS `pwmLight` demo.

| Item | PHYPLUS SDK (stock) | KLightPlus bulb (measured by BeamCtl) | Status |
|---|---|---|---|
| OTA service | `5833ff01-9b8b-5191-6142-22a4536ef123` | same | ✅ |
| OTA characteristics | Command `5833ff02-…` (write), Response `5833ff03-…` (notify), Data `5833ff04-…` | `..02:W`, `..03:N` | ✅ |
| OTA (mesh variant, `CFG_OTA_MESH`) | base `5833ff0x-9b52-babb-2c57-50ea674961de` | not seen | ✅ |
| Light service | `FF01` (`WRIST_SERV_UUID`) | `FF01` | ✅ |
| Command characteristic | `FF02` (`WRIST_CHAR_COMMAND_UUID`), READ \| WRITE \| NOTIFY, with CCCD and user description | `FF02`: RW (write-without-response works) | ✅ |
| Read-only characteristic | `FF10` (`WRIST_CHAR_READONLY_UUID`), READ | `FF10`: R | ✅ |
| Notify characteristic | **none** | `FF03`: N (vendor addition) | ✅ |
| Device name | scan response `PhyLight-XXXXXXXX` (last 8 hex chars of the BD address); GAP name `"PhyLight "` + address | `KLightPlus<MAC tail>` | ✅ |
| Advertising data | flags + 16-bit UUID list with `0x180D` (`HEARTRATE_SERV_UUID`, leftover from the wristband demo); no manufacturer-specific data | — | ✅ |
| Outputs | 3 PWM LED pins (`light_init(led_pins,3)`, `led_light.h`) | two CCT channels (white/yellow) | ✅ |
| Command frames | not analysed (see gaps) | SPM frames with CRC-8 poly `0xC9`, init `0x99` | ✅ (BeamCtl) |

Sources:
- OTA service bytes `{0x23,0xf1,0x6e,0x53,0xa4,0x22,0x42,0x61,0x91,0x51,0x8b,0x9b,0x01,0xff,0x33,0x58}`,
  read little-endian = `5833ff01-9b8b-5191-6142-22a4536ef123`:
  [pvvx/THB2 ota_service.c](https://github.com/pvvx/THB2/blob/master/bthome_phy6222/SDK/components/profiles/ota/ota_service.c);
  identical in `ota_app/ota_app_service.c` (service, Command ..02, Response ..03):
  [pvvx/THB2 ota_app_service.c](https://github.com/pvvx/THB2/blob/master/bthome_phy6222/SDK/components/profiles/ota_app/ota_app_service.c)
- `pwmLight` example (`example/ble_peripheral/pwmLight`, files `Source/ble/wristservice.h`,
  `Source/app_wrist.c`) in the archive `SDK/PHY62XX_SDK_3.1.1.zip`:
  [pvvx/PHY62x2 SDK](https://github.com/pvvx/PHY62x2/tree/master/SDK)
- KLightPlus measurements: [docs/BLE_PROTOCOL.md](https://github.com/dev-mindz/PHYPLUS-light-controller/blob/main/docs/BLE_PROTOCOL.md) §7

### Other PHY62xx SDK defaults

| Profile | Service / characteristics | Source file | Status |
|---|---|---|---|
| SimpleProfile | `FFF0` with `FFF1`–`FFF7` | `simpleBlePeripheral/source/sbpProfile_ota.h` | ✅ |
| `bleUart_AT` transparent UART | `FFE0` / `FFE1` | `bleUart_AT/Source/bleuart_service.c` | ✅ |
| SimpleKeys | `FFE0` / `FFE1` | SDK | ✅ |
| AudioProfile | commented as "0xFF01" but actually uses `0xB000`/`0xB001`/`0xB002` | [THB2 AudioGATTprofile.c](https://github.com/pvvx/THB2/blob/master/bthome_phy6222/SDK/components/profiles/AudioProfile/AudioGATTprofile.c) | ✅ |
| pvvx THB2 custom firmware (not SDK default) | OTA on characteristic `FFF3` inside an FFF0-style profile | [THB2 sbp_profile.c](https://github.com/pvvx/THB2/blob/master/bthome_phy6222/source/sbp_profile.c) | ✅ |

### Related chips

| Chip | Relation | Status | Source |
|---|---|---|---|
| PHY6202, PHY6212, PHY6218, PHY6220, PHY6222, PHY6250, PHY6252, PHY6230, PHY6260 | Datasheets in the PHY62x2 SDK doc folder | ✅ | [pvvx/PHY62x2 Doc](https://github.com/pvvx/PHY62x2/tree/master/Doc) |
| Lenze ST17H65, ST17H66B2 | Datasheets in the same doc folder; pvvx's THB2 firmware (built on the PHY62xx SDK) runs on ST17H66B key fobs and ST17H65 tags | ✅ | [pvvx/PHY62x2 Doc](https://github.com/pvvx/PHY62x2/tree/master/Doc), [pvvx/THB2](https://github.com/pvvx/THB2) |
| Tuya/TG TG7100B, TG7120B | Datasheets in the same doc folder | ✅ | [pvvx/PHY62x2 Doc](https://github.com/pvvx/PHY62x2/tree/master/Doc) |
| Lenze ST17H65/66, TG7100B/7120B as PHYPLUS rebrands | Inferred from shared SDK and tooling, not an official statement. They would expose the same `5833ff01…` OTA and could ship the same `pwmLight` FF01 service | ❔ | — |
| Chipsea CST92F25 | Only an LCSC listing found (QFN32 4x4 BLE RF IC). No confirmation that it is a PHY6222 rebrand | 🟡 | [LCSC C2922788](https://lcsc.com/product-detail/RF-Transceiver-ICs_CHIPSEA-CST92F25-QFN32_C2922788.html) |

PHYPLUS also publishes an iOS "PhyOTA" app supporting first-generation 6202 (20-byte transfers) and
second-generation 6212 (long-packet) OTA. 🟡 [App Store PhyOTA](https://apps.apple.com/am/app/phyota/id1492851629)

### What this means for BeamCtl

- ❔ Any bulb whose firmware started from `pwmLight` will expose `FF01`, whatever the brand. This
  supports the project rule of filtering the scan on service UUID `FF01`, not on device name.
- ❔ The `5833ff01-9b8b-5191-6142-22a4536ef123` OTA service identifies the PHYPLUS SDK family
  whatever the name. `FF01`+`FF02`+`FF10` identifies `pwmLight`-derived firmware. A name pattern
  like `*Light*<hex MAC>` is a weak hint only.
- ❔ The stock SDK OTA sample has no authentication, so these bulbs can likely be reflashed over the
  air with PHYPLUS's OTA protocol. Not tested. This is a research opportunity and a bricking risk:
  BeamCtl should detect OTA, never use it casually.
- ❔ Stock `pwmLight` notifies on `FF02` (there is no `FF03`), so a look-alike bulb from another OEM
  might expose `FF01`/`FF02`/`FF10` without `FF03`.

### Chipsea CST92F25 and "FFE0 emulation"

The Gemini claim "CST92F25 emulates FFE0" is **unverified** ❔. FFE0/FFE1 is simply the PHY62xx
SDK's `bleUart_AT` default, so if CST92F25 does use the PHY SDK, FFE0 would follow from that, not
from any "emulation".

## JieLi (AC63 SDK)

| Item | Value | Status |
|---|---|---|
| Primary service (transparent data) | `AE30` | ✅ |
| Characteristics | `AE01` WRITE_WITHOUT_RESPONSE, `AE02` NOTIFY, `AE03` WRITE_WITHOUT_RESPONSE, `AE04` NOTIFY, `AE05` INDICATE, `AE10` READ \| WRITE | ✅ |
| Other service | `180A` Device Info | ✅ |
| Advertising data | flags + Complete 16-bit Service UUIDs **`0xAF30`** + local name (not AE30) | ✅ |
| Client-side search | `ble_trans_search.c` looks for service `0xae30`, chars `0xae01`/`0xae02` | ✅ |
| Manufacturer-specific data | none in the demo | ✅ |

Source: `apps/spp_and_le/examples/trans_data/ble_trans_profile.h`, `ble_trans.c`, `ble_trans_search.c` in
[Jieli-Tech/fw-AC63_BT_SDK](https://github.com/Jieli-Tech/fw-AC63_BT_SDK/tree/master/apps/spp_and_le/examples/trans_data).

❔ A scanner filtering on the advertised UUID would need to look for **AF30**, because the JieLi demo
does not advertise AE30.

## Telink (TLSR825x)

| Item | Value | Status | Source |
|---|---|---|---|
| OTA service | `00010203-0405-0607-0809-0a0b0c0d1912` (`TELINK_OTA_UUID_SERVICE`) | ✅ | [pvvx/ATC_MiThermometer app_att.c](https://github.com/pvvx/ATC_MiThermometer/blob/master/src/app_att.c), [gist qwandor](https://gist.github.com/qwandor/39f97d84854e0f1fcdae00b8a130c0f3) |
| OTA characteristic | `00010203-0405-0607-0809-0a0b0c0d2b12` (bytes `12 2B 0d 0c … 01 00`), READ \| WRITE_WITHOUT_RSP, user description "OTA" | ✅ | same |

Govee H6xxx lights use the same `00010203-…` base (`…1910` service, `…2b11` control characteristic);
see [[Known Protocols]].

## Happy Lighting / Triones

| Item | Value | Status | Source |
|---|---|---|---|
| Services | `FFD5` (write `FFD9`) / `FFD0` (notify `FFD4`) | ✅ | [madhead/saberlight Triones protocol](https://github.com/madhead/saberlight/blob/master/protocols/Triones/protocol.md) |
| Status query | write `EF 01 77` to `FFD9`, listen on `FFD4` | ✅ | same |
| Note | the author notes that cheap bulbs look identical and differ only in GATT UUIDs | ✅ | same |
| Headlight use | RGB headlight kits (Lumen, AutoLEDTech RGBW) ship with the "Happy Lighting" app, implying Triones | 🟡 | [CARiD Lumen](https://carid.com/lumen/app-controlled-rgb-led-conversion-kit-h1-mpn-h1xxhlc-rgb.html), [AutoLEDTech](https://www.autoledtech.com/collections/led-replacement-bulbs/products/rgbw-led-headlight-bulbs) |

❔ RGB headlight bulbs sold with Happy Lighting are a separate protocol family from the PHYPLUS FF01
bi-colour (CCT) bulbs, and the most likely second family a BeamCtl user would meet. Full protocol
details are on [[Known Protocols]].

## Generic UUIDs prove little

❔ FFE0/FFE1 and FFF0/FFF1–FFF4 are defaults in the TI-derived SDKs of many vendors (PHYPLUS
confirmed here). They indicate a TI-derived SDK lineage, not a specific chip, and should be treated
as protocol hints, never as chip identifiers.

## Not covered (gaps)

Not researched within budget; values below are marked as unverified in the notes and are not
established facts:

| Family | Note | Status |
|---|---|---|
| Beken BK3431Q / BK3432 / BK3433 | defaults not checked | — |
| Realtek RTL8762 | OTA and "data transmission" service not checked | — |
| Freqchip FR801x | not checked | — |
| WCH CH573 / CH582 | examples believed to use FFE0 | ❔ unverified |
| Nordic nRF51 clones | NUS `6e400001-b5a3-f393-e0a9-e50e24dcca9e` is the Nordic default | ❔ unverified here |
| TI CC2541 clones | FFF0 SimpleProfile / FFE0 HM-10 | ❔ unverified here |
| BlueX BX2400, Panchip PAN1080 | not checked | — |

No Bluetooth SIG company-identifier lookup was done. None of the SDK demos checked (PHYPLUS
`pwmLight`, JieLi `trans_data`) put manufacturer-specific data in the advertisement.

## Fingerprint table

Use this to classify a GATT / advertising dump (see [[Contributing Bulb Data]]).

| Seen in dump | Likely family | Confidence | Status |
|---|---|---|---|
| Service `5833ff01-9b8b-5191-6142-22a4536ef123` (+ `5833ff02/03/04`) | PHYPLUS PHY62xx SDK (incl. ❔ Lenze ST17H65/66, TG7100B/7120B) | strong | ✅ |
| Service `5833ff0x-9b52-babb-2c57-50ea674961de` | PHYPLUS SDK, mesh OTA variant | strong | ✅ |
| Service `FF01` with `FF02` + `FF10` | PHYPLUS `pwmLight`-derived firmware | strong | ✅ |
| Service `FF01` with `FF02` + `FF03` + `FF10`, name `KLightPlus…` | KVD / SPM LED / KLightPlus: **supported by BeamCtl** | strong | ✅ |
| Advertised 16-bit UUID `0x180D` on a light | possible `pwmLight` leftover | weak | ❔ |
| Service `AE30` (`AE01` write / `AE02` notify); advertised `AF30` | JieLi AC63 transparent profile | strong | ✅ |
| Service `00010203-0405-0607-0809-0a0b0c0d1912` / char `…2b12` | Telink OTA | strong | ✅ |
| Char `00010203-0405-0607-0809-0a0b0c0d2b11` | Govee H6xxx | strong | ✅ |
| Service `FFD5`/`FFD9` + `FFD0`/`FFD4` | Triones / Happy Lighting | strong | ✅ |
| Service `FFE5`/`FFE9` (and `FFE0`/`FFE4`) | Magic Home BLE (older) | weak (mapping unverified) | ❔ |
| Service `FFF0` with `FFF3` write / `FFF4` notify | ELK-BLEDOM family | medium | ✅ |
| Service `FFF0` with `FFF1` write / `FFF2` notify and `FFFF` | Qunchen switch panel (Auxbeam AC-1200) | medium | ✅ |
| Char `FFE1` write, names `LEDBLE-…` | "LED Lamp" LEDBLE / ELK LEDBLE variants | medium | ✅ |
| Service `FFFF` with chars `FF01` write / `FF02` notify; names `LEDnetWF`, `IOTWF`, `IOTB`; company ID 0x5A00–0x5AFF | Zengge / Magic Home BLE | strong | ✅ |
| `6e400001-b5a3-f393-e0a9-e50e24dcca9e` | Nordic UART (e.g. DMRRBA-007 in elkbledom) | medium | ✅ |
| Service `FFB0` / char `FFB2`, 4 bytes `BB GG RR WW` | one generic RGBW bulb (urish write-up) | weak | 🟡 |
| `FFE0`/`FFE1` or `FFF0`/`FFF1–FFF7` only | TI-derived SDK lineage (PHYPLUS `bleUart_AT`/SimpleProfile and many others): **not a chip identifier** | weak | ❔ |

Collision to keep in mind: Zengge uses `FF01`/`FF02` as **characteristics** under service `FFFF`.
BeamCtl's service filter (`FF01`) does not collide, but a heuristic of the form "has characteristic
FF01/FF02" would. See [[Known Protocols]].

## FCC filings and teardowns

**Nothing found.** No FCC filing or public teardown identifying the BLE chip in an app-controlled LED
headlight bulb was found, and fccid.io was unreachable. Whether the BLE chip sits on the bulb PCB or
in the inline driver box remains open.

### Candidate FCC IDs to check

| FCC ID | Description | Status | Link |
|---|---|---|---|
| 2BNRC-LED | "car LED light" by Huilai (Guangzhou), listed with internal photos | 🟡 not opened | [fccid.io 2BNRC-LED](https://fccid.io/2BNRC-LED) |
| 2AQA6-H6005 | Bluetooth LED bulb, Shenzhen Intellirocks (Govee), household bulb | 🟡 not opened | [fccid.io 2AQA6-H6005](https://fccid.io/2AQA6-H6005) |
| 2BF9K-LEDAL02 | — | 🟡 not opened | [fccid.io 2BF9K-LEDAL02](https://fccid.io/2BF9K-LEDAL02) |
| DZO-LEDEXT-10X | Sylvania ZEVO Bluetooth lighting | 🟡 | [fcc.report](https://fcc.report/FCC-ID/DZO-LEDEXT-10X/3210333.pdf) |

- 🟡 A search for FCC IDs of Auxbeam, Sealight, Lasfit or Novsight app-controlled headlight bulbs
  returned no filings (search only, no URL).
- 🟡 A search for "LED headlight bluetooth teardown" found no headlight-specific teardown. Nearest
  unrelated hits: an iFixit hobby headlamp with an Azoteq IQS753 and an EDN OBD-II adapter with an
  RDA5869. [iFixit](https://www.ifixit.com/Teardown/Black+Diamond+Two-LED+Headlamp+Teardown/158228),
  [EDN](https://www.edn.com/teardown-obd-ii-bluetooth-adapter/)
- Teardown photos of KLightPlus / SPM / KVD bulbs (Reddit, AliExpress reviews, YouTube) were not found.

### Chip placement (bulb vs driver box)

- ❔ The `pwmLight` example drives LEDs directly from 3 PWM pins, so a single PHY6222-class SoC can be
  the whole controller, PWM-dimming an external constant-current driver for the two CCT channels.
  This fits both a chip on the bulb's driver PCB and a chip in an inline driver box, so placement
  cannot be inferred from the code.
- ❔ PHY6222-class parts are typically rated to 85 °C (unverified; check
  `PHY6222_BLE_SoC_Datasheet_v1.5` in [pvvx/PHY62x2 Doc](https://github.com/pvvx/PHY62x2/tree/master/Doc)),
  and a bulb neck can exceed that. This is a plausible reason to put the BLE board in the cable box,
  but it is unsourced.

### Next steps

- Open the FCC pages above (fccid.io / fcc.report) and search the grantee names of SPM / KVD /
  KLightPlus sellers.
- Owners can photograph the chip marking on their own bulb: PHY6222, ST17H66 and CST92F25 would all
  run the same firmware. See [[Contributing Bulb Data]].
- Analyse the stock `app_wrist.c` command handler (about 4,900 lines) against BeamCtl's frames, and
  check PHYPLUS documentation of the `pwmLight` FF02 command format (not done).
