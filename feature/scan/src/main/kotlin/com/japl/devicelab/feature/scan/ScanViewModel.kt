package com.japl.devicelab.feature.scan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.japl.devicelab.domain.BluetoothUnavailableException
import com.japl.devicelab.domain.ObserveNearbyPlugsUseCase
import com.japl.devicelab.domain.ScanFailedException
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class ScanViewModel @Inject constructor(
    private val observeNearbyPlugs: ObserveNearbyPlugsUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScanUiState())
    val uiState: StateFlow<ScanUiState> = _uiState.asStateFlow()

    private var scanJob: Job? = null

    fun startScan() {
        if (scanJob?.isActive == true) return
        _uiState.update { it.copy(isScanning = true, plugs = emptyList(), message = null) }
        scanJob = viewModelScope.launch {
            try {
                // Scanning drains the battery, so it always stops by itself.
                withTimeoutOrNull(SCAN_DURATION_MS) {
                    observeNearbyPlugs().collect { plugs -> _uiState.update { it.copy(plugs = plugs) } }
                }
            } catch (e: BluetoothUnavailableException) {
                _uiState.update { it.copy(message = ScanMessage.BLUETOOTH_OFF) }
            } catch (e: ScanFailedException) {
                _uiState.update { it.copy(message = ScanMessage.SCAN_FAILED) }
            } finally {
                _uiState.update { it.copy(isScanning = false) }
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        _uiState.update { it.copy(isScanning = false) }
    }

    fun onPermissionsDenied() {
        stopScan()
        _uiState.update { it.copy(message = ScanMessage.PERMISSIONS_DENIED) }
    }

    companion object {
        const val SCAN_DURATION_MS = 15_000L
    }
}
