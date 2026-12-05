package com.japl.devicelab.protocol

import java.util.UUID
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.Test

class PowerStateCodecTest {

    @Test
    fun encode_on_isOne() = assertContentEquals(byteArrayOf(1), PowerStateCodec.encode(true))

    @Test
    fun encode_off_isZero() = assertContentEquals(byteArrayOf(0), PowerStateCodec.encode(false))

    @Test
    fun decode_validValues() {
        assertEquals(true, PowerStateCodec.decode(byteArrayOf(1)))
        assertEquals(false, PowerStateCodec.decode(byteArrayOf(0)))
    }

    @Test
    fun decode_invalidValues_returnNull() {
        assertNull(PowerStateCodec.decode(byteArrayOf()))
        assertNull(PowerStateCodec.decode(byteArrayOf(2)))
        assertNull(PowerStateCodec.decode(byteArrayOf(1, 0)))
    }

    @Test
    fun cccd_isTheStandardDescriptor() = assertEquals(
        UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"),
        SmartPlugProfile.CLIENT_CHARACTERISTIC_CONFIG,
    )
}
