package com.japl.devicelab.simulator

import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What the service is doing, for the screen to render. The service is the only writer. */
object SimulatorState {

    data class Snapshot(
        val running: Boolean = false,
        val isOn: Boolean = false,
        val connectedDevices: Int = 0,
        val log: List<String> = emptyList(),
    )

    private const val MAX_LOG_LINES = 50
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")

    private val _state = MutableStateFlow(Snapshot())
    val state: StateFlow<Snapshot> = _state.asStateFlow()

    internal fun update(transform: (Snapshot) -> Snapshot) = _state.update(transform)

    internal fun log(line: String) = _state.update {
        it.copy(log = (listOf("${LocalTime.now().format(timeFormat)}  $line") + it.log).take(MAX_LOG_LINES))
    }
}
