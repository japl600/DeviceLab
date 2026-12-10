package com.japl.devicelab.data

import com.japl.devicelab.ble.BleUnavailableException
import com.japl.devicelab.ble.GattClient
import com.japl.devicelab.ble.GattLinkState
import com.japl.devicelab.ble.GattTimeoutException
import com.japl.devicelab.domain.ConnectionState
import com.japl.devicelab.domain.FailureReason
import com.japl.devicelab.domain.PowerState
import com.japl.devicelab.domain.SmartPlugSession
import com.japl.devicelab.protocol.PowerStateCodec
import com.japl.devicelab.protocol.SmartPlugProfile
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

/**
 * A session with one plug. Each connection attempt gets a fresh [GattClient] from [gattFactory]: after a failure
 * (status 133 above all) Android recovers more reliably from a new BluetoothGatt than from reusing the old one.
 */
internal class BleSmartPlugSession(
    private val gattFactory: () -> GattClient,
    scope: CoroutineScope,
) : SmartPlugSession {

    // A child of the caller's scope, so close() stops this session's collectors without touching the caller.
    private val sessionScope = scope + SupervisorJob(scope.coroutineContext[Job])

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    override val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _powerState = MutableStateFlow<PowerState?>(null)
    override val powerState: StateFlow<PowerState?> = _powerState.asStateFlow()

    private var client: GattClient? = null
    private var clientJob: Job? = null

    override suspend fun connect() {
        releaseClient()
        val gatt = gattFactory()
        client = gatt
        _connectionState.value = ConnectionState.Connecting
        // Listen before enabling notifications, so the first change cannot slip past.
        clientJob = sessionScope.launch {
            launch { gatt.changes.collect { change -> onChange(change.uuid, change.value) } }
            launch { gatt.linkState.collect(::onLinkState) }
            launch { gatt.servicesChanged.collect { onServicesChanged(gatt) } }
        }
        try {
            gatt.connect()
            if (!gatt.hasCharacteristic(SmartPlugProfile.SERVICE, SmartPlugProfile.POWER_STATE)) {
                return fail(FailureReason.NOT_A_PLUG)
            }
            _powerState.value = PowerStateCodec.decode(gatt.read(SmartPlugProfile.SERVICE, SmartPlugProfile.POWER_STATE))
                ?.toPowerState()
            gatt.enableNotifications(SmartPlugProfile.SERVICE, SmartPlugProfile.POWER_STATE)
            if (client !== gatt) return
            _connectionState.value = ConnectionState.Connected
            // The link-state collector ignores drops while still Connecting, so check once more after the switch.
            onLinkState(gatt.linkState.value)
        } catch (e: CancellationException) {
            if (client === gatt) {
                releaseClient()
                _connectionState.value = ConnectionState.Disconnected
            }
            throw e
        } catch (e: Exception) {
            // disconnect() or close() already released this client: its failure is expected, not news.
            if (client === gatt) fail(e.toFailureReason())
        }
    }

    override suspend fun setPower(state: PowerState): Result<Unit> {
        val gatt = client
        if (gatt == null || _connectionState.value != ConnectionState.Connected) {
            return Result.failure(IllegalStateException("Not connected"))
        }
        return try {
            gatt.write(SmartPlugProfile.SERVICE, SmartPlugProfile.POWER_STATE, PowerStateCodec.encode(state == PowerState.ON))
            _powerState.value = state
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: GattTimeoutException) {
            // Its callback may still arrive later and be taken for the next operation's: drop this client.
            if (client === gatt) fail(FailureReason.TIMEOUT)
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override fun disconnect() {
        releaseClient()
        _connectionState.value = ConnectionState.Disconnected
    }

    override fun close() {
        releaseClient()
        sessionScope.cancel()
        _connectionState.value = ConnectionState.Disconnected
    }

    private fun onChange(uuid: java.util.UUID, value: ByteArray) {
        if (uuid != SmartPlugProfile.POWER_STATE) return
        // A malformed payload is ignored rather than shown as a state the plug cannot be in.
        PowerStateCodec.decode(value)?.let { _powerState.value = it.toPowerState() }
    }

    private fun onLinkState(state: GattLinkState) {
        if (_connectionState.value != ConnectionState.Connected) return
        when (state) {
            GattLinkState.DISCONNECTED -> fail(FailureReason.CONNECTION_LOST)
            GattLinkState.ADAPTER_OFF -> fail(FailureReason.BLUETOOTH_OFF)
            GattLinkState.CONNECTING, GattLinkState.CONNECTED -> Unit
        }
    }

    /**
     * The plug's GATT table changed under a live link. If the plug service is gone (the simulator stopped, or new
     * firmware dropped it) the plug is lost to us even though the link is up. If it is still there, its handles may
     * have moved: read the state again and re-subscribe.
     */
    private suspend fun onServicesChanged(gatt: GattClient) {
        if (_connectionState.value != ConnectionState.Connected) return
        try {
            gatt.discoverServices()
            if (!gatt.hasCharacteristic(SmartPlugProfile.SERVICE, SmartPlugProfile.POWER_STATE)) {
                if (client === gatt) fail(FailureReason.CONNECTION_LOST)
                return
            }
            PowerStateCodec.decode(gatt.read(SmartPlugProfile.SERVICE, SmartPlugProfile.POWER_STATE))
                ?.let { _powerState.value = it.toPowerState() }
            gatt.enableNotifications(SmartPlugProfile.SERVICE, SmartPlugProfile.POWER_STATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (client === gatt) fail(e.toFailureReason())
        }
    }

    private fun fail(reason: FailureReason) {
        releaseClient()
        _connectionState.value = ConnectionState.Failed(reason)
    }

    private fun releaseClient() {
        clientJob?.cancel()
        clientJob = null
        client?.close()
        client = null
    }

    private fun Boolean.toPowerState() = if (this) PowerState.ON else PowerState.OFF

    private fun Exception.toFailureReason() = when (this) {
        is BleUnavailableException -> FailureReason.BLUETOOTH_OFF
        is GattTimeoutException -> FailureReason.TIMEOUT
        else -> FailureReason.UNKNOWN
    }
}
