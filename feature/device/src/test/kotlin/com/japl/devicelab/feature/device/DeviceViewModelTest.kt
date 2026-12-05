package com.japl.devicelab.feature.device

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.japl.devicelab.domain.ConnectionState
import com.japl.devicelab.domain.FailureReason
import com.japl.devicelab.domain.PowerState
import com.japl.devicelab.testing.FakeSmartPlugRepository
import com.japl.devicelab.testing.MainDispatcherRule
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test

class DeviceViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeSmartPlugRepository()

    private fun viewModel() = DeviceViewModel(ADDRESS, repository)
    private val session get() = repository.sessions.single()

    @Test
    fun init_opensSessionAndConnects() = runTest {
        viewModel()
        assertEquals(ADDRESS, session.address)
        assertEquals(1, session.connectCalls)
    }

    @Test
    fun uiState_mirrorsSession() = runTest {
        val viewModel = viewModel()
        session.powerState.value = PowerState.ON
        assertEquals(
            DeviceUiState(address = ADDRESS, connection = ConnectionState.Connected, power = PowerState.ON),
            viewModel.uiState.value,
        )
    }

    @Test
    fun togglePower_writesOppositeState() = runTest {
        val viewModel = viewModel()
        viewModel.togglePower()
        assertEquals(listOf(PowerState.ON), session.powerWrites)
        assertEquals(PowerState.ON, viewModel.uiState.value.power)
    }

    @Test
    fun togglePower_whenNotConnected_doesNothing() = runTest {
        repository.nextConnectResult(ConnectionState.Failed(FailureReason.TIMEOUT))
        val viewModel = viewModel()
        viewModel.togglePower()
        assertTrue(session.powerWrites.isEmpty())
    }

    @Test
    fun togglePower_whenWriteFails_setsWriteFailed() = runTest {
        val viewModel = viewModel()
        session.setPowerResult = Result.failure(IllegalStateException("GATT error"))
        viewModel.togglePower()
        assertTrue(viewModel.uiState.value.writeFailed)
        assertEquals(PowerState.OFF, viewModel.uiState.value.power)
    }

    @Test
    fun retry_afterFailure_connectsAgain() = runTest {
        repository.nextConnectResult(ConnectionState.Failed(FailureReason.TIMEOUT))
        val viewModel = viewModel()
        session.connectResult = ConnectionState.Connected
        viewModel.retry()
        assertEquals(2, session.connectCalls)
        assertEquals(ConnectionState.Connected, viewModel.uiState.value.connection)
    }

    @Test
    fun clearingViewModel_closesSession() = runTest {
        val store = ViewModelStore()
        ViewModelProvider.create(store, viewModelFactory { initializer { viewModel() } })[DeviceViewModel::class]
        store.clear()
        assertTrue(session.closed)
    }

    @Test
    fun pause_disconnectsSession() = runTest {
        val viewModel = viewModel()
        viewModel.pause()
        assertEquals(1, session.disconnectCalls)
        assertEquals(ConnectionState.Disconnected, viewModel.uiState.value.connection)
    }

    @Test
    fun resume_afterPause_reconnects() = runTest {
        val viewModel = viewModel()
        viewModel.pause()
        viewModel.resume()
        assertEquals(2, session.connectCalls)
        assertEquals(ConnectionState.Connected, viewModel.uiState.value.connection)
    }

    @Test
    fun resume_whileConnected_doesNothing() = runTest {
        val viewModel = viewModel()
        viewModel.resume()
        assertEquals(1, session.connectCalls)
    }

    private companion object {
        const val ADDRESS = "AA:BB:CC:DD:EE:FF"
    }
}
