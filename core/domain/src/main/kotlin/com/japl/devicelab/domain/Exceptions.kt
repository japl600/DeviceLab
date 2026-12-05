package com.japl.devicelab.domain

/** Bluetooth is off or the device has no Bluetooth adapter. */
class BluetoothUnavailableException : Exception("Bluetooth is unavailable")

/** The system refused to start the scan; [code] is the platform's scan error code. */
class ScanFailedException(val code: Int) : Exception("Scan failed with code $code")
