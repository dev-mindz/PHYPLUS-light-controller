# Contributing bulb data

BeamCtl supports KVD / KLightPlus bulbs (PHYPLUS chip, service `FF01`). To support other app-controlled
headlight bulbs, real data from owners is needed: no other headlight protocol is public (see
[[Known Protocols]]). This page explains what to collect and how to send it.

Every unsupported bulb needs four kinds of evidence. You can provide all of them with a phone and,
ideally, a computer with `adb`. Please open **one GitHub issue per bulb model** in
[dev-mindz/PHYPLUS-light-controller](https://github.com/dev-mindz/PHYPLUS-light-controller/issues)
and attach the files there, **except vendor APKs** (see step 3).

Before you start: turn the bulbs on (engine running or a 12 V supply), and **close the vendor app**
while you scan or dump, because most bulbs accept only one connection at a time.

## 1. GATT and advertising dump (nRF Connect)

1. Install **nRF Connect for Mobile**.
2. Scan and find the bulb. Note the **device name** and the **raw advertising data**: tap the entry
   and use "Raw" to see the hex.
3. Connect. Expand every service and characteristic.
4. Export or screenshot the full list, **including properties** (READ, WRITE, WRITE NO RESPONSE,
   NOTIFY).
5. Read every readable characteristic and include the values.

Compare what you see with the fingerprint table on [[BLE Chips and GATT]]. For example, a service
`5833ff01-9b8b-5191-6142-22a4536ef123` means a PHYPLUS chip, and `FF01` with `FF02`/`FF10` means
PHYPLUS `pwmLight`-derived firmware.

(A built-in "Diagnose a bulb" screen in BeamCtl is planned, see [[Roadmap]].)

## 2. Android HCI snoop log while using the vendor app

This is the single most valuable item: it contains the exact bytes the vendor app sends.

1. Enable **Developer options** on the phone.
2. Turn on **"Enable Bluetooth HCI snoop log"**.
3. Toggle Bluetooth off and on.
4. Disconnect headphones, watches and other Bluetooth devices.
5. Open the vendor app and perform this **fixed sequence**, slowly, writing down the time of each step:

| # | Action |
|---|---|
| 1 | Connect |
| 2 | Full white |
| 3 | Full yellow |
| 4 | Middle setting (4300K) |
| 5 | Brightness 100 % |
| 6 | Brightness 50 % |
| 7 | Brightness minimum |
| 8 | Each preset, one by one |
| 9 | Strobe on |
| 10 | Strobe off |
| 11 | Power off |
| 12 | Power on |
| 13 | Disconnect |

6. Collect the log. On modern phones it is inside a bug report:

```
adb bugreport bulb-capture.zip
# the log is in the zip under FS/data/misc/bluetooth/logs/btsnoop_hci.log
# (older phones: adb pull /sdcard/btsnoop_hci.log)
```

7. **Turn the snoop log off** afterwards.

Privacy: the log contains your phone's and the bulbs' Bluetooth addresses, and traffic of any other
Bluetooth device used during the capture. That is why other devices should be disconnected.

**If your bulb has a PIN or lock code, the log contains that code too.** Set the bulb back to the vendor's
default code before the capture and choose a new one afterwards. If you cannot, do not attach the log: say in the issue
that you have it, and the maintainer will arrange a private transfer. A report from BeamCtl's Diagnose tab and an
nRF Connect export contain the bulb's Bluetooth address as well.

## 3. The vendor app's APK

Pull the APK from the phone where the vendor app is installed. Modern apps are often split into
several APK files, so pull **all** of them:

```
adb shell pm path com.lcsx.light          # replace with the app's package name
adb pull /data/app/.../base.apk           # repeat for every path listed (split_*.apk)
```

Also note the **app version** shown in the app's settings or in Android's app info.

**Do not attach APKs to a public issue.** The repository is public and the APKs are copyrighted by
their publishers. Mention in the issue that you have them, and the maintainer will arrange a private
transfer.

Package names of known vendor apps are listed on [[Apps]] (for example `com.lcsx.light` for
AI TRICOLOR, `com.dl.drivelight` for Drive Light, `com.tc.tclight` for Two-Color,
`com.findn.driverlight` for Driver Light).

## 4. Photos of the hardware

- If a bulb or driver box can be opened without damage (or is already broken), photograph the PCB
  with the **largest chip in sharp focus** so its marking is legible, for example PHY6222, ST17H66,
  TG7100B, CST92F25, AC63xx, TLSR825x.
- Note whether the chip is in the **bulb base** or in the **inline driver box**. This is still an
  open question (see [[BLE Chips and GATT]]).
- Photograph the **FCC ID or CE label** on the packaging.
- Photograph the **manual page with the QR code** (it often names the app).

## What to put in the GitHub issue

| Field | Example |
|---|---|
| Bulb brand and product name | Auxbeam GX Bi-Color Smart |
| Socket | H4, H7, H11, 9005 … |
| Product listing URL | shop / marketplace link |
| Vendor app name and package | AI TRICOLOR, `com.lcsx.light` |
| Vendor app version | from app settings or Android app info |
| Advertised device name | as shown in nRF Connect |
| Raw advertising data | hex from nRF Connect "Raw" |
| GATT dump | export or screenshots with properties and read values |
| HCI snoop log | `btsnoop_hci.log` + your list of step times |
| APK | "I have the APK files" (do **not** attach) |
| Photos | chip marking, chip location, FCC/CE label, manual QR page |
| Notes | what works / does not work in the vendor app, number of bulbs |

Please keep personal data out of public issues (no e-mail addresses, phone numbers or lamp PINs).

## How the data is used

- Dumps are classified with the fingerprint table ([[BLE Chips and GATT]]).
- Snoop logs and APKs are decoded into a protocol description like
  [docs/BLE_PROTOCOL.md](https://github.com/dev-mindz/PHYPLUS-light-controller/blob/main/docs/BLE_PROTOCOL.md).
- A new family is added behind an "experimental" flag until an owner confirms it on real hardware
  (see [[Roadmap]]). BeamCtl never guesses byte layouts for unknown bulbs and never uses the OTA service.
