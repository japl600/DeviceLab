package com.japl.devicelab.data

import com.japl.devicelab.ble.AdvertisementSource
import com.japl.devicelab.ble.Advertisement
import com.japl.devicelab.ble.BleUnavailableException
import com.japl.devicelab.domain.BluetoothUnavailableException
import com.japl.devicelab.domain.NearbyPlug
import com.japl.devicelab.protocol.SmartPlugProfile
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test

class BleSmartPlugRepositoryTest {

    @Test
    fun scan_mapsAdvertisementsToNearbyPlugs() = runTest {
        var requestedService: Any? = null
        val source = AdvertisementSource { uuid ->
            requestedService = uuid
            flowOf(Advertisement(address = "AA", name = "Plug", rssi = -60))
        }
        val repository = BleSmartPlugRepository(source, gattFactory = { error("not used") })
        assertEquals(listOf(NearbyPlug("AA", "Plug", -60)), repository.scan().toList())
        assertEquals(SmartPlugProfile.SERVICE, requestedService)
    }

    @Test
    fun scan_whenBluetoothOff_mapsToDomainException() = runTest {
        val source = AdvertisementSource { flow { throw BleUnavailableException() } }
        val repository = BleSmartPlugRepository(source, gattFactory = { error("not used") })
        assertFailsWith<BluetoothUnavailableException> { repository.scan().toList() }
    }
}
