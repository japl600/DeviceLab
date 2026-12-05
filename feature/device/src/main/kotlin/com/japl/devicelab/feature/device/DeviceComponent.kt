package com.japl.devicelab.feature.device

import dagger.Subcomponent

@Subcomponent
interface DeviceComponent {
    fun inject(fragment: DeviceFragment)

    @Subcomponent.Factory
    interface Factory {
        fun create(): DeviceComponent
    }
}

/** Implemented by the Application, so this module never sees the app's AppComponent. */
interface DeviceComponentProvider {
    fun deviceComponent(): DeviceComponent
}

/** The navigation graph's deep link to this screen; the scan screen builds the same URI. */
const val DEVICE_DEEP_LINK = "devicelab://device/{address}"
const val ARG_ADDRESS = "address"
