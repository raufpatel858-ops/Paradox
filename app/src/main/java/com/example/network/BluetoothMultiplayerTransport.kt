package com.example.network

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import com.example.model.BluetoothPeer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID

/**
 * Offline Bluetooth Classic RFCOMM P2P Transport.
 * Allows direct phone-to-phone multiplayer and real-time chat without Wi-Fi, Hotspot, or Internet.
 */
class BluetoothMultiplayerTransport(
    private val context: Context,
    private val scope: CoroutineScope
) {
    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("8ce255c0-200a-11e0-ac64-0800200c9a66")
        const val SERVICE_NAME = "LudoLinkP2P"
    }

    sealed class BtEvent {
        data class Message(val peerId: String, val json: JSONObject) : BtEvent()
        data class Connected(val peerName: String, val isHostSide: Boolean) : BtEvent()
        data object Disconnected : BtEvent()
        data class Error(val message: String) : BtEvent()
    }

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val _events = MutableSharedFlow<BtEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<BtEvent> = _events.asSharedFlow()

    private val _peers = MutableStateFlow<List<BluetoothPeer>>(emptyList())
    val peers: StateFlow<List<BluetoothPeer>> = _peers.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private var serverSocket: BluetoothServerSocket? = null
    private var activeSocket: BluetoothSocket? = null
    private var activeWriter: BufferedWriter? = null

    private var acceptJob: Job? = null
    private var ioJob: Job? = null
    private var receiverRegistered = false

    private val discoveredMap = LinkedHashMap<String, BluetoothPeer>()

    private val discoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    device?.let { dev ->
                        val name = runCatching { dev.name }.getOrNull()?.takeIf { it.isNotBlank() }
                            ?: "Nearby Phone"
                        val peer = BluetoothPeer(name = name, address = dev.address, isBonded = false)
                        discoveredMap.putIfAbsent(peer.address, peer)
                        _peers.value = discoveredMap.values.toList()
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    _isScanning.value = false
                }
            }
        }
    }

    fun isBluetoothAvailable(): Boolean = adapter != null
    fun isBluetoothEnabled(): Boolean = adapter?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun refreshPairedAndScan() {
        val bt = adapter ?: run {
            _events.tryEmit(BtEvent.Error("Bluetooth hardware not available on this device."))
            return
        }
        if (!bt.isEnabled) {
            _events.tryEmit(BtEvent.Error("Turn on Bluetooth to discover nearby players."))
            return
        }

        discoveredMap.clear()
        runCatching {
            bt.bondedDevices?.forEach { dev ->
                val name = dev.name?.takeIf { it.isNotBlank() } ?: "Paired Device"
                discoveredMap[dev.address] = BluetoothPeer(name = name, address = dev.address, isBonded = true)
            }
        }
        _peers.value = discoveredMap.values.toList()

        registerReceiverIfNeeded()
        runCatching {
            if (bt.isDiscovering) bt.cancelDiscovery()
            _isScanning.value = bt.startDiscovery()
        }.onFailure {
            _isScanning.value = false
        }
    }

    @SuppressLint("MissingPermission")
    fun startHosting() {
        stopAll()
        val bt = adapter ?: run {
            _events.tryEmit(BtEvent.Error("Bluetooth hardware unavailable."))
            return
        }
        if (!bt.isEnabled) {
            _events.tryEmit(BtEvent.Error("Please enable Bluetooth first."))
            return
        }

        acceptJob = scope.launch(Dispatchers.IO) {
            try {
                val server = bt.listenUsingRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
                serverSocket = server
                val socket = server.accept()
                runCatching { server.close() }
                serverSocket = null
                handleConnectedSocket(socket, isHostSide = true)
            } catch (e: SecurityException) {
                _events.tryEmit(BtEvent.Error("Bluetooth permission required."))
            } catch (e: Exception) {
                if (isActive) {
                    _events.tryEmit(BtEvent.Error("Bluetooth host stopped: ${e.localizedMessage ?: "error"}"))
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connectToPeer(address: String, helloJson: String) {
        stopAll()
        val bt = adapter ?: return
        ioJob = scope.launch(Dispatchers.IO) {
            try {
                runCatching { bt.cancelDiscovery() }
                _isScanning.value = false
                val device = bt.getRemoteDevice(address)
                val socket = device.createRfcommSocketToServiceRecord(SERVICE_UUID)
                socket.connect()
                handleConnectedSocket(socket, isHostSide = false, initialPayload = helloJson)
            } catch (e: SecurityException) {
                _events.tryEmit(BtEvent.Error("Bluetooth permission denied."))
            } catch (e: Exception) {
                _events.tryEmit(BtEvent.Error("Could not connect via Bluetooth. Make sure friend is hosting LudoLink."))
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun handleConnectedSocket(
        socket: BluetoothSocket,
        isHostSide: Boolean,
        initialPayload: String? = null
    ) {
        activeSocket = socket
        val writer = BufferedWriter(OutputStreamWriter(socket.outputStream, Charsets.UTF_8))
        activeWriter = writer

        if (initialPayload != null) {
            synchronized(writer) {
                writer.write(initialPayload)
                writer.newLine()
                writer.flush()
            }
        }

        val remoteName = runCatching { socket.remoteDevice.name }.getOrNull() ?: "Bluetooth Friend"
        _events.tryEmit(BtEvent.Connected(remoteName, isHostSide))

        ioJob = scope.launch(Dispatchers.IO) {
            try {
                val reader = BufferedReader(InputStreamReader(socket.inputStream, Charsets.UTF_8))
                while (isActive && socket.isConnected) {
                    val line = reader.readLine() ?: break
                    runCatching { JSONObject(line) }.getOrNull()?.let { json ->
                        _events.tryEmit(BtEvent.Message("bt_peer", json))
                    }
                }
            } catch (_: Exception) {
            } finally {
                stopConnectionOnly()
                _events.tryEmit(BtEvent.Disconnected)
            }
        }
    }

    fun send(payload: String) {
        scope.launch(Dispatchers.IO) {
            val writer = activeWriter ?: return@launch
            try {
                synchronized(writer) {
                    writer.write(payload)
                    writer.newLine()
                    writer.flush()
                }
            } catch (_: Exception) {
                _events.tryEmit(BtEvent.Disconnected)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopAll() {
        acceptJob?.cancel()
        acceptJob = null
        ioJob?.cancel()
        ioJob = null
        runCatching { adapter?.cancelDiscovery() }
        _isScanning.value = false
        unregisterReceiverIfNeeded()
        stopConnectionOnly()
    }

    private fun stopConnectionOnly() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        runCatching { activeSocket?.close() }
        activeSocket = null
        activeWriter = null
    }

    private fun registerReceiverIfNeeded() {
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(discoveryReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(discoveryReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    private fun unregisterReceiverIfNeeded() {
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(discoveryReceiver) }
            receiverRegistered = false
        }
    }
}
