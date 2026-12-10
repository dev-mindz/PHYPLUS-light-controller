package com.h4control.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicReference

enum class LinkState { DISCONNECTED, CONNECTING, READY }

data class LinkInfo(
    val mac: String,
    val state: LinkState = LinkState.DISCONNECTED,
    val isMax: Boolean = false,
    val supportsHighLight: Boolean = false,
    /** GATT Device Name (0x2A00), read once per connection. */
    val deviceName: String? = null,
)

/** Desired colour state; the frame is built at send time so it follows late MAX detection. */
data class ColorCmd(val color: Float, val brightness: Float, val offByte: Int)

/**
 * One GATT link to one lamp. All GATT operations run strictly sequentially on a single
 * writer coroutine. Control frames (handshake, flash, …) are queued and never dropped;
 * colour frames are "latest wins" so fast effects never build up a backlog.
 */
@SuppressLint("MissingPermission")
class LightConnection(
    private val context: Context,
    val mac: String,
    private val scope: CoroutineScope,
    knownMax: Boolean,
    private val onInfo: (LinkInfo) -> Unit,
) {
    private val _info = MutableStateFlow(LinkInfo(mac, isMax = knownMax))
    val info: StateFlow<LinkInfo> = _info

    private val control = Channel<(Boolean) -> ByteArray>(Channel.UNLIMITED)
    private val pendingColor = AtomicReference<ColorCmd?>(null)
    private val wake = Channel<Unit>(Channel.CONFLATED)

    @Volatile private var gatt: BluetoothGatt? = null
    @Volatile private var writeChar: BluetoothGattCharacteristic? = null
    @Volatile private var connected: CompletableDeferred<Boolean>? = null
    @Volatile private var disconnected: CompletableDeferred<Unit>? = null
    @Volatile private var discovered: CompletableDeferred<Boolean>? = null
    @Volatile private var opDone: CompletableDeferred<Int>? = null
    @Volatile private var readValue: ByteArray? = null

    // Flow control. Measured on KLightPlus lamps: every frame is answered with a notify
    // ("31 02 00 35") and a lamp handles only ~20 frames/s. Sending faster built a queue of
    // up to 40 s inside the lamp. So: at most ACK_WINDOW frames in flight, and the newest
    // colour always wins. Lamps that never answer are not throttled.
    private val inFlight = java.util.concurrent.atomic.AtomicInteger(0)
    private val ackSignal = Channel<Unit>(Channel.CONFLATED)
    @Volatile private var acksSeen = false

    @Volatile private var wanted = false
    private var job: Job? = null

    private fun setInfo(t: (LinkInfo) -> LinkInfo) {
        _info.update(t)
        onInfo(_info.value)
    }

    fun start() {
        wanted = true
        if (job?.isActive == true) return
        job = scope.launch { runLoop() }
    }

    fun stop() {
        wanted = false
        job?.cancel()
        job = null
        closeGatt()
        setInfo { it.copy(state = LinkState.DISCONNECTED) }
    }

    /** Queue a colour/brightness state. Replaces any not-yet-sent colour frame. */
    fun sendColor(cmd: ColorCmd) {
        pendingColor.set(cmd)
        wake.trySend(Unit)
    }

    /** Suspend until nothing is queued or in flight (or [timeoutMs] passes). */
    suspend fun awaitIdle(timeoutMs: Long = 400) {
        withTimeoutOrNull(timeoutMs) {
            while (!control.isEmpty || pendingColor.get() != null || (acksSeen && inFlight.get() > 0)) delay(5)
        }
    }

    /** Debug console: send these exact bytes (no prefix / CRC added). */
    fun sendRaw(bytes: ByteArray) = sendControl { bytes }

    /** Queue a control frame; the builder receives "isMax" at send time. */
    fun sendControl(builder: (isMax: Boolean) -> ByteArray) {
        control.trySend(builder)
        wake.trySend(Unit)
    }

    private suspend fun runLoop() {
        var backoff = 1_000L
        while (wanted) {
            val ok = try {
                session()
            } catch (e: CancellationException) {
                closeGatt()
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "$mac session error", e)
                BleLog.err(mac, "session error: $e")
                false
            }
            closeGatt()
            setInfo { it.copy(state = LinkState.DISCONNECTED) }
            if (!wanted) break
            if (ok) backoff = 1_000L
            BleLog.conn(mac, "disconnected, retry in ${backoff / 1000}s")
            delay(backoff)
            backoff = (backoff * 2).coerceAtMost(15_000L)
        }
    }

    /** Returns true if the link reached READY at least once. Suspends until it drops. */
    private suspend fun session(): Boolean = coroutineScope {
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        if (adapter == null || !adapter.isEnabled) {
            BleLog.err(mac, "Bluetooth is off")
            return@coroutineScope false
        }
        val device = adapter.getRemoteDevice(mac)
        setInfo { it.copy(state = LinkState.CONNECTING) }
        BleLog.conn(mac, "connecting…")
        val t0 = System.currentTimeMillis()

        val c = CompletableDeferred<Boolean>().also { connected = it }
        val d = CompletableDeferred<Unit>().also { disconnected = it }
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        when (withTimeoutOrNull(12_000) { c.await() }) {
            true -> BleLog.conn(mac, "connected in ${System.currentTimeMillis() - t0}ms")
            null -> { BleLog.err(mac, "connect timeout (12s): lamp off or out of range?"); return@coroutineScope false }
            false -> return@coroutineScope false
        }

        delay(300) // let the link settle before discovery (helps on many stacks)
        val disc = CompletableDeferred<Boolean>().also { discovered = it }
        if (gatt?.discoverServices() != true) {
            BleLog.err(mac, "discoverServices() refused")
            return@coroutineScope false
        }
        if (withTimeoutOrNull(10_000) { disc.await() } != true) {
            BleLog.err(mac, "service discovery failed / timed out")
            return@coroutineScope false
        }

        val g = gatt ?: return@coroutineScope false
        val layout = g.services.joinToString("; ") { sv ->
            shortUuid(sv.uuid) + "[" + sv.characteristics.joinToString(",") { ch ->
                shortUuid(ch.uuid) + ":" + props(ch.properties)
            } + "]"
        }
        BleLog.stats(mac).services = layout
        BleLog.conn(mac, "services: $layout")
        val service = g.getService(Protocol.SERVICE_UUID)
        if (service == null) { BleLog.err(mac, "service FF01 not found"); return@coroutineScope false }
        val w = service.getCharacteristic(Protocol.WRITE_UUID)
        if (w == null) { BleLog.err(mac, "write characteristic FF02 not found"); return@coroutineScope false }
        val n = service.getCharacteristic(Protocol.NOTIFY_UUID)
        if (n == null) BleLog.err(mac, "notify characteristic FF03 not found (no replies possible)")
        writeChar = w

        // Handshake step 1: enable notifications on FF03 (CCCD).
        if (n != null) {
            g.setCharacteristicNotification(n, true)
            n.getDescriptor(Protocol.CCCD_UUID)?.let { writeDescriptor(g, it) }
        }

        // Read the GATT device name (connected lamps stop advertising, so this is how we learn it).
        g.getService(GAP_SERVICE)?.getCharacteristic(DEVICE_NAME)?.let { ch ->
            val done = CompletableDeferred<Int>().also { opDone = it }
            readValue = null
            val started = try { g.readCharacteristic(ch) } catch (_: SecurityException) { false }
            if (started) withTimeoutOrNull(1_500) { done.await() }
            opDone = null
            readValue?.let { String(it, Charsets.UTF_8).trim { c -> c <= ' ' } }?.takeIf { it.isNotEmpty() }?.let { n ->
                BleLog.conn(mac, "device name \"$n\"")
                setInfo { it.copy(deviceName = n) }
            }
            delay(OP_INTERVAL_MS)
        }

        // Drop anything queued while we were offline except the newest colour.
        while (control.tryReceive().isSuccess) { /* discard stale control frames */ }

        // Ask for the shortest connection interval: more frames per second per lamp.
        val prio = try { g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH) } catch (_: SecurityException) { false }
        BleLog.conn(mac, "connection priority HIGH requested: $prio")
        inFlight.set(0)
        acksSeen = false

        val writer = launch { writerLoop() }
        // Handshake step 2/3, exactly like the vendor app.
        sendControl { Protocol.QUERY_HIGHLIGHT }
        launch { delay(200); sendControl { Protocol.QUERY_MODEL } }

        setInfo { it.copy(state = LinkState.READY) }
        BleLog.conn(mac, "READY (${System.currentTimeMillis() - t0}ms total)")
        d.await()
        writer.cancel()
        true
    }

    /** Wait until the lamp has room for another frame (or give up waiting after a while). */
    private suspend fun awaitWindow() {
        if (!acksSeen) return
        while (inFlight.get() >= ACK_WINDOW) {
            if (withTimeoutOrNull(ACK_TIMEOUT_MS) { ackSignal.receive() } == null) {
                BleLog.err(mac, "no ack for ${ACK_TIMEOUT_MS}ms (${inFlight.get()} in flight), resync")
                inFlight.set(0)
            }
        }
    }

    private suspend fun writerLoop() {
        while (currentCoroutineContext().isActive) {
            awaitWindow()
            val ctrl = control.tryReceive().getOrNull()
            if (ctrl != null) {
                write(ctrl(_info.value.isMax))
                continue
            }
            val col = pendingColor.getAndSet(null)
            if (col != null) {
                write(Protocol.setColor(_info.value.isMax, col.color, col.brightness, col.offByte))
                continue
            }
            wake.receive()
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun write(data: ByteArray): Boolean {
        val g = gatt ?: return false
        val ch = writeChar ?: return false
        repeat(3) { attempt ->
            val done = CompletableDeferred<Int>().also { opDone = it }
            val t0 = System.nanoTime()
            val started = try {
                if (Build.VERSION.SDK_INT >= 33) {
                    g.writeCharacteristic(ch, data, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) ==
                        BluetoothStatusCodes.SUCCESS
                } else {
                    ch.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                    ch.value = data
                    g.writeCharacteristic(ch)
                }
            } catch (e: SecurityException) {
                false
            }
            if (started) {
                inFlight.incrementAndGet()
                // No-response writes still get onCharacteristicWrite on almost every stack;
                // the timeout keeps us moving on the ones that don't.
                val ack = withTimeoutOrNull(250) { done.await() }
                BleLog.tx(mac, data, if (ack != null) (System.nanoTime() - t0) / 1_000_000 else null, true)
                opDone = null
                delay(OP_INTERVAL_MS)
                return true
            }
            opDone = null
            delay(15L * (attempt + 1)) // stack busy, retry shortly
        }
        Log.w(TAG, "$mac write failed: ${Protocol.hex(data)}")
        BleLog.tx(mac, data, null, false)
        return false
    }

    @Suppress("DEPRECATION")
    private suspend fun writeDescriptor(g: BluetoothGatt, desc: BluetoothGattDescriptor) {
        val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        val done = CompletableDeferred<Int>().also { opDone = it }
        val started = if (Build.VERSION.SDK_INT >= 33) {
            g.writeDescriptor(desc, value) == BluetoothStatusCodes.SUCCESS
        } else {
            desc.value = value
            g.writeDescriptor(desc)
        }
        val st = if (started) withTimeoutOrNull(2_000) { done.await() } else null
        if (st == BluetoothGatt.GATT_SUCCESS) BleLog.conn(mac, "notifications enabled (CCCD)")
        else BleLog.err(mac, "enable notifications failed: started=$started status=$st")
        opDone = null
        delay(OP_INTERVAL_MS)
    }

    private fun handleNotify(value: ByteArray) {
        val hex = value.joinToString("") { "%02x".format(it) }
        BleLog.rx(mac, value)
        acksSeen = true
        if (inFlight.decrementAndGet() < 0) inFlight.set(0)
        ackSignal.trySend(Unit)
        if (hex == "60660101a2") setInfo { it.copy(supportsHighLight = true) }
        val text = String(value, Charsets.UTF_8)
        if (text.contains("150w", ignoreCase = true) && !_info.value.isMax) {
            setInfo { it.copy(isMax = true) }
        }
    }

    private fun closeGatt() {
        val g = gatt ?: return
        gatt = null
        writeChar = null
        try {
            g.disconnect()
            g.close()
        } catch (_: SecurityException) {
        }
        connected?.complete(false)
        disconnected?.complete(Unit)
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            val st = when (newState) {
                BluetoothProfile.STATE_CONNECTED -> "CONNECTED"
                BluetoothProfile.STATE_DISCONNECTED -> "DISCONNECTED"
                else -> "state $newState"
            }
            if (newState == BluetoothProfile.STATE_DISCONNECTED) BleLog.stats(mac).lastDisconnectStatus = status
            BleLog.add(
                mac, if (status == BluetoothGatt.GATT_SUCCESS) BleLog.Kind.CONN else BleLog.Kind.ERR,
                "link $st, status ${BleLog.gattStatus(status)}",
            )
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                connected?.complete(true)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                connected?.complete(false)
                disconnected?.complete(Unit)
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            discovered?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            opDone?.complete(status)
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) readValue = value
            opDone?.complete(status)
        }

        @Deprecated("API < 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            if (Build.VERSION.SDK_INT >= 33) return
            if (status == BluetoothGatt.GATT_SUCCESS) readValue = c.value?.copyOf()
            opDone?.complete(status)
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            opDone?.complete(status)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            handleNotify(value)
        }

        @Deprecated("API < 33")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < 33) c.value?.let { handleNotify(it.copyOf()) }
        }
    }

    private fun shortUuid(u: java.util.UUID): String {
        val s = u.toString()
        return if (s.endsWith("-0000-1000-8000-00805f9b34fb")) s.substring(4, 8).uppercase() else s
    }

    private fun props(p: Int): String = buildString {
        if (p and BluetoothGattCharacteristic.PROPERTY_READ != 0) append("R")
        if (p and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) append("W")
        if (p and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) append("w")
        if (p and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) append("N")
        if (p and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) append("I")
    }

    companion object {
        private const val TAG = "LightConnection"
        /** Same pacing as the vendor app's BLE options. */
        private const val OP_INTERVAL_MS = 10L
        private const val ACK_WINDOW = 2
        private const val ACK_TIMEOUT_MS = 400L
        private val GAP_SERVICE = java.util.UUID.fromString("00001800-0000-1000-8000-00805f9b34fb")
        private val DEVICE_NAME = java.util.UUID.fromString("00002a00-0000-1000-8000-00805f9b34fb")
    }
}
