package com.japl.devicelab.testing

import com.japl.devicelab.domain.ConnectionState
import com.japl.devicelab.domain.PowerState
import com.japl.devicelab.domain.SmartPlugSession
import kotlinx.coroutines.flow.MutableStateFlow

class FakeSmartPlugSession(val address: String) : SmartPlugSession {
    /** Tests drive these directly to simulate what the plug does. */
    override val connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val powerState = MutableStateFlow<PowerState?>(null)

    /** The state [connect] ends in. */
    var connectResult: ConnectionState = ConnectionState.Connected

    /** The power state reported once [connect] succeeds. */
    var powerAfterConnect: PowerState? = PowerState.OFF

    var setPowerResult: Result<Unit> = Result.success(Unit)

    var connectCalls = 0
        private set
    val powerWrites = mutableListOf<PowerState>()
    var closed = false
        private set
    var disconnectCalls = 0
        private set

    override suspend fun connect() {
        connectCalls++
        connectionState.value = ConnectionState.Connecting
        connectionState.value = connectResult
        if (connectResult == ConnectionState.Connected) powerState.value = powerAfterConnect
    }

    override suspend fun setPower(state: PowerState): Result<Unit> {
        powerWrites += state
        return setPowerResult.onSuccess { powerState.value = state }
    }

    override fun disconnect() {
        disconnectCalls++
        connectionState.value = ConnectionState.Disconnected
    }

    override fun close() {
        closed = true
        connectionState.value = ConnectionState.Disconnected
    }
}
