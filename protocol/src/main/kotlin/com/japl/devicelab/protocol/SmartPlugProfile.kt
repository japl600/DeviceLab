package com.japl.devicelab.protocol

import java.util.UUID

/** GATT layout of the DeviceLab smart plug. Both the simulator and the app build on these UUIDs. */
object SmartPlugProfile {
    /** Primary service advertised by the plug; the app filters its scan on it. */
    val SERVICE: UUID = UUID.fromString("a6c1e000-4b7d-4f3a-9c2e-1d5b8e6f7a01")

    /** Power state: read, write and notify. Payload encoded by [PowerStateCodec]. */
    val POWER_STATE: UUID = UUID.fromString("a6c1e001-4b7d-4f3a-9c2e-1d5b8e6f7a01")

    /** Standard Client Characteristic Configuration descriptor (0x2902): where a client turns notifications on. */
    val CLIENT_CHARACTERISTIC_CONFIG: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
}
