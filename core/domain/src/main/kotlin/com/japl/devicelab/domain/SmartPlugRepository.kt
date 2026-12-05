package com.japl.devicelab.domain

import kotlinx.coroutines.flow.Flow

interface SmartPlugRepository {
    /**
     * Emits one item per advertisement seen, for as long as it is collected. Fails with
     * [BluetoothUnavailableException] or [ScanFailedException].
     */
    fun scan(): Flow<NearbyPlug>

    fun openSession(address: String): SmartPlugSession
}
