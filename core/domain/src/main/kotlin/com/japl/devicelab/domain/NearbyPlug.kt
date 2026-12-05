package com.japl.devicelab.domain

/** A plug seen during a scan. [rssi] is the signal strength in dBm: closer to zero is stronger. */
data class NearbyPlug(val address: String, val name: String?, val rssi: Int)
