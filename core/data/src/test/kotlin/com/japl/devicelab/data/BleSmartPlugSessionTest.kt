package com.japl.devicelab.data

import com.japl.devicelab.ble.BleUnavailableException
import com.japl.devicelab.ble.CharacteristicChange
import com.japl.devicelab.ble.GattLinkState
import com.japl.devicelab.ble.GattTimeoutException
import com.japl.devicelab.domain.ConnectionState
import com.japl.devicelab.domain.FailureReason
import com.japl.devicelab.domain.PowerState
import com.japl.devicelab.protocol.SmartPlugProfile
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BleSmartPlugSessionTest {

    private val clients = mutableListOf<FakeGattClient>()
    private var configure: FakeGattClient.() -> Unit = {}

    private fun TestScope.session(scope: CoroutineScope = backgroundScope) =
        BleSmartPlugSession(gattFactory = { FakeGattClient().apply(configure).also { clients += it } }, scope = scope)

    private fun test(block: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher(), testBody = block)

    @Test
    fun connect_success_readsPowerAndEnablesNotifications() = test {
        configure = { powerValue = byteArrayOf(1) }
        val session = session()
        session.connect()
        assertEquals(ConnectionState.Connected, session.connectionState.value)
        assertEquals(PowerState.ON, session.powerState.value)
        assertEquals(listOf(SmartPlugProfile.POWER_STATE), clients.single().notificationsEnabled)
    }

    @Test
    fun connect_whenServiceMissing_failsWithNotAPlug() = test {
        configure = { hasPlugService = false }
        val session = session()
        session.connect()
        assertEquals(ConnectionState.Failed(FailureReason.NOT_A_PLUG), session.connectionState.value)
        assertTrue(clients.single().closed)
    }

    @Test
    fun connect_whenGattTimesOut_failsWithTimeout() = test {
        configure = { connectError = GattTimeoutException("connect") }
        val session = session()
        session.connect()
        assertEquals(ConnectionState.Failed(FailureReason.TIMEOUT), session.connectionState.value)
        assertTrue(clients.single().closed)
    }

    @Test
    fun connect_whenBluetoothOff_failsWithBluetoothOff() = test {
        configure = { connectError = BleUnavailableException() }
        val session = session()
        session.connect()
        assertEquals(ConnectionState.Failed(FailureReason.BLUETOOTH_OFF), session.connectionState.value)
    }

    @Test
    fun connect_afterFailure_usesAFreshGattClient() = test {
        configure = { connectError = FakeGattClient.failure(133) }
        val session = session()
        session.connect()
        assertEquals(ConnectionState.Failed(FailureReason.UNKNOWN), session.connectionState.value)
        configure = {}
        session.connect()
        assertEquals(ConnectionState.Connected, session.connectionState.value)
        assertEquals(2, clients.size)
    }

    @Test
    fun notification_updatesPowerState() = test {
        val session = session()
        session.connect()
        clients.single().changes.emit(CharacteristicChange(SmartPlugProfile.POWER_STATE, byteArrayOf(1)))
        assertEquals(PowerState.ON, session.powerState.value)
    }

    @Test
    fun invalidNotification_isIgnored() = test {
        val session = session()
        session.connect()
        clients.single().changes.emit(CharacteristicChange(SmartPlugProfile.POWER_STATE, byteArrayOf(2)))
        assertEquals(PowerState.OFF, session.powerState.value)
    }

    @Test
    fun linkDropsAfterConnected_failsWithConnectionLost() = test {
        val session = session()
        session.connect()
        clients.single().linkState.value = GattLinkState.DISCONNECTED
        assertEquals(ConnectionState.Failed(FailureReason.CONNECTION_LOST), session.connectionState.value)
    }

    @Test
    fun plugServiceRemovedWhileConnected_failsWithConnectionLost_andClosesGatt() = test {
        val session = session()
        session.connect()
        val gatt = clients.single()
        gatt.hasPlugService = false
        gatt.servicesChanged.emit(Unit)
        assertEquals(1, gatt.discoveries)
        assertEquals(ConnectionState.Failed(FailureReason.CONNECTION_LOST), session.connectionState.value)
        assertTrue(gatt.closed)
    }

    @Test
    fun servicesChangedButPlugStillThere_staysConnected_rereadsPower_andReenablesNotifications() = test {
        val session = session()
        session.connect()
        val gatt = clients.single()
        gatt.powerValue = byteArrayOf(1)
        gatt.servicesChanged.emit(Unit)
        assertEquals(1, gatt.discoveries)
        assertEquals(ConnectionState.Connected, session.connectionState.value)
        assertEquals(PowerState.ON, session.powerState.value)
        assertEquals(2, gatt.notificationsEnabled.size)
    }

    @Test
    fun bluetoothTurnedOffWhileConnected_failsWithBluetoothOff_andClosesGatt() = test {
        val session = session()
        session.connect()
        clients.single().linkState.value = GattLinkState.ADAPTER_OFF
        assertEquals(ConnectionState.Failed(FailureReason.BLUETOOTH_OFF), session.connectionState.value)
        assertTrue(clients.single().closed)
    }

    @Test
    fun bluetoothTurnedOffDuringSetup_failsWithBluetoothOff() = test {
        configure = { turnBluetoothOffOnEnableNotifications = true }
        val session = session()
        session.connect()
        assertEquals(ConnectionState.Failed(FailureReason.BLUETOOTH_OFF), session.connectionState.value)
    }

    @Test
    fun setPower_writesEncodedValue_andUpdatesState() = test {
        val session = session()
        session.connect()
        assertTrue(session.setPower(PowerState.ON).isSuccess)
        val (uuid, value) = clients.single().writes.single()
        assertEquals(SmartPlugProfile.POWER_STATE, uuid)
        assertContentEquals(byteArrayOf(1), value)
        assertEquals(PowerState.ON, session.powerState.value)
    }

    @Test
    fun setPower_whenWriteFails_returnsFailure_andKeepsState() = test {
        val session = session()
        session.connect()
        clients.single().writeError = FakeGattClient.failure(19)
        assertTrue(session.setPower(PowerState.ON).isFailure)
        assertEquals(PowerState.OFF, session.powerState.value)
    }

    @Test
    fun close_closesGatt_andReportsDisconnected() = test {
        val session = session()
        session.connect()
        session.close()
        assertTrue(clients.single().closed)
        assertEquals(ConnectionState.Disconnected, session.connectionState.value)
    }

    @Test
    fun cancelDuringConnect_closesGatt() = test {
        configure = { connectGate = CompletableDeferred() }
        val session = session()
        val job = launch { session.connect() }
        job.cancel()
        assertTrue(clients.single().closed)
    }

    @Test
    fun disconnectDuringConnect_endsDisconnected_andClosesGatt() = runTest {
        // A standard dispatcher, so the failed connect resumes after disconnect() returns, as on a real device.
        configure = { connectGate = CompletableDeferred() }
        val session = session()
        launch { session.connect() }
        runCurrent()
        session.disconnect()
        advanceUntilIdle()
        assertTrue(clients.single().closed)
        assertEquals(ConnectionState.Disconnected, session.connectionState.value)
    }

    @Test
    fun disconnect_afterConnected_closesGatt_andAllowsReconnect() = test {
        val session = session()
        session.connect()
        session.disconnect()
        assertTrue(clients.single().closed)
        assertEquals(ConnectionState.Disconnected, session.connectionState.value)
        session.connect()
        assertEquals(ConnectionState.Connected, session.connectionState.value)
        assertEquals(2, clients.size)
    }

    @Test
    fun setPower_whenWriteTimesOut_failsWithTimeout_andReleasesClient() = test {
        val session = session()
        session.connect()
        clients.single().writeError = GattTimeoutException("write")
        assertTrue(session.setPower(PowerState.ON).isFailure)
        assertEquals(ConnectionState.Failed(FailureReason.TIMEOUT), session.connectionState.value)
        assertTrue(clients.single().closed)
    }

    @Test
    fun linkDropsDuringSetup_failsWithConnectionLost() = test {
        configure = { dropLinkOnEnableNotifications = true }
        val session = session()
        session.connect()
        assertEquals(ConnectionState.Failed(FailureReason.CONNECTION_LOST), session.connectionState.value)
    }
}
