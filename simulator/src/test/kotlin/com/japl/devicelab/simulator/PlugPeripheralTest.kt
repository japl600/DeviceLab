package com.japl.devicelab.simulator

import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

class PlugPeripheralTest {

    private val enable = byteArrayOf(1, 0)
    private val disable = byteArrayOf(0, 0)

    private fun peripheralWith(vararg subscribers: String, on: Boolean = false) = PlugPeripheral(initiallyOn = on).apply {
        subscribers.forEach { setSubscription(it, enable) }
    }

    @Test
    fun readPower_returnsEncodedState() {
        val peripheral = PlugPeripheral(initiallyOn = true)
        assertContentEquals(byteArrayOf(1), peripheral.readPower(offset = 0))
        assertContentEquals(byteArrayOf(), peripheral.readPower(offset = 1))
    }

    @Test
    fun writePower_changesState_andNotifiesOtherSubscribers() {
        val peripheral = peripheralWith("A", "B")
        assertEquals(WriteResult.Accepted(setOf("B")), peripheral.writePower("A", byteArrayOf(1)))
        assertTrue(peripheral.isOn)
    }

    @Test
    fun writePower_withSameValue_notifiesNobody() {
        val peripheral = peripheralWith("A", "B")
        assertEquals(WriteResult.Accepted(emptySet()), peripheral.writePower("A", byteArrayOf(0)))
    }

    @Test
    fun writePower_withWrongLength_isRejected() {
        val peripheral = PlugPeripheral()
        assertEquals(WriteResult.Rejected(PlugPeripheral.INVALID_ATTRIBUTE_LENGTH), peripheral.writePower("A", byteArrayOf(1, 0)))
        assertFalse(peripheral.isOn)
    }

    @Test
    fun writePower_withValueTwo_isRejected() {
        val peripheral = PlugPeripheral()
        assertEquals(WriteResult.Rejected(PlugPeripheral.VALUE_NOT_ALLOWED), peripheral.writePower("A", byteArrayOf(2)))
        assertFalse(peripheral.isOn)
    }

    @Test
    fun setSubscription_enableThenDisable() {
        val peripheral = PlugPeripheral()
        assertTrue(peripheral.setSubscription("A", enable))
        assertEquals(setOf("A"), peripheral.subscribers)
        assertTrue(peripheral.setSubscription("A", disable))
        assertEquals(emptySet(), peripheral.subscribers)
        assertFalse(peripheral.setSubscription("A", byteArrayOf(2, 0)))
    }

    @Test
    fun toggleLocally_flipsState_andNotifiesAllSubscribers() {
        val peripheral = peripheralWith("A", "B")
        assertEquals(setOf("A", "B"), peripheral.toggleLocally())
        assertTrue(peripheral.isOn)
    }

    @Test
    fun onDisconnected_removesSubscription() {
        val peripheral = peripheralWith("A", "B")
        peripheral.onDisconnected("A")
        assertEquals(setOf("B"), peripheral.subscribers)
    }
}
