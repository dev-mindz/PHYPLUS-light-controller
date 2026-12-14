package com.h4control.ble

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A driver must report a colour frame that did not go out, so the connection sends it again. */
class DriverWriteTest {
    /** Lamp link whose writes succeed or fail as scripted (true when the script runs out). */
    private class FakeLink(vararg results: Boolean) : LampLink {
        private val script = ArrayDeque(results.toList())
        val sent = mutableListOf<ByteArray>()
        override val mac = "AA:BB:CC:DD:EE:FF"
        override val scope = CoroutineScope(Dispatchers.Unconfined)
        override val isMax = false
        override suspend fun write(data: ByteArray): Boolean =
            (script.removeFirstOrNull() ?: true).also { if (it) sent += data }
        override fun sendControl(builder: (isMax: Boolean) -> ByteArray) {}
        override fun setInfo(t: (LinkInfo) -> LinkInfo) {}
        override fun onAck() {}
    }

    private val col = ColorCmd(color = 50f, brightness = 80f, offByte = 0)

    @Test fun phyplusReportsAFailedWrite() = runTest {
        assertFalse(PhyplusDriver(FakeLink(false)).writeColor(col))
        assertTrue(PhyplusDriver(FakeLink(true)).writeColor(col))
    }

    @Test fun kingtoReportsAFailedPowerOnAndResendsIt() = runTest {
        val link = FakeLink(false)
        val d = KingtoDriver(link, pin = { "1234" })
        assertFalse(d.writeColor(col)) // power-on frame lost
        assertTrue(d.writeColor(col)) // retry: power on + dim
        assertEquals(2, link.sent.size)
    }

    @Test fun kingtoReportsAFailedDimFrame() = runTest {
        val d = KingtoDriver(FakeLink(true, false), pin = { "1234" })
        assertFalse(d.writeColor(col))
        assertTrue(d.writeColor(col)) // dim frame not remembered, so it goes out again
    }

    @Test fun kingtoReportsAFailedPowerOff() = runTest {
        val d = KingtoDriver(FakeLink(true, true, false), pin = { "1234" })
        assertTrue(d.writeColor(col))
        assertFalse(d.writeColor(col.copy(brightness = 0f)))
        assertTrue(d.writeColor(col.copy(brightness = 0f)))
    }
}
