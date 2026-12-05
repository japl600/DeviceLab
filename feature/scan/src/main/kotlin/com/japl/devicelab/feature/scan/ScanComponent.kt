package com.japl.devicelab.feature.scan

import dagger.Subcomponent

@Subcomponent
interface ScanComponent {
    fun inject(fragment: ScanFragment)

    @Subcomponent.Factory
    interface Factory {
        fun create(): ScanComponent
    }
}

/** Implemented by the Application, so this module never sees the app's AppComponent. */
interface ScanComponentProvider {
    fun scanComponent(): ScanComponent
}
