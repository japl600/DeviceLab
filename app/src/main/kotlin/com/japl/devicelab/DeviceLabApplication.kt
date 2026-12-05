package com.japl.devicelab

import android.app.Application
import com.japl.devicelab.feature.device.DeviceComponent
import com.japl.devicelab.feature.device.DeviceComponentProvider
import com.japl.devicelab.feature.scan.ScanComponent
import com.japl.devicelab.feature.scan.ScanComponentProvider

class DeviceLabApplication : Application(), ScanComponentProvider, DeviceComponentProvider {

    val appComponent: AppComponent by lazy { DaggerAppComponent.factory().create(this) }

    override fun scanComponent(): ScanComponent = appComponent.scanComponentFactory().create()

    override fun deviceComponent(): DeviceComponent = appComponent.deviceComponentFactory().create()
}
