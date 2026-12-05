package com.japl.devicelab.simulator

import com.japl.devicelab.protocol.PowerStateCodec

sealed interface WriteResult {
    /** The write was applied; [notify] are the subscribed devices to tell about the new value. */
    data class Accepted(val notify: Set<String>) : WriteResult

    /** The write was refused with an ATT error [status], and the state did not change. */
    data class Rejected(val status: Int) : WriteResult
}

/**
 * What the simulated plug does with each GATT request, without any Android type, so it runs as a plain unit test.
 * Devices are identified by their Bluetooth address.
 */
class PlugPeripheral(initiallyOn: Boolean = false) {

    var isOn: Boolean = initiallyOn
        private set

    private val _subscribers = mutableSetOf<String>()
    val subscribers: Set<String> get() = _subscribers.toSet()

    fun onDisconnected(device: String) {
        _subscribers -= device
    }

    /** Long reads come in pieces: [offset] is where this piece starts. */
    fun readPower(offset: Int): ByteArray {
        val value = PowerStateCodec.encode(isOn)
        return if (offset >= value.size) byteArrayOf() else value.copyOfRange(offset, value.size)
    }

    fun writePower(device: String, value: ByteArray): WriteResult {
        if (value.size != 1) return WriteResult.Rejected(INVALID_ATTRIBUTE_LENGTH)
        val newState = PowerStateCodec.decode(value) ?: return WriteResult.Rejected(VALUE_NOT_ALLOWED)
        if (newState == isOn) return WriteResult.Accepted(emptySet())
        isOn = newState
        // The writer already knows the new value from its write response.
        return WriteResult.Accepted(_subscribers - device)
    }

    /** Handles a write to the CCCD: [1, 0] turns notifications on, [0, 0] off. Returns false for anything else. */
    fun setSubscription(device: String, cccdValue: ByteArray): Boolean = when {
        cccdValue.contentEquals(ENABLE_NOTIFICATIONS) -> { _subscribers += device; true }
        cccdValue.contentEquals(DISABLE_NOTIFICATIONS) -> { _subscribers -= device; true }
        else -> false
    }

    /** The plug's own button: flips the state and returns every subscriber, since none of them caused it. */
    fun toggleLocally(): Set<String> {
        isOn = !isOn
        return subscribers
    }

    companion object {
        /** ATT error codes from the Bluetooth Core specification. */
        const val INVALID_ATTRIBUTE_LENGTH = 0x0D
        const val VALUE_NOT_ALLOWED = 0x13

        private val ENABLE_NOTIFICATIONS = byteArrayOf(1, 0)
        private val DISABLE_NOTIFICATIONS = byteArrayOf(0, 0)
    }
}
