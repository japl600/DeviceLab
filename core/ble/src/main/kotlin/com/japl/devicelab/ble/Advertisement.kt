package com.japl.devicelab.ble

import java.util.UUID
import kotlinx.coroutines.flow.Flow

/** One advertisement packet (plus its scan response) as seen by the scanner. */
data class Advertisement(val address: String, val name: String?, val rssi: Int)

fun interface AdvertisementSource {
    /** Emits while collected; fails with [BleUnavailableException] or [BleScanFailedException]. */
    fun scan(serviceUuid: UUID): Flow<Advertisement>
}
