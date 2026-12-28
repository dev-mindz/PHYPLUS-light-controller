# KLightPlus / SPM LED H4 – BLE protocol (recovered from the APK)

Source: static analysis of `base.apk` (package `com.spmled.lamp`). Classes:
`utils/DimmingControlUtils`, `utils/CoreBluetoothManager`, `data/flashByteString`,
`data/rebotString`, `data/*LightType`, `ui/screens/viewmodels/LightViewModel`.
All 10 hard-coded packets in the app were recomputed with the CRC below and match.

## 1. GATT

| Role | UUID |
|---|---|
| Service | `0000ff01-0000-1000-8000-00805f9b34fb` |
| Write | `0000ff02-0000-1000-8000-00805f9b34fb` (write type **1 = WRITE_NO_RESPONSE**) |
| Notify | `0000ff03-0000-1000-8000-00805f9b34fb` |

## 2. Frame format

```
NORMAL_LAMP (V1):        CMD  LEN  DATA[LEN]  CRC8
MAX_LAMP    (V2): 0x60   CMD  LEN  DATA[LEN]  CRC8
```

The CRC-8 covers **all** preceding bytes (including the `0x60` prefix):

```kotlin
fun crc8(data: ByteArray): Byte {
    var crc = 0x99                     // init
    for (b in data) {
        crc = crc xor (b.toInt() and 0xFF)
        repeat(8) {
            crc = if (crc and 0x80 != 0) ((crc shl 1) xor 0xC9) and 0xFF   // poly 0xC9
                  else (crc shl 1) and 0xFF
        }
    }
    return crc.toByte()                // no final XOR, MSB-first
}
```

## 3. Commands

| CMD | Function | V1 (normal) | V2 (MAX) |
|---|---|---|---|
| `0x31` | Set colour + brightness | `31 02 CT BR crc` | `60 31 02 CT BR crc` |
| `0x33` | Firmware flash ON | `33 01 01 2E` | `60 33 01 01 9B` |
| `0x33` | Firmware flash OFF | `33 01 00 E7` | `60 33 01 00 52` |
| `0x40` | Reboot | `40 16` (no LEN) | `60 40 01 01 39` |
| `0x61` | HighLight (boost) ON / OFF | – | `60 61 01 01 D5` / `60 61 01 00 1C` |
| `0x63` | Query HighLight support | – | `60 63 01 01 71` (sent to *every* lamp) |
| `0x66` | Query model / power | – | `60 66 00 0A` |
| `0x32` | Status response (lamp → app) | `32 02 CT BR crc` | – |

### 0x31 colour / brightness values
```
duty(pct)  = clamp( (int)(1 + pct * 255 / 100), 0, 254 )      // 0..100 % → 0x01..0xFE
CT (byte3) = duty(100 - colorValue)    colorValue: 100 = 6000K white, 50 = 4300K mix, 0 = 3000K yellow
BR (byte4) = duty(brightness)          brightness 0..100 %
```
Byte 3 is a **mix ratio** (0x01 = full white … 0xFE = full yellow), not a separate channel per colour.
Byte 4 is the overall brightness. There are **no** R/G/B/W bytes.

### Example packets

| Colour | Brightness | V1 | V2 (MAX) |
|---|---|---|---|
| 6000K white | 100% | `31 02 01 FE 5B` | `60 31 02 01 FE C6` |
| 6000K white | 75% | `31 02 01 C0 5F` | `60 31 02 01 C0 C2` |
| 6000K white | 50% | `31 02 01 80 08` | `60 31 02 01 80 95` |
| 6000K white | 25% | `31 02 01 40 F1` | `60 31 02 01 40 6C` |
| 4300K mix | 100% | `31 02 80 FE E7` | `60 31 02 80 FE 7A` |
| 4300K mix | 50% | `31 02 80 80 B4` | `60 31 02 80 80 29` |
| 3000K yellow | 100% | `31 02 FE FE A1` | `60 31 02 FE FE 3C` |
| 3000K yellow | 50% | `31 02 FE 80 F2` | `60 31 02 FE 80 6F` |

Presets in the original app: brightness 100 / 75 / 50 %, "FLASH" preset = 30 %.

## 4. Connection flow (as the original app does it)

1. Connect → enable notify on `FF03` (CCCD).
2. Once listening: send `60 63 01 01 71`.
3. After the callback + 200 ms: send `60 66 00 0A`.
4. Handle notifications on `FF03`:
   - hex == `60660101a2` → lamp supports **HighLight** (`0x61`).
   - payload as UTF-8 text contains `"150w"` → lamp is a **MAX_LAMP** → use V2 frames (prefix `0x60`).
   - otherwise → **NORMAL_LAMP** → V1 frames.
5. The product type is cached per MAC address.

BeamCtl also remembers MAX lamps, but checks it on every connection: when a lamp rejects both queries (`FF 00 06 F9`, as the
normal lamps in §7 do) and does not say `"150w"` within 2 s, it is a normal lamp again. No answer changes nothing.

## 5. Corrections to the earlier protocol notes

| Earlier claim | Reality |
|---|---|
| Header `0x32` = write | `0x32` is the **status/read response**; writing is `0x31` |
| Packet `[32 02 R G B W CS]` (7 bytes) | 5 bytes (V1) or 6 bytes (V2), 2 data bytes: mix ratio + brightness |
| Checksum = sum & 0xFF | **CRC-8, poly 0xC9, init 0x99** |
| `3202FFFE33` yellow, `3202FFFF34` white, `3202808034` mix | Invalid: the CRC is wrong (even the sum is wrong: `0x32+0x02+0xFF+0xFE = 0x31`, not `0x33`) |
| "Hardware has no built-in effects" | There is a **firmware flash** command (`0x33`) and **HighLight/boost** (`0x61`, MAX only) |
| CCCD handshake required | Correct: the app enables notify before sending anything; needed for the detection flow |
| Write with response | The app uses **WRITE_NO_RESPONSE** |

## 6. Not yet verified on hardware

> Update: brightness `0x00` and the write rate have since been measured, see §7.

- Whether `0x31` also works on MAX lamps without the prefix (the app never does that).
- Exact content of the `0x66` response besides the string `"150w"`.
- There is no separate "off" command among the constants; off = minimum `BR` (`0x00` or `0x01`, both measured as fully off).

### Power-on colour
When the bulb gets power it boots in white and switches to the last used setting within about
0.5 s (observed by the owner, e.g. white, then yellow at 25 %). The lamp restores that setting by
itself, before any app is connected. None of the commands the original app uses (table in §3)
sets a power-on colour, so this is firmware behaviour that the app cannot change.

## 7. Measured on real lamps (KLightPlus, test report v1, app v0.9)

- Advertised name `KLightPlus<MAC tail>`, e.g. `KLightPlus1A2B3C`. GATT layout:
  `1800[2A00:R,2A01:R,2A04:R]; 1801[2A05:I]; 180A[device info]; 5833ff01-9b8b-5191-6142-22a4536ef123[..02:W, ..03:N];
  FF01[FF02:RW, FF03:N, FF10:R]`. FF02 advertises Write (with response) but write-without-response works.
- **Every frame is answered** on FF03 with `31 02 00 35` (ACK, valid CRC-8).
- The handshake queries `60 63 01 01 71` / `60 66 00 0A` are answered with `FF 00 06 F9` (rejected / unknown;
  the CRC does not match our CRC-8). These lamps are not "MAX" lamps.
- **Throughput ≈ 20 frames/s per lamp** (one ACK every ~48 ms under load, ~120 ms latency when idle).
  Sending ~57 frames/s built a queue of ~40 s inside the lamp. The app therefore keeps at most 2 frames
  in flight per lamp (waits for the ACK) and requests connection priority HIGH.
- Brightness byte `0x00` and `0x01` both switch the lamp fully off; 1 % (`0x03`) is visibly on.
- Firmware flash `33 01 01` works (from the effects screen).

### Test report v2 (app v0.10, flow control + connection priority HIGH)
- ~45 frames/s per lamp, 0 failed writes, no queue left after the speed test (was ~20/s and a 40 s queue).
- Ramp smooth; strobe 5 / 10 / 20 Hz all clean; firmware flash on/off works.
- `33 01 xx` is answered with `33 01 00 32` (note: this CRC byte does not match our CRC-8 of `33 01 00`).
- The firmware flash starts its own timer per lamp, so two lamps only blink in step when the ON command
  reaches both at the same moment. The app now lets both links go quiet, sends OFF, then ON to all.
