package com.remoteplus.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PairedDeviceDao {
    @Query("SELECT * FROM paired_devices ORDER BY is_favorite DESC, room ASC, name ASC, id ASC")
    fun observeAll(): Flow<List<PairedDeviceEntity>>

    @Query("SELECT * FROM paired_devices WHERE id = :id LIMIT 1")
    fun observeById(id: Long): Flow<PairedDeviceEntity?>

    @Query("SELECT * FROM paired_devices WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): PairedDeviceEntity?

    @Query("SELECT * FROM paired_devices WHERE pairing_id = :pairingId LIMIT 1")
    suspend fun findByPairingId(pairingId: String): PairedDeviceEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: PairedDeviceEntity): Long

    @Query("UPDATE paired_devices SET name = :name, room = :room WHERE id = :id")
    suspend fun updateMetadata(id: Long, name: String, room: String): Int

    @Query("UPDATE paired_devices SET is_favorite = :isFavorite WHERE id = :id")
    suspend fun updateFavorite(id: Long, isFavorite: Boolean): Int

    @Query("UPDATE paired_devices SET profile_id = :profileId, model = :model, protocol_label = :protocolLabel WHERE id = :id")
    suspend fun updateProfileVariant(id: Long, profileId: String, model: String, protocolLabel: String): Int

    @Query("DELETE FROM paired_devices WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Transaction
    suspend fun saveIdempotent(entity: PairedDeviceEntity): Long {
        val existing = findByPairingId(entity.pairingId)
        if (existing != null) {
            updateMetadata(existing.id, entity.name, entity.room)
            return existing.id
        }
        val insertedId = insert(entity)
        if (insertedId != -1L) return insertedId
        return findByPairingId(entity.pairingId)?.id ?: -1L
    }
}
