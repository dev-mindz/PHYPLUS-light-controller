package com.h4control.ble

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a lamp's answers after connecting may change, and how often they get a reply. */
@OptIn(ExperimentalCoroutinesApi::class)
class LampHandshakeTest {
    private class FakeLink(override val scope: TestScope, max: Boolean = false) : LampLink {
        var info = LinkInfo("AA:BB:CC:DD:EE:FF", isMax = max)
        val sent = mutableListOf<String>()
        override val mac get() = info.mac
        override val isMax get() = info.isMax
        override suspend fun write(data: ByteArray) = true
        override fun sendControl(builder: (isMax: Boolean) -> ByteArray) { sent += Protocol.hex(builder(isMax)) }
        override fun setInfo(t: (LinkInfo) -> LinkInfo) { info = t(info) }
        override fun onAck() {}
    }

    private fun h(s: String) = Protocol.parseHex(s)!!
    private val rejected = h("FF 00 06 F9") // measured on a normal KLightPlus lamp
    private val model = "xx150W".toByteArray()

    /** Connects a lamp stored as [stored] that gives these [answers]; returns whether it counts as MAX after that. */
    private fun TestScope.maxAfter(stored: Boolean, vararg answers: ByteArray): Boolean {
        val link = FakeLink(this, stored)
        val d = PhyplusDriver(link)
        d.reset()
        d.startHandshake(this)
        advanceTimeBy(300)
        assertEquals(listOf(Protocol.QUERY_HIGHLIGHT, Protocol.QUERY_MODEL).map(Protocol::hex), link.sent)
        answers.forEach(d::onNotify)
        advanceTimeBy(5_000)
        return link.isMax
    }

    @Test fun maxLampIsFoundAndStaysMax() = runTest {
        assertTrue(maxAfter(false, model))
        assertTrue(maxAfter(true, model))
        assertTrue(maxAfter(true, rejected, model))
        assertTrue(maxAfter(true, model, rejected, rejected))
        assertTrue(maxAfter(true, h("60 66 01 01 A2"), rejected, rejected))
    }

    @Test fun silenceProvesNothing() = runTest {
        assertTrue(maxAfter(true))
        assertTrue(maxAfter(true, rejected))
        assertTrue(maxAfter(true, h("31 02 00 35"), h("31 02 00 35")))
    }

    @Test fun normalLampStoredAsMaxIsCorrected() = runTest {
        assertFalse(maxAfter(true, rejected, rejected))
        assertFalse(maxAfter(false, rejected, rejected))
    }

    private val wantsPin = h("2F 00 00 00 00 00 00 00 01 00 00 00")

    @Test fun kingtoLampGetsItsPin() = runTest {
        val link = FakeLink(this)
        val d = KingtoDriver(link, pin = { "9876" })
        d.reset()
        d.onNotify(wantsPin)
        advanceTimeBy(600)
        assertEquals(listOf("CF 09 08 07 06 FC"), link.sent)
        d.onNotify(h("A0 F0 00 00"))
        assertTrue(link.info.pinAccepted)
        // A new code from the user goes out at once, and again after a reconnect.
        d.resendPin()
        assertEquals(2, link.sent.size)
        d.reset()
        d.onNotify(wantsPin)
        advanceTimeBy(600)
        assertEquals(3, link.sent.size)
    }

    @Test fun repeatedPinRequestsDoNotFillTheQueue() = runTest {
        val link = FakeLink(this)
        val d = KingtoDriver(link, pin = { "9876" })
        repeat(1_000) { d.onNotify(wantsPin) }
        advanceTimeBy(600)
        assertEquals(1, link.sent.size)
        repeat(100) { d.onNotify(wantsPin); advanceTimeBy(600) }
        assertEquals(5, link.sent.size)
    }

    @Test fun fullScanListKeepsTheStrongest() {
        val full = (1..MAX_FOUND).fold(emptyList<Int>()) { l, i -> l.plusFound(-i) { it } }
        assertEquals(MAX_FOUND, full.size)
        assertEquals(full, full.plusFound(-150) { it })
        val near = full.plusFound(-10) { it }
        assertEquals(MAX_FOUND, near.size)
        assertEquals(-10, near.last()) // took the place of the weakest, the rest did not move
        assertEquals(full.dropLast(1), near.dropLast(1))
    }
}
