package com.japl.devicelab.domain

import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.runningFold

/** Turns the raw stream of advertisements into a list with one entry per plug, strongest signal first. */
class ObserveNearbyPlugsUseCase @Inject constructor(private val repository: SmartPlugRepository) {
    operator fun invoke(): Flow<List<NearbyPlug>> = repository.scan()
        .runningFold(emptyMap<String, NearbyPlug>()) { byAddress, plug -> byAddress + (plug.address to plug) }
        .drop(1)
        .map { byAddress -> byAddress.values.sortedByDescending { it.rssi } }
}
