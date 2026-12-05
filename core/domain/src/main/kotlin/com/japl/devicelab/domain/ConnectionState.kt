package com.japl.devicelab.domain

enum class FailureReason { BLUETOOTH_OFF, NOT_A_PLUG, TIMEOUT, CONNECTION_LOST, UNKNOWN }

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data object Connected : ConnectionState
    data class Failed(val reason: FailureReason) : ConnectionState
}
