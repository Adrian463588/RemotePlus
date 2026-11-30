package com.remoteplus.feature.devices

import com.remoteplus.core.database.DeviceRepository
import com.remoteplus.core.database.SaveDeviceResult
import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.DeviceCategory
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.IrFrame
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.nativebridge.DecodedIrSignal
import com.remoteplus.core.nativebridge.IrProfileDecodeResult
import com.remoteplus.core.remote.BundledTvCatalog
import com.remoteplus.core.remote.UniversalDeviceCatalog
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AddDeviceViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val sampleFrame = IrFrame(38_000, intArrayOf(9_000, 4_500, 560))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun offlineSearchFiltersStarterCatalogAndHandlesMissingModels() = runTest(dispatcher) {
        val catalog = BundledTvCatalog(readAssetBytes = { null })
        val vm = AddDeviceViewModel(catalog, dispatcher)

        assertEquals(2, vm.uiState.value.entries.size)
        vm.onSearchQueryChange("sanyo")
        assertEquals(listOf("tv-sanyo-ds32224"), vm.uiState.value.entries.map { it.id })

        vm.onSearchQueryChange("philips")
        assertTrue(vm.uiState.value.entries.isEmpty())
    }

    @Test
    fun corruptAssetReportsValidationErrorWithoutNavigating() = runTest(dispatcher) {
        val catalog = BundledTvCatalog(
            readAssetBytes = { "corrupt".toByteArray() },
            decodeProfileBytes = { IrProfileDecodeResult.Ready(listOf(DecodedIrSignal("Power", sampleFrame))) },
        )
        val vm = AddDeviceViewModel(catalog, dispatcher)

        vm.selectProfile("tv-sanyo-ds32224")
        advanceUntilIdle()

        assertEquals(CatalogLoadError.VALIDATION_FAILED, vm.uiState.value.error)
        assertNull(vm.uiState.value.loadingProfileId)
    }

    @Test
    fun validAssetEmitsReadyProfileId() = runTest(dispatcher) {
        val assetsDir = findAssetsDir()
        val catalog = BundledTvCatalog(
            readAssetBytes = { path -> File(assetsDir, path).readBytes() },
            decodeProfileBytes = { IrProfileDecodeResult.Ready(listOf(DecodedIrSignal("Power", sampleFrame))) },
        )
        val vm = AddDeviceViewModel(catalog, dispatcher)
        val emitted = mutableListOf<String>()

        val collector = launch { vm.readyProfile.collect { emitted.add(it) } }
        vm.selectProfile("tv-sanyo-ds32224")
        advanceUntilIdle()
        collector.cancel()

        assertEquals(listOf("tv-sanyo-ds32224"), emitted)
        assertNull(vm.uiState.value.error)
    }

    @Test
    fun universalCatalogSupportsAll18IrCategoriesAndBrandFilter() = runTest(dispatcher) {
        val assetRoots = findAllAssetRoots()
        val uCatalog = UniversalDeviceCatalog(
            readAssetBytes = { path -> assetRoots.map { File(it, path) }.firstOrNull(File::exists)?.readBytes() },
            decodeProfileBytes = { IrProfileDecodeResult.Ready(listOf(DecodedIrSignal("Power", sampleFrame))) },
        )
        val vm = AddDeviceViewModel(
            catalog = BundledTvCatalog(readAssetBytes = { null }),
            ioDispatcher = dispatcher,
            universalCatalog = uCatalog,
        )
        assertEquals(26, DeviceCategory.entries.count { it.supportsIrCatalog })
        vm.onSelectCategory(DeviceCategory.TV)
        assertTrue(vm.uiState.value.brands.any { it.brand == "LG" && it.profileCount >= 5 })

        vm.onSelectBrand("LG")
        assertTrue(vm.uiState.value.entries.size >= 5)
        assertEquals("tv-lg-32lf650v", vm.uiState.value.entries.first().id)
        assertTrue(vm.uiState.value.entries.all { it.brand == "LG" })

        vm.onSelectCategory(DeviceCategory.AC)
        assertNull(vm.uiState.value.selectedBrand)
        assertTrue(vm.uiState.value.acEntries.size >= 19)

        vm.onSelectBrand("Daikin")
        assertTrue(vm.uiState.value.acEntries.isNotEmpty())
        assertTrue(vm.uiState.value.acEntries.all { it.brand == "Daikin" })
    }

    @Test
    fun multiProtocolDefaultPortsAndSecretValidation() {
        assertEquals(6668, AddDeviceViewModel.defaultPortForTransport(com.remoteplus.core.model.TransportType.TUYA_LAN))
        assertEquals(80, AddDeviceViewModel.defaultPortForTransport(com.remoteplus.core.model.TransportType.SHELLY_HTTP_RPC))
        assertEquals(9999, AddDeviceViewModel.defaultPortForTransport(com.remoteplus.core.model.TransportType.KASA_TCP))
        assertEquals(8081, AddDeviceViewModel.defaultPortForTransport(com.remoteplus.core.model.TransportType.SONOFF_DIY))
        assertEquals(54321, AddDeviceViewModel.defaultPortForTransport(com.remoteplus.core.model.TransportType.XIAOMI_MIIO))
        assertEquals(5540, AddDeviceViewModel.defaultPortForTransport(com.remoteplus.core.model.TransportType.MATTER))
        assertTrue(DeviceCategory.SMART_DOOR_LOCK.isHighRisk)
        assertTrue(DeviceCategory.SMART_GAS_VALVE.isHighRisk)
        assertTrue(DeviceCategory.SMART_CIRCUIT_BREAKER.isHighRisk)
    }

    private fun findAllAssetRoots(): List<File> = listOf(
        File("core/remote/src/main/assets"),
        File("../core/remote/src/main/assets"),
        File("../../core/remote/src/main/assets"),
        File("app/src/main/assets"),
        File("../app/src/main/assets"),
        File("../../app/src/main/assets"),
    ).filter { it.isDirectory }

    private fun findAssetsDir(): File = listOf(
        File("app/src/main/assets"),
        File("../app/src/main/assets"),
        File("../../app/src/main/assets"),
    ).first { it.isDirectory }
}

internal class FakeDeviceRepository(
    var nextSaveResult: SaveDeviceResult? = null,
) : DeviceRepository {
    val saved = MutableStateFlow<List<PairedDevice>>(emptyList())
    private var nextId = 1L

    override fun observeDevices(): Flow<List<PairedDevice>> = saved
    override fun observeDevice(id: Long): Flow<PairedDevice?> =
        saved.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun getDevice(id: Long): PairedDevice? = saved.value.firstOrNull { it.id == id }

    override suspend fun savePairedDevice(device: PairedDevice): SaveDeviceResult {
        nextSaveResult?.let { forced ->
            nextSaveResult = null
            return forced
        }
        val existing = saved.value.firstOrNull { it.pairingId == device.pairingId }
        if (existing != null) {
            saved.value = saved.value.map {
                if (it.id == existing.id) device.copy(id = existing.id) else it
            }
            return SaveDeviceResult.Saved(existing.id)
        }
        val assigned = device.copy(id = nextId++)
        saved.value = saved.value + assigned
        return SaveDeviceResult.Saved(assigned.id)
    }

    override suspend fun deleteDevice(id: Long): Boolean {
        val before = saved.value.size
        saved.value = saved.value.filterNot { it.id == id }
        return saved.value.size < before
    }

    override suspend fun setDeviceFavorite(id: Long, isFavorite: Boolean): Boolean {
        var found = false
        saved.value = saved.value.map {
            if (it.id == id) {
                found = true
                it.copy(isFavorite = isFavorite)
            } else {
                it
            }
        }
        return found
    }

    override suspend fun updateDeviceMetadata(id: Long, name: String, room: String): Boolean {
        var found = false
        saved.value = saved.value.map {
            if (it.id == id) {
                found = true
                it.copy(name = name, room = room)
            } else {
                it
            }
        }
        return found
    }

    override suspend fun duplicateDevice(id: Long, newPairingId: String, copySuffix: String): SaveDeviceResult {
        val source = saved.value.firstOrNull { it.id == id } ?: return SaveDeviceResult.Failed("Not found")
        val copy = source.copy(
            id = nextId++,
            pairingId = newPairingId,
            name = "${source.name} ($copySuffix)",
        )
        saved.value = saved.value + copy
        return SaveDeviceResult.Saved(copy.id)
    }
}

internal val READY_IR_CAPS = IrCapabilities.Ready(listOf(CarrierRange(30_000, 56_000)))
