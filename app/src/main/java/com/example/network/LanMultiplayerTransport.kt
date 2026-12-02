package com.example.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.example.model.DiscoveredRoom
import com.example.model.GameType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

/**
 * Offline Wi-Fi / Personal Hotspot LAN Transport.
 * Uses TCP sockets for reliable game & chat messaging, plus BOTH Android NsdManager (mDNS)
 * and UDP broadcast beacons so discovery works seamlessly on routers AND mobile hotspots
 * with zero internet connection.
 */
class LanMultiplayerTransport(
    private val context: Context,
    private val scope: CoroutineScope
) {
    companion object {
        const val DEFAULT_TCP_PORT = 45454
        const val DISCOVERY_UDP_PORT = 45455
        const val NSD_SERVICE_TYPE = "_ludolink._tcp."
    }

    sealed class IncomingEvent {
        data class Message(val peerId: String, val json: JSONObject) : IncomingEvent()
        data class PeerDisconnected(val peerId: String) : IncomingEvent()
        data class ConnectionError(val reason: String) : IncomingEvent()
        data object ConnectedToHost : IncomingEvent()
    }

    private val _events = MutableSharedFlow<IncomingEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<IncomingEvent> = _events.asSharedFlow()

    private val _discoveredRooms = MutableStateFlow<List<DiscoveredRoom>>(emptyList())
    val discoveredRooms: StateFlow<List<DiscoveredRoom>> = _discoveredRooms.asStateFlow()

    private val _hostPort = MutableStateFlow(DEFAULT_TCP_PORT)
    val hostPort: StateFlow<Int> = _hostPort.asStateFlow()

    private val _localIp = MutableStateFlow("127.0.0.1")
    val localIp: StateFlow<String> = _localIp.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var clientSocket: Socket? = null
    private var clientWriter: BufferedWriter? = null

    private val hostClients = ConcurrentHashMap<String, ClientConnection>()
    private val roomExpiryMap = ConcurrentHashMap<String, Pair<DiscoveredRoom, Long>>()

    private var acceptJob: Job? = null
    private var beaconJob: Job? = null
    private var scanJob: Job? = null
    private var clientReadJob: Job? = null

    private var nsdManager: NsdManager? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    private var currentRoomName: String = "LudoLink Room"
    private var currentGameType: GameType = GameType.LUDO
    private var currentPlayerCount: Int = 1

    private class ClientConnection(
        val id: String,
        val socket: Socket,
        val writer: BufferedWriter
    )

    fun refreshLocalIp(): String {
        val ip = findLocalIpv4Address() ?: "192.168.43.1"
        _localIp.value = ip
        return ip
    }

    fun startHosting(
        roomName: String,
        gameType: GameType,
        playerCount: Int
    ) {
        stopAll()
        currentRoomName = roomName
        currentGameType = gameType
        currentPlayerCount = playerCount
        refreshLocalIp()

        acceptJob = scope.launch(Dispatchers.IO) {
            try {
                val server = try {
                    ServerSocket(DEFAULT_TCP_PORT)
                } catch (_: Exception) {
                    ServerSocket(0)
                }
                serverSocket = server
                _hostPort.value = server.localPort
                registerNsdService(roomName, server.localPort)
                startUdpBeacon()

                while (isActive && !server.isClosed) {
                    val socket = try {
                        server.accept()
                    } catch (_: Exception) {
                        break
                    }
                    socket.tcpNoDelay = true
                    val peerId = "lan_${socket.inetAddress.hostAddress}_${socket.port}"
                    val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                    val conn = ClientConnection(peerId, socket, writer)
                    hostClients[peerId] = conn
                    launchClientReader(conn)
                }
            } catch (e: Exception) {
                _events.tryEmit(IncomingEvent.ConnectionError("Could not start LAN host: ${e.message}"))
            }
        }
    }

    fun updateHostMetadata(roomName: String, gameType: GameType, playerCount: Int) {
        currentRoomName = roomName
        currentGameType = gameType
        currentPlayerCount = playerCount
    }

    private fun launchClientReader(conn: ClientConnection) {
        scope.launch(Dispatchers.IO) {
            try {
                val reader = BufferedReader(InputStreamReader(conn.socket.getInputStream(), Charsets.UTF_8))
                while (isActive && !conn.socket.isClosed) {
                    val line = reader.readLine() ?: break
                    runCatching { JSONObject(line) }.getOrNull()?.let { json ->
                        _events.tryEmit(IncomingEvent.Message(conn.id, json))
                    }
                }
            } catch (_: Exception) {
            } finally {
                hostClients.remove(conn.id)
                runCatching { conn.socket.close() }
                _events.tryEmit(IncomingEvent.PeerDisconnected(conn.id))
            }
        }
    }

    fun broadcastFromHost(payload: String, excludePeerId: String? = null) {
        scope.launch(Dispatchers.IO) {
            val dead = mutableListOf<String>()
            hostClients.forEach { (id, conn) ->
                if (id != excludePeerId) {
                    try {
                        synchronized(conn.writer) {
                            conn.writer.write(payload)
                            conn.writer.newLine()
                            conn.writer.flush()
                        }
                    } catch (_: Exception) {
                        dead.add(id)
                    }
                }
            }
            dead.forEach { id ->
                hostClients.remove(id)?.let { runCatching { it.socket.close() } }
                _events.tryEmit(IncomingEvent.PeerDisconnected(id))
            }
        }
    }

    fun sendToHost(payload: String) {
        scope.launch(Dispatchers.IO) {
            val writer = clientWriter ?: return@launch
            try {
                synchronized(writer) {
                    writer.write(payload)
                    writer.newLine()
                    writer.flush()
                }
            } catch (e: Exception) {
                _events.tryEmit(IncomingEvent.ConnectionError("Lost connection to host"))
            }
        }
    }

    fun connectToHost(hostAddress: String, port: Int, helloJson: String) {
        stopClientOnly()
        clientReadJob = scope.launch(Dispatchers.IO) {
            try {
                val socket = Socket()
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(hostAddress.trim(), port), 5000)
                clientSocket = socket
                val writer = BufferedWriter(OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8))
                clientWriter = writer
                synchronized(writer) {
                    writer.write(helloJson)
                    writer.newLine()
                    writer.flush()
                }
                _events.tryEmit(IncomingEvent.ConnectedToHost)

                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                while (isActive && !socket.isClosed) {
                    val line = reader.readLine() ?: break
                    runCatching { JSONObject(line) }.getOrNull()?.let { json ->
                        _events.tryEmit(IncomingEvent.Message("host", json))
                    }
                }
            } catch (e: Exception) {
                _events.tryEmit(IncomingEvent.ConnectionError("Unable to connect to $hostAddress:$port (${e.localizedMessage ?: "timeout"})"))
            } finally {
                stopClientOnly()
                _events.tryEmit(IncomingEvent.PeerDisconnected("host"))
            }
        }
    }

    fun startDiscovery() {
        stopDiscovery()
        acquireMulticastLock()
        startNsdDiscovery()

        scanJob = scope.launch(Dispatchers.IO) {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket(null).apply {
                    reuseAddress = true
                    bind(InetSocketAddress(DISCOVERY_UDP_PORT))
                    soTimeout = 1000
                }
                val buffer = ByteArray(1024)
                while (isActive) {
                    val now = System.currentTimeMillis()
                    roomExpiryMap.entries.removeIf { now - it.value.second > 5000L }
                    _discoveredRooms.value = roomExpiryMap.values.map { it.first }
                        .sortedBy { it.roomName }

                    try {
                        val packet = DatagramPacket(buffer, buffer.size)
                        socket.receive(packet)
                        val text = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val obj = JSONObject(text)
                        if (obj.optString("app") == "LudoLink") {
                            val senderIp = packet.address.hostAddress ?: continue
                            val port = obj.optInt("port", DEFAULT_TCP_PORT)
                            val game = GameType.entries.firstOrNull { it.name == obj.optString("game") }
                                ?: GameType.LUDO
                            val room = DiscoveredRoom(
                                id = "${senderIp}:$port",
                                roomName = obj.optString("room", "LudoLink Room"),
                                hostAddress = senderIp,
                                port = port,
                                gameType = game,
                                playerCount = obj.optInt("players", 1),
                                maxPlayers = game.maxPlayers
                            )
                            roomExpiryMap[room.id] = room to System.currentTimeMillis()
                            _discoveredRooms.value = roomExpiryMap.values.map { it.first }
                                .sortedBy { it.roomName }
                        }
                    } catch (_: Exception) {
                        // Socket timeout is normal
                    }
                }
            } catch (_: Exception) {
            } finally {
                runCatching { socket?.close() }
            }
        }
    }

    fun stopDiscovery() {
        scanJob?.cancel()
        scanJob = null
        discoveryListener?.let { listener ->
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
        releaseMulticastLock()
    }

    fun stopAll() {
        stopDiscovery()
        beaconJob?.cancel()
        beaconJob = null
        acceptJob?.cancel()
        acceptJob = null

        registrationListener?.let { listener ->
            runCatching { nsdManager?.unregisterService(listener) }
        }
        registrationListener = null

        hostClients.values.forEach { runCatching { it.socket.close() } }
        hostClients.clear()

        runCatching { serverSocket?.close() }
        serverSocket = null

        stopClientOnly()
    }

    private fun stopClientOnly() {
        clientReadJob?.cancel()
        clientReadJob = null
        runCatching { clientSocket?.close() }
        clientSocket = null
        clientWriter = null
    }

    private fun startUdpBeacon() {
        beaconJob?.cancel()
        beaconJob = scope.launch(Dispatchers.IO) {
            var udpSocket: DatagramSocket? = null
            try {
                udpSocket = DatagramSocket().apply { broadcast = true }
                while (isActive) {
                    val payload = JSONObject().apply {
                        put("app", "LudoLink")
                        put("room", currentRoomName)
                        put("game", currentGameType.name)
                        put("port", _hostPort.value)
                        put("players", currentPlayerCount)
                    }.toString().toByteArray(Charsets.UTF_8)

                    val targets = buildSet {
                        add(InetAddress.getByName("255.255.255.255"))
                        computeSubnetBroadcast()?.let(::add)
                    }
                    targets.forEach { addr ->
                        runCatching {
                            udpSocket.send(DatagramPacket(payload, payload.size, addr, DISCOVERY_UDP_PORT))
                        }
                    }
                    delay(1200)
                }
            } catch (_: Exception) {
            } finally {
                runCatching { udpSocket?.close() }
            }
        }
    }

    private fun registerNsdService(roomName: String, port: Int) {
        val manager = (context.getSystemService(Context.NSD_SERVICE) as? NsdManager) ?: return
        nsdManager = manager
        val safeName = roomName.replace(Regex("[^A-Za-z0-9 _-]"), "").take(24).ifBlank { "LudoLink" }
        val info = NsdServiceInfo().apply {
            serviceName = "LudoLink_$safeName"
            serviceType = NSD_SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    private fun startNsdDiscovery() {
        val manager = (context.getSystemService(Context.NSD_SERVICE) as? NsdManager) ?: return
        nsdManager = manager
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType == NSD_SERVICE_TYPE && service.serviceName.startsWith("LudoLink_")) {
                    runCatching {
                        @Suppress("DEPRECATION")
                        manager.resolveService(service, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val host = serviceInfo.host?.hostAddress ?: return
                                val port = serviceInfo.port
                                val roomName = serviceInfo.serviceName.removePrefix("LudoLink_")
                                    .ifBlank { "LudoLink Room" }
                                val room = DiscoveredRoom(
                                    id = "$host:$port",
                                    roomName = roomName,
                                    hostAddress = host,
                                    port = port,
                                    gameType = GameType.LUDO,
                                    playerCount = 1,
                                    maxPlayers = 4
                                )
                                roomExpiryMap[room.id] = room to System.currentTimeMillis()
                                _discoveredRooms.value = roomExpiryMap.values.map { it.first }
                                    .sortedBy { it.roomName }
                            }
                        })
                    }
                }
            }
            override fun onServiceLost(service: NsdServiceInfo) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        discoveryListener = listener
        runCatching { manager.discoverServices(NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    private fun acquireMulticastLock() {
        runCatching {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("ludolink_mdns")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }

    private fun findLocalIpv4Address(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces().toList()
            val candidates = interfaces.filter { it.isUp && !it.isLoopback }
                .flatMap { ni ->
                    ni.inetAddresses.toList().filterIsInstance<Inet4Address>()
                        .filter { !it.isLoopbackAddress }
                        .map { ni.name to it.hostAddress }
                }
            candidates.firstOrNull { (name, ip) ->
                (name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan")) &&
                    ip != null && !ip.startsWith("127.")
            }?.second ?: candidates.firstOrNull { (_, ip) ->
                ip != null && (ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172."))
            }?.second ?: candidates.firstOrNull()?.second
        }.getOrNull()
    }

    private fun computeSubnetBroadcast(): InetAddress? {
        return runCatching {
            val ip = findLocalIpv4Address() ?: return null
            val parts = ip.split(".")
            if (parts.size == 4) {
                InetAddress.getByName("${parts[0]}.${parts[1]}.${parts[2]}.255")
            } else null
        }.getOrNull()
    }
}
