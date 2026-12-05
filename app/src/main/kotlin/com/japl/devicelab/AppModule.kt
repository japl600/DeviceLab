package com.japl.devicelab

import android.bluetooth.BluetoothManager
import android.content.Context
import dagger.Module
import dagger.Provides

@Module
object AppModule {
    @Provides
    fun provideBluetoothManager(context: Context): BluetoothManager =
        context.getSystemService(BluetoothManager::class.java)
}
