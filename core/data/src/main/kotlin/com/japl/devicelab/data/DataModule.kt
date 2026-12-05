package com.japl.devicelab.data

import android.bluetooth.BluetoothManager
import android.content.Context
import com.japl.devicelab.ble.AdvertisementSource
import com.japl.devicelab.ble.AndroidGattClient
import com.japl.devicelab.ble.BleScanner
import com.japl.devicelab.ble.GattClientFactory
import com.japl.devicelab.domain.SmartPlugRepository
import dagger.Binds
import dagger.Module
import dagger.Provides

@Module
interface DataModule {

    @Binds
    fun bindRepository(impl: BleSmartPlugRepository): SmartPlugRepository

    @Binds
    fun bindAdvertisementSource(impl: BleScanner): AdvertisementSource

    companion object {
        @Provides
        fun provideGattClientFactory(context: Context, bluetoothManager: BluetoothManager): GattClientFactory =
            GattClientFactory { address -> AndroidGattClient(context, bluetoothManager, address) }
    }
}
