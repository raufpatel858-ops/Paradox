package com.example.model

enum class GameType(val displayName: String, val maxPlayers: Int, val minPlayers: Int) {
    LUDO("Ludo Royal", 4, 2),
    DROP_FOUR("Drop 4", 2, 2)
}

enum class ConnectionMode(val title: String) {
    WIFI_LAN("Wi-Fi / Hotspot LAN"),
    BLUETOOTH_P2P("Bluetooth P2P"),
    PASS_AND_PLAY("Pass & Play"),
    SOLO_BOT("Solo vs Bots")
}

enum class PlayerColor(val label: String, val index: Int) {
    RED("Coral", 0),
    GREEN("Emerald", 1),
    YELLOW("Amber", 2),
    BLUE("Cobalt", 3);

    companion object {
        fun fromIndex(idx: Int): PlayerColor = entries[idx.coerceIn(0, entries.lastIndex)]
    }
}

data class PlayerSlot(
    val id: String,
    val name: String,
    val color: PlayerColor,
    val isHost: Boolean = false,
    val isBot: Boolean = false,
    val isReady: Boolean = true,
    val isConnected: Boolean = true
)

data class ChatMessage(
    val id: String,
    val senderId: String,
    val senderName: String,
    val senderColor: PlayerColor?,
    val text: String,
    val timestampMs: Long,
    val isSystem: Boolean = false,
    val isReaction: Boolean = false
)

data class DiscoveredRoom(
    val id: String,
    val roomName: String,
    val hostAddress: String,
    val port: Int,
    val gameType: GameType,
    val playerCount: Int,
    val maxPlayers: Int
)

data class BluetoothPeer(
    val name: String,
    val address: String,
    val isBonded: Boolean
)

data class LudoToken(
    val id: Int,
    val progress: Int = -1 // -1 = Yard, 0..50 = Main Track, 51..55 = Home Stretch, 56 = Finished
)

data class LudoGameState(
    val players: List<PlayerSlot>,
    val tokensByColor: Map<PlayerColor, List<LudoToken>>,
    val currentTurnIndex: Int = 0,
    val diceValue: Int? = null,
    val hasRolled: Boolean = false,
    val consecutiveSixes: Int = 0,
    val winnerOrder: List<PlayerColor> = emptyList(),
    val lastActionBanner: String? = null,
    val movableTokenIds: List<Int> = emptyList(),
    val moveSequence: Long = 0L
) {
    val currentPlayer: PlayerSlot?
        get() = players.getOrNull(currentTurnIndex)

    val isGameOver: Boolean
        get() = players.isNotEmpty() && winnerOrder.size >= (players.size - 1).coerceAtLeast(1)
}

data class DropFourState(
    val players: List<PlayerSlot>,
    val board: List<List<Int>> = List(6) { List(7) { -1 } }, // 6 rows x 7 cols
    val currentTurnIndex: Int = 0,
    val winnerIndex: Int? = null,
    val isDraw: Boolean = false,
    val winningCells: List<Pair<Int, Int>> = emptyList(),
    val lastDropRow: Int? = null,
    val lastDropCol: Int? = null,
    val moveSequence: Long = 0L
) {
    val currentPlayer: PlayerSlot?
        get() = players.getOrNull(currentTurnIndex)

    val isGameOver: Boolean
        get() = winnerIndex != null || isDraw
}
