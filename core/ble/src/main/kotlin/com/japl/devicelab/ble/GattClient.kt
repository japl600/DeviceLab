package com.japl.devicelab.ble

import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** ADAPTER_OFF: the phone's Bluetooth was turned off, which takes every link down. */
enum class GattLinkState { CONNECTING, CONNECTED, DISCONNECTED, ADAPTER_OFF }

/** A notification from the peripheral: the characteristic and its new value. */
class CharacteristicChange(val uuid: UUID, val value: ByteArray)

/**
 * One GATT connection as suspend functions. Operations run one at a time: Android's GATT client silently drops an
 * operation started while another one is still waiting for its callback.
 */
interface GattClient {
    val linkState: StateFlow<GattLinkState>
    val changes: Flow<CharacteristicChange>

    /**
     * The peripheral's GATT table changed (a Service Changed indication): services may have been added or removed,
     * and characteristics found before are stale. The link itself may still be up.
     */
    val servicesChanged: Flow<Unit>

    /** Connects and discovers services. Throws [GattException] (including [GattTimeoutException]) or [BleUnavailableException]. */
    suspend fun connect()

    /** Discovers services again, after [servicesChanged]. */
    suspend fun discoverServices()

    fun hasCharacteristic(service: UUID, characteristic: UUID): Boolean

    suspend fun read(service: UUID, characteristic: UUID): ByteArray

    /** A write with response: returns once the peripheral has acknowledged it. */
    suspend fun write(service: UUID, characteristic: UUID, value: ByteArray)

    /** Turns notifications on locally and writes the CCCD so the peripheral starts sending them. */
    suspend fun enableNotifications(service: UUID, characteristic: UUID)

    /** Disconnects and releases the connection. The client cannot be reused afterwards. */
    fun close()
}

fun interface GattClientFactory {
    fun create(address: String): GattClient
}
