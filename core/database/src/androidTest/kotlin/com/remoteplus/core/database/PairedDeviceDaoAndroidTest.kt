package com.remoteplus.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PairedDeviceDaoAndroidTest {
    private lateinit var database: RemotePlusDatabase
    private lateinit var dao: PairedDeviceDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, RemotePlusDatabase::class.java).build()
        dao = database.pairedDeviceDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun idempotentSavePersistsSingleRowAndDeletesCleanly() = runTest {
        val entity = PairedDeviceEntity(
            pairingId = "pair-uuid-1",
            profileId = "tv-continental-edison-celd55sqldv24b6",
            brand = "Continental Edison",
            model = "CELD55SQLDV24B6",
            name = "Living Room TV",
            room = "Living Room",
            createdAtEpochMs = 1_700_000_000_000L,
        )

        val firstId = dao.saveIdempotent(entity)
        val retryId = dao.saveIdempotent(entity.copy(name = "Main TV"))
        assertEquals(firstId, retryId)

        val rows = dao.observeAll().first()
        assertEquals(1, rows.size)
        assertEquals("Main TV", rows.single().name)

        assertEquals(1, dao.deleteById(firstId))
        assertNull(dao.findById(firstId))
    }
}
