package com.remoteplus.core.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.remoteplus.core.model.AiChatSession
import com.remoteplus.core.model.AiStoredMessage
import com.remoteplus.core.model.RemoteTimeouts
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Entity(tableName = "ai_sessions")
data class AiSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    @ColumnInfo(name = "created_at_epoch_ms") val createdAtEpochMs: Long,
    @ColumnInfo(name = "updated_at_epoch_ms") val updatedAtEpochMs: Long,
) {
    fun toDomain(): AiChatSession = AiChatSession(
        id = id,
        title = title,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
    )

    companion object {
        fun fromDomain(session: AiChatSession): AiSessionEntity = AiSessionEntity(
            id = session.id,
            title = session.title,
            createdAtEpochMs = session.createdAtEpochMs,
            updatedAtEpochMs = session.updatedAtEpochMs,
        )
    }
}

@Entity(
    tableName = "ai_messages",
    indices = [Index(value = ["session_id", "timestamp_epoch_ms"])],
)
data class AiMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "session_id") val sessionId: Long,
    @ColumnInfo(name = "from_user") val fromUser: Boolean,
    val text: String,
    @ColumnInfo(name = "tool_results_json") val toolResultsJson: String = "[]",
    @ColumnInfo(name = "origin_prompt") val originPrompt: String = "",
    @ColumnInfo(name = "timestamp_epoch_ms") val timestampEpochMs: Long,
) {
    fun toDomain(): AiStoredMessage = AiStoredMessage(
        id = id,
        sessionId = sessionId,
        fromUser = fromUser,
        text = text,
        toolResultsJson = toolResultsJson,
        originPrompt = originPrompt,
        timestampEpochMs = timestampEpochMs,
    )

    companion object {
        fun fromDomain(msg: AiStoredMessage): AiMessageEntity = AiMessageEntity(
            id = msg.id,
            sessionId = msg.sessionId,
            fromUser = msg.fromUser,
            text = msg.text,
            toolResultsJson = msg.toolResultsJson,
            originPrompt = msg.originPrompt,
            timestampEpochMs = msg.timestampEpochMs,
        )
    }
}

@Dao
interface AiChatDao {
    @Query("SELECT * FROM ai_sessions ORDER BY updated_at_epoch_ms DESC, id DESC")
    fun observeSessions(): Flow<List<AiSessionEntity>>

    @Query("SELECT * FROM ai_sessions ORDER BY updated_at_epoch_ms DESC, id DESC")
    suspend fun listSessions(): List<AiSessionEntity>

    @Query("SELECT * FROM ai_sessions WHERE id = :id LIMIT 1")
    suspend fun findSession(id: Long): AiSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSession(entity: AiSessionEntity): Long

    @Query("DELETE FROM ai_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long): Int

    @Query("SELECT * FROM ai_messages WHERE session_id = :sessionId ORDER BY timestamp_epoch_ms ASC, id ASC")
    fun observeMessages(sessionId: Long): Flow<List<AiMessageEntity>>

    @Query("SELECT * FROM ai_messages ORDER BY timestamp_epoch_ms ASC, id ASC")
    suspend fun listAllMessages(): List<AiMessageEntity>

    @Query("SELECT * FROM ai_messages WHERE session_id = :sessionId ORDER BY timestamp_epoch_ms ASC, id ASC")
    suspend fun listMessages(sessionId: Long): List<AiMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(entity: AiMessageEntity): Long

    @Query("DELETE FROM ai_messages WHERE session_id = :sessionId")
    suspend fun clearSessionMessages(sessionId: Long)
}

interface AiChatRepository {
    fun observeSessions(): Flow<List<AiChatSession>> = flowOf(emptyList())
    fun observeMessages(sessionId: Long): Flow<List<AiStoredMessage>> = flowOf(emptyList())
    suspend fun listSessions(): List<AiChatSession> = emptyList()
    suspend fun listAllMessages(): List<AiStoredMessage> = emptyList()
    suspend fun ensureSession(sessionId: Long = 1L, defaultTitle: String = "Assistant Session"): AiChatSession =
        AiChatSession(id = sessionId, title = defaultTitle)
    suspend fun createNewSession(title: String = "New Chat"): Long = 1L
    suspend fun appendMessage(message: AiStoredMessage): Long = -1L
    suspend fun replaceLastMessage(message: AiStoredMessage): Long = -1L
    suspend fun clearSession(sessionId: Long) {}
    suspend fun deleteSession(sessionId: Long) {}
    suspend fun importRestored(sessions: List<AiChatSession>, messages: List<AiStoredMessage>) {}
}

class RoomAiChatRepository(
    private val dao: AiChatDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AiChatRepository {

    override fun observeSessions(): Flow<List<AiChatSession>> =
        dao.observeSessions().map { list -> list.map(AiSessionEntity::toDomain) }

    override fun observeMessages(sessionId: Long): Flow<List<AiStoredMessage>> =
        dao.observeMessages(sessionId).map { list -> list.map(AiMessageEntity::toDomain) }

    override suspend fun listSessions(): List<AiChatSession> =
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) { dao.listSessions().map(AiSessionEntity::toDomain) }
        } ?: emptyList()

    override suspend fun listAllMessages(): List<AiStoredMessage> =
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) { dao.listAllMessages().map(AiMessageEntity::toDomain) }
        } ?: emptyList()

    override suspend fun ensureSession(sessionId: Long, defaultTitle: String): AiChatSession =
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                val existing = dao.findSession(sessionId)
                if (existing != null) {
                    existing.toDomain()
                } else {
                    val now = System.currentTimeMillis()
                    val insertedId = dao.upsertSession(
                        AiSessionEntity(
                            id = if (sessionId > 0L) sessionId else 0L,
                            title = defaultTitle,
                            createdAtEpochMs = now,
                            updatedAtEpochMs = now,
                        ),
                    )
                    AiChatSession(id = insertedId, title = defaultTitle, createdAtEpochMs = now, updatedAtEpochMs = now)
                }
            }
        } ?: AiChatSession(id = sessionId, title = defaultTitle)

    override suspend fun createNewSession(title: String): Long =
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                val now = System.currentTimeMillis()
                dao.upsertSession(
                    AiSessionEntity(
                        id = 0L,
                        title = title.ifBlank { "New Chat" },
                        createdAtEpochMs = now,
                        updatedAtEpochMs = now,
                    ),
                )
            }
        } ?: 1L

    override suspend fun appendMessage(message: AiStoredMessage): Long =
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                val now = message.timestampEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis()
                val existingSession = dao.findSession(message.sessionId)
                if (existingSession == null) {
                    dao.upsertSession(
                        AiSessionEntity(
                            id = if (message.sessionId > 0L) message.sessionId else 0L,
                            title = "Assistant Session",
                            createdAtEpochMs = now,
                            updatedAtEpochMs = now,
                        ),
                    )
                } else {
                    val updatedTitle = if (existingSession.title == "New Chat" && message.fromUser && message.text.isNotBlank()) {
                        message.text.trim().take(42)
                    } else {
                        existingSession.title
                    }
                    dao.upsertSession(existingSession.copy(title = updatedTitle, updatedAtEpochMs = now))
                }
                dao.insertMessage(AiMessageEntity.fromDomain(message.copy(timestampEpochMs = now)))
            }
        } ?: -1L

    override suspend fun replaceLastMessage(message: AiStoredMessage): Long =
        appendMessage(message)

    override suspend fun clearSession(sessionId: Long) {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) { dao.clearSessionMessages(sessionId) }
        }
    }

    override suspend fun deleteSession(sessionId: Long) {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                dao.clearSessionMessages(sessionId)
                dao.deleteSession(sessionId)
            }
        }
    }

    override suspend fun importRestored(sessions: List<AiChatSession>, messages: List<AiStoredMessage>) {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                val existingSessions = dao.listSessions().associateBy { it.id }
                val existingMsgKeys = dao.listAllMessages().map { Triple(it.sessionId, it.timestampEpochMs, it.text) }.toHashSet()
                val remappedSessionIds = mutableMapOf<Long, Long>()
                sessions.forEach { s ->
                    val existing = existingSessions[s.id]
                    if (existing == null) {
                        val savedId = dao.upsertSession(AiSessionEntity.fromDomain(s.copy(id = if (s.id > 0L) s.id else 0L)))
                        remappedSessionIds[s.id] = savedId
                    } else {
                        remappedSessionIds[s.id] = existing.id
                    }
                }
                messages.forEach { m ->
                    val targetSession = remappedSessionIds[m.sessionId] ?: m.sessionId
                    val key = Triple(targetSession, m.timestampEpochMs, m.text)
                    if (key !in existingMsgKeys) {
                        dao.insertMessage(AiMessageEntity.fromDomain(m.copy(id = 0L, sessionId = targetSession)))
                        existingMsgKeys.add(key)
                    }
                }
            }
        }
    }
}

fun createAiChatRepository(context: android.content.Context): AiChatRepository {
    val db = RemotePlusDatabase.getInstance(context.applicationContext)
    return RoomAiChatRepository(dao = db.aiChatDao())
}
