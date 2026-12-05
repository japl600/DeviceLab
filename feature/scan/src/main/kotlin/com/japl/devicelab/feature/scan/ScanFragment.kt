package com.japl.devicelab.feature.scan

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDeepLinkRequest
import androidx.navigation.fragment.findNavController
import com.japl.devicelab.ble.requiredBlePermissions
import com.japl.devicelab.feature.scan.databinding.FragmentScanBinding
import javax.inject.Inject
import javax.inject.Provider
import kotlinx.coroutines.launch

class ScanFragment : Fragment(R.layout.fragment_scan) {

    @Inject
    lateinit var viewModelProvider: Provider<ScanViewModel>

    private val viewModel: ScanViewModel by viewModels { viewModelFactory { initializer { viewModelProvider.get() } } }

    private var binding: FragmentScanBinding? = null
    private val adapter = PlugAdapter { plug -> openDevice(plug.address) }

    private val permissionRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.values.all { it }) viewModel.startScan() else viewModel.onPermissionsDenied()
    }

    private val enableBluetooth = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) startScanWithPermissions()
    }

    override fun onAttach(context: Context) {
        (context.applicationContext as ScanComponentProvider).scanComponent().inject(this)
        super.onAttach(context)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentScanBinding.bind(view).also { binding = it }
        binding.plugList.adapter = adapter
        binding.scanButton.setOnClickListener {
            if (viewModel.uiState.value.isScanning) viewModel.stopScan() else startScanWithPermissions()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect(::render)
            }
        }
    }

    private fun render(state: ScanUiState) {
        val binding = binding ?: return
        binding.scanProgress.isVisible = state.isScanning
        binding.scanButton.setText(if (state.isScanning) R.string.stop else R.string.scan)
        binding.emptyText.isVisible = state.plugs.isEmpty() && state.message == null
        adapter.submitList(state.plugs)

        binding.messageGroup.isVisible = state.message != null
        when (state.message) {
            ScanMessage.PERMISSIONS_DENIED -> showMessage(R.string.message_permissions, R.string.action_grant, ::requestPermissionsAgain)
            ScanMessage.BLUETOOTH_OFF -> showMessage(R.string.message_bluetooth_off, R.string.action_turn_on) {
                enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            }
            ScanMessage.SCAN_FAILED -> showMessage(R.string.message_scan_failed, R.string.action_retry, ::startScanWithPermissions)
            null -> Unit
        }
    }

    private fun showMessage(text: Int, action: Int, onAction: () -> Unit) {
        val binding = binding ?: return
        binding.messageText.setText(text)
        binding.messageAction.setText(action)
        binding.messageAction.setOnClickListener { onAction() }
    }

    private fun missingPermissions() = requiredBlePermissions(Build.VERSION.SDK_INT).filter {
        ContextCompat.checkSelfPermission(requireContext(), it) != PackageManager.PERMISSION_GRANTED
    }

    private fun startScanWithPermissions() {
        val missing = missingPermissions()
        if (missing.isEmpty()) viewModel.startScan() else permissionRequest.launch(missing.toTypedArray())
    }

    /**
     * After a denial Android shows the rationale flag; once the user picks "don't ask again" it no longer shows the
     * dialog at all, so the only way left is the app's system settings.
     */
    private fun requestPermissionsAgain() {
        val missing = missingPermissions()
        when {
            missing.isEmpty() -> viewModel.startScan()
            missing.any { shouldShowRequestPermissionRationale(it) } -> permissionRequest.launch(missing.toTypedArray())
            else -> startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", requireContext().packageName, null)),
            )
        }
    }

    private fun openDevice(address: String) {
        viewModel.stopScan()
        val uri = Uri.parse("devicelab://device/${Uri.encode(address)}")
        findNavController().navigate(NavDeepLinkRequest.Builder.fromUri(uri).build())
    }

    override fun onStop() {
        super.onStop()
        viewModel.stopScan()
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
