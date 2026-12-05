package com.japl.devicelab.domain

import kotlin.test.assertEquals
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test

class ObserveNearbyPlugsUseCaseTest {

    private fun a(rssi: Int) = NearbyPlug(address = "AA", name = "Plug A", rssi = rssi)
    private fun b(rssi: Int) = NearbyPlug(address = "BB", name = "Plug B", rssi = rssi)

    /** Local stub: :core:domain does not depend on :core:testing. */
    private class StubRepository(private val sightings: Flow<NearbyPlug>) : SmartPlugRepository {
        override fun scan(): Flow<NearbyPlug> = sightings
        override fun openSession(address: String): SmartPlugSession = error("not used")
    }

    private val useCase = ObserveNearbyPlugsUseCase(StubRepository(flowOf(a(-70), b(-50), a(-40))))

    @Test
    fun mergesSightingsByAddress_keepingLatestRssi() = runTest {
        assertEquals(listOf(a(-40), b(-50)), useCase().toList().last())
    }

    @Test
    fun sortsStrongestSignalFirst() = runTest {
        assertEquals(listOf(b(-50), a(-70)), useCase().toList()[1])
    }

    @Test
    fun emitsOncePerSighting() = runTest {
        assertEquals(3, useCase().toList().size)
    }
}
