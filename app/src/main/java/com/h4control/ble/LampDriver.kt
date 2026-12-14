package com.h4control.ble

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job

/**
 * What a [LampDriver] may use of its [LightConnection]: the GATT work (connect, queue, write,
 * flow control) stays in the connection, the driver only decides what to send.
 */
internal interface LampLink {
    val mac: String
    val scope: CoroutineScope
    val isMax: Boolean
    /** Write one frame now (from the writer coroutine). */
    suspend fun write(data: ByteArray): Boolean
    /** Queue a control frame; the builder receives "isMax" at send time. */
    fun sendControl(builder: (isMax: Boolean) -> ByteArray)
    fun setInfo(t: (LinkInfo) -> LinkInfo)
    /** The lamp acknowledged a frame (flow control). */
    fun onAck()
}

/** The part of a lamp link that differs per lamp family ([LampKind]). */
internal interface LampDriver {
    /**
     * Marks the link as this family and returns its write + notify characteristic
     * (the notify one may be missing); null when the write characteristic is missing.
     */
    fun characteristics(g: BluetoothGatt): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic?>?

    /** Forget everything learned on the previous connection. */
    fun reset() {}

    /** First frames after connecting; may return a job that runs as long as the link (keep-alive). */
    fun startHandshake(scope: CoroutineScope): Job?

    /** Send a colour / brightness state; false when a frame could not be written. */
    suspend fun writeColor(col: ColorCmd): Boolean

    /** Called before every write. */
    suspend fun beforeWrite() {}

    /** A notification from the lamp. */
    fun onNotify(value: ByteArray)
}
