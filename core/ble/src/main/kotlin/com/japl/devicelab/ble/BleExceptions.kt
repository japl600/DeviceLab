package com.japl.devicelab.ble

/** The adapter is missing or Bluetooth is off. */
class BleUnavailableException : Exception("Bluetooth is unavailable")

/** ScanCallback.onScanFailed: [code] is one of the ScanCallback.SCAN_FAILED_* constants. */
class BleScanFailedException(val code: Int) : Exception("Scan failed with code $code")

/** A GATT operation failed. [status] is the GATT status from the callback, or null if the operation never started. */
open class GattException(val status: Int?, message: String) : Exception(message)

/** The callback for an operation never arrived: common when the peripheral walks out of range. */
class GattTimeoutException(operation: String) : GattException(null, "$operation timed out")
