package com.japl.devicelab.ble

import android.Manifest
import kotlin.test.assertEquals
import org.junit.Test

class BlePermissionsTest {

    @Test
    fun requiredBlePermissions_api31_isScanAndConnect() = assertEquals(
        listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT),
        requiredBlePermissions(31),
    )

    @Test
    fun requiredBlePermissions_api30_isFineLocation() = assertEquals(
        listOf(Manifest.permission.ACCESS_FINE_LOCATION),
        requiredBlePermissions(30),
    )
}
