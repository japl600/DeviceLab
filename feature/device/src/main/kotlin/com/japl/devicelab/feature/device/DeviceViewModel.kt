package com.japl.devicelab.feature.device

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.japl.devicelab.domain.ConnectionState
import com.japl.devicelab.domain.PowerState
import com.japl.devicelab.domain.SmartPlugRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Owns the session with one plug for as long as the screen lives; the address comes from navigation. */
class DeviceViewModel @AssistedInject constructor(
    @Assisted private val address: String,
    repository: SmartPlugRepository,
) : ViewModel() {

    private val session = repository.openSession(address)
    private val isWriting = MutableStateFlow(false)
    private val writeFailed = MutableStateFlow(false)

    val uiState: StateFlow<DeviceUiState> = combine(
        session.connectionState,
        session.powerState,
        isWriting,
        writeFailed,
    ) { connection, power, writing, failed ->
        DeviceUiState(address, connection, power, writing, failed)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, DeviceUiState(address))

    init {
        connect()
    }

    fun retry() {
        val state = session.connectionState.value
        if (state is ConnectionState.Failed || state == ConnectionState.Disconnected) connect()
    }

    /** The screen left the foreground: give the connection back (the design keeps BLE links only in the foreground). */
    fun pause() = session.disconnect()

    /** The screen came back: reconnect if [pause] dropped the link. A failure waits for the user's Retry. */
    fun resume() {
        if (session.connectionState.value == ConnectionState.Disconnected) connect()
    }

    fun togglePower() {
        val power = session.powerState.value ?: return
        if (session.connectionState.value != ConnectionState.Connected || isWriting.value) return
        viewModelScope.launch {
            isWriting.value = true
            writeFailed.value = false
            val result = session.setPower(if (power == PowerState.ON) PowerState.OFF else PowerState.ON)
            writeFailed.value = result.isFailure
            isWriting.value = false
        }
    }

    private fun connect() {
        viewModelScope.launch { session.connect() }
    }

    // Leaving the screen must release the GATT client: the stack only has a few of them.
    override fun onCleared() = session.close()

    @AssistedFactory
    interface Factory {
        fun create(address: String): DeviceViewModel
    }
}
