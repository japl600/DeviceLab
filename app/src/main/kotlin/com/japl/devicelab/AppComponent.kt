package com.japl.devicelab

import android.content.Context
import com.japl.devicelab.data.DataModule
import com.japl.devicelab.feature.device.DeviceComponent
import com.japl.devicelab.feature.scan.ScanComponent
import dagger.BindsInstance
import dagger.Component
import dagger.Module
import javax.inject.Singleton

@Singleton
@Component(modules = [AppModule::class, DataModule::class, SubcomponentsModule::class])
interface AppComponent {
    fun scanComponentFactory(): ScanComponent.Factory

    fun deviceComponentFactory(): DeviceComponent.Factory

    @Component.Factory
    interface Factory {
        fun create(@BindsInstance context: Context): AppComponent
    }
}

/** Each feature declares its own subcomponent; the app only lists them here. */
@Module(subcomponents = [ScanComponent::class, DeviceComponent::class])
interface SubcomponentsModule
