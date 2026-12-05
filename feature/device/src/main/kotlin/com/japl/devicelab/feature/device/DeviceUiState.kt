package com.japl.devicelab.feature.device

import com.japl.devicelab.domain.ConnectionState
import com.japl.devicelab.domain.PowerState

data class DeviceUiState(
    val address: String,
    val connection: ConnectionState = ConnectionState.Disconnected,
    val power: PowerState? = null,
    val isWriting: Boolean = false,
    val writeFailed: Boolean = false,
)
