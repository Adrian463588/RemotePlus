package com.remoteplus.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.PairedDevice

@Entity(
    tableName = "paired_devices",
    indices = [Index(value = ["pairing_id"], unique = true)],
)
data class PairedDeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "pairing_id") val pairingId: String,
    @ColumnInfo(name = "profile_id") val profileId: String,
    val brand: String,
    val model: String,
    val name: String,
    val room: String,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    @ColumnInfo(name = "category", defaultValue = "TV") val category: String = DeviceCategory.TV.name,
    @ColumnInfo(name = "is_favorite", defaultValue = "0") val isFavorite: Boolean = false,
    @ColumnInfo(name = "protocol_label", defaultValue = "NEC") val protocolLabel: String = "NEC",
) {
    fun toDomain(): PairedDevice = PairedDevice(
        id = id,
        pairingId = pairingId,
        profileId = profileId,
        brand = brand,
        model = model,
        name = name,
        room = room,
        createdAtEpochMs = createdAtEpochMs,
        category = DeviceCategory.entries.firstOrNull { it.name == category } ?: DeviceCategory.TV,
        isFavorite = isFavorite,
        protocolLabel = protocolLabel,
    )

    companion object {
        fun fromDomain(device: PairedDevice): PairedDeviceEntity = PairedDeviceEntity(
            id = device.id,
            pairingId = device.pairingId,
            profileId = device.profileId,
            brand = device.brand,
            model = device.model,
            name = device.name,
            room = device.room,
            createdAtEpochMs = device.createdAtEpochMs,
            category = device.category.name,
            isFavorite = device.isFavorite,
            protocolLabel = device.protocolLabel,
        )
    }
}
