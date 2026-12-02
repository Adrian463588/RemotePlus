package com.remoteplus.core.database

import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.RemoteTimeouts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RoomDeviceRepositoryTest {
    @Test
    fun `idempotent save reuses existing row across retries`() = runTest {
        val dao = FakePairedDeviceDao()
        val repo = RoomDeviceRepository(dao, StandardTestDispatcher(testScheduler))
        val first = PairedDevice(
            pairingId = "pair-1",
            profileId = "tv-sanyo-ds32224",
            brand = "Sanyo",
            model = "DS32224",
            name = "Bedroom TV",
            room = "Bedroom",
            createdAtEpochMs = 100L,
        )

        val res1 = repo.savePairedDevice(first)
        val res2 = repo.savePairedDevice(first.copy(name = "Master TV"))

        assertTrue(res1 is SaveDeviceResult.Saved)
        assertEquals(res1, res2)
        val stored = repo.observeDevices().first()
        assertEquals(1, stored.size)
        assertEquals("Master TV", stored.single().name)
    }

    @Test
    fun `interactive save times out cleanly after five seconds`() = runTest {
        val dao = FakePairedDeviceDao(hangWrite = CompletableDeferred())
        val repo = RoomDeviceRepository(dao, StandardTestDispatcher(testScheduler))
        val device = PairedDevice(
            pairingId = "pair-timeout",
            profileId = "tv-sanyo-ds32224",
            brand = "Sanyo",
            model = "DS32224",
            name = "Guest TV",
            room = "Guest Room",
            createdAtEpochMs = 200L,
        )

        var outcome: SaveDeviceResult? = null
        val job = launch { outcome = repo.savePairedDevice(device) }
        runCurrent()
        advanceTimeBy(RemoteTimeouts.DATABASE_OPERATION_MS)
        runCurrent()
        job.join()

        assertEquals(SaveDeviceResult.TimedOut, outcome)
    }

    @Test
    fun `blank name or room is rejected without writing`() = runTest {
        val dao = FakePairedDeviceDao()
        val repo = RoomDeviceRepository(dao, StandardTestDispatcher(testScheduler))
        val invalid = PairedDevice(
            pairingId = "pair-bad",
            profileId = "tv-sanyo-ds32224",
            brand = "Sanyo",
            model = "DS32224",
            name = "   ",
            room = "Bedroom",
            createdAtEpochMs = 300L,
        )

        assertTrue(repo.savePairedDevice(invalid) is SaveDeviceResult.Failed)
        assertTrue(repo.observeDevices().first().isEmpty())
    }

    private class FakePairedDeviceDao(
        private val hangWrite: CompletableDeferred<Unit>? = null,
    ) : PairedDeviceDao {
        private val rows = MutableStateFlow<List<PairedDeviceEntity>>(emptyList())
        private var nextId = 1L

        override fun observeAll(): Flow<List<PairedDeviceEntity>> = rows
        override fun observeById(id: Long): Flow<PairedDeviceEntity?> =
            rows.map { list -> list.firstOrNull { it.id == id } }

        override suspend fun findById(id: Long): PairedDeviceEntity? =
            rows.value.firstOrNull { it.id == id }

        override suspend fun findByPairingId(pairingId: String): PairedDeviceEntity? =
            rows.value.firstOrNull { it.pairingId == pairingId }

        override suspend fun insert(entity: PairedDeviceEntity): Long {
            hangWrite?.await()
            if (rows.value.any { it.pairingId == entity.pairingId }) return -1L
            val assigned = entity.copy(id = nextId++)
            rows.value = rows.value + assigned
            return assigned.id
        }

        override suspend fun updateMetadata(id: Long, name: String, room: String): Int {
            val current = rows.value
            val idx = current.indexOfFirst { it.id == id }
            if (idx < 0) return 0
            rows.value = current.toMutableList().apply {
                this[idx] = this[idx].copy(name = name, room = room)
            }
            return 1
        }

        override suspend fun updateFavorite(id: Long, isFavorite: Boolean): Int {
            val current = rows.value
            val idx = current.indexOfFirst { it.id == id }
            if (idx < 0) return 0
            rows.value = current.toMutableList().apply {
                this[idx] = this[idx].copy(isFavorite = isFavorite)
            }
            return 1
        }

        override suspend fun updateProfileVariant(id: Long, profileId: String, model: String, protocolLabel: String): Int {
            val current = rows.value
            val idx = current.indexOfFirst { it.id == id }
            if (idx < 0) return 0
            rows.value = current.toMutableList().apply {
                this[idx] = this[idx].copy(profileId = profileId, model = model, protocolLabel = protocolLabel)
            }
            return 1
        }

        override suspend fun deleteById(id: Long): Int {
            val before = rows.value.size
            rows.value = rows.value.filterNot { it.id == id }
            return before - rows.value.size
        }

        override suspend fun saveIdempotent(entity: PairedDeviceEntity): Long {
            hangWrite?.await()
            return super.saveIdempotent(entity)
        }
    }
}
