package com.japl.devicelab.testing

import com.japl.devicelab.domain.ConnectionState
import com.japl.devicelab.domain.NearbyPlug
import com.japl.devicelab.domain.SmartPlugRepository
import com.japl.devicelab.domain.SmartPlugSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow

class FakeSmartPlugRepository : SmartPlugRepository {
    /** Emit here to simulate advertisements while a scan is collected. */
    val plugs = MutableSharedFlow<NearbyPlug>()

    /** When set, the scan fails with this error right after it starts. */
    var scanError: Throwable? = null

    var scanSubscriptions = 0
        private set

    private val _sessions = mutableListOf<FakeSmartPlugSession>()
    val sessions: List<FakeSmartPlugSession> get() = _sessions

    override fun scan(): Flow<NearbyPlug> = flow {
        scanSubscriptions++
        scanError?.let { throw it }
        plugs.collect { emit(it) }
    }

    private var connectResultForNewSessions: ConnectionState = ConnectionState.Connected

    /** Sessions opened from now on end [FakeSmartPlugSession.connect] in [result]. */
    fun nextConnectResult(result: ConnectionState) {
        connectResultForNewSessions = result
    }

    override fun openSession(address: String): SmartPlugSession =
        FakeSmartPlugSession(address).apply { connectResult = connectResultForNewSessions }.also { _sessions += it }
}
