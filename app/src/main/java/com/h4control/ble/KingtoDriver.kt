package com.h4control.ble

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Kingto lamps (DRIVELIGHT / AI Tricolor apps), service FFD5 (docs/BLE_PROTOCOL_KINGTO.md).
 * Experimental: recovered from the vendor APKs, never tested on a real lamp.
 *
 * @param pin PIN sent to lamps that ask for one (vendor default "1234").
 */
internal class KingtoDriver(private val link: LampLink, private val pin: () -> String) : LampDriver {
    private val mac get() = link.mac

    // Power state we last sent (null = unknown) and the lamp's own flash on/off.
    @Volatile private var powered: Boolean? = null
    @Volatile private var lastDim: ByteArray? = null
    @Volatile var flash = false
    @Volatile private var lastWriteAt = 0L
    @Volatile private var challengeAnswered: CompletableDeferred<Unit>? = null
    @Volatile private var pinJob: Job? = null
    @Volatile private var pinReplies = 0

    override fun characteristics(g: BluetoothGatt): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic?>? {
        val kService = g.getService(KingtoProtocol.WRITE_SERVICE_UUID) ?: return null
        link.setInfo { it.copy(kind = LampKind.KINGTO) }
        BleLog.conn(mac, "Kingto lamp (service FFD5): experimental protocol")
        val w = kService.getCharacteristic(KingtoProtocol.WRITE_UUID)
            ?: run { BleLog.err(mac, "write characteristic FFD9 not found"); return null }
        val n = g.getService(KingtoProtocol.NOTIFY_SERVICE_UUID)?.getCharacteristic(KingtoProtocol.NOTIFY_UUID)
            ?: g.getService(KingtoProtocol.ALT_NOTIFY_SERVICE_UUID)?.getCharacteristic(KingtoProtocol.ALT_NOTIFY_UUID)
        if (n == null) BleLog.err(mac, "notify characteristic FFD4/FFE1 not found (no replies possible)")
        return w to n
    }

    override fun reset() {
        powered = null
        lastDim = null
        challengeAnswered = null
        pinJob?.cancel()
        pinJob = null
        pinReplies = 0
    }

    /** A raw frame may have changed the lamp: send the next colour in full. */
    fun forgetDim() {
        lastDim = null
    }

    /** (Re)send the current PIN now, e.g. right after the user typed a new one. */
    fun resendPin() {
        val p = KingtoProtocol.pin(pin()) ?: return
        link.setInfo { it.copy(pinRejected = false) }
        link.sendControl { p }
    }

    override fun startHandshake(scope: CoroutineScope): Job = scope.launch { handshake() }

    /**
     * Handshake as DRIVELIGHT does it: challenge (up to 3 tries, 1 s apart), then the
     * state and settings queries. DRIVELIGHT drops the link when the lamp never answers the
     * challenge; we keep it (and log it), the lamp may still accept commands. Afterwards the
     * challenge is repeated every 15 s as keep-alive, like AI Tricolor does.
     */
    private suspend fun handshake() {
        val answered = CompletableDeferred<Unit>().also { challengeAnswered = it }
        val ch = KingtoProtocol.challenge()
        var ok = false
        for (attempt in 1..3) {
            link.sendControl { ch }
            if (withTimeoutOrNull(1_000) { answered.await() } != null) { ok = true; break }
        }
        if (ok) BleLog.conn(mac, "Kingto challenge answered")
        else BleLog.err(mac, "Kingto lamp did not answer the challenge (vendor app would disconnect)")
        delay(50)
        link.sendControl { KingtoProtocol.QUERY_STATE }
        delay(250)
        link.sendControl { KingtoProtocol.QUERY_SETTINGS }
        while (currentCoroutineContext().isActive) {
            delay(15_000)
            link.sendControl { KingtoProtocol.CHALLENGE_FIXED }
        }
    }

    /** Brightness 0 = power off; anything else = power on (if needed) + dim frame. */
    override suspend fun writeColor(col: ColorCmd): Boolean {
        if (col.brightness <= 0f) {
            if (powered != false && link.write(KingtoProtocol.POWER_OFF)) powered = false
            return powered == false
        }
        if (powered != true && link.write(KingtoProtocol.POWER_ON)) powered = true
        val mode = if (flash) KingtoProtocol.flashModeFor(col.color) else KingtoProtocol.MODE_STEADY
        val dim = KingtoProtocol.dim(col.color, col.brightness, mode)
        // The lamp keeps its dim setting while switched off (the LightsUp app strobes with power
        // frames only), so a strobe that does not change colour costs one frame per step.
        if (lastDim?.contentEquals(dim) == true) return powered == true
        if (link.write(dim)) lastDim = dim else return false
        return powered == true
    }

    override suspend fun beforeWrite() {
        // The vendor apps never send faster than one frame per 20-50 ms and these lamps send
        // no ACKs, so there is no flow control to lean on: keep a fixed gap.
        val wait = lastWriteAt + MIN_GAP_MS - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        lastWriteAt = System.currentTimeMillis()
    }

    override fun onNotify(value: ByteArray) {
        // Kingto lamps only answer queries, they do not ACK every frame: no flow control.
        if (KingtoProtocol.isChallengeAnswer(value)) challengeAnswered?.complete(Unit)
        if (value.size >= 3 && value[0] == 0x66.toByte()) {
            when (value[2]) {
                0x23.toByte() -> powered = true
                0x24.toByte() -> powered = false
            }
        }
        if (KingtoProtocol.wantsPin(value)) answerPin()
        if (value.size >= 2 && value[0] == 0xA0.toByte()) {
            if (value[1] == 0xF0.toByte()) {
                BleLog.conn(mac, "Kingto lamp accepted the PIN")
                link.setInfo { it.copy(pinRejected = false, pinAccepted = true) }
            } else {
                BleLog.err(mac, "Kingto lamp rejected the PIN (locked with another code?)")
                link.setInfo { it.copy(pinRejected = true, pinAccepted = false) }
            }
        }
    }

    /**
     * One answer at a time and [MAX_PIN_REPLIES] per connection. A lamp only asks after our settings
     * query, once per connection; one that keeps asking would fill the send queue.
     */
    private fun answerPin() {
        if (pinJob?.isActive == true || pinReplies >= MAX_PIN_REPLIES) return
        pinReplies++
        val p = KingtoProtocol.pin(pin())
        if (p != null) {
            BleLog.conn(mac, "Kingto lamp wants a PIN, sending it")
            pinJob = link.scope.launch { delay(500); link.sendControl { p } }
        } else BleLog.err(mac, "Kingto lamp wants a PIN but the stored PIN is not 4 digits")
    }

    private companion object {
        const val MAX_PIN_REPLIES = 5
        const val MIN_GAP_MS = 30L
    }
}
