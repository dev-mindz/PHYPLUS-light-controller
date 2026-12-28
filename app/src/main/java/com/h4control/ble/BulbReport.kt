package com.h4control.ble

import java.util.Locale
import java.util.UUID

/**
 * Result of the "Diagnose a bulb" tool: what a BLE device advertises and its full GATT table,
 * read without ever writing to the device. Plain Kotlin so it can be unit-tested.
 */

/** What one advertisement (plus scan response) of the device contained. */
data class AdvertData(
    val name: String?,
    val rssi: Int,
    val connectable: Boolean?,
    val txPower: Int?,
    val serviceUuids: List<UUID>,
    /** Company id (as Android reports it, little-endian already decoded) to payload. */
    val manufacturerData: Map<Int, ByteArray>,
    val serviceData: Map<UUID, ByteArray>,
    val raw: ByteArray?,
)

data class DescriptorDump(val uuid: UUID, val value: ByteArray?, val error: String?)

data class CharacteristicDump(
    val uuid: UUID,
    /** BluetoothGattCharacteristic.PROPERTY_* bit mask. */
    val properties: Int,
    val value: ByteArray?,
    /** Why the value is missing: not readable, a GATT status, a timeout … */
    val error: String?,
    val descriptors: List<DescriptorDump>,
)

data class ServiceDump(val uuid: UUID, val primary: Boolean, val characteristics: List<CharacteristicDump>)

enum class Confidence { STRONG, MEDIUM, WEAK }

data class FamilyMatch(val family: String, val confidence: Confidence, val evidence: String, val beamCtl: String)

data class BulbReport(
    val header: String,
    val mac: String,
    val advert: AdvertData?,
    /** null when the connection or service discovery failed. */
    val services: List<ServiceDump>?,
    val error: String?,
    val durationMs: Long,
) {
    val families: List<FamilyMatch> by lazy { BulbFingerprint.match(advert, services) }
}

// ---------------------------------------------------------------------- fingerprinting

/**
 * Classifies a device by its advertised and GATT UUIDs (never by name: names differ per seller).
 * Table: wiki "BLE Chips and GATT" → Fingerprint table.
 */
object BulbFingerprint {
    fun short(id: Int): UUID = UUID.fromString("0000%04x-0000-1000-8000-00805f9b34fb".format(id))

    private val PHYPLUS_OTA = UUID.fromString("5833ff01-9b8b-5191-6142-22a4536ef123")
    private const val PHYPLUS_MESH_OTA_SUFFIX = "-9b52-babb-2c57-50ea674961de"
    private val TELINK_OTA = UUID.fromString("00010203-0405-0607-0809-0a0b0c0d1912")
    private val GOVEE_CHAR = UUID.fromString("00010203-0405-0607-0809-0a0b0c0d2b11")
    private val NORDIC_UART = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")

    const val SUPPORTED = "supported"
    const val EXPERIMENTAL = "experimental support"
    const val NOT_SUPPORTED = "not supported (yet)"

    fun match(advert: AdvertData?, services: List<ServiceDump>?): List<FamilyMatch> {
        val adv = advert?.serviceUuids.orEmpty().toSet()
        val svc = services.orEmpty().map { it.uuid }.toSet()
        val anySvc = adv + svc
        fun chars(service: UUID) = services.orEmpty().filter { it.uuid == service }
            .flatMap { s -> s.characteristics.map { it.uuid } }.toSet()
        val allChars = services.orEmpty().flatMap { s -> s.characteristics.map { it.uuid } }.toSet()
        val mfr = advert?.manufacturerData?.keys.orEmpty()
        val out = mutableListOf<FamilyMatch>()

        // PHYPLUS: FF01 service.
        val ff01 = chars(short(0xFF01))
        if (short(0xFF01) in svc) {
            when {
                short(0xFF02) in ff01 && short(0xFF03) in ff01 -> out += FamilyMatch(
                    "KVD / KLightPlus / SPM LED (PHYPLUS)", Confidence.STRONG,
                    "service FF01 with FF02 write + FF03 notify", SUPPORTED,
                )
                short(0xFF02) in ff01 && short(0xFF10) in ff01 -> out += FamilyMatch(
                    "PHYPLUS pwmLight-derived firmware", Confidence.STRONG,
                    "service FF01 with FF02 + FF10, no FF03", NOT_SUPPORTED,
                )
                else -> out += FamilyMatch(
                    "PHYPLUS-like (FF01 service)", Confidence.MEDIUM,
                    "service FF01, characteristics ${ff01.joinToString { shortName(it) }}", NOT_SUPPORTED,
                )
            }
        } else if (short(0xFF01) in adv) {
            out += FamilyMatch(
                "PHYPLUS lamp (FF01 advertised)", Confidence.MEDIUM,
                "advertises service FF01 (not connected / not found in GATT)", SUPPORTED,
            )
        }
        if (PHYPLUS_OTA in anySvc) out += FamilyMatch(
            "PHYPLUS PHY62xx SDK (OTA service)", Confidence.STRONG, "service 5833ff01-9b8b-…", "chip id only",
        )
        if (anySvc.any { it.toString().endsWith(PHYPLUS_MESH_OTA_SUFFIX) && it.toString().startsWith("5833ff0") }) {
            out += FamilyMatch("PHYPLUS SDK, mesh OTA variant", Confidence.STRONG, "service 5833ff0x-9b52-…", "chip id only")
        }

        // Kingto (DRIVELIGHT / AI Tricolor) shares FFD5/FFD0 with Triones; 0xD707 is Kingto only.
        val ffd = short(0xFFD5) in anySvc || short(0xFFD0) in anySvc
        when {
            KingtoProtocol.MANUFACTURER_ID in mfr -> out += FamilyMatch(
                "Kingto (DRIVELIGHT / AI Tricolor)", Confidence.STRONG,
                "manufacturer id 0xD707" + if (ffd) " + service FFD5/FFD0" else "", EXPERIMENTAL,
            )
            ffd -> out += FamilyMatch(
                "Kingto or Triones (FFD5 / FFD0)", Confidence.MEDIUM,
                "service FFD5 (write FFD9) / FFD0 (notify FFD4), no manufacturer id 0xD707", EXPERIMENTAL,
            )
        }

        if (short(0xAE30) in anySvc || short(0xAF30) in anySvc) out += FamilyMatch(
            "JieLi AC63 transparent profile", Confidence.STRONG, "service AE30 / advertised AF30", NOT_SUPPORTED,
        )
        if (TELINK_OTA in anySvc) out += FamilyMatch(
            "Telink chip (OTA service)", Confidence.STRONG, "service 00010203-…-1912", "chip id only",
        )
        if (GOVEE_CHAR in allChars) out += FamilyMatch(
            "Govee H6xxx", Confidence.STRONG, "characteristic 00010203-…-2b11", NOT_SUPPORTED,
        )
        if (short(0xFFE5) in anySvc) out += FamilyMatch(
            "Magic Home BLE (older)", Confidence.WEAK, "service FFE5", NOT_SUPPORTED,
        )
        if (short(0xFFF0) in svc) {
            val c = chars(short(0xFFF0))
            if (short(0xFFF3) in c) out += FamilyMatch(
                "ELK-BLEDOM", Confidence.MEDIUM, "service FFF0 with FFF3", NOT_SUPPORTED,
            )
            if (short(0xFFF1) in c && short(0xFFF2) in c && short(0xFFFF) in svc) out += FamilyMatch(
                "Qunchen switch panel", Confidence.MEDIUM, "service FFF0 with FFF1 + FFF2, and service FFFF", NOT_SUPPORTED,
            )
        }
        val zenggeMfr = mfr.any { it in 0x5A00..0x5AFF }
        val ffff = chars(short(0xFFFF))
        if (zenggeMfr || (short(0xFFFF) in svc && short(0xFF01) in ffff && short(0xFF02) in ffff)) out += FamilyMatch(
            "Zengge / Magic Home BLE", if (zenggeMfr) Confidence.STRONG else Confidence.MEDIUM,
            listOfNotNull(
                "manufacturer id 0x5Axx".takeIf { zenggeMfr },
                "service FFFF with FF01 + FF02".takeIf { short(0xFFFF) in svc && short(0xFF01) in ffff },
            ).joinToString(" + "),
            NOT_SUPPORTED,
        )
        if (NORDIC_UART in anySvc) out += FamilyMatch(
            "Nordic UART", Confidence.MEDIUM, "service 6e400001-…", NOT_SUPPORTED,
        )
        if (short(0xFFB0) in anySvc && (services == null || short(0xFFB2) in allChars)) out += FamilyMatch(
            "Generic RGBW bulb (FFB0)", Confidence.WEAK, "service FFB0 / characteristic FFB2", NOT_SUPPORTED,
        )
        if (out.isEmpty() && (short(0xFFE0) in anySvc || short(0xFFF0) in anySvc)) out += FamilyMatch(
            "TI-derived SDK lineage (no chip id)", Confidence.WEAK, "only FFE0 / FFF0 style services", NOT_SUPPORTED,
        )
        if (out.isEmpty()) out += FamilyMatch("Unknown", Confidence.WEAK, "no known fingerprint", NOT_SUPPORTED)
        return out
    }

    /** "FF01" for a Bluetooth base UUID, the full UUID otherwise. */
    fun shortName(u: UUID): String {
        val s = u.toString()
        return if (s.startsWith("0000") && s.endsWith("-0000-1000-8000-00805f9b34fb")) s.substring(4, 8).uppercase(Locale.US) else s
    }

    /** A well-known name for standard services/characteristics/descriptors, if any. */
    fun knownName(u: UUID): String? = KNOWN[shortName(u)]

    private val KNOWN = mapOf(
        "1800" to "Generic Access", "1801" to "Generic Attribute", "180A" to "Device Information",
        "180F" to "Battery", "180D" to "Heart Rate", "2A00" to "Device Name", "2A01" to "Appearance",
        "2A04" to "Conn. Parameters", "2A05" to "Service Changed", "2A19" to "Battery Level",
        "2A23" to "System ID", "2A24" to "Model Number", "2A25" to "Serial Number",
        "2A26" to "Firmware Revision", "2A27" to "Hardware Revision", "2A28" to "Software Revision",
        "2A29" to "Manufacturer Name", "2A50" to "PnP ID", "2AA6" to "Central Addr. Resolution",
        "2900" to "Extended Properties", "2901" to "User Description", "2902" to "CCCD",
        "FF01" to "PHYPLUS lamp service", "FF02" to "PHYPLUS write", "FF03" to "PHYPLUS notify",
        "FFD5" to "Kingto write service", "FFD9" to "Kingto write", "FFD0" to "Kingto notify service",
        "FFD4" to "Kingto notify",
    )
}

// ---------------------------------------------------------------------- export

object BulbReportFormat {
    private const val P_BROADCAST = 0x01
    private const val P_READ = 0x02
    private const val P_WRITE_NR = 0x04
    private const val P_WRITE = 0x08
    private const val P_NOTIFY = 0x10
    private const val P_INDICATE = 0x20
    private const val P_SIGNED = 0x40
    private const val P_EXT = 0x80

    fun properties(p: Int): List<String> = listOfNotNull(
        "BROADCAST".takeIf { (p and P_BROADCAST) != 0 },
        "READ".takeIf { (p and P_READ) != 0 },
        "WRITE_NO_RESPONSE".takeIf { (p and P_WRITE_NR) != 0 },
        "WRITE".takeIf { (p and P_WRITE) != 0 },
        "NOTIFY".takeIf { (p and P_NOTIFY) != 0 },
        "INDICATE".takeIf { (p and P_INDICATE) != 0 },
        "SIGNED_WRITE".takeIf { (p and P_SIGNED) != 0 },
        "EXTENDED".takeIf { (p and P_EXT) != 0 },
    )

    fun hex(b: ByteArray): String = b.joinToString(" ") { "%02X".format(it) }

    /** The bytes as text when they are printable ASCII/UTF-8 (device name, firmware version …). */
    fun ascii(b: ByteArray): String? {
        if (b.isEmpty()) return null
        val trimmed = b.dropLastWhile { it == 0.toByte() }.toByteArray()
        if (trimmed.isEmpty() || trimmed.any { it < 0x20 || it > 0x7E }) return null
        return String(trimmed, Charsets.US_ASCII)
    }

    private fun name(u: UUID): String {
        val s = BulbFingerprint.shortName(u)
        return BulbFingerprint.knownName(u)?.let { "$s ($it)" } ?: s
    }

    private fun value(v: ByteArray?, err: String?): String = when {
        v != null -> hex(v).ifEmpty { "(empty)" } + (ascii(v)?.let { "  \"$it\"" } ?: "")
        else -> "- (${err ?: "no value"})"
    }

    fun text(r: BulbReport): String = buildString {
        appendLine("== BeamCtl bulb diagnosis ==")
        append(r.header.trimEnd()).append('\n')
        appendLine("Device: ${r.mac}")
        appendLine("Read-only: no data was written to the device.")
        appendLine("Took ${r.durationMs} ms")
        appendLine()
        appendLine("== FAMILY ==")
        r.families.forEach { f ->
            appendLine("${f.family}  [${f.confidence.name.lowercase()}, BeamCtl: ${f.beamCtl}]")
            appendLine("  evidence: ${f.evidence}")
        }
        appendLine()
        appendLine("== ADVERTISEMENT ==")
        val a = r.advert
        if (a == null) appendLine("(not seen in this scan)") else {
            appendLine("name: ${a.name?.let(::oneLine) ?: "-"}")
            appendLine("rssi: ${a.rssi} dBm")
            a.connectable?.let { appendLine("connectable: $it") }
            a.txPower?.let { appendLine("tx power: $it dBm") }
            appendLine("service uuids: ${a.serviceUuids.joinToString { name(it) }.ifEmpty { "-" }}")
            if (a.manufacturerData.isEmpty()) appendLine("manufacturer data: -")
            a.manufacturerData.forEach { (id, b) -> appendLine("manufacturer 0x%04X: ".format(id) + hex(b)) }
            a.serviceData.forEach { (u, b) -> appendLine("service data ${name(u)}: ${hex(b)}") }
            appendLine("raw: ${a.raw?.let { hex(trimRaw(it)) } ?: "-"}")
        }
        appendLine()
        appendLine("== GATT ==")
        if (r.error != null) appendLine("error: ${r.error}")
        r.services?.forEach { s ->
            appendLine("service ${name(s.uuid)}${if (s.primary) "" else " (secondary)"}")
            s.characteristics.forEach { c ->
                appendLine("  char ${name(c.uuid)}  [${properties(c.properties).joinToString(",")}]")
                if ((c.properties and P_READ) != 0 || c.value != null) appendLine("    value: ${value(c.value, c.error)}")
                c.descriptors.forEach { d -> appendLine("    desc ${name(d.uuid)}: ${value(d.value, d.error)}") }
            }
        }
        if (r.services.isNullOrEmpty() && r.error == null) appendLine("(no services)")
    }

    /** Advertising payload without the zero padding Android adds up to 62 bytes. */
    fun trimRaw(raw: ByteArray): ByteArray {
        var i = 0
        while (i < raw.size) {
            val len = raw[i].toInt() and 0xFF
            if (len == 0) break
            i += len + 1
        }
        return raw.copyOf(minOf(i, raw.size))
    }

    // ------------------------------------------------------------ JSON (hand-written: no org.json in unit tests)

    private fun str(s: String?): String = if (s == null) "null" else buildString {
        append('"')
        s.forEach { ch ->
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch < ' ') append("\\u%04x".format(ch.code)) else append(ch)
            }
        }
        append('"')
    }

    private fun hexStr(b: ByteArray?) = str(b?.let { hex(it).replace(" ", "") })

    private fun obj(vararg kv: Pair<String, String>) = kv.joinToString(",", "{", "}") { (k, v) -> "${str(k)}:$v" }
    private fun <T> arr(items: Iterable<T>, f: (T) -> String) = items.joinToString(",", "[", "]") { f(it) }

    fun json(r: BulbReport): String {
        val a = r.advert
        return obj(
            "format" to str("beamctl-bulb-diagnosis/1"),
            "app" to str(r.header.lineSequence().firstOrNull()),
            "header" to str(r.header.trimEnd()),
            "mac" to str(r.mac),
            "durationMs" to r.durationMs.toString(),
            "families" to arr(r.families) { f ->
                obj(
                    "family" to str(f.family), "confidence" to str(f.confidence.name.lowercase()),
                    "evidence" to str(f.evidence), "beamCtl" to str(f.beamCtl),
                )
            },
            "advertisement" to if (a == null) "null" else obj(
                "name" to str(a.name),
                "rssi" to a.rssi.toString(),
                "connectable" to (a.connectable?.toString() ?: "null"),
                "txPower" to (a.txPower?.toString() ?: "null"),
                "serviceUuids" to arr(a.serviceUuids) { str(it.toString()) },
                "manufacturerData" to arr(a.manufacturerData.entries) { (id, b) ->
                    obj("companyId" to str("0x%04X".format(id)), "data" to hexStr(b))
                },
                "serviceData" to arr(a.serviceData.entries) { (u, b) -> obj("uuid" to str(u.toString()), "data" to hexStr(b)) },
                "raw" to hexStr(a.raw?.let(::trimRaw)),
            ),
            "error" to str(r.error),
            "services" to (r.services?.let { list ->
                arr(list) { s ->
                    obj(
                        "uuid" to str(s.uuid.toString()),
                        "primary" to s.primary.toString(),
                        "characteristics" to arr(s.characteristics) { c ->
                            obj(
                                "uuid" to str(c.uuid.toString()),
                                "properties" to arr(properties(c.properties)) { str(it) },
                                "value" to hexStr(c.value),
                                "text" to str(c.value?.let(::ascii)),
                                "error" to str(c.error),
                                "descriptors" to arr(c.descriptors) { d ->
                                    obj("uuid" to str(d.uuid.toString()), "value" to hexStr(d.value), "error" to str(d.error))
                                },
                            )
                        },
                    )
                }
            } ?: "null"),
        )
    }
}
