package com.remoteplus.core.database

import android.content.Context
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.ModelMetadata
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.model.RemoteTimeouts
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

fun createDeviceRepository(context: Context): DeviceRepository {
    val db = RemotePlusDatabase.getInstance(context)
    return RoomDeviceRepository(
        dao = db.pairedDeviceDao(),
        customProfileDao = db.customProfileDao(),
        desiredStateDao = db.desiredStateDao(),
        commandReceiptDao = db.commandReceiptDao(),
        modelMetadataDao = db.modelMetadataDao(),
    )
}

sealed interface SaveDeviceResult {
    data class Saved(val id: Long) : SaveDeviceResult
    data object TimedOut : SaveDeviceResult
    data class Failed(val message: String) : SaveDeviceResult
}

interface DeviceRepository {
    fun observeDevices(): Flow<List<PairedDevice>>
    fun observeDevice(id: Long): Flow<PairedDevice?>
    suspend fun getDevice(id: Long): PairedDevice?
    suspend fun savePairedDevice(device: PairedDevice): SaveDeviceResult
    suspend fun updateDeviceMetadata(id: Long, name: String, room: String): Boolean = false
    suspend fun updateDeviceProfile(id: Long, profileId: String, model: String, protocolLabel: String): Boolean = false
    suspend fun setDeviceFavorite(id: Long, isFavorite: Boolean): Boolean = false
    suspend fun duplicateDevice(id: Long, newPairingId: String, copySuffix: String = "Copy"): SaveDeviceResult =
        SaveDeviceResult.Failed("Unsupported")
    suspend fun deleteDevice(id: Long): Boolean

    fun observeCustomProfiles(): Flow<List<CustomProfile>> = flowOf(emptyList())
    suspend fun getCustomProfile(profileId: String): CustomProfile? = null
    suspend fun saveCustomProfile(profile: CustomProfile) {}

    fun observeDesiredAcState(deviceId: Long): Flow<DesiredAcState?> = flowOf(null)
    suspend fun getDesiredAcState(deviceId: Long): DesiredAcState? = null
    suspend fun saveDesiredAcState(state: DesiredAcState) {}

    fun observeRecentReceipts(limit: Int = 100): Flow<List<CommandReceipt>> = flowOf(emptyList())
    suspend fun recordCommandReceipt(receipt: CommandReceipt) {}
    suspend fun clearCommandReceipts() {}

    fun observeActiveModelMetadata(): Flow<ModelMetadata?> = flowOf(null)
    suspend fun getActiveModelMetadata(): ModelMetadata? = null
    suspend fun saveModelMetadata(metadata: ModelMetadata) {}
    suspend fun clearModelMetadata() {}
}

class RoomDeviceRepository(
    private val dao: PairedDeviceDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val customProfileDao: CustomProfileDao? = null,
    private val desiredStateDao: DesiredStateDao? = null,
    private val commandReceiptDao: CommandReceiptDao? = null,
    private val modelMetadataDao: ModelMetadataDao? = null,
) : DeviceRepository {
    override fun observeDevices(): Flow<List<PairedDevice>> =
        dao.observeAll().map { entities -> entities.map(PairedDeviceEntity::toDomain) }

    override fun observeDevice(id: Long): Flow<PairedDevice?> =
        dao.observeById(id).map { it?.toDomain() }

    override suspend fun getDevice(id: Long): PairedDevice? = withContext(ioDispatcher) {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            dao.findById(id)?.toDomain()
        }
    }

    override suspend fun savePairedDevice(device: PairedDevice): SaveDeviceResult {
        val trimmedName = device.name.trim()
        val trimmedRoom = device.room.trim()
        if (device.pairingId.isBlank() || device.profileId.isBlank() || trimmedName.isEmpty() || trimmedRoom.isEmpty()) {
            return SaveDeviceResult.Failed("Invalid device metadata")
        }
        val normalized = device.copy(name = trimmedName, room = trimmedRoom)
        return try {
            val savedId = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
                withContext(ioDispatcher) {
                    dao.saveIdempotent(PairedDeviceEntity.fromDomain(normalized))
                }
            }
            when {
                savedId == null -> SaveDeviceResult.TimedOut
                savedId <= 0L -> SaveDeviceResult.Failed("Unable to persist paired device")
                else -> SaveDeviceResult.Saved(savedId)
            }
        } catch (ex: RuntimeException) {
            SaveDeviceResult.Failed(ex.message ?: "Database error")
        }
    }

    override suspend fun updateDeviceMetadata(id: Long, name: String, room: String): Boolean {
        val trimmedName = name.trim()
        val trimmedRoom = room.trim()
        if (trimmedName.isEmpty() || trimmedRoom.isEmpty()) return false
        return withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                dao.updateMetadata(id, trimmedName, trimmedRoom) > 0
            }
        } == true
    }

    override suspend fun updateDeviceProfile(
        id: Long,
        profileId: String,
        model: String,
        protocolLabel: String,
    ): Boolean {
        if (profileId.isBlank() || protocolLabel.isBlank()) return false
        return withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                dao.updateProfileVariant(id, profileId.trim(), model.trim(), protocolLabel.trim()) > 0
            }
        } == true
    }

    override suspend fun setDeviceFavorite(id: Long, isFavorite: Boolean): Boolean {
        return withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                dao.updateFavorite(id, isFavorite) > 0
            }
        } == true
    }

    override suspend fun duplicateDevice(id: Long, newPairingId: String, copySuffix: String): SaveDeviceResult {
        val original = getDevice(id) ?: return SaveDeviceResult.Failed("Device not found")
        val copy = original.copy(
            id = 0L,
            pairingId = newPairingId,
            name = "${original.name} ($copySuffix)",
            createdAtEpochMs = System.currentTimeMillis(),
        )
        val saved = savePairedDevice(copy)
        if (saved is SaveDeviceResult.Saved) {
            getDesiredAcState(id)?.let { acState ->
                saveDesiredAcState(acState.copy(deviceId = saved.id))
            }
        }
        return saved
    }

    override suspend fun deleteDevice(id: Long): Boolean {
        val deleted = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                dao.deleteById(id) > 0
            }
        }
        return deleted == true
    }

    override fun observeCustomProfiles(): Flow<List<CustomProfile>> =
        customProfileDao?.observeAll()?.map { list -> list.map(CustomProfileEntity::toDomain) }
            ?: kotlinx.coroutines.flow.flowOf(emptyList())

    override suspend fun getCustomProfile(profileId: String): CustomProfile? = withContext(ioDispatcher) {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            customProfileDao?.findById(profileId)?.toDomain()
        }
    }

    override suspend fun saveCustomProfile(profile: CustomProfile) {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                customProfileDao?.upsert(CustomProfileEntity.fromDomain(profile))
            }
        }
    }

    override fun observeDesiredAcState(deviceId: Long): Flow<DesiredAcState?> =
        desiredStateDao?.observeForDevice(deviceId)?.map { it?.toDomain() }
            ?: kotlinx.coroutines.flow.flowOf(null)

    override suspend fun getDesiredAcState(deviceId: Long): DesiredAcState? = withContext(ioDispatcher) {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            desiredStateDao?.findForDevice(deviceId)?.toDomain()
        }
    }

    override suspend fun saveDesiredAcState(state: DesiredAcState) {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                desiredStateDao?.upsert(DesiredStateEntity.fromDomain(state))
            }
        }
    }

    override fun observeRecentReceipts(limit: Int): Flow<List<CommandReceipt>> =
        commandReceiptDao?.observeRecent(limit)?.map { list -> list.map(CommandReceiptEntity::toDomain) }
            ?: kotlinx.coroutines.flow.flowOf(emptyList())

    override suspend fun recordCommandReceipt(receipt: CommandReceipt) {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                commandReceiptDao?.insert(CommandReceiptEntity.fromDomain(receipt))
            }
        }
    }

    override suspend fun clearCommandReceipts() {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                commandReceiptDao?.clearAll()
            }
        }
    }

    override fun observeActiveModelMetadata(): Flow<ModelMetadata?> =
        modelMetadataDao?.observeActive()?.map { it?.toDomain() }
            ?: kotlinx.coroutines.flow.flowOf(null)

    override suspend fun getActiveModelMetadata(): ModelMetadata? = withContext(ioDispatcher) {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            modelMetadataDao?.getActive()?.toDomain()
        }
    }

    override suspend fun saveModelMetadata(metadata: ModelMetadata) {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                modelMetadataDao?.upsert(ModelMetadataEntity.fromDomain(metadata))
            }
        }
    }

    override suspend fun clearModelMetadata() {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                modelMetadataDao?.clearAll()
            }
        }
    }

    companion object {
        fun open(context: android.content.Context): RoomDeviceRepository {
            val db = RemotePlusDatabase.getInstance(context.applicationContext)
            return RoomDeviceRepository(
                dao = db.pairedDeviceDao(),
                customProfileDao = db.customProfileDao(),
                desiredStateDao = db.desiredStateDao(),
                commandReceiptDao = db.commandReceiptDao(),
                modelMetadataDao = db.modelMetadataDao(),
            )
        }
    }
}
