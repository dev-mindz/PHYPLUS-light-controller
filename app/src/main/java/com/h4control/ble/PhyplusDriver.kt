package com.h4control.ble

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** SPM LED / KLightPlus lamps with the PHYPLUS chip, service FF01 (docs/BLE_PROTOCOL.md). */
internal class PhyplusDriver(private val link: LampLink) : LampDriver {
    private val mac get() = link.mac

    // What the lamp said on this connection about being a MAX lamp.
    @Volatile private var saysMax = false
    @Volatile private var rejected = 0

    override fun reset() {
        saysMax = false
        rejected = 0
    }

    override fun characteristics(g: BluetoothGatt): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic?>? {
        val service = g.getService(Protocol.SERVICE_UUID) ?: return null
        link.setInfo { it.copy(kind = LampKind.PHYPLUS) }
        val w = service.getCharacteristic(Protocol.WRITE_UUID)
            ?: run { BleLog.err(mac, "write characteristic FF02 not found"); return null }
        val n = service.getCharacteristic(Protocol.NOTIFY_UUID)
        if (n == null) BleLog.err(mac, "notify characteristic FF03 not found (no replies possible)")
        return w to n
    }

    override fun startHandshake(scope: CoroutineScope): Job {
        // Handshake step 2/3, exactly like the vendor app.
        link.sendControl { Protocol.QUERY_HIGHLIGHT }
        return scope.launch {
            delay(200)
            link.sendControl { Protocol.QUERY_MODEL }
            delay(MODEL_ANSWER_MS)
            // Stored as MAX, but it rejects both queries as normal lamps do (measured, docs/BLE_PROTOCOL.md §7).
            // No answer proves nothing: then it stays MAX.
            if (link.isMax && !saysMax && rejected >= 2) {
                BleLog.conn(mac, "not a MAX lamp after all: back to normal frames")
                link.setInfo { it.copy(isMax = false) }
            }
        }
    }

    override suspend fun writeColor(col: ColorCmd): Boolean =
        link.write(Protocol.setColor(link.isMax, col.color, col.brightness, col.offByte))

    override fun onNotify(value: ByteArray) {
        link.onAck()
        if (value.contentEquals(REJECTED)) rejected++
        if (value.contentEquals(HIGHLIGHT_SUPPORTED)) {
            saysMax = true
            link.setInfo { it.copy(supportsHighLight = true) }
        }
        val text = String(value, Charsets.UTF_8)
        if (text.contains("150w", ignoreCase = true)) {
            saysMax = true
            if (!link.isMax) link.setInfo { it.copy(isMax = true) }
        }
    }

    private companion object {
        /** The lamp's answer to [Protocol.QUERY_MODEL] when it can do high light. */
        val HIGHLIGHT_SUPPORTED = byteArrayOf(0x60, 0x66, 0x01, 0x01, 0xA2.toByte())

        /** A normal lamp's answer to both queries. */
        val REJECTED = byteArrayOf(0xFF.toByte(), 0x00, 0x06, 0xF9.toByte())

        /** Far more than a lamp needs to answer (some 120 ms). */
        const val MODEL_ANSWER_MS = 2_000L
    }
}
