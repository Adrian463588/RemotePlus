package com.remoteplus.core.database

import android.content.Context
import com.remoteplus.core.model.AutomationRule
import com.remoteplus.core.model.DeviceGroup
import com.remoteplus.core.model.EnergyAggregate
import com.remoteplus.core.model.EnergyPeriod
import com.remoteplus.core.model.EnergySample
import com.remoteplus.core.model.ExecutionLog
import com.remoteplus.core.model.Home
import com.remoteplus.core.model.HomeRoom
import com.remoteplus.core.model.RemoteTimeouts
import com.remoteplus.core.model.Scene
import com.remoteplus.core.model.SmartDevice
import com.remoteplus.core.model.SmartDeviceState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

fun createSmartHomeRepository(context: Context): SmartHomeRepository {
    val db = RemotePlusDatabase.getInstance(context)
    return RoomSmartHomeRepository(
        homeDao = db.homeDao(),
        roomDao = db.homeRoomDao(),
        groupDao = db.deviceGroupDao(),
        iotDeviceDao = db.iotDeviceDao(),
        iotStateDao = db.iotDeviceStateDao(),
        energySampleDao = db.energySampleDao(),
        energyAggregateDao = db.energyAggregateDao(),
        automationRuleDao = db.automationRuleDao(),
        sceneDao = db.sceneDao(),
        executionLogDao = db.executionLogDao(),
    )
}

interface SmartHomeRepository {
    fun observeHomes(): Flow<List<Home>> = flowOf(emptyList())
    suspend fun saveHome(home: Home): Long = -1L

    fun observeRooms(homeId: Long): Flow<List<HomeRoom>> = flowOf(emptyList())
    suspend fun saveRoom(room: HomeRoom): Long = -1L
    suspend fun deleteRoom(roomId: Long): Boolean = false

    fun observeDeviceGroups(homeId: Long): Flow<List<DeviceGroup>> = flowOf(emptyList())
    suspend fun getDeviceGroup(groupId: Long): DeviceGroup? = null
    suspend fun saveDeviceGroup(group: DeviceGroup): Long = -1L
    suspend fun deleteDeviceGroup(groupId: Long): Boolean = false

    fun observeIotDevices(): Flow<List<SmartDevice>> = flowOf(emptyList())
    fun observeIotDevice(id: Long): Flow<SmartDevice?> = flowOf(null)
    suspend fun getIotDevice(id: Long): SmartDevice? = null
    suspend fun saveIotDevice(device: SmartDevice): Long = -1L
    suspend fun deleteIotDevice(id: Long): Boolean = false

    fun observeIotDeviceStates(): Flow<List<SmartDeviceState>> = flowOf(emptyList())
    fun observeIotDeviceState(deviceId: Long): Flow<SmartDeviceState?> = flowOf(null)
    suspend fun getIotDeviceState(deviceId: Long): SmartDeviceState? = null
    suspend fun saveIotDeviceState(state: SmartDeviceState) {}

    fun observeEnergySamples(deviceId: Long, fromMs: Long, toMs: Long): Flow<List<EnergySample>> = flowOf(emptyList())
    suspend fun listEnergySamples(deviceId: Long): List<EnergySample> = emptyList()
    suspend fun listEnergySamplesSince(fromMs: Long): List<EnergySample> = emptyList()
    suspend fun recordEnergySample(sample: EnergySample): Boolean = false
    suspend fun clearEnergyForDevice(deviceId: Long) {}
    suspend fun countEnergySamples(deviceId: Long): Int = 0

    fun observeEnergyAggregates(deviceId: Long, period: EnergyPeriod): Flow<List<EnergyAggregate>> = flowOf(emptyList())
    suspend fun saveEnergyAggregates(aggregates: List<EnergyAggregate>) {}

    fun observeAutomationRules(): Flow<List<AutomationRule>> = flowOf(emptyList())
    suspend fun listAutomationRules(): List<AutomationRule> = emptyList()
    suspend fun getAutomationRule(id: Long): AutomationRule? = null
    suspend fun saveAutomationRule(rule: AutomationRule): Long = -1L
    suspend fun deleteAutomationRule(id: Long): Boolean = false

    fun observeScenes(): Flow<List<Scene>> = flowOf(emptyList())
    suspend fun getScene(id: Long): Scene? = null
    suspend fun saveScene(scene: Scene): Long = -1L
    suspend fun deleteScene(id: Long): Boolean = false

    fun observeExecutionLogs(limit: Int = 100): Flow<List<ExecutionLog>> = flowOf(emptyList())
    suspend fun hasExecutionId(executionId: String): Boolean = false
    suspend fun recordExecutionLog(log: ExecutionLog): Boolean = false
    suspend fun clearExecutionLogs() {}
}

class RoomSmartHomeRepository(
    private val homeDao: HomeDao,
    private val roomDao: HomeRoomDao,
    private val groupDao: DeviceGroupDao,
    private val iotDeviceDao: IotDeviceDao,
    private val iotStateDao: IotDeviceStateDao,
    private val energySampleDao: EnergySampleDao,
    private val energyAggregateDao: EnergyAggregateDao,
    private val automationRuleDao: AutomationRuleDao,
    private val sceneDao: SceneDao,
    private val executionLogDao: ExecutionLogDao,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : SmartHomeRepository {

    override fun observeHomes(): Flow<List<Home>> =
        homeDao.observeAll().map { it.map(HomeEntity::toDomain) }

    override suspend fun saveHome(home: Home): Long = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
        withContext(ioDispatcher) { homeDao.upsert(HomeEntity.fromDomain(home)) }
    } ?: -1L

    override fun observeRooms(homeId: Long): Flow<List<HomeRoom>> =
        roomDao.observeForHome(homeId).map { it.map(HomeRoomEntity::toDomain) }

    override suspend fun saveRoom(room: HomeRoom): Long = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
        withContext(ioDispatcher) { roomDao.upsert(HomeRoomEntity.fromDomain(room)) }
    } ?: -1L

    override suspend fun deleteRoom(roomId: Long): Boolean = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
        withContext(ioDispatcher) { roomDao.deleteById(roomId) > 0 }
    } == true

    override fun observeDeviceGroups(homeId: Long): Flow<List<DeviceGroup>> =
        groupDao.observeForHome(homeId).map { it.map(DeviceGroupEntity::toDomain) }

    override suspend fun getDeviceGroup(groupId: Long): DeviceGroup? = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
        withContext(ioDispatcher) { groupDao.findById(groupId)?.toDomain() }
    }

    override suspend fun saveDeviceGroup(group: DeviceGroup): Long = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
        withContext(ioDispatcher) { groupDao.upsert(DeviceGroupEntity.fromDomain(group)) }
    } ?: -1L

    override suspend fun deleteDeviceGroup(groupId: Long): Boolean = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
        withContext(ioDispatcher) { groupDao.deleteById(groupId) > 0 }
    } == true

    override fun observeIotDevices(): Flow<List<SmartDevice>> =
        iotDeviceDao.observeAll().map { it.map(IotDeviceEntity::toDomain) }

    override fun observeIotDevice(id: Long): Flow<SmartDevice?> =
        iotDeviceDao.observeById(id).map { it?.toDomain() }

    override suspend fun getIotDevice(id: Long): SmartDevice? = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
        withContext(ioDispatcher) { iotDeviceDao.findById(id)?.toDomain() }
    }

    override suspend fun saveIotDevice(device: SmartDevice): Long = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
        withContext(ioDispatcher) { iotDeviceDao.saveIdempotent(IotDeviceEntity.fromDomain(device)) }
    } ?: -1L

    override suspend fun deleteIotDevice(id: Long): Boolean = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
        withContext(ioDispatcher) { iotDeviceDao.deleteById(id) > 0 }
    } == true

    override fun observeIotDeviceStates(): Flow<List<SmartDeviceState>> =
        iotStateDao.observeAll().map { it.map(IotDeviceStateEntity::toDomain) }

    override fun observeIotDeviceState(deviceId: Long): Flow<SmartDeviceState?> =
        iotStateDao.observeByDevice(deviceId).map { it?.toDomain() }

    override suspend fun getIotDeviceState(deviceId: Long): SmartDeviceState? = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
        withContext(ioDispatcher) { iotStateDao.findByDevice(deviceId)?.toDomain() }
    }

    override suspend fun saveIotDeviceState(state: SmartDeviceState) {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) { iotStateDao.upsert(IotDeviceStateEntity.fromDomain(state)) }
        }
    }

    override fun observeEnergySamples(deviceId: Long, fromMs: Long, toMs: Long): Flow<List<EnergySample>> =
        energySampleDao.observeRange(deviceId, fromMs, toMs).map { it.map(EnergySampleEntity::toDomain) }

    override suspend fun listEnergySamples(deviceId: Long): List<EnergySample> =
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) { energySampleDao.listForDevice(deviceId).map(EnergySampleEntity::toDomain) }
        } ?: emptyList()

    override suspend fun listEnergySamplesSince(fromMs: Long): List<EnergySample> =
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) { energySampleDao.listSince(fromMs).map(EnergySampleEntity::toDomain) }
        } ?: emptyList()

    override suspend fun recordEnergySample(sample: EnergySample): Boolean =
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) { energySampleDao.insertIgnore(EnergySampleEntity.fromDomain(sample)) > 0L }
        } == true

    override suspend fun clearEnergyForDevice(deviceId: Long) {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                energySampleDao.clearForDevice(deviceId)
                energyAggregateDao.clearForDevice(deviceId)
            }
        }
    }

    override suspend fun countEnergySamples(deviceId: Long): Int =
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) { energySampleDao.countForDevice(deviceId) }
        } ?: 0

    override fun observeEnergyAggregates(deviceId: Long, period: EnergyPeriod): Flow<List<EnergyAggregate>> =
        energyAggregateDao.observeForDevice(deviceId, period.name).map { it.map(EnergyAggregateEntity::toDomain) }

    override suspend fun saveEnergyAggregates(aggregates: List<EnergyAggregate>) {
        if (aggregates.isEmpty()) return
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) {
                energyAggregateDao.upsertAll(aggregates.map(EnergyAggregateEntity::fromDomain))
            }
        }
    }

    override fun observeAutomationRules(): Flow<List<AutomationRule>> =
        automationRuleDao.observeAll().map { it.map(AutomationRuleEntity::toDomain) }

    override suspend fun listAutomationRules(): List<AutomationRule> =
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) { automationRuleDao.listAll().map(AutomationRuleEntity::toDomain) }
        } ?: emptyList()

    override suspend fun getAutomationRule(id: Long): AutomationRule? =
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) { automationRuleDao.findById(id)?.toDomain() }
        }

    override suspend fun saveAutomationRule(rule: AutomationRule): Long =
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) { automationRuleDao.upsert(AutomationRuleEntity.fromDomain(rule)) }
        } ?: -1L

    override suspend fun deleteAutomationRule(id: Long): Boolean =
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) { automationRuleDao.deleteById(id) > 0 }
        } == true

    override fun observeScenes(): Flow<List<Scene>> =
        sceneDao.observeAll().map { it.map(SceneEntity::toDomain) }

    override suspend fun getScene(id: Long): Scene? = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
        withContext(ioDispatcher) { sceneDao.findById(id)?.toDomain() }
    }

    override suspend fun saveScene(scene: Scene): Long = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
        withContext(ioDispatcher) { sceneDao.upsert(SceneEntity.fromDomain(scene)) }
    } ?: -1L

    override suspend fun deleteScene(id: Long): Boolean = withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
        withContext(ioDispatcher) { sceneDao.deleteById(id) > 0 }
    } == true

    override fun observeExecutionLogs(limit: Int): Flow<List<ExecutionLog>> =
        executionLogDao.observeRecent(limit).map { it.map(ExecutionLogEntity::toDomain) }

    override suspend fun hasExecutionId(executionId: String): Boolean =
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) { executionLogDao.existsExecution(executionId) }
        } == true

    override suspend fun recordExecutionLog(log: ExecutionLog): Boolean =
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) { executionLogDao.insertIgnore(ExecutionLogEntity.fromDomain(log)) > 0L }
        } == true

    override suspend fun clearExecutionLogs() {
        withTimeoutOrNull(RemoteTimeouts.DATABASE_OPERATION_MS) {
            withContext(ioDispatcher) { executionLogDao.clearAll() }
        }
    }
}
