package com.japl.devicelab.ble

import android.Manifest
import android.os.Build

/**
 * Runtime permissions needed to scan and connect. Android 12 split them out of location: before it, a BLE scan
 * needed location permission (and location services on), because scan results can reveal where the user is.
 */
fun requiredBlePermissions(sdkInt: Int): List<String> =
    if (sdkInt >= Build.VERSION_CODES.S) {
        listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        listOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }
