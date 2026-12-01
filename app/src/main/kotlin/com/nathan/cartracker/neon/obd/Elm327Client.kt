package com.nathan.cartracker.neon.obd

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

class ElmDisconnectedException : Exception("The adapter disconnected")

class ElmTimeoutException : Exception("Adapter not responding")

/**
 * Request/response framing for an ELM327 adapter: sends a command terminated
 * by CR and collects text until the '>' prompt arrives.
 */
class Elm327Client(
    private val connection: ObdConnection,
    scope: CoroutineScope,
) {
    private val sendMutex = Mutex()
    private val stateLock = Any()
    private val buffer = StringBuilder()
    private var pending: CompletableDeferred<String>? = null
    @Volatile
    var disconnected: Boolean = false
        private set

    private val readerJob: Job = scope.launch {
        connection.incoming.collect { event ->
            when (event) {
                is ObdTransportEvent.Data -> onChunk(event.chunk)
                ObdTransportEvent.Disconnected -> onDisconnected()
            }
        }
        onDisconnected()
    }

    suspend fun send(command: String, timeoutMs: Long = 2_000L): String = sendMutex.withLock {
        val deferred = synchronized(stateLock) {
            if (disconnected) throw ElmDisconnectedException()
            buffer.setLength(0)
            CompletableDeferred<String>().also { pending = it }
        }
        try {
            connection.write("$command\r")
            withTimeoutOrNull(timeoutMs) { deferred.await() }
                ?: throw ElmTimeoutException()
        } finally {
            synchronized(stateLock) {
                if (pending === deferred) pending = null
            }
        }
    }

    private fun onChunk(chunk: String) {
        val completed: Pair<CompletableDeferred<String>, String>? = synchronized(stateLock) {
            buffer.append(chunk)
            val promptIndex = buffer.indexOf(">")
            if (promptIndex < 0) return@synchronized null
            val reply = buffer.substring(0, promptIndex)
            val remainder = buffer.substring(promptIndex + 1)
            buffer.setLength(0)
            buffer.append(remainder)
            val target = pending
            pending = null
            if (target != null) target to reply else null
        }
        completed?.let { (deferred, reply) -> deferred.complete(reply) }
    }

    private fun onDisconnected() {
        val target = synchronized(stateLock) {
            disconnected = true
            val p = pending
            pending = null
            p
        }
        target?.completeExceptionally(ElmDisconnectedException())
    }

    suspend fun close() {
        readerJob.cancel()
        onDisconnected()
        connection.close()
    }
}
