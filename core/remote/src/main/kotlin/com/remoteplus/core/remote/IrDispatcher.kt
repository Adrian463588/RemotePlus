package com.remoteplus.core.remote

import android.content.Context
import android.hardware.ConsumerIrManager
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrCapabilityFailure
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.RemoteTimeouts
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

interface IrTransport {
    fun capabilities(): IrCapabilities
    fun transmit(frame: IrFrame)
}

enum class IrSendReceipt {
    SENT_UNVERIFIED,
    NO_EMITTER,
    CAPABILITIES_UNAVAILABLE,
    ACCESS_DENIED,
    UNSUPPORTED_CARRIER,
    OUTCOME_UNKNOWN,
    DUPLICATE,
    COOLDOWN_DEBOUNCED,
    BUSY,
    QUEUE_TIMEOUT,
}

class AndroidIrTransport(context: Context) : IrTransport {
    private val appContext = context.applicationContext
    private val probe = AndroidIrCapabilityProbe(appContext)

    override fun capabilities(): IrCapabilities = probe.detect()

    override fun transmit(frame: IrFrame) {
        val manager = appContext.getSystemService(ConsumerIrManager::class.java)
            ?: throw IllegalStateException("ConsumerIrManager unavailable")
        manager.transmit(frame.carrierHz, frame.copyTimingsUs())
    }
}

/**
 * Serializes hardware IR transmissions through a bounded queue with duplicate-ID suppression,
 * rapid-tap debounce, and async inter-frame cooldown.
 */
class IrDispatcher(
    private val transport: IrTransport,
    private val workerDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val minInterFrameCooldownMs: Long = 0L,
    private val debounceWindowMs: Long = 0L,
    private val clockMs: () -> Long = System::currentTimeMillis,
) {
    private val stateLock = Any()
    private var laneActive = false
    private val waiters = ArrayDeque<CompletableDeferred<Unit>>(MAX_QUEUED_REQUESTS)
    private val queuedRequestIds = HashSet<String>()
    private val acceptedRequestIds = LinkedHashSet<String>()
    private val recentSignatures = HashMap<String, Long>()
    private var lastTransmitEndMs: Long = 0L

    suspend fun send(
        requestId: String,
        frame: IrFrame,
        signatureKey: String? = null,
    ): IrSendReceipt {
        if (requestId.isBlank()) return IrSendReceipt.CAPABILITIES_UNAVAILABLE

        var waiter: CompletableDeferred<Unit>? = null
        synchronized(stateLock) {
            if (requestId in acceptedRequestIds || requestId in queuedRequestIds) {
                return IrSendReceipt.DUPLICATE
            }
            if (!signatureKey.isNullOrBlank() && debounceWindowMs > 0L) {
                val now = clockMs()
                val prevAt = recentSignatures[signatureKey]
                if (prevAt != null && (now - prevAt) in 0 until debounceWindowMs) {
                    return IrSendReceipt.COOLDOWN_DEBOUNCED
                }
                if (recentSignatures.size > MAX_REMEMBERED_REQUEST_IDS) {
                    recentSignatures.entries.removeIf { (now - it.value) >= debounceWindowMs }
                }
                recentSignatures[signatureKey] = now
            }
            if (!laneActive) {
                laneActive = true
                recordAcceptedLocked(requestId)
            } else if (waiters.size >= MAX_QUEUED_REQUESTS) {
                return IrSendReceipt.BUSY
            } else {
                val next = CompletableDeferred<Unit>()
                waiters.addLast(next)
                queuedRequestIds.add(requestId)
                waiter = next
            }
        }

        val pendingWaiter = waiter
        if (pendingWaiter != null) {
            val acquired = try {
                withTimeoutOrNull(RemoteTimeouts.IR_QUEUE_WAIT_MS) {
                    pendingWaiter.await()
                    true
                } ?: false
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable) {
                    cleanupWaiter(requestId, pendingWaiter)
                }
                throw cancelled
            }
            if (!acquired) {
                cleanupWaiter(requestId, pendingWaiter)
                return IrSendReceipt.QUEUE_TIMEOUT
            }
            synchronized(stateLock) {
                queuedRequestIds.remove(requestId)
                if (!recordAcceptedLocked(requestId)) {
                    releaseLaneLocked()
                    return IrSendReceipt.DUPLICATE
                }
            }
        }

        return withContext(workerDispatcher + NonCancellable) {
            try {
                if (minInterFrameCooldownMs > 0L) {
                    val lastEnd = synchronized(stateLock) { lastTransmitEndMs }
                    if (lastEnd > 0L) {
                        val elapsed = clockMs() - lastEnd
                        if (elapsed in 0 until minInterFrameCooldownMs) {
                            delay(minInterFrameCooldownMs - elapsed)
                        }
                    }
                }
                val receipt = executeOnTransport(frame)
                synchronized(stateLock) {
                    lastTransmitEndMs = clockMs()
                }
                receipt
            } finally {
                synchronized(stateLock) {
                    releaseLaneLocked()
                }
            }
        }
    }

    private fun executeOnTransport(frame: IrFrame): IrSendReceipt {
        val capabilities = try {
            transport.capabilities()
        } catch (_: SecurityException) {
            return IrSendReceipt.ACCESS_DENIED
        } catch (_: RuntimeException) {
            return IrSendReceipt.CAPABILITIES_UNAVAILABLE
        }

        return when (capabilities) {
            IrCapabilities.NoEmitter -> IrSendReceipt.NO_EMITTER
            is IrCapabilities.Unavailable -> when (capabilities.reason) {
                IrCapabilityFailure.ACCESS_DENIED -> IrSendReceipt.ACCESS_DENIED
                else -> IrSendReceipt.CAPABILITIES_UNAVAILABLE
            }
            is IrCapabilities.Ready -> {
                val carrierSupported = capabilities.carrierRanges.any { range ->
                    frame.carrierHz in range.minHz..range.maxHz
                }
                if (!carrierSupported) {
                    IrSendReceipt.UNSUPPORTED_CARRIER
                } else {
                    try {
                        transport.transmit(frame)
                        IrSendReceipt.SENT_UNVERIFIED
                    } catch (_: SecurityException) {
                        IrSendReceipt.ACCESS_DENIED
                    } catch (_: RuntimeException) {
                        IrSendReceipt.OUTCOME_UNKNOWN
                    }
                }
            }
        }
    }

    private fun cleanupWaiter(requestId: String, waiter: CompletableDeferred<Unit>) {
        synchronized(stateLock) {
            queuedRequestIds.remove(requestId)
            waiters.remove(waiter)
            val alreadyHandedOff = waiter.isCompleted && !waiter.isCancelled
            waiter.cancel()
            if (alreadyHandedOff) {
                releaseLaneLocked()
            }
        }
    }

    private fun releaseLaneLocked() {
        while (waiters.isNotEmpty()) {
            val next = waiters.removeFirst()
            if (next.complete(Unit)) {
                return
            }
        }
        laneActive = false
    }

    private fun recordAcceptedLocked(requestId: String): Boolean {
        if (!acceptedRequestIds.add(requestId)) return false
        while (acceptedRequestIds.size > MAX_REMEMBERED_REQUEST_IDS) {
            val oldest = acceptedRequestIds.first()
            acceptedRequestIds.remove(oldest)
        }
        return true
    }

    companion object {
        const val MAX_QUEUED_REQUESTS = 3
        private const val MAX_REMEMBERED_REQUEST_IDS = 1_024
    }
}
