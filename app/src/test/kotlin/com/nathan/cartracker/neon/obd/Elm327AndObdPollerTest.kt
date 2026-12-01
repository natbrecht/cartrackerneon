package com.nathan.cartracker.neon.obd

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class Elm327AndObdPollerTest {

    @Test
    fun `parseLoadRpm decodes ATS0, spaces, SEARCHING, reverse order, echoed cmd, and ISO-TP frames`() {
        val r1 = Elm327Protocol.parseLoadRpm("4104CC0C1F40\r\r")!!
        assertEquals(80.0, r1.load!!, 0.01)
        assertEquals(2000.0, r1.rpm!!, 1e-9)

        val r2 = Elm327Protocol.parseLoadRpm("SEARCHING...\r41 04 80 0C 0C 80 \r\r>")!!
        assertEquals(50.2, r2.load!!, 0.1)
        assertEquals(800.0, r2.rpm!!, 1e-9)

        val rev = Elm327Protocol.parseLoadRpm("410C1F404104FF")!!
        assertEquals(100.0, rev.load!!, 1e-9)
        assertEquals(2000.0, rev.rpm!!, 1e-9)
        assertNull(Elm327Protocol.parseLoadRpm("4104FF")!!.rpm)
        assertEquals(1000.0, Elm327Protocol.parseLoadRpm("410C0FA0")!!.rpm!!, 1e-9)

        val echoed = Elm327Protocol.parseLoadRpm("01040C1\r4104CC0C1F40\r")!!
        assertTrue(echoed.isComplete)
        assertEquals(2000.0, echoed.rpm!!, 1e-9)

        val isoTp = Elm327Protocol.parseLoadRpm("009\r0:4104CC0C1F\r1:40\r")!!
        assertEquals(80.0, isoTp.load!!, 0.01)
        assertEquals(2000.0, isoTp.rpm!!, 1e-9)

        // Clone ignored ATH0 and left 11-bit or 29-bit CAN ECU headers in place
        val with11BitHeader = Elm327Protocol.parseLoadRpm("7E8 06 41 04 CC 0C 1F 40\r\r")!!
        assertEquals(80.0, with11BitHeader.load!!, 0.01)
        assertEquals(2000.0, with11BitHeader.rpm!!, 1e-9)
        val with29BitHeader = Elm327Protocol.parseLoadRpm("18DAF11004410C1F40\r")!!
        assertEquals(2000.0, with29BitHeader.rpm!!, 1e-9)

        assertNull(Elm327Protocol.parseLoadRpm("NO DATA"))
        assertNull(Elm327Protocol.parseLoadRpm("?"))
        assertNull(Elm327Protocol.parseLoadRpm("OK"))
        assertNull(Elm327Protocol.parseLoadRpm(""))
        assertTrue(Elm327Protocol.replyError("NO DATA\r")!!.contains("ignition"))
        assertNotNull(Elm327Protocol.replyError("CAN ERROR"))
        assertNull(Elm327Protocol.replyError("4104CC"))
    }

    @Test
    fun `Elm327Client collects chunked reply until prompt and handles timeout and disconnect`() = runTest {
        val channel = Channel<ObdTransportEvent>(Channel.UNLIMITED)
        val sent = mutableListOf<String>()
        val conn = object : ObdConnection {
            override val incoming: Flow<ObdTransportEvent> = channel.receiveAsFlow()
            override suspend fun write(data: String) { sent.add(data) }
            override suspend fun close() { channel.close() }
        }
        val elm = Elm327Client(conn, backgroundScope)

        val replyDeferred = CompletableDeferred<String>()
        launch { replyDeferred.complete(elm.send("010C")) }
        runCurrent()
        channel.send(ObdTransportEvent.Data("410C"))
        channel.send(ObdTransportEvent.Data("1F40\r\r"))
        channel.send(ObdTransportEvent.Data(">"))
        assertEquals("410C1F40\r\r", replyDeferred.await())
        assertEquals(listOf("010C\r"), sent)

        // Timeout
        var timedOut = false
        try {
            elm.send("ATZ", timeoutMs = 20L)
        } catch (_: ElmTimeoutException) {
            timedOut = true
        }
        assertTrue(timedOut)

        // Disconnect fails both pending and subsequent sends
        val pendingAfterDrop = CompletableDeferred<Throwable>()
        launch {
            try {
                elm.send("0100")
            } catch (t: Throwable) {
                pendingAfterDrop.complete(t)
            }
        }
        yield()
        channel.send(ObdTransportEvent.Disconnected)
        assertTrue(pendingAfterDrop.await() is ElmDisconnectedException)
        var disconnected = false
        try {
            elm.send("0100")
        } catch (_: ElmDisconnectedException) {
            disconnected = true
        }
        assertTrue(disconnected)
        elm.close()
    }

    private class FakeObdTransport(
        private val combinedReply: String? = "4104CC0C1F40",
    ) : ObdTransport {
        val commands = mutableListOf<String>()
        var connected = false

        override fun hasPermission(): Boolean = true
        override fun bondedDevices(): Result<List<BtDevice>> = Result.success(emptyList())

        override suspend fun connect(address: String): ObdConnection {
            connected = true
            val channel = Channel<ObdTransportEvent>(Channel.UNLIMITED)
            return object : ObdConnection {
                override val incoming: Flow<ObdTransportEvent> = channel.receiveAsFlow()
                override suspend fun write(data: String) {
                    val cmd = data.trim()
                    commands.add(cmd)
                    val reply = when {
                        cmd == "ATZ" -> "\r\rELM327 v2.1\r\r>"
                        cmd.startsWith("AT") -> "OK\r\r>"
                        cmd == "0100" -> "4100BE3FA813\r\r>"
                        cmd == "01040C1" -> "${combinedReply ?: "4104CC"}\r\r>"
                        cmd == "01041" -> "4104CC\r\r>"
                        cmd == "010C1" -> "410C1F40\r\r>"
                        else -> "?\r\r>"
                    }
                    channel.trySend(ObdTransportEvent.Data(reply))
                }

                override suspend fun close() {
                    connected = false
                    channel.close()
                }
            }
        }
    }

    @Test
    fun `ObdPoller initializes adapter and polls combined load and RPM`() = runTest {
        val transport = FakeObdTransport()
        val poller = ObdPoller(transport)
        val samples = mutableListOf<Pair<Double, Double>>()
        val enough = CompletableDeferred<Unit>()

        val job = launch {
            poller.run("00:11:22:33:44:55") { l, r ->
                samples.add(l to r)
                if (samples.size >= 5) enough.complete(Unit)
            }
        }

        enough.await()
        assertEquals(ObdState.LIVE, poller.status.value.state)
        job.cancel()
        job.join()

        assertEquals(80.0, samples.first().first, 0.01)
        assertEquals(2000.0, samples.first().second, 1e-9)
        assertEquals(
            listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATAT2", "ATSP6", "ATSH7E0", "0100"),
            transport.commands.take(9),
        )
        assertEquals(setOf("01040C1"), transport.commands.drop(9).toSet())
        assertFalse(transport.connected)
    }

    @Test
    fun `ObdPoller falls back to separate PID requests when ECU ignores multi-PID`() = runTest {
        val transport = FakeObdTransport(combinedReply = null)
        val poller = ObdPoller(transport)
        val samples = mutableListOf<Pair<Double, Double>>()
        val enough = CompletableDeferred<Unit>()

        val job = launch {
            poller.run("00:11:22:33:44:55") { l, r ->
                samples.add(l to r)
                if (samples.size >= 2) enough.complete(Unit)
            }
        }

        enough.await()
        job.cancel()
        job.join()

        assertEquals(2000.0, samples.last().second, 1e-9)
        val afterInit = transport.commands.drop(9)
        assertEquals(listOf("01040C1", "01040C1", "01040C1", "01041", "010C1"), afterInit.take(5))
    }

    @Test
    fun `ObdPoller steps down to plain 0104 and 010C when fake v2_1 clone rejects multi-PID and trailing 1`() = runTest {
        val commands = mutableListOf<String>()
        val strictCloneTransport = object : ObdTransport {
            override fun hasPermission(): Boolean = true
            override fun bondedDevices(): Result<List<BtDevice>> = Result.success(emptyList())
            override suspend fun connect(address: String): ObdConnection {
                val channel = Channel<ObdTransportEvent>(Channel.UNLIMITED)
                return object : ObdConnection {
                    override val incoming: Flow<ObdTransportEvent> = channel.receiveAsFlow()
                    override suspend fun write(data: String) {
                        val cmd = data.trim()
                        commands.add(cmd)
                        val reply = when (cmd) {
                            "ATZ" -> "\r\rELM327 v2.1\r\r>"
                            "ATAT2" -> "?\r\r>" // cheap clone doesn't know ATAT2
                            "0100" -> "4100BE3FA813\r\r>"
                            "0104" -> "41 04 CC\r\r>"
                            "010C" -> "41 0C 1F 40\r\r>"
                            else -> if (cmd.startsWith("AT")) "OK\r\r>" else "?\r\r>"
                        }
                        channel.trySend(ObdTransportEvent.Data(reply))
                    }
                    override suspend fun close() { channel.close() }
                }
            }
        }

        val poller = ObdPoller(strictCloneTransport)
        val samples = mutableListOf<Pair<Double, Double>>()
        val enough = CompletableDeferred<Unit>()

        val job = launch {
            poller.run("00:11:22:33:44:55") { l, r ->
                samples.add(l to r)
                if (samples.size >= 2) enough.complete(Unit)
            }
        }

        enough.await()
        assertEquals(ObdState.LIVE, poller.status.value.state)
        job.cancel()
        job.join()

        assertEquals(80.0, samples.first().first, 0.01)
        assertEquals(2000.0, samples.first().second, 1e-9)
        // Walked cleanly: 01040C1 (?) -> 01040C (?) -> 01041 (?) -> 0104 + 010C (LIVE)
        assertEquals(
            listOf("01040C1", "01040C", "01041", "0104", "010C"),
            commands.drop(9).take(5),
        )
    }

    @Test
    fun `ObdPoller resets ATSH7E0 with ATD before ATSP0 auto-search when ATSP6 probe fails`() = runTest {
        val commands = mutableListOf<String>()
        var sawAtd = false
        val fallbackTransport = object : ObdTransport {
            override fun hasPermission(): Boolean = true
            override fun bondedDevices(): Result<List<BtDevice>> = Result.success(emptyList())
            override suspend fun connect(address: String): ObdConnection {
                val channel = Channel<ObdTransportEvent>(Channel.UNLIMITED)
                return object : ObdConnection {
                    override val incoming: Flow<ObdTransportEvent> = channel.receiveAsFlow()
                    override suspend fun write(data: String) {
                        val cmd = data.trim()
                        commands.add(cmd)
                        if (cmd == "ATD") sawAtd = true
                        val reply = when {
                            cmd == "ATZ" -> "\r\rELM327 v1.5\r\r>"
                            cmd.startsWith("AT") -> "OK\r\r>"
                            cmd == "0100" -> if (sawAtd) "4100BE3FA813\r\r>" else "UNABLE TO CONNECT\r\r>"
                            cmd == "01040C1" -> "4104CC0C1F40\r\r>"
                            else -> "?\r\r>"
                        }
                        channel.trySend(ObdTransportEvent.Data(reply))
                    }
                    override suspend fun close() { channel.close() }
                }
            }
        }

        val poller = ObdPoller(fallbackTransport)
        val gotSample = CompletableDeferred<Unit>()
        val job = launch {
            poller.run("00:11:22:33:44:55") { _, _ ->
                gotSample.complete(Unit)
            }
        }
        gotSample.await()
        job.cancel()
        job.join()

        assertTrue(commands.contains("ATD"))
        assertTrue(commands.indexOf("ATD") < commands.indexOf("ATSP0"))
    }
}
