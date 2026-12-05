package com.japl.devicelab.domain

import kotlinx.coroutines.flow.StateFlow

/** A connection to one plug. Call [close] when done: Android allows only a few open GATT clients. */
interface SmartPlugSession {
    val connectionState: StateFlow<ConnectionState>

    /** Null until the first read after connecting. */
    val powerState: StateFlow<PowerState?>

    /** Connects, reads the power state and subscribes to its changes. Never throws: failures land in [connectionState]. */
    suspend fun connect()

    suspend fun setPower(state: PowerState): Result<Unit>

    /** Drops the connection but keeps the session usable: [connect] can be called again. */
    fun disconnect()

    /** Releases the session for good. */
    fun close()
}
