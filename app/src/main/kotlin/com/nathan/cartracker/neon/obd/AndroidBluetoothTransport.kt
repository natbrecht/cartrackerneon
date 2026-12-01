package com.nathan.cartracker.neon.obd

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Production Android Bluetooth Classic (RFCOMM SPP) transport for ELM327 OBD-II
 * adapters (including Vgate iCar 2 and budget v1.5/v2.1 clones).
 */
class AndroidBluetoothTransport(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ObdTransport {

    private val appContext = context.applicationContext

    private fun adapter(): BluetoothAdapter? =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    override fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    private fun hasScanPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_SCAN) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    override fun bondedDevices(): Result<List<BtDevice>> {
        val btAdapter = adapter()
            ?: return Result.failure(ObdTransportException("This phone has no Bluetooth"))
        if (!hasPermission()) {
            return Result.failure(ObdTransportException("Bluetooth permission was denied"))
        }
        if (!btAdapter.isEnabled) {
            return Result.failure(ObdTransportException("Bluetooth is turned off"))
        }
        return try {
            val devices = btAdapter.bondedDevices.map { device ->
                BtDevice(name = device.name ?: device.address, address = device.address)
            }
            Result.success(devices)
        } catch (e: SecurityException) {
            Result.failure(ObdTransportException("Bluetooth permission was denied", e))
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun connect(address: String): ObdConnection = withContext(ioDispatcher) {
        val btAdapter = adapter()
        if (btAdapter == null || !hasPermission()) {
            throw ObdTransportException("Bluetooth is unavailable or permission was denied")
        }
        if (!btAdapter.isEnabled) {
            throw ObdTransportException("Bluetooth is turned off")
        }

        // On Android 12+, cancelDiscovery() requires BLUETOOTH_SCAN (which we intentionally
        // don't request since the app only connects to already-paired adapters). Calling it
        // without BLUETOOTH_SCAN throws SecurityException and aborts the connection.
        if (hasScanPermission()) {
            runCatching { btAdapter.cancelDiscovery() }
        }

        val remote = try {
            btAdapter.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            throw ObdTransportException("Invalid Bluetooth address", e)
        }

        val socket = openSocketWithFallbacks(remote)
            ?: throw ObdTransportException("Could not connect to the adapter")

        AndroidBluetoothConnection(socket, ioDispatcher)
    }

    /**
     * Tries the standard SPP socket first, then insecure SPP and RFCOMM channel 1
     * fallbacks that budget ELM327 clones often require. Aborts an in-flight
     * blocking `connect()` promptly if the coroutine is cancelled.
     */
    @SuppressLint("MissingPermission")
    private suspend fun openSocketWithFallbacks(device: BluetoothDevice): BluetoothSocket? {
        val attempts: List<() -> BluetoothSocket> = listOf(
            { device.createRfcommSocketToServiceRecord(SPP_UUID) },
            { device.createInsecureRfcommSocketToServiceRecord(SPP_UUID) },
            {
                device.javaClass
                    .getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                    .invoke(device, 1) as BluetoothSocket
            },
        )

        val inFlight = AtomicReference<BluetoothSocket?>(null)
        val cancelHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                inFlight.getAndSet(null)?.closeQuietly()
            }
        }

        try {
            for ((index, attempt) in attempts.withIndex()) {
                currentCoroutineContext().ensureActive()
                var candidate: BluetoothSocket? = null
                try {
                    candidate = attempt()
                    inFlight.set(candidate)
                    candidate.connect()
                    inFlight.set(null)
                    return candidate
                } catch (e: SecurityException) {
                    inFlight.compareAndSet(candidate, null)
                    candidate?.closeQuietly()
                    throw ObdTransportException("Bluetooth permission was denied", e)
                } catch (_: Exception) {
                    inFlight.compareAndSet(candidate, null)
                    candidate?.closeQuietly()
                    currentCoroutineContext().ensureActive()
                    if (index < attempts.lastIndex) {
                        delay(RETRY_PAUSE_MS)
                    }
                }
            }
            return null
        } finally {
            cancelHandle?.dispose()
        }
    }

    private class AndroidBluetoothConnection(
        private val socket: BluetoothSocket,
        private val ioDispatcher: CoroutineDispatcher,
    ) : ObdConnection {

        private val closed = AtomicBoolean(false)
        private val writeMutex = Mutex()
        private val channel = Channel<ObdTransportEvent>(Channel.UNLIMITED)

        override val incoming: Flow<ObdTransportEvent> = channel.receiveAsFlow()

        init {
            Thread(::readLoop, "obd-spp-reader").apply {
                isDaemon = true
                start()
            }
        }

        private fun readLoop() {
            val buffer = ByteArray(1024)
            try {
                val input = socket.inputStream
                while (!closed.get()) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count > 0) {
                        val text = String(buffer, 0, count, Charsets.ISO_8859_1)
                        channel.trySend(ObdTransportEvent.Data(text))
                    }
                }
            } catch (_: IOException) {
                // Socket closed locally or Bluetooth link lost.
            } finally {
                channel.trySend(ObdTransportEvent.Disconnected)
                channel.close()
            }
        }

        override suspend fun write(data: String) {
            if (closed.get()) throw ObdTransportException("Not connected")
            writeMutex.withLock {
                withContext(ioDispatcher) {
                    try {
                        socket.outputStream.write(data.toByteArray(Charsets.ISO_8859_1))
                        socket.outputStream.flush()
                    } catch (e: IOException) {
                        throw ObdTransportException(e.message ?: "Write failed", e)
                    }
                }
            }
        }

        override suspend fun close() {
            if (!closed.compareAndSet(false, true)) return
            withContext(ioDispatcher) {
                socket.closeQuietly()
            }
            channel.close()
        }
    }

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val RETRY_PAUSE_MS = 150L

        private fun BluetoothSocket.closeQuietly() {
            try {
                close()
            } catch (_: IOException) {
                // Best-effort cleanup
            }
        }
    }
}
