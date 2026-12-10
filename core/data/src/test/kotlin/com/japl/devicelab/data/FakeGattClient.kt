package com.japl.devicelab.data

import com.japl.devicelab.ble.CharacteristicChange
import com.japl.devicelab.ble.GattClient
import com.japl.devicelab.ble.GattException
import com.japl.devicelab.ble.GattLinkState
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/** Scripted stand-in for a GATT connection to a plug. */
class FakeGattClient : GattClient {
    override val linkState = MutableStateFlow(GattLinkState.DISCONNECTED)
    override val changes = MutableSharedFlow<CharacteristicChange>()
    override val servicesChanged = MutableSharedFlow<Unit>()

    var connectError: Throwable? = null
    var hasPlugService = true
    var powerValue = byteArrayOf(0)
    var writeError: Throwable? = null

    /** When set, connect() suspends until it completes; close() fails it, like the real client does. */
    var connectGate: CompletableDeferred<Unit>? = null

    /** Simulates the link dropping right after notifications are enabled, before the session reports Connected. */
    var dropLinkOnEnableNotifications = false

    var discoveries = 0
        private set

    /** Simulates Bluetooth being turned off right after notifications are enabled. */
    var turnBluetoothOffOnEnableNotifications = false

    val writes = mutableListOf<Pair<UUID, ByteArray>>()
    val notificationsEnabled = mutableListOf<UUID>()
    var closed = false
        private set

    override suspend fun connect() {
        linkState.value = GattLinkState.CONNECTING
        connectError?.let {
            linkState.value = GattLinkState.DISCONNECTED
            throw it
        }
        connectGate?.await()
        linkState.value = GattLinkState.CONNECTED
    }

    override suspend fun discoverServices() {
        discoveries++
    }

    override fun hasCharacteristic(service: UUID, characteristic: UUID) = hasPlugService

    override suspend fun read(service: UUID, characteristic: UUID): ByteArray = powerValue

    override suspend fun write(service: UUID, characteristic: UUID, value: ByteArray) {
        writeError?.let { throw it }
        writes += characteristic to value
    }

    override suspend fun enableNotifications(service: UUID, characteristic: UUID) {
        notificationsEnabled += characteristic
        if (dropLinkOnEnableNotifications) linkState.value = GattLinkState.DISCONNECTED
        if (turnBluetoothOffOnEnableNotifications) linkState.value = GattLinkState.ADAPTER_OFF
    }

    override fun close() {
        closed = true
        connectGate?.completeExceptionally(GattException(null, "Connection closed"))
        linkState.value = GattLinkState.DISCONNECTED
    }

    companion object {
        fun failure(status: Int) = GattException(status, "GATT error $status")
    }
}
