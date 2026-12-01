package com.nathan.cartracker.neon.obd

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

enum class ObdState {
    CONNECTING,
    INITIALIZING,
    LIVE,
    NO_DATA,
    FAILED,
}

data class ObdStatus(
    val state: ObdState = ObdState.CONNECTING,
    val message: String = "Connecting…",
    val hz: Double = 0.0,
)

/**
 * Connects to an ELM327 adapter and polls calculated load (PID 04) and RPM
 * (PID 0C) from the engine ECU as fast as the adapter answers.
 *
 * Includes progressive fallbacks for budget ELM327 v1.5/v2.1 clones that reject
 * multi-PID commands, trailing response-count digits, or explicit CAN headers.
 */
class ObdPoller(
    private val transport: ObdTransport,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private enum class PollMode {
        COMBINED_FAST,   // 01040C1 (single round-trip, stop after 1 frame)
        COMBINED_PLAIN,  // 01040C  (even length for clones rejecting trailing '1')
        SEPARATE_FAST,   // 01041 + 010C1 (when ECU refuses multi-PID)
        SEPARATE_PLAIN,  // 0104 + 010C   (universal baseline for strict clones)
    }

    private val _status = MutableStateFlow(ObdStatus())
    val status: StateFlow<ObdStatus> = _status.asStateFlow()

    suspend fun run(
        address: String,
        onSample: (load: Double, rpm: Double) -> Unit,
    ) {
        setStatus(ObdState.CONNECTING, "Connecting…")
        var client: Elm327Client? = null
        try {
            if (!transport.hasPermission()) {
                setStatus(ObdState.FAILED, "Bluetooth permission denied")
                return
            }
            val connection = transport.connect(address)
            coroutineScope {
                val elm = Elm327Client(connection, this)
                client = elm

                setStatus(ObdState.INITIALIZING, "Setting up adapter…")
                elm.send("ATZ", timeoutMs = 5_000L)
                for (cmd in INIT_COMMANDS) {
                    elm.send(cmd)
                }

                var probe = elm.send("0100", timeoutMs = 6_000L)
                var probeSucceeded = Elm327Protocol.normalizeReply(probe).startsWith("4100")
                if (!probeSucceeded) {
                    // Reset header/protocol overrides (ATSH7E0 / ATSP6) before auto-search
                    // so non-MQB ECUs and picky clones aren't stuck on a fixed 11-bit header.
                    for (cmd in FALLBACK_INIT_COMMANDS) {
                        elm.send(cmd)
                    }
                    probe = elm.send("0100", timeoutMs = 12_000L)
                    probeSucceeded = Elm327Protocol.normalizeReply(probe).startsWith("4100")
                }

                pollLoop(elm, probeSucceeded, onSample)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: ElmDisconnectedException) {
            setStatus(ObdState.FAILED, "Adapter disconnected")
        } catch (_: ElmTimeoutException) {
            setStatus(ObdState.FAILED, "Adapter not responding")
        } catch (e: ObdTransportException) {
            setStatus(ObdState.FAILED, e.message ?: "Bluetooth error")
        } catch (e: Exception) {
            setStatus(ObdState.FAILED, e.message ?: e.toString())
        } finally {
            withContext(NonCancellable) {
                client?.close()
            }
        }
    }

    private suspend fun pollLoop(
        elm: Elm327Client,
        probeSucceeded: Boolean,
        onSample: (Double, Double) -> Unit,
    ) {
        var mode = PollMode.COMBINED_FAST
        var partialCount = 0
        var consecutiveErrors = 0
        var sampleCount = 0
        var windowStartMs = clockMs()

        while (currentCoroutineContext().isActive) {
            val errorReply: String
            val reading: LoadRpm?
            var rejectedCommand = false

            when (mode) {
                PollMode.COMBINED_FAST, PollMode.COMBINED_PLAIN -> {
                    val cmd = if (mode == PollMode.COMBINED_FAST) "01040C1" else "01040C"
                    val reply = elm.send(cmd, timeoutMs = 1_500L)
                    errorReply = reply
                    reading = Elm327Protocol.parseLoadRpm(reply)
                    rejectedCommand = isRejectedCommand(reply)
                }
                PollMode.SEPARATE_FAST, PollMode.SEPARATE_PLAIN -> {
                    val loadCmd = if (mode == PollMode.SEPARATE_FAST) "01041" else "0104"
                    val rpmCmd = if (mode == PollMode.SEPARATE_FAST) "010C1" else "010C"
                    val loadReply = elm.send(loadCmd, timeoutMs = 1_500L)
                    if (isRejectedCommand(loadReply)) {
                        rejectedCommand = true
                        errorReply = loadReply
                        reading = null
                    } else {
                        val load = Elm327Protocol.parseLoadRpm(loadReply)?.load
                        val rpmReply = elm.send(rpmCmd, timeoutMs = 1_500L)
                        rejectedCommand = isRejectedCommand(rpmReply)
                        val rpm = Elm327Protocol.parseLoadRpm(rpmReply)?.rpm
                        reading = if (load == null && rpm == null) null else LoadRpm(load = load, rpm = rpm)
                        errorReply = if (load == null) loadReply else rpmReply
                    }
                }
            }

            if (reading != null && reading.isComplete) {
                partialCount = 0
                consecutiveErrors = 0
                onSample(reading.load!!, reading.rpm!!)
                sampleCount++
                if (_status.value.state != ObdState.LIVE) {
                    _status.value = ObdStatus(ObdState.LIVE, "Live", _status.value.hz)
                }
            } else {
                // Immediately step down if a cheap clone rejects the command format with '?'
                if (rejectedCommand) {
                    val next = nextFallbackMode(mode)
                    if (next != null) {
                        mode = next
                        partialCount = 0
                        consecutiveErrors = 0
                        continue
                    }
                }

                // ECU understood the request but ignored multi-PID (returned only one PID)
                if ((mode == PollMode.COMBINED_FAST || mode == PollMode.COMBINED_PLAIN) &&
                    reading != null && !reading.isComplete && ++partialCount >= 3
                ) {
                    mode = if (mode == PollMode.COMBINED_FAST) PollMode.SEPARATE_FAST else PollMode.SEPARATE_PLAIN
                    partialCount = 0
                    consecutiveErrors = 0
                    continue
                }

                // If 0100 already proved the ECU is awake, step down after repeated failures on combined/fast cmds
                if (probeSucceeded && reading == null && ++consecutiveErrors >= 2) {
                    val next = nextFallbackMode(mode)
                    if (next != null) {
                        mode = next
                        partialCount = 0
                        consecutiveErrors = 0
                        continue
                    }
                }

                setStatus(ObdState.NO_DATA, Elm327Protocol.replyError(errorReply) ?: "No data")
                delay(500L)
            }

            val elapsedMs = clockMs() - windowStartMs
            if (elapsedMs >= 1_000L) {
                val hz = sampleCount * 1000.0 / elapsedMs.toDouble()
                sampleCount = 0
                windowStartMs = clockMs()
                _status.value = _status.value.copy(hz = hz)
            }
        }
    }

    private fun isRejectedCommand(reply: String): Boolean =
        reply.replace(">", "").trim() == "?"

    private fun nextFallbackMode(current: PollMode): PollMode? = when (current) {
        PollMode.COMBINED_FAST -> PollMode.COMBINED_PLAIN
        PollMode.COMBINED_PLAIN -> PollMode.SEPARATE_FAST
        PollMode.SEPARATE_FAST -> PollMode.SEPARATE_PLAIN
        PollMode.SEPARATE_PLAIN -> null
    }

    private fun setStatus(state: ObdState, message: String) {
        _status.value = ObdStatus(
            state = state,
            message = message,
            hz = if (state == ObdState.LIVE) _status.value.hz else 0.0,
        )
    }

    companion object {
        private val INIT_COMMANDS = listOf(
            "ATE0",    // echo off
            "ATL0",    // no linefeeds
            "ATS0",    // no spaces
            "ATH0",    // no headers
            "ATAT2",   // aggressive adaptive timing
            "ATSP6",   // ISO 15765-4 CAN 11-bit 500k (VW MQB)
            "ATSH7E0", // talk to the engine ECU only
        )

        private val FALLBACK_INIT_COMMANDS = listOf(
            "ATD",   // restore defaults (clears ATSH7E0 / ATSP6)
            "ATE0",  // echo off
            "ATL0",  // no linefeeds
            "ATS0",  // no spaces
            "ATH0",  // no headers
            "ATSP0", // automatic protocol search
        )
    }
}
