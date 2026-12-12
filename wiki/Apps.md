# Apps

Catalogue of vendor apps for Bluetooth-LE white/yellow (3000K–6500K) LED headlight and fog bulbs,
researched December 2026. Status markers: ✅ verified, 🟡 snippet / unverified, ❔ inferred,
❌ false / not found (see [[Home]]).

**Method and limits.** play.google.com, apps.apple.com, apkcombo.com, chrome-stats.com and the APK
download hosts could not be reached. Every store fact below comes from **search-result snippets**
of those pages (🟡), not from a direct page read. Snippets were sometimes inconsistent between
snapshots (install counts, versions); both values are given where that happened. Framework detection
(native / Flutter / React Native / uni-app) was not possible, and **no APK was downloaded or
decompiled**: UUIDs, frame formats and command bytes are unknown for every app except KVD.

## Overview

| App | Android package | iOS id | Publisher | Version / date | Installs / rating | Purpose | Status |
|---|---|---|---|---|---|---|---|
| KVD | `com.spmled.lamp` | 6747338543 | 胡家庆 (Hu Jiaqing), individual; support domain spmled.com.cn (SPM LED) | 2.1.0, updated August 2026, about 21 MB (APKPure 20.8 MB), Android 8.1+; iOS 15+ | not obtained | White/yellow headlight bulbs (KLightPlus). **Supported by BeamCtl** | 🟡 store, ✅ protocol |
| AI TRICOLOR | `com.lcsx.light` | 6744784612 | Guangzhou Lichuang Electronics Co., Ltd (广州力创电子有限公司); iOS: WANG XIAN FENG | 1.2.1, updated 1 Feb 2026 (AppBrain); Play date 2 Feb 2026; iOS 1.0.6 (06/06/2025) or 1.0.9 depending on snapshot | 10K+ (also 5K+) on Play; about 25K (AppBrain) | White/yellow headlight bulbs (Auxbeam GX Bi-Color Smart, CT60) | 🟡 |
| Two-Color | `com.tc.tclight` | 6744796434 | iOS seller 朋 唐 (Peng Tang); Play developer not obtained | not obtained | not obtained | Dedicated white/yellow headlight app | 🟡 |
| Drive Light | `com.dl.drivelight` | (6504749504, see below) | KINGTO (China; support domain king-to.com) | 1.2.3, updated 2025-07-03, about 5.95 MB, Android 5.0+ | 100K+, about 4.0–4.3 stars (4.1/535, 4.0/407, 4.3/306 reviews in different snapshots); RuStore: 1,000+, about 3.9 MB | "LED controller" colour temperature + brightness | 🟡 |
| Driver Light | `com.findn.driverlight` | (6749253615 "Driver Light" exists; link unverified) | OOBIZ, LLC (Shrewsbury, MA, USA) | updated 11 Aug 2025 | not obtained | Headlight brightness + colour temperature, presets, strobe | 🟡 |
| Car Lamp | `com.findn.CarLight` | not found | OOBIZ, LLC | not obtained | not obtained | Warm/cool colour + brightness, presets | 🟡 |
| Schwartz | `com.findn.schwarts` | not found | OOBIZ, LLC | not obtained | not obtained | Same headlight description as Driver Light | 🟡 |
| Lighting Driver | not found | 6748679810 | 文栋 顾 | 39.6 MB, iOS 13+ | not enough ratings | "Links to LED controllers over Bluetooth", colour temperature + brightness | 🟡 |
| AI LIGHT - Better Car Lights | not found | 6744893914 | 波 宁 | 1.1 (27 Jun 2025), about 705 KB (AppBrain 689 KB), iOS 15+ | almost none | BLE car-light modules | 🟡 |
| DualSpectra | not found | 6746123474 | 炜 张 (Wei Zhang) | 7.1 MB, iOS 12+ | no ratings | Colour temperature + brightness | 🟡 |
| Drive Light - Smart Control | not found | 6504749504 | 伟鹏 吴 | not obtained | 4.4 from 155 ratings | Same description as Drive Light; same vendor not confirmed | 🟡 |
| Car Light | `com.ttcble.light_zhuoye` | not found | not obtained | 1.1.2 (Nov 2023, APKPure) | not obtained | Headlights, rear lights; colour, brightness, effects, music via mic | 🟡 |
| TRENT LED app | not found | not found | TRENT | not obtained | not obtained | White-to-yellow headlight kit | 🟡 |
| LightsUp.pro app | `pro.lightsup.lightsup_app` | not found | LightsUp.pro | — | — | Package **not found** | ❌ |
| BLEHeadLight | `com.yazhe.bleheadlight` | 1302602894 | Portman Electronics Ltd. | 1.7, 17 Jul 2018, Android 4.3+ | not obtained | SF300 headlight units, no colour temperature | 🟡 (not a bulb app) |
| CAR-LIGHTS | `ysn.com.app.lights` | 1212705026 ("Car-lights") | 胡纯 | 1.2.6 (3 Oct 2024, APKPure), updated 17 Sep 2025, Android 6.0+ | 10K+, about 2.2 stars (17 reviews); iOS 1.6 from 129 ratings | Generic RGB/effects controller | 🟡 (not a white/yellow app) |

## Details per app

### KVD (`com.spmled.lamp`) — the app BeamCtl replaces

- 🟡 Play listing: Bluetooth control of "brightness and color ratio of the lights" and scene lighting
  effects; support address at the spmled.com.cn domain.
  [Google Play](https://play.google.com/store/apps/details?id=com.spmled.lamp&hl=en_US),
  [Google Play (IN)](https://play.google.com/store/apps/details?id=com.spmled.lamp&hl=en_IN)
- 🟡 APKCombo: version 2.1.0, updated August 2026, developer 胡家庆, Tools category, about 21 MB;
  APKPure: same version, 20.8 MB, Android 8.1+.
  [APKCombo](https://apkcombo.com/kvd/com.spmled.lamp/), [APKPure](https://apkpure.com/kvd/com.spmled.lamp),
  [APKPure (.net)](https://apkpure.net/kvd/com.spmled.lamp)
- 🟡 iOS: "KVD" id6747338543, developer 家庆 胡, Bluetooth control of colour temperature and
  brightness, iOS 15+. [App Store (US)](https://apps.apple.com/us/app/kvd/id6747338543),
  [App Store (IN)](https://apps.apple.com/in/app/kvd/id6747338543)
- 🟡 Zhongshan Pyramid Lighting Co., Ltd.: site spmled.cn, founded 2011, Guzhen (Zhongshan),
  Guangdong. [Alibaba](https://spmled.en.alibaba.com/), [ExportHub](https://www.exporthub.com/zhongshan-pyramid-lighting-co-ltd/)
- ❔ The developer account is an individual (probably an SPM employee) publishing for SPM LED.
- ✅ Protocol recovered from the APK and measured on lamps: see
  [docs/BLE_PROTOCOL.md](https://github.com/dev-mindz/PHYPLUS-light-controller/blob/main/docs/BLE_PROTOCOL.md).
- Gaps: install count, rating, first release date, framework. No other apps by this publisher were
  found. "Magic SPI" (seller 倩雯 罗) came up in search but is not linked to this developer.

### AI TRICOLOR (`com.lcsx.light`) — Guangzhou Lichuang Electronics, used by Auxbeam

- 🟡 Play: developer Guangzhou Lichuang Electronics Co., Ltd (广州力创电子有限公司), Baiyun District,
  Guangzhou. Described as a Bluetooth car-light test tool for custom scene lights (DRL, angel eyes),
  multi-level brightness and colour. Snapshots show 10K+ (and 5K+) downloads, rated Everyone, date
  2 Feb 2026. [Google Play](https://play.google.com/store/apps/details?id=com.lcsx.light&hl=en),
  [Google Play (SG)](https://play.google.com/store/apps/details?id=com.lcsx.light&hl=en_SG)
- 🟡 AppBrain: about 25K installs, version 1.2.1, updated 1 Feb 2026, on Play since about Oct 2025.
  [AppBrain](https://www.appbrain.com/app/ai-tricolor/com.lcsx.light)
- 🟡 iOS: id6744784612, developer WANG XIAN FENG (individual), copyright 广州力创电子公司, launched
  13 May 2025, 16+. Version history mentions support for "Lcsx" BLE devices; describes DRL/angel-eye
  modes, multi-level brightness and colour. Latest version is 1.0.6 (06/06/2025) in one snapshot and
  1.0.9 in another. [App Store](https://apps.apple.com/us/app/ai-tricolor/id6744784612),
  [IndieTower](https://indietower.com/apps/ios/6744784612)
- 🟡 Auxbeam GX Bi-Color Smart (H1, H4, H11/H9/H8/H16, 9005, 9006) and CT60 pages: "scan the QR code
  in the manual (or search 'AI TRICOLOR' on the App Store / Google Play)"; all colour/mode changes go
  through the app; the switch is only on/off; slider 3000K yellow to 6500K white plus presets; memory
  restores the last setting. [Auxbeam H1](https://auxbeam.com/products/h1-gx-bi-color-smart),
  [Auxbeam GX Smart](https://auxbeam.com/products/gx-smart-bulbs),
  [Auxbeam CT60](https://auxbeam.com/products/ct60-smart-bi-color-led-headlights),
  [Auxbeam H4](https://auxbeam.com/products/h4-led-headlight-bulbs-gx-smart),
  [ExtremeTerrain H4](https://www.extremeterrain.com/uxt-gx-bi-color-smart-series-switchback-led-headlight-bulbs-bluetooth-app-control-h4-gd002775.html)
- 🟡 Conflict: one Auxbeam 9005 FAQ says "download the Auxbeam Lighting app"; the other pages
  consistently say AI TRICOLOR. [Auxbeam 9005](https://auxbeam.com/products/9005-hb3-bi-color-smart-series)
- Conflict between research passes: one pass found no web-search result for `com.lcsx.light`; the
  app catalogue pass found the Play and AppBrain listings, so the package is treated as real.
- ❔ The BLE device-name prefix is probably "Lcsx…" (from the iOS changelog). Not verified on hardware.
  BeamCtl will not add a name filter for it (project rule: filter on service UUID only).
- ❔ AliExpress "AI Bluetooth APP Control 3–6.5K" bulbs (e.g. Dualvision) may use AI TRICOLOR or
  AI LIGHT; not confirmed. [AliExpress Dualvision](https://www.aliexpress.com/item/1005010494451183.html)
- ❔ iOS ids 6744784612 (AI TRICOLOR) and 6744796434 (Two-Color) are close together (both about
  April 2025 submissions), possibly the same OEM ecosystem. Speculative.
- Gaps: chip, service UUID, framework. An "Auxbeam Lighting" app was not checked.

### Two-Color (`com.tc.tclight`)

- 🟡 "Smart headlight control app": white and yellow light independently controllable for
  single-colour lighting and brightness, weather/road presets, adaptive mode, signal-flash function.
  [Google Play](https://play.google.com/store/apps/details?id=com.tc.tclight&hl=en_US)
- 🟡 iOS "Two-Color" id6744796434, seller 朋 唐 (Peng Tang), free, Lifestyle, no data collected,
  iPhone only; "mainly used for adjusting car headlight lighting, switching between white and yellow
  light"; connection method not stated. [App Store](https://apps.apple.com/ca/app/two-color/id6744796434),
  [mwm.ai](https://mwm.ai/apps/two-color/6744796434)
- Gaps: Play developer name, installs, version, whether it uses Bluetooth, which bulbs ship with it.

### Drive Light (`com.dl.drivelight`) — KINGTO

- 🟡 Developer KINGTO; "connects to the LED controller via Bluetooth", adjusts colour temperature and
  brightness in real time. KINGTO's developer page showed only this app.
  [Google Play](https://play.google.com/store/apps/details?id=com.dl.drivelight),
  [Google Play (IN)](https://play.google.com/store/apps/details?id=com.dl.drivelight&hl=en_IN),
  [developer page](https://play.google.com/store/apps/developer?id=KINGTO&hl=en_US)
- 🟡 Version 1.2.3, updated 2025-07-03, about 5.95 MB, Android 5.0+. Permissions include
  `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`, `BLUETOOTH_ADVERTISE` and fine/coarse location.
  [mi9](https://mi9.com/package/com.dl.drivelight/), [APKPure](https://apkpure.com/drive-light/com.dl.drivelight),
  [chrome-stats](https://chrome-stats.com/d/com.dl.drivelight?hl=en)
- 🟡 RuStore lists 1,000+ downloads and about 3.9 MB (different store/version than Play).
  [RuStore](https://www.rustore.ru/catalog/app/com.dl.drivelight)
- 🟡 Reviews: only one lamp can be changed at a time; a request for Samsung Modes & Routines.
- ❔ `BLUETOOTH_ADVERTISE` hints that it may send commands as BLE advertisements (broadcast) rather
  than only over GATT. Worth checking in the APK.
- ❔ The ~3.9–5.95 MB size suggests a native Java/Kotlin app rather than Flutter. Heuristic only.
- 🟡 iOS "Drive Light - Smart Control" id6504749504, developer 伟鹏 吴, 4.4 from 155 ratings, same
  description; **not confirmed** to be the same vendor.
  [App Store](https://apps.apple.com/us/app/drive-light-smart-control/id6504749504),
  [App Store](https://apps.apple.com/app/id6504749504)
- Unrelated: the macOS "DriveLight" by TTKB, LLC is a disk activity monitor.
  [Mac App Store](https://apps.apple.com/us/app/drivelight/id6446650999?mt=12)
- Gaps: first release date, framework, BLE names/UUIDs.

### OOBIZ, LLC / FINDN apps: Driver Light, Car Lamp, Schwartz

- 🟡 Driver Light (`com.findn.driverlight`): developer OOBIZ, LLC, Shrewsbury MA; updated 11 Aug 2025,
  rated Everyone; Bluetooth control of headlight brightness and colour temperature, weather/road
  presets, flash/strobe mode. [Google Play](https://play.google.com/store/apps/details?id=com.findn.driverlight&hl=en_US)
- 🟡 Car Lamp (`com.findn.CarLight`), OOBIZ, LLC: warm/cool colour and brightness, presets
  (sunny/rainy/foggy/snowy, city/highway). [Google Play](https://play.google.com/store/apps/details?id=com.findn.CarLight)
- 🟡 Schwartz (`com.findn.schwarts`), OOBIZ, LLC: same headlight description.
  [Google Play](https://play.google.com/store/apps/details?id=com.findn.schwarts&hl=en_US)
- 🟡 Related, not headlights: "Dynamic ambient lighting" (`com.findn.htx`, FINDN LTD) for interior
  ambient lighting; a related FINDN LTD app was reportedly removed from Google Play on 2025-12-26.
  AQUAVIE (`com.findn.aquavie`) is not about lighting.
  [chrome-stats htx](https://chrome-stats.com/d/com.findn.htx), [Play htx](https://play.google.com/store/apps/details?id=com.findn.htx),
  [Play aquavie](https://play.google.com/store/apps/details?id=com.findn.aquavie&hl=en_CA)
- 🟡 An iOS app "Driver Light" id6749253615 exists; its link to `com.findn.driverlight` is unverified.
  [App Store](https://apps.apple.com/lb/app/driver-light/id6749253615)
- ❔ OOBIZ/FINDN looks like a white-label app house publishing brand-specific copies that likely
  share one protocol.
- Gaps: installs, rating, version, iOS equivalents, BLE names.

### iOS-only apps: Lighting Driver, AI LIGHT, DualSpectra

- 🟡 **Lighting Driver** id6748679810: developer 文栋 顾, Utilities, free, 39.6 MB, iOS 13+, 16+;
  "links to LED controllers over Bluetooth" to adjust colour temperature and brightness; no data
  collected; not enough ratings. [App Store](https://apps.apple.com/cd/app/lighting-driver/id6748679810)
- 🟡 **AI LIGHT - Better Car Lights** id6744893914: developer 波 宁; BLE controller for car-light
  modules: on/off, flash, brightness, colour, scenes/groups; version 1.1 (27 Jun 2025), iOS 15+,
  about 705 KB (AppBrain 689 KB). [App Store](https://apps.apple.com/au/app/ai-light-better-car-lights/id6744893914),
  [AppBrain iOS](https://www.appbrain.com/appstore/ai-light-better-car-lights/ios-6744893914)
- 🟡 **DualSpectra** id6746123474: developer 炜 张 (Wei Zhang), Utilities, free, iPhone only, 7.1 MB,
  iOS 12+; real-time colour temperature and brightness; no ratings.
  [App Store](https://apps.apple.com/mx/app/dualspectra/id6746123474)
- ❔ AI LIGHT's tiny size (about 700 KB) suggests a native Swift app rather than Flutter/React Native.
- ❔ Lighting Driver's description is nearly identical to Drive Light (KINGTO): possibly a
  white-label clone. Not verified.
- Gaps: Android packages for these three; which bulbs use them.

### Car Light (`com.ttcble.light_zhuoye`)

- 🟡 Bluetooth control of headlights, rear lights and others, with colour, brightness, effects and
  music via the microphone; APKPure version 1.1.2 (Nov 2023).
  [Google Play](https://play.google.com/store/apps/details?id=com.ttcble.light_zhuoye&hl=en_NZ),
  [APKPure](https://apkpure.com/car-light/com.ttcble.light_zhuoye)

### LightsUp.pro (`pro.lightsup.lightsup_app`) — package not found

- 🟡 LightsUp.pro is a real bulb seller (H1–HB4 and D2S–D6S, 3000K–6500K, strobe, Android and iOS
  app). [lightsup.pro](https://www.lightsup.pro/),
  [H4](https://www.lightsup.pro/product-page/lightsup-h4-led-bulbs-magic-app-control-with-strobe-effect),
  [D-series](https://www.lightsup.pro/product-page/lightsup-xenon-d2s-d3s-d4s-d5s-d6s-diy-led-bulbs-magic-app-c)
- ❌ No store listing with package `pro.lightsup.lightsup_app` was found. The "LightsUp" apps on Play
  (`io.lightsup.lightsup`) and iOS (id6446200752) are unrelated KNX smart-home apps.
  [Play io.lightsup.lightsup](https://play.google.com/store/apps/details?id=io.lightsup.lightsup&hl=en),
  [App Store id6446200752](https://apps.apple.com/us/app/lightsup/id6446200752)
- 🟡 Trustpilot: app "pretty lightweight"; one user says Bluetooth does not work from inside the car.
  [Trustpilot](https://au.trustpilot.com/review/lightsup.pro)
- ❔ LightsUp probably resells bulbs that use a generic Chinese app. Which one needs the manual or QR code.

### BLEHeadLight (`com.yazhe.bleheadlight`) — not a bi-colour bulb app

- 🟡 iOS id1302602894, developer Portman Electronics Ltd., free, iPhone only, "a Bluetooth 4.0 based
  BLE program" to "control a pair of SF300 HeadLight devices": brightness −5 to +5 and a hazard
  button, no colour temperature. [App Store (US)](https://apps.apple.com/us/app/bleheadlight/id1302602894),
  [App Store (AU)](https://apps.apple.com/au/app/bleheadlight/id1302602894),
  [App Store](https://apps.apple.com/us/app/id1302602894)
- 🟡 Android: latest version 1.7, 17 Jul 2018, Android 4.3+; Play listing has SF300 mounting notes
  (antenna upright). [APKPure](https://apkpure.com/bleheadlight/com.yazhe.bleheadlight),
  [m.apkpure](https://m.apkpure.com/bleheadlight/com.yazhe.bleheadlight),
  [Google Play](https://play.google.com/store/apps/details?id=com.yazhe.bleheadlight&hl=pt&gl=US)
- 🟡 Same package prefix: myFLEET (`com.yazhe.fleetmanagamen`), Extreme Alarm (`com.yazhe.immobilizer`).
  [Play myFLEET](https://play.google.com/store/apps/details?id=com.yazhe.fleetmanagamen&hl=en_US&gl=US),
  [APKPure Extreme Alarm](https://apkpure.net/extreme-alarm/com.yazhe.immobilizer)
- ❔ Probably not a PHYPLUS/FF01 bulb. Not relevant for BeamCtl.

### CAR-LIGHTS (`ysn.com.app.lights`) — RGB/effects app

- 🟡 Developer 胡纯 (China), "Bluetooth car lights APP controller", effects, colour; updated
  17 Sep 2025; about 2.2 stars from 17 reviews; 10K+ downloads; reviews mention crashes on new
  Android versions. [Google Play](https://play.google.com/store/apps/details?id=ysn.com.app.lights)
- 🟡 APKPure: version 1.2.6, 3 Oct 2024, Android 6.0+. [APKPure](https://apkpure.com/car-lights/ysn.com.app.lights)
- 🟡 iOS "Car-lights" id1212705026, 1.6 from 129 ratings, iOS 11+; a review says it does not save
  the main colour. [App Store](https://apps.apple.com/us/app/car-lights/id1212705026)
- Not specifically for white/yellow bulbs.

### Other apps seen (not white/yellow bulb apps)

| App | Package / id | What it is | Status | Link |
|---|---|---|---|---|
| Novsight | `com.wangyi.carlamp` | Novsight off-road lights, Cybereyes rings, DRLs | 🟡 | [Google Play](https://play.google.com/store/apps/details?id=com.wangyi.carlamp&hl=en_US) |
| Car Light | iOS id1190438663 | Bluetooth 4.0; a review mentions "Auxbeam rgb app" (RGB products) | 🟡 | [App Store](https://apps.apple.com/us/app/car-light/id1190438663) |
| Switch panel | iOS id1569109150 | WM-LED, Auxbeam AR-800 switch panel | 🟡 | [App Store](https://apps.apple.com/us/app/switch-panel/id1569109150) |
| Morimoto XBT | iOS id1182665073 | Halos/RGB boards | 🟡 | [App Store](https://apps.apple.com/us/app/id1182665073) |
| Osram LEDambient CONNECT | — | Interior ambient lights | 🟡 | [Osram](https://www.osram.com/ledambient-app) |
| PhyOTA | iOS id1492851629 | PHYPLUS OTA tool (6202 and 6212 OTA) | 🟡 | [App Store](https://apps.apple.com/am/app/phyota/id1492851629) |
| Switch panel (Qunchen) | `com.qunchen.ble.switchpanel`, `com.qunchen.ble.another2.switchpanel` | Auxbeam AC-1200 / Rough Country switch panels (see [[Known Protocols]]) | ✅ | [auxbeam-controller](https://github.com/misterbisson/auxbeam-controller) |
| BLEDIM | `com.forwell.bledim` | Light app; review: phone must be right next to the light | 🟡 | [Google Play](https://play.google.com/store/apps/details?id=com.forwell.bledim&hl=en_US&gl=US) |
| mimoodz | `com.mimoodz.android.app` | Bulb app; review: one bulb not reconnected for hours | 🟡 | [androidblip](https://www.androidblip.com/android-apps/com.mimoodz.android.app.html) |

Not yet searched: "LED PLUS" (`com.ledplus`) and "Magic SPI" (came up only in passing).

## Gemini claims checked

An earlier AI-generated (Gemini) summary named several apps and chips. Each claim was checked:

| Gemini claim | Verdict | Status | Evidence |
|---|---|---|---|
| AI TRICOLOR, `com.lcsx.light`, Guangzhou Lichuang, used by Auxbeam | **True** | 🟡 | [Google Play](https://play.google.com/store/apps/details?id=com.lcsx.light&hl=en), [Auxbeam](https://auxbeam.com/products/h1-gx-bi-color-smart) |
| Driver Light, `com.findn.driverlight`, OOBIZ LLC | **True** | 🟡 | [Google Play](https://play.google.com/store/apps/details?id=com.findn.driverlight&hl=en_US) |
| Drive Light, `com.dl.drivelight`, KINGTO | **True** | 🟡 | [Google Play](https://play.google.com/store/apps/details?id=com.dl.drivelight) |
| iOS ids 6748679810, 6744893914, 6746123474 | **True**: the apps exist; which bulbs use them is unknown | 🟡 | [Lighting Driver](https://apps.apple.com/cd/app/lighting-driver/id6748679810), [AI LIGHT](https://apps.apple.com/au/app/ai-light-better-car-lights/id6744893914), [DualSpectra](https://apps.apple.com/mx/app/dualspectra/id6746123474) |
| LightsUp.pro app `pro.lightsup.lightsup_app` | **Not found**; the store "LightsUp" apps are an unrelated KNX smart-home app | ❌ | [Play](https://play.google.com/store/apps/details?id=io.lightsup.lightsup&hl=en) |
| BLEHeadLight (`com.yazhe.bleheadlight`) is a bi-colour bulb app | **Misleading**: a 2018 app for Portman Electronics SF300 headlight units, brightness −5..+5 and hazard only, no colour temperature | ❌ | [App Store](https://apps.apple.com/us/app/bleheadlight/id1302602894), [APKPure](https://apkpure.com/bleheadlight/com.yazhe.bleheadlight) |
| CAR-LIGHTS (`ysn.com.app.lights`) is a headlight colour app | **Misleading**: generic RGB/effects controller, 2.2 stars | ❌ | [Google Play](https://play.google.com/store/apps/details?id=ysn.com.app.lights) |
| JieLi chips use service AE30 | **True with a caveat**: the GATT service is AE30 (AE01 write, AE02 notify) but the demo *advertises* AF30 | ✅ | [fw-AC63_BT_SDK](https://github.com/Jieli-Tech/fw-AC63_BT_SDK/tree/master/apps/spp_and_le/examples/trans_data) |
| Chipsea CST92F25 "emulates FFE0" | **Unverified**: FFE0/FFE1 is simply the PHY62xx SDK's `bleUart_AT` default, so it would follow from SDK reuse, not emulation | ❔ | [LCSC](https://lcsc.com/product-detail/RF-Transceiver-ICs_CHIPSEA-CST92F25-QFN32_C2922788.html) |

Full verification of the store claims still needs direct reads of play.google.com, apps.apple.com
and apkcombo.com.

## APK decompilation status

- ❌ No APK was obtained, so nothing was decompiled. play.google.com was refused by the session
  proxy (HTTP 403, "host not allowed"); `d.apkpure.com` and `backapi.rustore.ru` were outside the
  allowed domains; apkcombo, Uptodown and APKMirror were not attempted after that.
- ✅ GitHub code and repository search for `com.dl.drivelight`, `com.spmled`, `BLEHeadLight`,
  `lightsup`, "drivelight ble", "headlight ble led app", "led headlight bluetooth protocol" and
  "car headlight bluetooth reverse" returned no relevant code or repos (2026-12-11).
- To continue: allow `apkpure.com` / `d.apkpure.com`, `backapi.rustore.ru`, `apkcombo.com` /
  `download.apkcombo.com` or `dw.uptodown.com`, or have an owner pull the APK from a phone (see
  [[Contributing Bulb Data]]). Planned pipeline: androguard or jadx, plus `strings` on
  `lib*/libapp.so` for Flutter or `assets/apps/*/www/app-service.js` for uni-app.
- No sha256 or versionCode is available for any APK.

See also: [[Bulb Brands and Listings]], [[Known Protocols]], [[Roadmap]].
