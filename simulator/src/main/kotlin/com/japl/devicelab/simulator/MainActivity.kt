package com.japl.devicelab.simulator

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.japl.devicelab.simulator.databinding.ActivityMainBinding
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        // Notifications are optional; the Bluetooth permissions are not.
        val bluetoothGranted = SimulatorService.requiredPermissions(Build.VERSION.SDK_INT).all { results[it] == true }
        if (bluetoothGranted) startSimulator() else Toast.makeText(this, R.string.permissions_denied, Toast.LENGTH_LONG).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.startStopButton.setOnClickListener {
            if (SimulatorState.state.value.running) {
                startService(SimulatorService.intent(this, SimulatorService.ACTION_STOP))
            } else {
                requestPermissionsAndStart()
            }
        }
        // A click, not a checked-change listener: rendering the state must not send a toggle back.
        binding.powerSwitch.setOnClickListener {
            startService(SimulatorService.intent(this, SimulatorService.ACTION_TOGGLE_POWER))
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                SimulatorState.state.collect(::render)
            }
        }
    }

    private fun render(state: SimulatorState.Snapshot) = with(binding) {
        statusText.setText(if (state.running) R.string.status_running else R.string.status_stopped)
        connectedText.text = getString(R.string.connected_devices, state.connectedDevices)
        startStopButton.setText(if (state.running) R.string.stop else R.string.start)
        powerSwitch.isEnabled = state.running
        powerSwitch.isChecked = state.isOn
        logText.text = state.log.joinToString("\n")
    }

    private fun requestPermissionsAndStart() {
        val permissions = SimulatorService.requiredPermissions(Build.VERSION.SDK_INT) +
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()
        if (permissions.isEmpty()) startSimulator() else permissionRequest.launch(permissions.toTypedArray())
    }

    private fun startSimulator() {
        ContextCompat.startForegroundService(this, SimulatorService.intent(this, SimulatorService.ACTION_START))
    }
}
