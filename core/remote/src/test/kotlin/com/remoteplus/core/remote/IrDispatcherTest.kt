package com.remoteplus.core.remote

import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrCapabilityFailure
import com.remoteplus.core.model.IrFrame
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IrDispatcherTest {
    private val frame = IrFrame(38_000, intArrayOf(9_000, 4_500, 560))
    private val available = IrCapabilities.Ready(listOf(CarrierRange(38_000, 38_000)))

    @Test
    fun `readiness and carrier are checked before each request`() = runTest {
        var capabilities: IrCapabilities = IrCapabilities.NoEmitter
        var sends = 0
        val dispatcher = IrDispatcher(
            transport({ capabilities }) { sends++ },
            StandardTestDispatcher(testScheduler),
        )

        assertEquals(IrSendReceipt.NO_EMITTER, dispatcher.send("absent", frame))
        capabilities = IrCapabilities.Unavailable(IrCapabilityFailure.CARRIER_RANGES_UNAVAILABLE)
        assertEquals(IrSendReceipt.CAPABILITIES_UNAVAILABLE, dispatcher.send("unreadable", frame))
        capabilities = IrCapabilities.Unavailable(IrCapabilityFailure.ACCESS_DENIED)
        assertEquals(IrSendReceipt.ACCESS_DENIED, dispatcher.send("denied", frame))
        capabilities = IrCapabilities.Ready(listOf(CarrierRange(30_000, 37_999)))
        assertEquals(IrSendReceipt.UNSUPPORTED_CARRIER, dispatcher.send("off-frequency", frame))
        capabilities = available
        assertEquals(IrSendReceipt.SENT_UNVERIFIED, dispatcher.send("allowed", frame))
        assertEquals(1, sends)
    }

    @Test
    fun `an uncertain transmission is never replayed with the same request id`() = runTest {
        var sends = 0
        val dispatcher = IrDispatcher(
            transport {
                sends++
                throw IllegalStateException("platform interrupted the call")
            },
            StandardTestDispatcher(testScheduler),
        )

        assertEquals(IrSendReceipt.OUTCOME_UNKNOWN, dispatcher.send("test", frame))
        assertEquals(IrSendReceipt.DUPLICATE, dispatcher.send("test", frame))
        assertEquals(1, sends)
    }

    @Test
    fun `queue is bounded and expires during a noncooperative call even after caller cancellation`() = runTest {
        val entered = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        Executors.newSingleThreadExecutor().asCoroutineDispatcher().use { worker ->
            var sends = 0
            val dispatcher = IrDispatcher(
                transport {
                    if (++sends == 1) {
                        entered.complete(Unit)
                        check(release.await(10, TimeUnit.SECONDS))
                    }
                },
                worker,
            )
            try {
                val first = async { dispatcher.send("active", frame) }
                entered.await()
                assertEquals(IrSendReceipt.DUPLICATE, dispatcher.send("active", frame))
                first.cancel()
                val waiting = (1..3).map { index -> async { dispatcher.send("queued-$index", frame) } }
                runCurrent()
                assertEquals(IrSendReceipt.BUSY, dispatcher.send("overflow", frame))
                advanceTimeBy(3_000)
                runCurrent()
                assertEquals(List(3) { IrSendReceipt.QUEUE_TIMEOUT }, waiting.map { it.await() })
                assertFalse(first.isCompleted)

                release.countDown()
                first.join()
                assertEquals(IrSendReceipt.DUPLICATE, dispatcher.send("active", frame))
                assertEquals(IrSendReceipt.SENT_UNVERIFIED, dispatcher.send("manual-retry", frame))
                assertEquals(2, sends)
            } finally {
                release.countDown()
            }
        }
    }

    @Test
    fun `frame duration and mutable input cannot evade the Android boundary`() {
        val timings = intArrayOf(1_999_999)
        val nearLimit = IrFrame(38_000, timings)
        timings[0] = 0
        nearLimit.copyTimingsUs()[0] = 0
        assertEquals(1_999_999, nearLimit.copyTimingsUs()[0])
        assertThrows(IllegalArgumentException::class.java) { IrFrame(38_000, intArrayOf(2_000_000)) }
        assertThrows(IllegalArgumentException::class.java) { IrFrame(38_000, intArrayOf(Int.MAX_VALUE, Int.MAX_VALUE)) }
        assertThrows(IllegalArgumentException::class.java) { IrFrame(38_000, intArrayOf(1, 0)) }
        assertThrows(IllegalArgumentException::class.java) { IrFrame(38_000, IntArray(1_025) { 1 }) }
        assertThrows(IllegalArgumentException::class.java) { IrFrame(0, intArrayOf(1)) }
    }

    @Test
    fun `rapid tap identical signature is debounced and distinct signatures respect inter-frame cooldown`() = runTest {
        var nowMs = 1_000L
        var sends = 0
        val disp = IrDispatcher(
            transport = transport { sends++ },
            workerDispatcher = StandardTestDispatcher(testScheduler),
            minInterFrameCooldownMs = 60L,
            debounceWindowMs = 120L,
            clockMs = { nowMs },
        )

        assertEquals(IrSendReceipt.SENT_UNVERIFIED, disp.send("tap-1", frame, signatureKey = "tv:1:POWER"))
        nowMs += 40L
        assertEquals(IrSendReceipt.COOLDOWN_DEBOUNCED, disp.send("tap-2", frame, signatureKey = "tv:1:POWER"))

        val next = async { disp.send("tap-3", frame, signatureKey = "tv:1:VOL_UP") }
        advanceTimeBy(60L)
        runCurrent()
        assertEquals(IrSendReceipt.SENT_UNVERIFIED, next.await())
        assertEquals(2, sends)
    }

    private fun transport(
        read: () -> IrCapabilities = { available },
        send: (IrFrame) -> Unit,
    ) = object : IrTransport {
        override fun capabilities() = read()
        override fun transmit(frame: IrFrame) = send(frame)
    }
}
