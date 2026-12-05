package com.japl.devicelab.feature.device

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.fragment.findNavController
import com.japl.devicelab.domain.ConnectionState
import com.japl.devicelab.domain.FailureReason
import com.japl.devicelab.domain.PowerState
import com.japl.devicelab.feature.device.databinding.FragmentDeviceBinding
import javax.inject.Inject
import kotlinx.coroutines.launch

class DeviceFragment : Fragment(R.layout.fragment_device) {

    @Inject
    lateinit var viewModelFactory: DeviceViewModel.Factory

    private val address: String by lazy { Uri.decode(requireNotNull(requireArguments().getString(ARG_ADDRESS))) }

    private val viewModel: DeviceViewModel by viewModels {
        viewModelFactory { initializer { this@DeviceFragment.viewModelFactory.create(address) } }
    }

    private var binding: FragmentDeviceBinding? = null

    override fun onAttach(context: Context) {
        (context.applicationContext as DeviceComponentProvider).deviceComponent().inject(this)
        super.onAttach(context)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentDeviceBinding.bind(view).also { binding = it }
        binding.toolbar.title = address
        binding.toolbar.setNavigationOnClickListener { findNavController().navigateUp() }
        // A click, not a checked-change listener: rendering the state must not trigger a write.
        binding.powerSwitch.setOnClickListener { viewModel.togglePower() }
        binding.retryButton.setOnClickListener { viewModel.retry() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect(::render)
            }
        }
    }

    private fun render(state: DeviceUiState) {
        val binding = binding ?: return
        val connection = state.connection
        binding.connectionText.setText(
            when (connection) {
                ConnectionState.Disconnected -> R.string.state_disconnected
                ConnectionState.Connecting -> R.string.state_connecting
                ConnectionState.Connected -> R.string.state_connected
                is ConnectionState.Failed -> R.string.state_failed
            },
        )
        binding.connectingProgress.isVisible = connection == ConnectionState.Connecting || state.isWriting
        binding.retryButton.isVisible = connection is ConnectionState.Failed

        val error = when {
            connection is ConnectionState.Failed -> connection.reason.message()
            state.writeFailed -> R.string.error_write_failed
            else -> null
        }
        binding.errorText.isVisible = error != null
        error?.let(binding.errorText::setText)

        binding.powerSwitch.isEnabled = connection == ConnectionState.Connected && state.power != null && !state.isWriting
        binding.powerSwitch.isChecked = state.power == PowerState.ON
    }

    private fun FailureReason.message() = when (this) {
        FailureReason.BLUETOOTH_OFF -> R.string.error_bluetooth_off
        FailureReason.NOT_A_PLUG -> R.string.error_not_a_plug
        FailureReason.TIMEOUT -> R.string.error_timeout
        FailureReason.CONNECTION_LOST -> R.string.error_connection_lost
        FailureReason.UNKNOWN -> R.string.error_unknown
    }

    override fun onStart() {
        super.onStart()
        viewModel.resume()
    }

    override fun onStop() {
        super.onStop()
        // A rotation stops and restarts the screen with the same ViewModel: keep the link through it.
        if (!requireActivity().isChangingConfigurations) viewModel.pause()
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }
}
