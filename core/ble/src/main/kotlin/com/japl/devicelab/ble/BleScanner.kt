package com.japl.devicelab.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.os.ParcelUuid
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Wraps BluetoothLeScanner as a Flow: collecting starts the scan, cancelling stops it. */
@SuppressLint("MissingPermission") // The scan screen requests requiredBlePermissions() before collecting.
class BleScanner @Inject constructor(private val bluetoothManager: BluetoothManager) : AdvertisementSource {

    override fun scan(serviceUuid: UUID): Flow<Advertisement> = callbackFlow {
        val adapter = bluetoothManager.adapter
        val scanner = adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner ?: throw BleUnavailableException()

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                // The name comes from the scan response; BluetoothDevice.getName() would need BLUETOOTH_CONNECT.
                trySend(Advertisement(result.device.address, result.scanRecord?.deviceName, result.rssi))
            }

            override fun onScanFailed(errorCode: Int) {
                close(BleScanFailedException(errorCode))
            }
        }

        // Filtering in the controller, not in the app, is what lets Android keep scanning efficiently.
        val filters = listOf(ScanFilter.Builder().setServiceUuid(ParcelUuid(serviceUuid)).build())
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner.startScan(filters, settings, callback)

        awaitClose {
            // stopScan throws if Bluetooth was turned off mid-scan; the scan is gone in that case anyway.
            runCatching { scanner.stopScan(callback) }
        }
    }
}
