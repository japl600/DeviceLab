package com.japl.devicelab.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.core.content.ContextCompat
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

/**
 * [GattClient] on top of BluetoothGatt. Every operation follows the same pattern: take the mutex, start the
 * operation, then suspend on a deferred that the matching BluetoothGattCallback method completes. The callbacks
 * arrive on a Binder thread, which is why [pending] is volatile.
 */
@SuppressLint("MissingPermission") // DeviceLab requests requiredBlePermissions() before opening a session.
class AndroidGattClient(
    private val context: Context,
    private val bluetoothManager: BluetoothManager,
    private val address: String,
    private val timeoutMs: Long = OPERATION_TIMEOUT_MS,
) : GattClient {

    private val mutex = Mutex()

    @Volatile private var gatt: BluetoothGatt? = null

    @Volatile private var pending: CompletableDeferred<ByteArray?>? = null

    private val _linkState = MutableStateFlow(GattLinkState.DISCONNECTED)
    override val linkState: StateFlow<GattLinkState> = _linkState.asStateFlow()

    private val _changes = MutableSharedFlow<CharacteristicChange>(extraBufferCapacity = 64)
    override val changes: Flow<CharacteristicChange> = _changes.asSharedFlow()

    // Several indications in a row need only one rediscovery: keep the latest.
    private val _servicesChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    override val servicesChanged: Flow<Unit> = _servicesChanged.asSharedFlow()

    private var watchingAdapter = false

    // Turning Bluetooth off takes the link down without any BluetoothGattCallback: the client would look connected
    // forever, and every operation would fail with DeadObjectException. Watch the adapter instead.
    private val adapterReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            if (state == BluetoothAdapter.STATE_TURNING_OFF || state == BluetoothAdapter.STATE_OFF) {
                _linkState.value = GattLinkState.ADAPTER_OFF
                pending?.completeExceptionally(BleUnavailableException())
            }
        }
    }

    override suspend fun connect() {
        val adapter = bluetoothManager.adapter?.takeIf { it.isEnabled } ?: throw BleUnavailableException()
        val device = adapter.getRemoteDevice(address)
        ContextCompat.registerReceiver(
            context,
            adapterReceiver,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        watchingAdapter = true
        runOperation("connect") {
            _linkState.value = GattLinkState.CONNECTING
            // autoConnect = false: connect now or fail fast. TRANSPORT_LE avoids dual-mode phones picking Classic.
            // Deprecated on the newest SDK, but its replacement does not exist on minSdk 26.
            @Suppress("DEPRECATION")
            gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            true
        }
    }

    // An operation like any other: onServicesDiscovered completes it, so it must not overlap a read or a write.
    override suspend fun discoverServices() {
        runOperation("discover services") { requireGatt().discoverServices() }
    }

    override fun hasCharacteristic(service: UUID, characteristic: UUID): Boolean =
        gatt?.getService(service)?.getCharacteristic(characteristic) != null

    override suspend fun read(service: UUID, characteristic: UUID): ByteArray {
        val target = characteristic(service, characteristic)
        return runOperation("read") { requireGatt().readCharacteristic(target) } ?: byteArrayOf()
    }

    override suspend fun write(service: UUID, characteristic: UUID, value: ByteArray) {
        val target = characteristic(service, characteristic)
        runOperation("write") {
            val gatt = requireGatt()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(target, value, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) ==
                    BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                target.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                @Suppress("DEPRECATION")
                target.value = value
                @Suppress("DEPRECATION")
                gatt.writeCharacteristic(target)
            }
        }
    }

    override suspend fun enableNotifications(service: UUID, characteristic: UUID) {
        val target = characteristic(service, characteristic)
        val cccd = target.getDescriptor(CLIENT_CHARACTERISTIC_CONFIG)
            ?: throw GattException(null, "$characteristic has no CCCD")
        // Local half: route this characteristic's notifications to our callback.
        if (!requireGatt().setCharacteristicNotification(target, true)) {
            throw GattException(null, "Could not enable notifications locally")
        }
        // Remote half: ask the peripheral to start sending them.
        val enable = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        runOperation("enable notifications") {
            val gatt = requireGatt()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(cccd, enable) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                cccd.value = enable
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(cccd)
            }
        }
    }

    override fun close() {
        if (watchingAdapter) {
            context.unregisterReceiver(adapterReceiver)
            watchingAdapter = false
        }
        // close(), not only disconnect(): each BluetoothGatt holds one of the few client slots the stack has.
        gatt?.let {
            it.disconnect()
            it.close()
        }
        gatt = null
        _linkState.value = GattLinkState.DISCONNECTED
        pending?.completeExceptionally(GattException(null, "Connection closed"))
    }

    /**
     * Runs one operation at a time. [start] returns false when Android refuses to start it (for example, because
     * the stack is busy); otherwise the result comes from the callback, or a [GattTimeoutException] after [timeoutMs].
     */
    private suspend fun runOperation(name: String, start: () -> Boolean): ByteArray? = mutex.withLock {
        val deferred = CompletableDeferred<ByteArray?>()
        pending = deferred
        try {
            withTimeout(timeoutMs) {
                if (!start()) throw GattException(null, "$name could not start")
                deferred.await()
            }
        } catch (e: TimeoutCancellationException) {
            throw GattTimeoutException(name)
        } finally {
            pending = null
        }
    }

    private fun requireGatt(): BluetoothGatt = gatt ?: throw GattException(null, "Not connected")

    private fun characteristic(service: UUID, characteristic: UUID): BluetoothGattCharacteristic =
        requireGatt().getService(service)?.getCharacteristic(characteristic)
            ?: throw GattException(null, "Characteristic $characteristic not found")

    private fun complete(status: Int, value: ByteArray?) {
        if (status == BluetoothGatt.GATT_SUCCESS) {
            pending?.complete(value)
        } else {
            pending?.completeExceptionally(GattException(status, "GATT status $status"))
        }
    }

    private val callback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_CONNECTED) {
                // Connected is not usable yet: the GATT table must be discovered first. connect() completes there.
                if (!gatt.discoverServices()) {
                    pending?.completeExceptionally(GattException(null, "Service discovery could not start"))
                }
                return
            }
            // Status 133 (GATT_ERROR) lands here too: the classic "connection failed" from the Android stack.
            _linkState.value = GattLinkState.DISCONNECTED
            pending?.completeExceptionally(GattException(status, "Disconnected with status $status"))
        }

        // Android 12+. A peripheral that removes its service may keep the link up (another app on it can hold the
        // same connection), so this, not a disconnection, is how the central learns the service is gone.
        override fun onServiceChanged(gatt: BluetoothGatt) {
            _servicesChanged.tryEmit(Unit)
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) _linkState.value = GattLinkState.CONNECTED
            complete(status, null)
        }

        // Android 13+ passes the value as a parameter; older versions only through characteristic.value.
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) = complete(status, value)

        @Deprecated("Used below Android 13")
        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            @Suppress("DEPRECATION")
            complete(status, characteristic.value)
        }

        override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) =
            complete(status, null)

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) =
            complete(status, null)

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            _changes.tryEmit(CharacteristicChange(characteristic.uuid, value))
        }

        @Deprecated("Used below Android 13")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return
            @Suppress("DEPRECATION")
            _changes.tryEmit(CharacteristicChange(characteristic.uuid, characteristic.value))
        }
    }

    companion object {
        const val OPERATION_TIMEOUT_MS = 5_000L

        private val CLIENT_CHARACTERISTIC_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
