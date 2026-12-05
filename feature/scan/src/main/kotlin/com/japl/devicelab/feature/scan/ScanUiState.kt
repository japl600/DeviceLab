package com.japl.devicelab.feature.scan

import com.japl.devicelab.domain.NearbyPlug

data class ScanUiState(
    val isScanning: Boolean = false,
    val plugs: List<NearbyPlug> = emptyList(),
    val message: ScanMessage? = null,
)

enum class ScanMessage { PERMISSIONS_DENIED, BLUETOOTH_OFF, SCAN_FAILED }
