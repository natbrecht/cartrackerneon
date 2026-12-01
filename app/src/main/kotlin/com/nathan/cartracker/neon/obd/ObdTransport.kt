package com.nathan.cartracker.neon.obd

import kotlinx.coroutines.flow.Flow

sealed interface ObdTransportEvent {
    data class Data(val chunk: String) : ObdTransportEvent
    data object Disconnected : ObdTransportEvent
}

class ObdTransportException(message: String, cause: Throwable? = null) : Exception(message, cause)

interface ObdConnection {
    /** Stream of raw text chunks received from the adapter, terminating with [ObdTransportEvent.Disconnected]. */
    val incoming: Flow<ObdTransportEvent>
    suspend fun write(data: String)
    suspend fun close()
}

interface ObdTransport {
    fun hasPermission(): Boolean
    fun bondedDevices(): Result<List<BtDevice>>
    suspend fun connect(address: String): ObdConnection
}
