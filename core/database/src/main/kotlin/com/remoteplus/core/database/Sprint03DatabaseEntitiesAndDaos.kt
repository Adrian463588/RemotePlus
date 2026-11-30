package com.remoteplus.core.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.remoteplus.core.model.AcAirflowDirection
import com.remoteplus.core.model.AcFanSpeed
import com.remoteplus.core.model.AcMode
import com.remoteplus.core.model.AcProtocol
import com.remoteplus.core.model.CommandReceipt
import com.remoteplus.core.model.CustomProfile
import com.remoteplus.core.model.CustomRemoteSignal
import com.remoteplus.core.model.DesiredAcState
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.ManualProtocol
import com.remoteplus.core.model.ModelMetadata
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class StoredSignalJson(
    val name: String,
    val protocol: String,
    val carrierHz: Int,
    val addressHex: String = "",
    val commandHex: String = "",
    val timingsUs: List<Int>,
)

@Entity(tableName = "custom_profiles")
data class CustomProfileEntity(
    @PrimaryKey @ColumnInfo(name = "profile_id") val profileId: String,
    val name: String,
    val room: String,
    val category: String,
    @ColumnInfo(name = "signals_json") val signalsJson: String,
    @ColumnInfo(name = "is_favorite", defaultValue = "0") val isFavorite: Boolean = false,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
) {
    fun toDomain(): CustomProfile {
        val signals = try {
            codecJson.decodeFromString<List<StoredSignalJson>>(signalsJson).mapNotNull { item ->
                val proto = ManualProtocol.entries.firstOrNull { it.name == item.protocol }
                    ?: return@mapNotNull null
                CustomRemoteSignal(
                    name = item.name,
                    protocol = proto,
                    carrierHz = item.carrierHz,
                    addressHex = item.addressHex,
                    commandHex = item.commandHex,
                    timingsUs = item.timingsUs,
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
        return CustomProfile(
            profileId = profileId,
            name = name,
            room = room,
            category = DeviceCategory.entries.firstOrNull { it.name == category } ?: DeviceCategory.CUSTOM,
            signals = signals,
            isFavorite = isFavorite,
            createdAtEpochMs = createdAtEpochMs,
        )
    }

    companion object {
        private val codecJson = Json { ignoreUnknownKeys = true }

        fun fromDomain(profile: CustomProfile): CustomProfileEntity = CustomProfileEntity(
            profileId = profile.profileId,
            name = profile.name,
            room = profile.room,
            category = profile.category.name,
            signalsJson = codecJson.encodeToString(
                profile.signals.map {
                    StoredSignalJson(
                        name = it.name,
                        protocol = it.protocol.name,
                        carrierHz = it.carrierHz,
                        addressHex = it.addressHex,
                        commandHex = it.commandHex,
                        timingsUs = it.timingsUs,
                    )
                },
            ),
            isFavorite = profile.isFavorite,
            createdAtEpochMs = profile.createdAtEpochMs,
        )
    }
}

@Entity(tableName = "desired_states")
data class DesiredStateEntity(
    @PrimaryKey @ColumnInfo(name = "device_id") val deviceId: Long,
    val protocol: String,
    @ColumnInfo(name = "power_on") val powerOn: Boolean,
    @ColumnInfo(name = "temperature_c") val temperatureC: Int,
    val mode: String,
    @ColumnInfo(name = "fan_speed") val fanSpeed: String,
    val swing: Boolean,
    @ColumnInfo(name = "horizontal_swing", defaultValue = "0") val horizontalSwing: Boolean = false,
    @ColumnInfo(name = "airflow_direction", defaultValue = "AUTO") val airflowDirection: String = AcAirflowDirection.AUTO.name,
    @ColumnInfo(name = "timer_minutes", defaultValue = "0") val timerMinutes: Int = 0,
    @ColumnInfo(name = "sleep_mode", defaultValue = "0") val sleepMode: Boolean = false,
    @ColumnInfo(name = "turbo_mode", defaultValue = "0") val turboMode: Boolean = false,
    @ColumnInfo(name = "eco_mode", defaultValue = "0") val ecoMode: Boolean = false,
    @ColumnInfo(name = "quiet_mode", defaultValue = "0") val quietMode: Boolean = false,
    @ColumnInfo(name = "display_led_on", defaultValue = "1") val displayLedOn: Boolean = true,
    @ColumnInfo(name = "last_commanded_summary", defaultValue = "") val lastCommandedSummary: String = "",
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long,
) {
    fun toDomain(): DesiredAcState = DesiredAcState(
        deviceId = deviceId,
        protocol = AcProtocol.entries.firstOrNull { it.name == protocol } ?: AcProtocol.LG_28BIT,
        powerOn = powerOn,
        temperatureC = temperatureC,
        mode = AcMode.entries.firstOrNull { it.name == mode } ?: AcMode.COOL,
        fanSpeed = AcFanSpeed.entries.firstOrNull { it.name == fanSpeed } ?: AcFanSpeed.AUTO,
        swing = swing,
        horizontalSwing = horizontalSwing,
        airflowDirection = AcAirflowDirection.entries.firstOrNull { it.name == airflowDirection } ?: AcAirflowDirection.AUTO,
        timerMinutes = timerMinutes,
        sleepMode = sleepMode,
        turboMode = turboMode,
        ecoMode = ecoMode,
        quietMode = quietMode,
        displayLedOn = displayLedOn,
        lastCommandedSummary = lastCommandedSummary,
        updatedAtEpochMs = updatedAtEpochMs,
    )

    companion object {
        fun fromDomain(state: DesiredAcState): DesiredStateEntity = DesiredStateEntity(
            deviceId = state.deviceId,
            protocol = state.protocol.name,
            powerOn = state.powerOn,
            temperatureC = state.temperatureC,
            mode = state.mode.name,
            fanSpeed = state.fanSpeed.name,
            swing = state.swing,
            horizontalSwing = state.horizontalSwing,
            airflowDirection = state.airflowDirection.name,
            timerMinutes = state.timerMinutes,
            sleepMode = state.sleepMode,
            turboMode = state.turboMode,
            ecoMode = state.ecoMode,
            quietMode = state.quietMode,
            displayLedOn = state.displayLedOn,
            lastCommandedSummary = state.lastCommandedSummary,
            updatedAtEpochMs = state.updatedAtEpochMs,
        )
    }
}

@Entity(
    tableName = "command_receipts",
    indices = [Index(value = ["timestamp_epoch_ms"])],
)
data class CommandReceiptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "device_id") val deviceId: Long,
    @ColumnInfo(name = "device_name") val deviceName: String,
    @ColumnInfo(name = "action_label") val actionLabel: String,
    @ColumnInfo(name = "status_label") val statusLabel: String,
    val detail: String,
    @ColumnInfo(name = "timestamp_epoch_ms") val timestampEpochMs: Long,
) {
    fun toDomain(): CommandReceipt = CommandReceipt(
        id = id,
        deviceId = deviceId,
        deviceName = deviceName,
        actionLabel = actionLabel,
        statusLabel = statusLabel,
        detail = detail,
        timestampEpochMs = timestampEpochMs,
    )

    companion object {
        fun fromDomain(receipt: CommandReceipt): CommandReceiptEntity = CommandReceiptEntity(
            id = receipt.id,
            deviceId = receipt.deviceId,
            deviceName = receipt.deviceName,
            actionLabel = receipt.actionLabel,
            statusLabel = receipt.statusLabel,
            detail = receipt.detail,
            timestampEpochMs = receipt.timestampEpochMs,
        )
    }
}

@Entity(tableName = "model_metadata")
data class ModelMetadataEntity(
    @PrimaryKey @ColumnInfo(name = "model_id") val modelId: String,
    @ColumnInfo(name = "file_name") val fileName: String,
    @ColumnInfo(name = "file_path") val filePath: String,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "sha256_hex") val sha256Hex: String,
    @ColumnInfo(name = "verified_at_epoch_ms") val verifiedAtEpochMs: Long,
) {
    fun toDomain(): ModelMetadata = ModelMetadata(
        modelId = modelId,
        fileName = fileName,
        filePath = filePath,
        sizeBytes = sizeBytes,
        sha256Hex = sha256Hex,
        verifiedAtEpochMs = verifiedAtEpochMs,
    )

    companion object {
        fun fromDomain(meta: ModelMetadata): ModelMetadataEntity = ModelMetadataEntity(
            modelId = meta.modelId,
            fileName = meta.fileName,
            filePath = meta.filePath,
            sizeBytes = meta.sizeBytes,
            sha256Hex = meta.sha256Hex,
            verifiedAtEpochMs = meta.verifiedAtEpochMs,
        )
    }
}

@Dao
interface CustomProfileDao {
    @Query("SELECT * FROM custom_profiles ORDER BY is_favorite DESC, created_at_epoch_ms DESC")
    fun observeAll(): Flow<List<CustomProfileEntity>>

    @Query("SELECT * FROM custom_profiles WHERE profile_id = :profileId LIMIT 1")
    suspend fun findById(profileId: String): CustomProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CustomProfileEntity)

    @Query("DELETE FROM custom_profiles WHERE profile_id = :profileId")
    suspend fun deleteById(profileId: String): Int
}

@Dao
interface DesiredStateDao {
    @Query("SELECT * FROM desired_states WHERE device_id = :deviceId LIMIT 1")
    fun observeForDevice(deviceId: Long): Flow<DesiredStateEntity?>

    @Query("SELECT * FROM desired_states WHERE device_id = :deviceId LIMIT 1")
    suspend fun findForDevice(deviceId: Long): DesiredStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DesiredStateEntity)
}

@Dao
interface CommandReceiptDao {
    @Query("SELECT * FROM command_receipts ORDER BY timestamp_epoch_ms DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<CommandReceiptEntity>>

    @Insert
    suspend fun insert(entity: CommandReceiptEntity): Long

    @Query("DELETE FROM command_receipts")
    suspend fun clearAll()
}

@Dao
interface ModelMetadataDao {
    @Query("SELECT * FROM model_metadata ORDER BY verified_at_epoch_ms DESC LIMIT 1")
    fun observeActive(): Flow<ModelMetadataEntity?>

    @Query("SELECT * FROM model_metadata ORDER BY verified_at_epoch_ms DESC LIMIT 1")
    suspend fun getActive(): ModelMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ModelMetadataEntity)

    @Query("DELETE FROM model_metadata WHERE model_id = :modelId")
    suspend fun deleteById(modelId: String): Int

    @Query("DELETE FROM model_metadata")
    suspend fun clearAll()
}
