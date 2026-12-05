package com.japl.devicelab.simulator

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.ParcelUuid
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.japl.devicelab.protocol.PowerStateCodec
import com.japl.devicelab.protocol.SmartPlugProfile

/**
 * Turns the phone into a BLE smart plug: a GATT server with the Smart Plug service plus a connectable advertisement.
 * Every request is delegated to [PlugPeripheral]; this class only speaks to the Android Bluetooth stack.
 */
@SuppressLint("MissingPermission") // Permissions are checked in hasBluetoothPermissions() before any Bluetooth call.
class SimulatorService : Service() {

    private val lock = Any()
    private val peripheral = PlugPeripheral()
    private val connected = mutableMapOf<String, BluetoothDevice>()

    private var gattServer: BluetoothGattServer? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var powerCharacteristic: BluetoothGattCharacteristic? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start()
            ACTION_STOP -> stopSelf()
            ACTION_TOGGLE_POWER -> togglePower()
        }
        return START_NOT_STICKY
    }

    private fun start() {
        // Must run within seconds of startForegroundService(), before touching Bluetooth.
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0,
        )
        if (gattServer != null) return

        val manager = getSystemService(BluetoothManager::class.java)
        val adapter = manager?.adapter
        when {
            !hasBluetoothPermissions() -> return fail("Missing Bluetooth permissions")
            adapter == null || !adapter.isEnabled -> return fail("Bluetooth is off")
        }

        val characteristic = BluetoothGattCharacteristic(
            SmartPlugProfile.POWER_STATE,
            BluetoothGattCharacteristic.PROPERTY_READ or
                BluetoothGattCharacteristic.PROPERTY_WRITE or
                BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ or BluetoothGattCharacteristic.PERMISSION_WRITE,
        ).apply {
            addDescriptor(
                BluetoothGattDescriptor(
                    SmartPlugProfile.CLIENT_CHARACTERISTIC_CONFIG,
                    BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE,
                ),
            )
        }
        powerCharacteristic = characteristic

        val service = BluetoothGattService(SmartPlugProfile.SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        service.addCharacteristic(characteristic)

        val server = manager.openGattServer(this, gattCallback) ?: return fail("Could not open the GATT server")
        gattServer = server
        advertiser = adapter.bluetoothLeAdvertiser
        // Advertising starts in onServiceAdded, once the service actually exists.
        server.addService(service)
    }

    private fun startAdvertising() {
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setConnectable(true)
            .build()
        // A 128-bit UUID takes 18 of the 31 advertising bytes, so the name goes in the scan response.
        val data = AdvertiseData.Builder()
            .addServiceUuid(ParcelUuid(SmartPlugProfile.SERVICE))
            .build()
        val scanResponse = AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .build()
        advertiser?.startAdvertising(settings, data, scanResponse, advertiseCallback)
            ?: fail("This phone cannot advertise over BLE")
    }

    private fun togglePower() {
        if (gattServer == null) return
        val toNotify = synchronized(lock) { peripheral.toggleLocally() }
        SimulatorState.update { it.copy(isOn = peripheral.isOn) }
        SimulatorState.log("Button pressed: power ${onOff(peripheral.isOn)}")
        notify(toNotify)
    }

    private fun notify(devices: Set<String>) {
        val server = gattServer ?: return
        val characteristic = powerCharacteristic ?: return
        val value = PowerStateCodec.encode(peripheral.isOn)
        devices.mapNotNull { connected[it] }.forEach { device ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                server.notifyCharacteristicChanged(device, characteristic, false, value)
            } else {
                @Suppress("DEPRECATION")
                characteristic.value = value
                @Suppress("DEPRECATION")
                server.notifyCharacteristicChanged(device, characteristic, false)
            }
            SimulatorState.log("Notified ${device.address}: ${onOff(peripheral.isOn)}")
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            SimulatorState.update { it.copy(running = true, isOn = peripheral.isOn) }
            SimulatorState.log("Advertising started")
        }

        override fun onStartFailure(errorCode: Int) = fail("Advertising failed with code $errorCode")
    }

    private val gattCallback = object : BluetoothGattServerCallback() {

        override fun onServiceAdded(status: Int, service: BluetoothGattService) {
            if (status == BluetoothGatt.GATT_SUCCESS) startAdvertising() else fail("Adding the service failed: $status")
        }

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            synchronized(lock) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    connected[device.address] = device
                } else {
                    connected.remove(device.address)
                    peripheral.onDisconnected(device.address)
                }
            }
            val connectedNow = newState == BluetoothProfile.STATE_CONNECTED
            SimulatorState.update { it.copy(connectedDevices = connected.size) }
            SimulatorState.log("${device.address} ${if (connectedNow) "connected" else "disconnected"} (status $status)")
        }

        override fun onCharacteristicReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic,
        ) {
            val value = synchronized(lock) { peripheral.readPower(offset) }
            gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
            SimulatorState.log("${device.address} read power: ${onOff(peripheral.isOn)}")
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray,
        ) {
            if (preparedWrite) {
                if (responseNeeded) gattServer?.sendResponse(device, requestId, GATT_REQUEST_NOT_SUPPORTED, offset, null)
                return
            }
            val result = synchronized(lock) { peripheral.writePower(device.address, value) }
            when (result) {
                is WriteResult.Accepted -> {
                    if (responseNeeded) gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
                    SimulatorState.update { it.copy(isOn = peripheral.isOn) }
                    SimulatorState.log("${device.address} wrote power: ${onOff(peripheral.isOn)}")
                    notify(result.notify)
                }
                is WriteResult.Rejected -> {
                    if (responseNeeded) gattServer?.sendResponse(device, requestId, result.status, offset, null)
                    SimulatorState.log("${device.address} write rejected (0x%02X): %s".format(result.status, value.toHex()))
                }
            }
        }

        override fun onDescriptorReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            descriptor: BluetoothGattDescriptor,
        ) {
            val subscribed = synchronized(lock) { device.address in peripheral.subscribers }
            val value = if (subscribed) {
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            } else {
                BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE
            }
            gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray,
        ) {
            val accepted = synchronized(lock) { peripheral.setSubscription(device.address, value) }
            val status = if (accepted) BluetoothGatt.GATT_SUCCESS else PlugPeripheral.VALUE_NOT_ALLOWED
            if (responseNeeded) gattServer?.sendResponse(device, requestId, status, offset, null)
            SimulatorState.log("${device.address} notifications ${if (value.firstOrNull() == 1.toByte()) "on" else "off"}")
        }
    }

    override fun onDestroy() {
        if (hasBluetoothPermissions()) {
            advertiser?.stopAdvertising(advertiseCallback)
            // Drop the centrals explicitly: closing the server alone may leave their links up until a supervision timeout.
            gattServer?.let { server -> connected.values.toList().forEach(server::cancelConnection) }
            gattServer?.close()
        }
        gattServer = null
        advertiser = null
        connected.clear()
        SimulatorState.update { it.copy(running = false, connectedDevices = 0) }
        SimulatorState.log("Stopped")
        super.onDestroy()
    }

    private fun fail(message: String) {
        SimulatorState.log(message)
        stopSelf()
    }

    private fun hasBluetoothPermissions(): Boolean = requiredPermissions(Build.VERSION.SDK_INT).all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW),
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_text))
            .setOngoing(true)
            .build()
    }

    companion object {
        const val ACTION_START = "com.japl.devicelab.simulator.START"
        const val ACTION_STOP = "com.japl.devicelab.simulator.STOP"
        const val ACTION_TOGGLE_POWER = "com.japl.devicelab.simulator.TOGGLE_POWER"

        private const val CHANNEL_ID = "simulator"
        private const val NOTIFICATION_ID = 1
        private const val GATT_REQUEST_NOT_SUPPORTED = 0x06

        /** Runtime permissions the peripheral needs. Below Android 12 they are granted at install time. */
        fun requiredPermissions(sdkInt: Int): List<String> =
            if (sdkInt >= Build.VERSION_CODES.S) {
                listOf(Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                emptyList()
            }

        fun intent(context: Context, action: String) = Intent(context, SimulatorService::class.java).setAction(action)

        private fun onOff(isOn: Boolean) = if (isOn) "ON" else "OFF"

        private fun ByteArray.toHex() = joinToString(" ") { "%02X".format(it) }
    }
}
