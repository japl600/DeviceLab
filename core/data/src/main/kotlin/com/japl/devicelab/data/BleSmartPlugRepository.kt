package com.japl.devicelab.data

import com.japl.devicelab.ble.AdvertisementSource
import com.japl.devicelab.ble.BleScanFailedException
import com.japl.devicelab.ble.BleUnavailableException
import com.japl.devicelab.ble.GattClientFactory
import com.japl.devicelab.domain.BluetoothUnavailableException
import com.japl.devicelab.domain.NearbyPlug
import com.japl.devicelab.domain.ScanFailedException
import com.japl.devicelab.domain.SmartPlugRepository
import com.japl.devicelab.domain.SmartPlugSession
import com.japl.devicelab.protocol.SmartPlugProfile
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

class BleSmartPlugRepository @Inject constructor(
    private val advertisements: AdvertisementSource,
    private val gattFactory: GattClientFactory,
) : SmartPlugRepository {

    override fun scan(): Flow<NearbyPlug> = advertisements.scan(SmartPlugProfile.SERVICE)
        .map { NearbyPlug(address = it.address, name = it.name, rssi = it.rssi) }
        .catch { error ->
            throw when (error) {
                is BleUnavailableException -> BluetoothUnavailableException()
                is BleScanFailedException -> ScanFailedException(error.code)
                else -> error
            }
        }

    override fun openSession(address: String): SmartPlugSession = BleSmartPlugSession(
        gattFactory = { gattFactory.create(address) },
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )
}
