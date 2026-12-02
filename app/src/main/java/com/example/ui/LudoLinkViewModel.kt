package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.PlayerPreferences
import com.example.game.DropFourEngine
import com.example.game.LudoEngine
import com.example.model.BluetoothPeer
import com.example.model.ChatMessage
import com.example.model.ConnectionMode
import com.example.model.DiscoveredRoom
import com.example.model.DropFourState
import com.example.model.GameType
import com.example.model.LudoGameState
import com.example.model.PlayerColor
import com.example.model.PlayerSlot
import com.example.network.BluetoothMultiplayerTransport
import com.example.network.LanMultiplayerTransport
import com.example.network.WireProtocol
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

sealed class NavDestination {
    data object Home : NavDestination()
    data object Lobby : NavDestination()
    data object Game : NavDestination()
}

data class LudoLinkUiState(
    val localPlayerId: String = "",
    val playerName: String = "Player",
    val preferredColor: PlayerColor = PlayerColor.RED,
    val selectedGame: GameType = GameType.LUDO,
    val connectionMode: ConnectionMode = ConnectionMode.WIFI_LAN,
    val isHost: Boolean = true,
    val isConnectedToLobby: Boolean = false,
    val isHostingActive: Boolean = false,
    val roomName: String = "LudoLink Arena",
    val hostIp: String = "",
    val hostPort: Int = LanMultiplayerTransport.DEFAULT_TCP_PORT,
    val discoveredRooms: List<DiscoveredRoom> = emptyList(),
    val bluetoothPeers: List<BluetoothPeer> = emptyList(),
    val isBluetoothScanning: Boolean = false,
    val players: List<PlayerSlot> = emptyList(),
    val ludoState: LudoGameState? = null,
    val dropFourState: DropFourState? = null,
    val chatMessages: List<ChatMessage> = emptyList(),
    val unreadChatCount: Int = 0,
    val isChatOpen: Boolean = false,
    val latestChatPreview: ChatMessage? = null,
    val statusBanner: String? = null,
    val currentScreen: NavDestination = NavDestination.Home,
    val isRollingDiceAnim: Boolean = false
)

class LudoLinkViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = PlayerPreferences(application)
    private val lanTransport = LanMultiplayerTransport(application, viewModelScope)
    private val btTransport = BluetoothMultiplayerTransport(application, viewModelScope)

    private val localId = UUID.randomUUID().toString().take(8)
    private val peerIdToPlayerId = mutableMapOf<String, String>()

    private val _uiState = MutableStateFlow(LudoLinkUiState(localPlayerId = localId))
    val uiState: StateFlow<LudoLinkUiState> = _uiState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private var botTurnJob: Job? = null
    private var previewDismissJob: Job? = null

    init {
        viewModelScope.launch {
            val saved = prefs.profileFlow.first()
            _uiState.update {
                it.copy(
                    playerName = saved.name,
                    preferredColor = saved.preferredColor,
                    roomName = "${saved.name}'s Room"
                )
            }
        }

        viewModelScope.launch {
            lanTransport.discoveredRooms.collect { rooms ->
                _uiState.update { it.copy(discoveredRooms = rooms) }
            }
        }
        viewModelScope.launch {
            lanTransport.hostPort.collect { port ->
                _uiState.update { it.copy(hostPort = port) }
            }
        }
        viewModelScope.launch {
            lanTransport.localIp.collect { ip ->
                _uiState.update { it.copy(hostIp = ip) }
            }
        }
        viewModelScope.launch {
            btTransport.peers.collect { peers ->
                _uiState.update { it.copy(bluetoothPeers = peers) }
            }
        }
        viewModelScope.launch {
            btTransport.isScanning.collect { scanning ->
                _uiState.update { it.copy(isBluetoothScanning = scanning) }
            }
        }

        observeLanEvents()
        observeBluetoothEvents()
    }

    fun updateProfile(name: String, color: PlayerColor) {
        val clean = name.take(18)
        _uiState.update {
            it.copy(
                playerName = clean,
                preferredColor = color,
                roomName = if (clean.isNotBlank()) "${clean.trim()}'s Room" else "LudoLink Room"
            )
        }
        viewModelScope.launch {
            prefs.saveProfile(clean, color)
        }
    }

    fun selectGame(gameType: GameType) {
        _uiState.update { it.copy(selectedGame = gameType) }
        val state = _uiState.value
        if (state.isHost && state.currentScreen == NavDestination.Lobby) {
            if (state.connectionMode == ConnectionMode.PASS_AND_PLAY) {
                setupPassAndPlayPlayers(gameType)
            } else if (state.connectionMode == ConnectionMode.SOLO_BOT) {
                setupSoloBotPlayers(gameType)
            } else {
                val trimmed = trimPlayersForGame(state.players, gameType)
                _uiState.update { it.copy(players = trimmed) }
                broadcastLobbyState()
            }
        }
    }

    fun enterMode(mode: ConnectionMode) {
        stopAllConnections()
        val state = _uiState.value
        val hostPlayer = PlayerSlot(
            id = localId,
            name = state.playerName.ifBlank { "Player" },
            color = state.preferredColor,
            isHost = true
        )

        when (mode) {
            ConnectionMode.WIFI_LAN -> {
                val ip = lanTransport.refreshLocalIp()
                _uiState.update {
                    it.copy(
                        connectionMode = mode,
                        isHost = true,
                        isHostingActive = false,
                        isConnectedToLobby = false,
                        hostIp = ip,
                        players = listOf(hostPlayer),
                        chatMessages = emptyList(),
                        unreadChatCount = 0,
                        statusBanner = null,
                        currentScreen = NavDestination.Lobby
                    )
                }
                lanTransport.startDiscovery()
            }
            ConnectionMode.BLUETOOTH_P2P -> {
                _uiState.update {
                    it.copy(
                        connectionMode = mode,
                        isHost = true,
                        isHostingActive = false,
                        isConnectedToLobby = false,
                        players = listOf(hostPlayer),
                        chatMessages = emptyList(),
                        unreadChatCount = 0,
                        statusBanner = null,
                        currentScreen = NavDestination.Lobby
                    )
                }
            }
            ConnectionMode.PASS_AND_PLAY -> {
                _uiState.update {
                    it.copy(
                        connectionMode = mode,
                        isHost = true,
                        isConnectedToLobby = true,
                        chatMessages = emptyList(),
                        unreadChatCount = 0,
                        statusBanner = null,
                        currentScreen = NavDestination.Lobby
                    )
                }
                setupPassAndPlayPlayers(state.selectedGame)
                appendSystemChat("Pass & Play ready! Hand the phone around after each turn.")
            }
            ConnectionMode.SOLO_BOT -> {
                _uiState.update {
                    it.copy(
                        connectionMode = mode,
                        isHost = true,
                        isConnectedToLobby = true,
                        chatMessages = emptyList(),
                        unreadChatCount = 0,
                        statusBanner = null,
                        currentScreen = NavDestination.Lobby
                    )
                }
                setupSoloBotPlayers(state.selectedGame)
                appendSystemChat("Offline Solo Arena ready with tactical AI bots.")
            }
        }
    }

    fun startLanHost() {
        val state = _uiState.value
        val hostSlot = PlayerSlot(
            id = localId,
            name = state.playerName.ifBlank { "Host" },
            color = state.preferredColor,
            isHost = true
        )
        lanTransport.stopDiscovery()
        lanTransport.startHosting(state.roomName, state.selectedGame, 1)
        _uiState.update {
            it.copy(
                isHost = true,
                isHostingActive = true,
                isConnectedToLobby = true,
                players = listOf(hostSlot),
                statusBanner = "Hosting offline room on Wi-Fi/Hotspot"
            )
        }
        appendSystemChat("Room open! Friends on the same Wi-Fi or Hotspot can join now.")
    }

    fun joinLanRoom(hostAddress: String, port: Int = LanMultiplayerTransport.DEFAULT_TCP_PORT) {
        if (hostAddress.isBlank()) {
            _snackbarEvents.tryEmit("Enter a valid local IP address")
            return
        }
        val state = _uiState.value
        lanTransport.stopDiscovery()
        _uiState.update {
            it.copy(
                isHost = false,
                isHostingActive = false,
                statusBanner = "Connecting to $hostAddress..."
            )
        }
        lanTransport.connectToHost(
            hostAddress = hostAddress,
            port = port,
            helloJson = WireProtocol.hello(localId, state.playerName.ifBlank { "Guest" })
        )
    }

    fun startBluetoothHost() {
        if (!btTransport.isBluetoothAvailable()) {
            _snackbarEvents.tryEmit("Bluetooth hardware not available on this device.")
            return
        }
        if (!btTransport.isBluetoothEnabled()) {
            _snackbarEvents.tryEmit("Please enable Bluetooth in device settings.")
            return
        }
        val state = _uiState.value
        val hostSlot = PlayerSlot(
            id = localId,
            name = state.playerName.ifBlank { "Host" },
            color = state.preferredColor,
            isHost = true
        )
        btTransport.startHosting()
        _uiState.update {
            it.copy(
                isHost = true,
                isHostingActive = true,
                isConnectedToLobby = true,
                players = listOf(hostSlot),
                statusBanner = "Waiting for a Bluetooth friend to connect..."
            )
        }
        appendSystemChat("Bluetooth P2P host active. Ask your friend to tap your device name.")
    }

    fun scanBluetoothPeers() {
        btTransport.refreshPairedAndScan()
    }

    fun joinBluetoothPeer(peer: BluetoothPeer) {
        val state = _uiState.value
        _uiState.update {
            it.copy(
                isHost = false,
                isHostingActive = false,
                statusBanner = "Connecting to ${peer.name} via Bluetooth..."
            )
        }
        btTransport.connectToPeer(
            address = peer.address,
            helloJson = WireProtocol.hello(localId, state.playerName.ifBlank { "Guest" })
        )
    }

    fun addBotToLobby() {
        val state = _uiState.value
        if (!state.isHost) return
        if (state.players.size >= state.selectedGame.maxPlayers) {
            _snackbarEvents.tryEmit("Room is already full (${state.selectedGame.maxPlayers} players max)")
            return
        }
        val usedColors = state.players.map { it.color }.toSet()
        val nextColor = PlayerColor.entries.firstOrNull { it !in usedColors } ?: return
        val botNames = listOf("Bot Ava", "Bot Kabir", "Bot Zoya", "Bot Arjun")
        val existingNames = state.players.map { it.name }.toSet()
        val botName = botNames.firstOrNull { it !in existingNames } ?: "Bot ${state.players.size + 1}"
        val bot = PlayerSlot(
            id = "bot_${UUID.randomUUID().toString().take(5)}",
            name = botName,
            color = nextColor,
            isHost = false,
            isBot = true
        )
        _uiState.update { it.copy(players = it.players + bot) }
        broadcastLobbyState()
        appendSystemChat("$botName joined the table.")
    }

    fun addPassAndPlayPlayer() {
        val state = _uiState.value
        if (state.connectionMode != ConnectionMode.PASS_AND_PLAY) return
        if (state.players.size >= state.selectedGame.maxPlayers) return
        val usedColors = state.players.map { it.color }.toSet()
        val nextColor = PlayerColor.entries.firstOrNull { it !in usedColors } ?: return
        val idx = state.players.size + 1
        val slot = PlayerSlot(
            id = "local_$idx",
            name = "Player $idx",
            color = nextColor,
            isHost = false
        )
        _uiState.update { it.copy(players = it.players + slot) }
    }

    fun removePlayerFromLobby(playerId: String) {
        val state = _uiState.value
        if (!state.isHost || playerId == localId) return
        val removed = state.players.firstOrNull { it.id == playerId } ?: return
        _uiState.update { it.copy(players = it.players.filterNot { p -> p.id == playerId }) }
        broadcastLobbyState()
        appendSystemChat("${removed.name} left the lobby.")
    }

    fun updatePassAndPlayName(playerId: String, newName: String) {
        _uiState.update { state ->
            state.copy(
                players = state.players.map { p ->
                    if (p.id == playerId) p.copy(name = newName.take(16)) else p
                }
            )
        }
    }

    fun startMatch() {
        val state = _uiState.value
        if (!state.isHost) return
        if (state.players.size < state.selectedGame.minPlayers) {
            _snackbarEvents.tryEmit("Need at least ${state.selectedGame.minPlayers} players (add a friend or Bot).")
            return
        }
        val activePlayers = trimPlayersForGame(state.players, state.selectedGame)

        when (state.selectedGame) {
            GameType.LUDO -> {
                val initial = LudoEngine.createInitialState(activePlayers)
                _uiState.update {
                    it.copy(
                        players = activePlayers,
                        ludoState = initial,
                        dropFourState = null,
                        currentScreen = NavDestination.Game
                    )
                }
                sendHostPacket(WireProtocol.startGame(GameType.LUDO))
                sendHostPacket(WireProtocol.ludoState(initial))
                scheduleBotTurnIfNeeded()
            }
            GameType.DROP_FOUR -> {
                val initial = DropFourEngine.createInitialState(activePlayers)
                _uiState.update {
                    it.copy(
                        players = activePlayers,
                        dropFourState = initial,
                        ludoState = null,
                        currentScreen = NavDestination.Game
                    )
                }
                sendHostPacket(WireProtocol.startGame(GameType.DROP_FOUR))
                sendHostPacket(WireProtocol.drop4State(initial))
                scheduleBotTurnIfNeeded()
            }
        }
        appendSystemChat("${state.selectedGame.displayName} match started!")
    }

    fun rematch() {
        val state = _uiState.value
        if (!state.isHost) {
            sendGuestPacket(WireProtocol.gameAction(localId, "REMATCH"))
            return
        }
        startMatch()
    }

    fun returnToLobbyFromGame() {
        botTurnJob?.cancel()
        val state = _uiState.value
        if (state.isHost && (state.connectionMode == ConnectionMode.WIFI_LAN || state.connectionMode == ConnectionMode.BLUETOOTH_P2P)) {
            sendHostPacket(WireProtocol.returnLobby())
        }
        _uiState.update {
            it.copy(
                ludoState = null,
                dropFourState = null,
                currentScreen = NavDestination.Lobby
            )
        }
    }

    fun leaveLobbyToHome() {
        botTurnJob?.cancel()
        stopAllConnections()
        _uiState.update {
            it.copy(
                isHostingActive = false,
                isConnectedToLobby = false,
                players = emptyList(),
                ludoState = null,
                dropFourState = null,
                chatMessages = emptyList(),
                unreadChatCount = 0,
                isChatOpen = false,
                latestChatPreview = null,
                statusBanner = null,
                currentScreen = NavDestination.Home
            )
        }
    }

    // --- Ludo Actions ---

    fun onRollDiceClicked() {
        val state = _uiState.value
        val ludo = state.ludoState ?: return
        val current = ludo.currentPlayer ?: return
        if (ludo.isGameOver || ludo.hasRolled || state.isRollingDiceAnim) return

        // Verify turn ownership for networked modes
        if (isNetworkedMode(state.connectionMode) && current.id != localId) {
            _snackbarEvents.tryEmit("Wait for ${current.name}'s turn!")
            return
        }
        if (current.isBot) return

        if (state.isHost) {
            performHostRollDice()
        } else {
            sendGuestPacket(WireProtocol.gameAction(localId, "ROLL_DICE"))
        }
    }

    fun onLudoTokenClicked(tokenId: Int) {
        val state = _uiState.value
        val ludo = state.ludoState ?: return
        val current = ludo.currentPlayer ?: return
        if (ludo.isGameOver || !ludo.hasRolled) return
        if (tokenId !in ludo.movableTokenIds) return

        if (isNetworkedMode(state.connectionMode) && current.id != localId) return
        if (current.isBot) return

        if (state.isHost) {
            performHostMoveToken(tokenId)
        } else {
            sendGuestPacket(WireProtocol.gameAction(localId, "MOVE_TOKEN", tokenId))
        }
    }

    // --- Drop 4 Actions ---

    fun onDropColumnClicked(col: Int) {
        val state = _uiState.value
        val drop4 = state.dropFourState ?: return
        val current = drop4.currentPlayer ?: return
        if (drop4.isGameOver) return

        if (isNetworkedMode(state.connectionMode) && current.id != localId) {
            _snackbarEvents.tryEmit("Wait for ${current.name}'s move!")
            return
        }
        if (current.isBot) return

        if (state.isHost) {
            performHostDropDisc(col)
        } else {
            sendGuestPacket(WireProtocol.gameAction(localId, "DROP_DISC", col))
        }
    }

    // --- Real-time Chat ---

    fun setChatOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isChatOpen = open,
                unreadChatCount = if (open) 0 else it.unreadChatCount,
                latestChatPreview = if (open) null else it.latestChatPreview
            )
        }
    }

    fun sendChatText(text: String, isReaction: Boolean = false) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        val state = _uiState.value
        val mySlot = state.players.firstOrNull { it.id == localId }
        val senderColor = mySlot?.color ?: state.preferredColor
        val senderName = mySlot?.name ?: state.playerName.ifBlank { "Player" }

        val msg = ChatMessage(
            id = UUID.randomUUID().toString(),
            senderId = localId,
            senderName = senderName,
            senderColor = senderColor,
            text = trimmed,
            timestampMs = System.currentTimeMillis(),
            isSystem = false,
            isReaction = isReaction
        )

        if (!isNetworkedMode(state.connectionMode)) {
            appendChatMessage(msg, fromRemote = false)
        } else if (state.isHost) {
            appendChatMessage(msg, fromRemote = false)
            sendHostPacket(WireProtocol.chatMsg(msg))
        } else {
            // Show optimistically locally? Let's show immediately and host relays to others
            appendChatMessage(msg, fromRemote = false)
            sendGuestPacket(WireProtocol.chatMsg(msg))
        }
    }

    // --- Host Authoritative Game Execution ---

    private fun performHostRollDice() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRollingDiceAnim = true) }
            delay(280)
            val currentLudo = _uiState.value.ludoState ?: run {
                _uiState.update { it.copy(isRollingDiceAnim = false) }
                return@launch
            }
            val result = LudoEngine.rollDice(currentLudo)
            _uiState.update {
                it.copy(
                    ludoState = result.newState,
                    isRollingDiceAnim = false
                )
            }
            sendHostPacket(WireProtocol.ludoState(result.newState))
            result.systemChatEvent?.let { appendSystemChat(it, broadcast = true) }
            scheduleBotTurnIfNeeded()
        }
    }

    private fun performHostMoveToken(tokenId: Int) {
        val currentLudo = _uiState.value.ludoState ?: return
        val result = LudoEngine.moveToken(currentLudo, tokenId)
        _uiState.update { it.copy(ludoState = result.newState) }
        sendHostPacket(WireProtocol.ludoState(result.newState))
        result.systemChatEvent?.let { appendSystemChat(it, broadcast = true) }
        scheduleBotTurnIfNeeded()
    }

    private fun performHostDropDisc(col: Int) {
        val currentDrop = _uiState.value.dropFourState ?: return
        val next = DropFourEngine.dropDisc(currentDrop, col)
        _uiState.update { it.copy(dropFourState = next) }
        sendHostPacket(WireProtocol.drop4State(next))
        if (next.winnerIndex != null) {
            val winnerName = next.players.getOrNull(next.winnerIndex)?.name ?: "Player"
            appendSystemChat("$winnerName connected 4 and won! 🏆", broadcast = true)
        } else if (next.isDraw) {
            appendSystemChat("Drop 4 ended in a draw!", broadcast = true)
        }
        scheduleBotTurnIfNeeded()
    }

    private fun scheduleBotTurnIfNeeded() {
        botTurnJob?.cancel()
        val state = _uiState.value
        if (!state.isHost) return

        val ludo = state.ludoState
        if (ludo != null && !ludo.isGameOver && ludo.currentPlayer?.isBot == true) {
            botTurnJob = viewModelScope.launch {
                delay(650)
                val latest = _uiState.value.ludoState ?: return@launch
                if (latest.isGameOver || latest.currentPlayer?.isBot != true) return@launch
                if (!latest.hasRolled) {
                    val rollResult = LudoEngine.rollDice(latest)
                    _uiState.update { it.copy(ludoState = rollResult.newState) }
                    sendHostPacket(WireProtocol.ludoState(rollResult.newState))
                    rollResult.systemChatEvent?.let { appendSystemChat(it, broadcast = true) }
                    delay(650)
                    val afterRoll = _uiState.value.ludoState ?: return@launch
                    if (afterRoll.hasRolled && afterRoll.currentPlayer?.isBot == true) {
                        val chosen = LudoEngine.chooseBotToken(afterRoll)
                        if (chosen != null) {
                            performHostMoveToken(chosen)
                        }
                    } else {
                        scheduleBotTurnIfNeeded()
                    }
                } else {
                    val chosen = LudoEngine.chooseBotToken(latest)
                    if (chosen != null) {
                        performHostMoveToken(chosen)
                    }
                }
            }
            return
        }

        val drop4 = state.dropFourState
        if (drop4 != null && !drop4.isGameOver && drop4.currentPlayer?.isBot == true) {
            botTurnJob = viewModelScope.launch {
                delay(600)
                val latest = _uiState.value.dropFourState ?: return@launch
                if (latest.isGameOver || latest.currentPlayer?.isBot != true) return@launch
                val col = DropFourEngine.chooseBotColumn(latest) ?: return@launch
                performHostDropDisc(col)
            }
        }
    }

    // --- Transport Observers ---

    private fun observeLanEvents() {
        viewModelScope.launch {
            lanTransport.events.collect { event ->
                when (event) {
                    is LanMultiplayerTransport.IncomingEvent.ConnectedToHost -> {
                        _uiState.update {
                            it.copy(
                                isConnectedToLobby = true,
                                statusBanner = "Connected to offline LAN room!"
                            )
                        }
                    }
                    is LanMultiplayerTransport.IncomingEvent.Message -> {
                        handleIncomingJson(event.peerId, event.json)
                    }
                    is LanMultiplayerTransport.IncomingEvent.PeerDisconnected -> {
                        handlePeerDisconnected(event.peerId)
                    }
                    is LanMultiplayerTransport.IncomingEvent.ConnectionError -> {
                        _uiState.update { it.copy(statusBanner = event.reason) }
                        _snackbarEvents.tryEmit(event.reason)
                    }
                }
            }
        }
    }

    private fun observeBluetoothEvents() {
        viewModelScope.launch {
            btTransport.events.collect { event ->
                when (event) {
                    is BluetoothMultiplayerTransport.BtEvent.Connected -> {
                        _uiState.update {
                            it.copy(
                                isConnectedToLobby = true,
                                statusBanner = "Bluetooth linked with ${event.peerName}"
                            )
                        }
                        if (event.isHostSide) {
                            broadcastLobbyState()
                        }
                    }
                    is BluetoothMultiplayerTransport.BtEvent.Message -> {
                        handleIncomingJson(event.peerId, event.json)
                    }
                    is BluetoothMultiplayerTransport.BtEvent.Disconnected -> {
                        handlePeerDisconnected("bt_peer")
                    }
                    is BluetoothMultiplayerTransport.BtEvent.Error -> {
                        _uiState.update { it.copy(statusBanner = event.message) }
                        _snackbarEvents.tryEmit(event.message)
                    }
                }
            }
        }
    }

    private fun handleIncomingJson(peerId: String, json: JSONObject) {
        val state = _uiState.value
        when (json.optString("type")) {
            WireProtocol.TYPE_HELLO -> {
                if (!state.isHost) return
                val guestId = json.optString("playerId").ifBlank { peerId }
                val guestName = json.optString("playerName").ifBlank { "Friend" }
                peerIdToPlayerId[peerId] = guestId

                if (state.players.size >= state.selectedGame.maxPlayers) {
                    _snackbarEvents.tryEmit("$guestName tried to join, but room is full.")
                    return
                }
                if (state.players.none { it.id == guestId }) {
                    val usedColors = state.players.map { it.color }.toSet()
                    val color = PlayerColor.entries.firstOrNull { it !in usedColors } ?: PlayerColor.BLUE
                    val newSlot = PlayerSlot(
                        id = guestId,
                        name = guestName,
                        color = color,
                        isHost = false
                    )
                    _uiState.update { it.copy(players = it.players + newSlot) }
                    broadcastLobbyState()
                    appendSystemChat("$guestName joined the room!", broadcast = true)
                }
            }

            WireProtocol.TYPE_LOBBY_STATE -> {
                if (state.isHost) return
                val room = json.optString("roomName", state.roomName)
                val game = GameType.entries.firstOrNull { it.name == json.optString("gameType") }
                    ?: GameType.LUDO
                val players = WireProtocol.parsePlayers(json.getJSONArray("players"))
                _uiState.update {
                    it.copy(
                        roomName = room,
                        selectedGame = game,
                        players = players,
                        isConnectedToLobby = true
                    )
                }
            }

            WireProtocol.TYPE_CHAT_MSG -> {
                val msg = WireProtocol.parseChatMsg(json)
                if (state.isHost) {
                    // Relay chat message to all other connected LAN peers
                    if (msg.senderId != localId) {
                        appendChatMessage(msg, fromRemote = true)
                        if (state.connectionMode == ConnectionMode.WIFI_LAN) {
                            lanTransport.broadcastFromHost(WireProtocol.chatMsg(msg), excludePeerId = peerId)
                        }
                    }
                } else {
                    if (msg.senderId != localId) {
                        appendChatMessage(msg, fromRemote = true)
                    }
                }
            }

            WireProtocol.TYPE_START_GAME -> {
                if (state.isHost) return
                val game = GameType.entries.firstOrNull { it.name == json.optString("gameType") }
                    ?: GameType.LUDO
                _uiState.update {
                    it.copy(
                        selectedGame = game,
                        currentScreen = NavDestination.Game
                    )
                }
            }

            WireProtocol.TYPE_RETURN_LOBBY -> {
                if (state.isHost) return
                _uiState.update {
                    it.copy(
                        ludoState = null,
                        dropFourState = null,
                        currentScreen = NavDestination.Lobby
                    )
                }
            }

            WireProtocol.TYPE_GAME_ACTION -> {
                if (!state.isHost) return
                val actorId = json.optString("playerId")
                val action = json.optString("action")
                val arg = json.optInt("arg", -1)
                when (action) {
                    "ROLL_DICE" -> {
                        val current = state.ludoState?.currentPlayer
                        if (current?.id == actorId) performHostRollDice()
                    }
                    "MOVE_TOKEN" -> {
                        val current = state.ludoState?.currentPlayer
                        if (current?.id == actorId) performHostMoveToken(arg)
                    }
                    "DROP_DISC" -> {
                        val current = state.dropFourState?.currentPlayer
                        if (current?.id == actorId) performHostDropDisc(arg)
                    }
                    "REMATCH" -> {
                        startMatch()
                    }
                }
            }

            WireProtocol.TYPE_LUDO_STATE -> {
                if (state.isHost) return
                val ludo = WireProtocol.parseLudoState(json)
                _uiState.update {
                    it.copy(
                        selectedGame = GameType.LUDO,
                        ludoState = ludo,
                        dropFourState = null,
                        currentScreen = NavDestination.Game
                    )
                }
            }

            WireProtocol.TYPE_DROP4_STATE -> {
                if (state.isHost) return
                val drop4 = WireProtocol.parseDrop4State(json)
                _uiState.update {
                    it.copy(
                        selectedGame = GameType.DROP_FOUR,
                        dropFourState = drop4,
                        ludoState = null,
                        currentScreen = NavDestination.Game
                    )
                }
            }
        }
    }

    private fun handlePeerDisconnected(peerId: String) {
        val state = _uiState.value
        if (!state.isHost) {
            if (state.isConnectedToLobby) {
                _snackbarEvents.tryEmit("Disconnected from host.")
                _uiState.update {
                    it.copy(
                        isConnectedToLobby = false,
                        statusBanner = "Host disconnected."
                    )
                }
            }
            return
        }
        val playerId = peerIdToPlayerId.remove(peerId) ?: return
        val departing = state.players.firstOrNull { it.id == playerId } ?: return
        _uiState.update { s ->
            s.copy(players = s.players.filterNot { it.id == playerId })
        }
        broadcastLobbyState()
        appendSystemChat("${departing.name} disconnected.", broadcast = true)
    }

    // --- Helpers ---

    private fun setupPassAndPlayPlayers(gameType: GameType) {
        val myName = _uiState.value.playerName.ifBlank { "Player 1" }
        val myColor = _uiState.value.preferredColor
        val otherColors = PlayerColor.entries.filter { it != myColor }
        val p1 = PlayerSlot(id = localId, name = myName, color = myColor, isHost = true)
        val p2 = PlayerSlot(id = "local_2", name = "Player 2", color = otherColors[0], isHost = false)
        val list = if (gameType == GameType.LUDO) {
            listOf(p1, p2)
        } else {
            listOf(p1, p2)
        }
        _uiState.update { it.copy(players = list) }
    }

    private fun setupSoloBotPlayers(gameType: GameType) {
        val myName = _uiState.value.playerName.ifBlank { "You" }
        val myColor = _uiState.value.preferredColor
        val otherColors = PlayerColor.entries.filter { it != myColor }
        val me = PlayerSlot(id = localId, name = myName, color = myColor, isHost = true)
        val bots = if (gameType == GameType.LUDO) {
            listOf(
                PlayerSlot(id = "bot_1", name = "Bot Ava", color = otherColors[0], isBot = true),
                PlayerSlot(id = "bot_2", name = "Bot Kabir", color = otherColors[1], isBot = true),
                PlayerSlot(id = "bot_3", name = "Bot Zoya", color = otherColors[2], isBot = true)
            )
        } else {
            listOf(PlayerSlot(id = "bot_1", name = "Bot Ava", color = otherColors[0], isBot = true))
        }
        _uiState.update { it.copy(players = listOf(me) + bots) }
    }

    private fun trimPlayersForGame(players: List<PlayerSlot>, gameType: GameType): List<PlayerSlot> =
        players.take(gameType.maxPlayers)

    private fun broadcastLobbyState() {
        val state = _uiState.value
        if (!state.isHost) return
        if (state.connectionMode == ConnectionMode.WIFI_LAN) {
            lanTransport.updateHostMetadata(state.roomName, state.selectedGame, state.players.size)
            lanTransport.broadcastFromHost(
                WireProtocol.lobbyState(state.roomName, state.selectedGame, state.players)
            )
        } else if (state.connectionMode == ConnectionMode.BLUETOOTH_P2P) {
            btTransport.send(WireProtocol.lobbyState(state.roomName, state.selectedGame, state.players))
        }
    }

    private fun sendHostPacket(payload: String) {
        when (_uiState.value.connectionMode) {
            ConnectionMode.WIFI_LAN -> lanTransport.broadcastFromHost(payload)
            ConnectionMode.BLUETOOTH_P2P -> btTransport.send(payload)
            else -> Unit
        }
    }

    private fun sendGuestPacket(payload: String) {
        when (_uiState.value.connectionMode) {
            ConnectionMode.WIFI_LAN -> lanTransport.sendToHost(payload)
            ConnectionMode.BLUETOOTH_P2P -> btTransport.send(payload)
            else -> Unit
        }
    }

    private fun appendSystemChat(text: String, broadcast: Boolean = false) {
        val msg = ChatMessage(
            id = UUID.randomUUID().toString(),
            senderId = "system",
            senderName = "Arena",
            senderColor = null,
            text = text,
            timestampMs = System.currentTimeMillis(),
            isSystem = true
        )
        appendChatMessage(msg, fromRemote = false)
        if (broadcast && _uiState.value.isHost) {
            sendHostPacket(WireProtocol.chatMsg(msg))
        }
    }

    private fun appendChatMessage(msg: ChatMessage, fromRemote: Boolean) {
        _uiState.update { s ->
            val unread = if (!s.isChatOpen && fromRemote && !msg.isSystem) {
                s.unreadChatCount + 1
            } else {
                s.unreadChatCount
            }
            val preview = if (!s.isChatOpen && fromRemote && !msg.isSystem) msg else s.latestChatPreview
            s.copy(
                chatMessages = (s.chatMessages + msg).takeLast(120),
                unreadChatCount = unread,
                latestChatPreview = preview
            )
        }
        if (fromRemote && !msg.isSystem && !_uiState.value.isChatOpen) {
            previewDismissJob?.cancel()
            previewDismissJob = viewModelScope.launch {
                delay(3500)
                _uiState.update { it.copy(latestChatPreview = null) }
            }
        }
    }

    private fun isNetworkedMode(mode: ConnectionMode): Boolean =
        mode == ConnectionMode.WIFI_LAN || mode == ConnectionMode.BLUETOOTH_P2P

    private fun stopAllConnections() {
        lanTransport.stopAll()
        btTransport.stopAll()
        peerIdToPlayerId.clear()
    }

    override fun onCleared() {
        super.onCleared()
        stopAllConnections()
    }
}
