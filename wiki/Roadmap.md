# Roadmap

Recommended priority order for extending BeamCtl beyond KVD/KLightPlus bulbs, from the December 2026
research (see [[Home]]). This is a proposal, not a commitment.

Because no non-KVD headlight protocol is publicly known (see [[Known Protocols]]), the order follows
the evidence pipeline: first make BeamCtl able to **collect and recognise** unknown bulbs, then build
the **abstraction** that lets a second family slot in, then **implement families** as owners supply
captures (see [[Contributing Bulb Data]]).

## Priorities

| Priority | Item | Why | Depends on |
|---|---|---|---|
| **P0** | **"Diagnose a bulb" screen**: for any device in the "Show all" scan, record name, RSSI, raw advertising data (service UUIDs, manufacturer and service data), then connect and dump every service/characteristic with properties and readable values; export as JSON/text via the share sheet | Turns every user with an unsupported bulb into a data source without needing nRF Connect or adb; standardises reports | nothing |
| **P0** | **Family fingerprinting in the dump**: flag PHYPLUS OTA `5833ff01-…`, `pwmLight` FF01+FF02+FF10, Telink OTA `…1912`, JieLi AE30/AF30, Triones FFD5, ELK FFF0/FFF3, Zengge FFFF+FF01, Qunchen FFF0+FFFF (see the fingerprint table in [[BLE Chips and GATT]]) | Tells the user and maintainer immediately which family a bulb belongs to | P0 dump |
| **P0** | GitHub issue template "New bulb" asking for the dump, vendor app name/package, product link, socket, and the items on [[Contributing Bulb Data]] | Keeps reports comparable | nothing |
| **P1** | **Protocol abstraction** in `com.h4control.ble`: a `LampFamily` interface (scan service UUIDs, GATT ids, write type, connect handshake, encode colour/brightness/power/strobe, parse status) with the current KVD V1/V2 as the first implementation; scanning filters on the union of all families' *service* UUIDs (never names, per project rule) | Lets new families be added without touching the UI; keeps `ProtocolTest` as the per-family test pattern | nothing |
| **P1** | **PHYPLUS look-alikes**: accept bulbs that expose FF01/FF02 but not FF03 (stock `pwmLight` notifies on FF02), and analyse the stock `app_wrist.c` command handler to see whether other OEMs kept the demo's command set | Cheapest coverage gain; same chip family as current support | P1 abstraction |
| **P1** | **AI TRICOLOR / Lcsx (Auxbeam GX Smart, CT60)**: obtain the APK (`com.lcsx.light`) and an HCI snoop log from an owner, decode, implement | Largest identifiable brand and install base after KVD | owner data |
| **P2** | Drive Light (KINGTO) and its iOS look-alike Lighting Driver: decompile to check whether control is GATT or advertisement broadcast (`BLUETOOTH_ADVERTISE`) | 100K+ installs; broadcast control would need a different transport (BLE advertiser) | APK |
| **P2** | OOBIZ/FINDN apps (Driver Light, Car Lamp, Schwartz) and Two-Color | Likely one protocol for several brands | APKs, captures |
| **P2** | ELK-BLEDOM adapter (CT + brightness + effect) | Only known public family with a real CCT command; implement only once a white/yellow headlight is shown to use FFF0/FFF3 | evidence from a dump |
| **P3** | Triones / Zengge adapters | Mostly RGB kits; outside the white/yellow scope unless users ask | evidence |
| **P3** | Reliability features users of other apps miss: control both bulbs at once, automatic per-bulb reconnect, state memory, Android shortcuts/routines | Review complaints about Drive Light and similar apps ([Drive Light](https://play.google.com/store/apps/details?id=com.dl.drivelight), [mimoodz](https://www.androidblip.com/android-apps/com.mimoodz.android.app.html)) | nothing |
| **Not planned** | Power-toggle switchback bulbs | No radio (see [[Bulb Brands and Listings]]) | n/a |
| **Not planned** | OTA flashing | Bricking risk on a car's headlights; BeamCtl should detect the OTA service, never use it casually | n/a |

## Cautions

- **Do not implement a family from a guessed byte layout.** A wrong write to an unknown bulb can at
  worst trigger a reboot or OTA mode. New families stay behind an "experimental" flag until an owner
  confirms them with real hardware.
- **Keep the scanner rule intact.** Adding more *service UUIDs* to the scan filter is consistent with
  the project decision; adding name prefixes such as "Lcsx" is not, even though the AI TRICOLOR
  changelog hints at that name.

## Context

- ✅ The KLightPlus firmware is the PHYPLUS `pwmLight` SDK demo with SPM's framing on top, so
  "supporting PHYPLUS bulbs" really means supporting a reference design that other OEMs can ship
  under any brand and several chip labels. The `FF01` service filter is the right tool to find them.
- 🟡 Beyond that family, the second-largest ecosystem (AI TRICOLOR / Auxbeam) and the most installed
  generic app (Drive Light) have no public protocol.
- ❔ A diagnose-and-export feature, a family abstraction and one well-captured AI TRICOLOR bulb would
  move BeamCtl from a single-vendor replacement towards a reference open-source controller for this
  product class, the way led-ble and elkbledom did for LED strips.
