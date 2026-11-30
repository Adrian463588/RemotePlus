package com.remoteplus.feature.devices

import com.remoteplus.core.model.CarrierRange
import com.remoteplus.core.model.IrCapabilities
import com.remoteplus.core.model.PairedDevice
import com.remoteplus.core.nativebridge.NativeBridgeStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DevicesHomeViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun filtersByRoomAndQueryAndDeletesWithConfirmation() = runTest(dispatcher) {
        val repo = FakeDeviceRepository()
        val tv1 = PairedDevice(1L, "p1", "tv-sanyo-ds32224", "Sanyo", "DS32224", "Bedroom TV", "Bedroom", 1L)
        val tv2 = PairedDevice(2L, "p2", "tv-continental-edison-celd55sqldv24b6", "Continental Edison", "CELD55SQLDV24B6", "Main TV", "Living Room", 2L)
        repo.saved.value = listOf(tv1, tv2)

        val vm = DevicesHomeViewModel(
            detectInfrared = { IrCapabilities.Ready(listOf(CarrierRange(30_000, 56_000))) },
            checkNativeBridge = { NativeBridgeStatus.Ready(1) },
            repository = repo,
            infraredWorker = dispatcher,
            nativeWorker = dispatcher,
        )
        val collector = launch { vm.uiState.collect() }
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.filteredDevices.size)
        vm.onSelectRoom("Bedroom")
        runCurrent()
        assertEquals(listOf(tv1), vm.uiState.value.filteredDevices)

        vm.clearFilters()
        vm.onSearchQueryChange("continental")
        runCurrent()
        assertEquals(listOf(tv2), vm.uiState.value.filteredDevices)

        vm.requestDelete(tv2)
        runCurrent()
        assertEquals(tv2, vm.uiState.value.pendingDelete)
        vm.confirmDelete()
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingDelete)
        assertEquals(listOf(tv1), vm.uiState.value.allDevices)

        collector.cancel()
    }

    @Test
    fun duplicatesDeviceAndTogglesFavorite() = runTest(dispatcher) {
        val repo = FakeDeviceRepository()
        val ac = PairedDevice(1L, "p1", "ac-lg-standard-28", "LG", "Dual Inverter", "LG AC", "Living Room", 1L)
        repo.saved.value = listOf(ac)

        val vm = DevicesHomeViewModel(
            detectInfrared = { IrCapabilities.Ready(listOf(CarrierRange(30_000, 56_000))) },
            checkNativeBridge = { NativeBridgeStatus.Ready(1) },
            repository = repo,
            infraredWorker = dispatcher,
            nativeWorker = dispatcher,
        )
        val collector = launch { vm.uiState.collect() }
        advanceUntilIdle()

        vm.toggleFavorite(ac)
        advanceUntilIdle()
        assertEquals(true, vm.uiState.value.allDevices.single().isFavorite)

        vm.duplicateDevice(vm.uiState.value.allDevices.single())
        advanceUntilIdle()
        assertEquals(2, vm.uiState.value.allDevices.size)
        assertEquals("LG AC (Copy)", vm.uiState.value.allDevices.last().name)

        collector.cancel()
    }

    @Test
    fun onDeviceSavedResetsStaleFiltersSoNewDeviceShowsImmediately() = runTest(dispatcher) {
        val repo = FakeDeviceRepository()
        val oldTv = PairedDevice(1L, "p1", "tv-sony-bravia", "Sony", "Bravia", "Living TV", "Living Room", 1L, isFavorite = true)
        repo.saved.value = listOf(oldTv)

        val vm = DevicesHomeViewModel(
            detectInfrared = { IrCapabilities.Ready(listOf(CarrierRange(30_000, 56_000))) },
            checkNativeBridge = { NativeBridgeStatus.Ready(1) },
            repository = repo,
            infraredWorker = dispatcher,
            nativeWorker = dispatcher,
        )
        val collector = launch { vm.uiState.collect() }
        advanceUntilIdle()

        vm.selectHomeTab(HomeTab.FAVORITES)
        vm.onSelectRoom("Living Room")
        vm.onSearchQueryChange("Sony")
        runCurrent()
        assertEquals(listOf(oldTv), vm.uiState.value.filteredDevices)

        val newAc = PairedDevice(2L, "p2", "ac-lg-standard-28", "LG", "Split AC", "LG Bedroom", "Bedroom", 2L, isFavorite = false)
        repo.saved.value = listOf(oldTv, newAc)
        runCurrent()
        assertEquals(listOf(oldTv), vm.uiState.value.filteredDevices)

        vm.onDeviceSaved()
        runCurrent()
        assertEquals(HomeTab.ALL, vm.uiState.value.selectedHomeTab)
        assertNull(vm.uiState.value.selectedRoom)
        assertEquals("", vm.uiState.value.searchQuery)
        assertEquals(listOf(oldTv, newAc), vm.uiState.value.filteredDevices)

        collector.cancel()
    }
}
