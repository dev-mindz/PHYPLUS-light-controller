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

    override fun characteristics(g: BluetoothGatt): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic?>? {
        val service = g.getService(Protocol.SERVICE_UUID) ?: return null
        link.setInfo { it.copy(kind = LampKind.PHYPLUS) }
        val w = service.getCharacteristic(Protocol.WRITE_UUID)
            ?: run { BleLog.err(mac, "write characteristic FF02 not found"); return null }
        val n = service.getCharacteristic(Protocol.NOTIFY_UUID)
        if (n == null) BleLog.err(mac, "notify characteristic FF03 not found (no replies possible)")
        return w to n
    }

    override fun startHandshake(scope: CoroutineScope): Job? {
        // Handshake step 2/3, exactly like the vendor app.
        link.sendControl { Protocol.QUERY_HIGHLIGHT }
        scope.launch { delay(200); link.sendControl { Protocol.QUERY_MODEL } }
        return null
    }

    override suspend fun writeColor(col: ColorCmd): Boolean =
        link.write(Protocol.setColor(link.isMax, col.color, col.brightness, col.offByte))

    override fun onNotify(value: ByteArray) {
        val hex = value.joinToString("") { "%02x".format(it) }
        link.onAck()
        if (hex == "60660101a2") link.setInfo { it.copy(supportsHighLight = true) }
        val text = String(value, Charsets.UTF_8)
        if (text.contains("150w", ignoreCase = true) && !link.isMax) {
            link.setInfo { it.copy(isMax = true) }
        }
    }
}
