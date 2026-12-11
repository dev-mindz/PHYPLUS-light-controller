# BeamCtl wiki

BeamCtl is an open-source Android app for LED headlight bulbs with the PHYPLUS BLE chip (H1, H3, H4,
H7, H8 …, sold as KLightPlus / SPM LED / KVD). It replaces the vendor app "KVD" (`com.spmled.lamp`).
The protocol BeamCtl uses is documented in the repository:
[docs/BLE_PROTOCOL.md](https://github.com/dev-mindz/PHYPLUS-light-controller/blob/main/docs/BLE_PROTOCOL.md).

This wiki collects what is publicly known about the wider market of **app-controlled white/yellow
(3000K–6500K, bi-colour or tri-colour) LED headlight bulbs**: which brands sell them, which apps
control them, which BLE chips and GATT layouts they are likely to use, which related BLE light
protocols are already reverse engineered, and how bulb owners can help add support for more bulbs.

## Research date and scope

- Research done in **December 2026** (search and code reads dated 2026-12-11).
- Sources: web search, store-listing snippets, and source code of public GitHub repositories
  (PHYPLUS PHY62xx SDK as mirrored by pvvx, JieLi AC63 SDK, Telink code, led-ble, flux_led,
  elkbledom, lednetwf_ble, govee_ble_lights, auxbeam-controller and others).
- Only facts from those sources and from this repository are included. Every claim keeps its source link.

## Limits of the research

- **App stores, APK mirrors and fccid.io were unreachable** from the research session (outside its
  network allowlist): play.google.com, apps.apple.com, apkcombo.com, apkpure (download host),
  RuStore API, chrome-stats.com, auxbeam.com, durvient.com, extremeterrain.com and fccid.io.
- Facts about those pages therefore come from **search-engine result snippets** pointing at the
  cited URL, not from a full page read. Version numbers, install counts, ratings and prices need a
  re-check on the live page.
- **No APK of a non-KVD app was obtained or decompiled**, and no FCC internal photo was opened.
  Every protocol other than KVD/KLightPlus is therefore still unknown.
- Some chip families were not researched within budget (Beken, Realtek, Freqchip, WCH, BlueX,
  Panchip, nRF51/CC2541 clones). They are listed as gaps, not filled in.

## Status markers used on every page

| Marker | Meaning |
|---|---|
| ✅ | Verified: source code read in a cloned repository, or measured by this project on real lamps |
| 🟡 | Snippet / unverified: seen in a search-result summary tied to the cited URL; page itself not opened |
| ❔ | Inferred: a reasoned conclusion without a primary source |
| ❌ | False, misleading, or not found |

## Summary of findings

- ✅ **The KLightPlus GATT layout is the PHYPLUS SDK `pwmLight` example.** Service `FF01` with
  characteristics `FF02`/`FF10`, the `5833ff01-…` OTA service and the `<name><MAC suffix>` naming all
  come from the PHYPLUS PHY62xx SDK 3.1.1. The visible vendor changes are an extra `FF03` notify
  characteristic and SPM's own frames with CRC-8 (poly `0xC9`, init `0x99`). See [[BLE Chips and GATT]].
- ❔ Any bulb whose firmware started from `pwmLight` (including chips sold as Lenze ST17H65/66 or
  Tuya TG7100B/TG7120B) is a candidate for BeamCtl, whatever its brand or name. This supports the
  project rule of filtering the scan on service UUID `FF01`, not on device name.
- 🟡 **AI TRICOLOR** (`com.lcsx.light`, Guangzhou Lichuang Electronics) is the second-largest family:
  it is the app for **Auxbeam GX Bi-Color Smart** bulbs and the CT60. Its chip and protocol are unknown.
- 🟡 Other white/yellow headlight apps: **Two-Color** (`com.tc.tclight`), **Drive Light**
  (`com.dl.drivelight`, KINGTO, 100K+ installs), the **OOBIZ/FINDN** apps (Driver Light, Car Lamp,
  Schwartz) and several iOS-only apps. See [[Apps]].
- ✅ / 🟡 **No public reverse-engineered protocol for any other app-controlled headlight bulb was
  found.** Public protocols exist for LED strip/bulb families (Triones, ELK-BLEDOM, Zengge, Govee …)
  and for the Auxbeam AC-1200 switch panel. See [[Known Protocols]].
- 🟡 Most "dual colour" / "switchback" headlight bulbs change colour by toggling power and have no
  radio; BeamCtl can never support those. See [[Bulb Brands and Listings]].
- Of an earlier Gemini summary, most app names and iOS ids are real, but `pro.lightsup.lightsup_app`
  was not found, BLEHeadLight and CAR-LIGHTS are not white/yellow bulb apps, and "Chipsea CST92F25
  emulates FFE0" is unsupported. See [Apps: Gemini claims checked](Apps#gemini-claims-checked).
- The recommended next step for BeamCtl is data collection (a diagnose/dump screen, a family
  abstraction, AI TRICOLOR as the first new target). See [[Roadmap]] and [[Contributing Bulb Data]].

## Pages

| Page | Content |
|---|---|
| [[Bulb Brands and Listings]] | Brands, products, sockets, colour modes, apps, prices; brands without an app bulb; power-toggle bulbs; Alibaba OEMs; owner complaints |
| [[Apps]] | Catalogue of vendor apps (package, iOS id, publisher, version, installs, features) and the Gemini claim check |
| [[BLE Chips and GATT]] | PHYPLUS, JieLi, Telink, Chipsea, Triones and other SDK defaults; UUID fingerprint table; FCC and teardowns |
| [[Known Protocols]] | KVD/PHYPLUS summary and every related public BLE light protocol with UUIDs and example frames |
| [[Roadmap]] | Prioritised plan (P0–P3, not planned) |
| [[Contributing Bulb Data]] | How bulb owners can send GATT dumps, HCI snoop logs, APKs and photos |

Repository: [dev-mindz/PHYPLUS-light-controller](https://github.com/dev-mindz/PHYPLUS-light-controller)
