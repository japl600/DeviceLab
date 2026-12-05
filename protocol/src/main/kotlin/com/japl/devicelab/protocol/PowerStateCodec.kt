package com.japl.devicelab.protocol

/** The power state travels as a single byte: 0 = off, 1 = on. */
object PowerStateCodec {
    private const val OFF: Byte = 0
    private const val ON: Byte = 1

    fun encode(isOn: Boolean): ByteArray = byteArrayOf(if (isOn) ON else OFF)

    /** Returns null for any payload that is not exactly one byte with value 0 or 1. */
    fun decode(value: ByteArray): Boolean? = when {
        value.size != 1 -> null
        value[0] == ON -> true
        value[0] == OFF -> false
        else -> null
    }
}
