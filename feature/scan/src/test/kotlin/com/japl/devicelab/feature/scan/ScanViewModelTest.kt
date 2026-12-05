package com.japl.devicelab.feature.scan

import com.japl.devicelab.domain.BluetoothUnavailableException
import com.japl.devicelab.domain.NearbyPlug
import com.japl.devicelab.domain.ObserveNearbyPlugsUseCase
import com.japl.devicelab.domain.ScanFailedException
import com.japl.devicelab.testing.FakeSmartPlugRepository
import com.japl.devicelab.testing.MainDispatcherRule
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScanViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeSmartPlugRepository()
    private val viewModel = ScanViewModel(ObserveNearbyPlugsUseCase(repository))
    private val plug = NearbyPlug(address = "AA", name = "Plug", rssi = -60)

    private fun test(block: suspend kotlinx.coroutines.test.TestScope.() -> Unit) =
        runTest(mainDispatcherRule.dispatcher, testBody = block)

    @Test
    fun startScan_collectsPlugs() = test {
        viewModel.startScan()
        repository.plugs.emit(plug)
        assertTrue(viewModel.uiState.value.isScanning)
        assertEquals(listOf(plug), viewModel.uiState.value.plugs)
    }

    @Test
    fun startScan_stopsAfterScanDuration() = test {
        viewModel.startScan()
        advanceTimeBy(ScanViewModel.SCAN_DURATION_MS + 1)
        assertFalse(viewModel.uiState.value.isScanning)
    }

    @Test
    fun startScan_whenBluetoothOff_showsBluetoothOffMessage() = test {
        repository.scanError = BluetoothUnavailableException()
        viewModel.startScan()
        assertEquals(ScanMessage.BLUETOOTH_OFF, viewModel.uiState.value.message)
        assertFalse(viewModel.uiState.value.isScanning)
    }

    @Test
    fun startScan_whenScanFails_showsScanFailed() = test {
        repository.scanError = ScanFailedException(code = 2)
        viewModel.startScan()
        assertEquals(ScanMessage.SCAN_FAILED, viewModel.uiState.value.message)
    }

    @Test
    fun onPermissionsDenied_showsMessageAndDoesNotScan() = test {
        viewModel.onPermissionsDenied()
        assertEquals(ScanMessage.PERMISSIONS_DENIED, viewModel.uiState.value.message)
        assertEquals(0, repository.scanSubscriptions)
    }

    @Test
    fun startScanTwice_subscribesOnce() = test {
        viewModel.startScan()
        viewModel.startScan()
        assertEquals(1, repository.scanSubscriptions)
    }

    @Test
    fun startScan_clearsPreviousMessage() = test {
        viewModel.onPermissionsDenied()
        viewModel.startScan()
        assertNull(viewModel.uiState.value.message)
    }

    @Test
    fun stopScan_stopsScanning() = test {
        viewModel.startScan()
        viewModel.stopScan()
        assertFalse(viewModel.uiState.value.isScanning)
    }
}
