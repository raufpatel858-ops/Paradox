package com.example.network

import com.example.model.ChatMessage
import com.example.model.DropFourState
import com.example.model.GameType
import com.example.model.LudoGameState
import com.example.model.LudoToken
import com.example.model.PlayerColor
import com.example.model.PlayerSlot
import org.json.JSONArray
import org.json.JSONObject

/**
 * Line-delimited JSON wire protocol shared identically across Wi-Fi/Hotspot TCP sockets
 * and Bluetooth RFCOMM streams so offline multiplayer and chat behave uniformly.
 */
object WireProtocol {

    const val TYPE_HELLO = "HELLO"
    const val TYPE_LOBBY_STATE = "LOBBY_STATE"
    const val TYPE_CHAT_MSG = "CHAT_MSG"
    const val TYPE_START_GAME = "START_GAME"
    const val TYPE_GAME_ACTION = "GAME_ACTION"
    const val TYPE_LUDO_STATE = "LUDO_STATE"
    const val TYPE_DROP4_STATE = "DROP4_STATE"
    const val TYPE_RETURN_LOBBY = "RETURN_LOBBY"

    fun hello(playerId: String, playerName: String): String =
        JSONObject().apply {
            put("type", TYPE_HELLO)
            put("playerId", playerId)
            put("playerName", playerName)
        }.toString()

    fun lobbyState(roomName: String, gameType: GameType, players: List<PlayerSlot>): String =
        JSONObject().apply {
            put("type", TYPE_LOBBY_STATE)
            put("roomName", roomName)
            put("gameType", gameType.name)
            put("players", playersToJson(players))
        }.toString()

    fun chatMsg(message: ChatMessage): String =
        JSONObject().apply {
            put("type", TYPE_CHAT_MSG)
            put("id", message.id)
            put("senderId", message.senderId)
            put("senderName", message.senderName)
            put("senderColor", message.senderColor?.name ?: "")
            put("text", message.text)
            put("timestampMs", message.timestampMs)
            put("isSystem", message.isSystem)
            put("isReaction", message.isReaction)
        }.toString()

    fun startGame(gameType: GameType): String =
        JSONObject().apply {
            put("type", TYPE_START_GAME)
            put("gameType", gameType.name)
        }.toString()

    fun returnLobby(): String =
        JSONObject().apply {
            put("type", TYPE_RETURN_LOBBY)
        }.toString()

    fun gameAction(playerId: String, action: String, arg: Int = -1): String =
        JSONObject().apply {
            put("type", TYPE_GAME_ACTION)
            put("playerId", playerId)
            put("action", action)
            put("arg", arg)
        }.toString()

    fun ludoState(state: LudoGameState): String =
        JSONObject().apply {
            put("type", TYPE_LUDO_STATE)
            put("players", playersToJson(state.players))
            put("currentTurnIndex", state.currentTurnIndex)
            put("diceValue", state.diceValue ?: -1)
            put("hasRolled", state.hasRolled)
            put("consecutiveSixes", state.consecutiveSixes)
            put("lastActionBanner", state.lastActionBanner ?: "")
            put("moveSequence", state.moveSequence)
            put("winners", JSONArray().apply {
                state.winnerOrder.forEach { put(it.name) }
            })
            put("movableIds", JSONArray().apply {
                state.movableTokenIds.forEach { put(it) }
            })
            val tokensObj = JSONObject()
            state.tokensByColor.forEach { (color, tokens) ->
                tokensObj.put(color.name, JSONArray().apply {
                    tokens.forEach { t ->
                        put(JSONObject().apply {
                            put("id", t.id)
                            put("progress", t.progress)
                        })
                    }
                })
            }
            put("tokensByColor", tokensObj)
        }.toString()

    fun drop4State(state: DropFourState): String =
        JSONObject().apply {
            put("type", TYPE_DROP4_STATE)
            put("players", playersToJson(state.players))
            put("currentTurnIndex", state.currentTurnIndex)
            put("winnerIndex", state.winnerIndex ?: -1)
            put("isDraw", state.isDraw)
            put("lastDropRow", state.lastDropRow ?: -1)
            put("lastDropCol", state.lastDropCol ?: -1)
            put("moveSequence", state.moveSequence)
            put("board", JSONArray().apply {
                state.board.forEach { row ->
                    put(JSONArray().apply { row.forEach { put(it) } })
                }
            })
            put("winningCells", JSONArray().apply {
                state.winningCells.forEach { (r, c) ->
                    put(JSONArray().apply { put(r); put(c) })
                }
            })
        }.toString()

    fun parseChatMsg(obj: JSONObject): ChatMessage {
        val colorStr = obj.optString("senderColor", "")
        val color = PlayerColor.entries.firstOrNull { it.name == colorStr }
        return ChatMessage(
            id = obj.optString("id"),
            senderId = obj.optString("senderId"),
            senderName = obj.optString("senderName"),
            senderColor = color,
            text = obj.optString("text"),
            timestampMs = obj.optLong("timestampMs"),
            isSystem = obj.optBoolean("isSystem", false),
            isReaction = obj.optBoolean("isReaction", false)
        )
    }

    fun parsePlayers(arr: JSONArray): List<PlayerSlot> =
        buildList {
            for (i in 0 until arr.length()) {
                val p = arr.getJSONObject(i)
                val color = PlayerColor.entries.firstOrNull { it.name == p.optString("color") }
                    ?: PlayerColor.fromIndex(i)
                add(
                    PlayerSlot(
                        id = p.optString("id"),
                        name = p.optString("name"),
                        color = color,
                        isHost = p.optBoolean("isHost", false),
                        isBot = p.optBoolean("isBot", false),
                        isReady = p.optBoolean("isReady", true),
                        isConnected = p.optBoolean("isConnected", true)
                    )
                )
            }
        }

    fun parseLudoState(obj: JSONObject): LudoGameState {
        val players = parsePlayers(obj.getJSONArray("players"))
        val winnersArr = obj.getJSONArray("winners")
        val winners = buildList {
            for (i in 0 until winnersArr.length()) {
                PlayerColor.entries.firstOrNull { it.name == winnersArr.getString(i) }?.let(::add)
            }
        }
        val movableArr = obj.getJSONArray("movableIds")
        val movable = buildList {
            for (i in 0 until movableArr.length()) add(movableArr.getInt(i))
        }
        val tokensObj = obj.getJSONObject("tokensByColor")
        val tokensMap = mutableMapOf<PlayerColor, List<LudoToken>>()
        for (color in PlayerColor.entries) {
            if (tokensObj.has(color.name)) {
                val arr = tokensObj.getJSONArray(color.name)
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val tObj = arr.getJSONObject(i)
                        add(LudoToken(id = tObj.getInt("id"), progress = tObj.getInt("progress")))
                    }
                }
                tokensMap[color] = list
            }
        }
        val dice = obj.optInt("diceValue", -1).let { if (it in 1..6) it else null }
        val banner = obj.optString("lastActionBanner", "").ifBlank { null }
        return LudoGameState(
            players = players,
            tokensByColor = tokensMap,
            currentTurnIndex = obj.optInt("currentTurnIndex", 0),
            diceValue = dice,
            hasRolled = obj.optBoolean("hasRolled", false),
            consecutiveSixes = obj.optInt("consecutiveSixes", 0),
            winnerOrder = winners,
            lastActionBanner = banner,
            movableTokenIds = movable,
            moveSequence = obj.optLong("moveSequence", 0L)
        )
    }

    fun parseDrop4State(obj: JSONObject): DropFourState {
        val players = parsePlayers(obj.getJSONArray("players"))
        val boardArr = obj.getJSONArray("board")
        val board = buildList {
            for (r in 0 until boardArr.length()) {
                val rowArr = boardArr.getJSONArray(r)
                add(buildList {
                    for (c in 0 until rowArr.length()) add(rowArr.getInt(c))
                })
            }
        }
        val winArr = obj.getJSONArray("winningCells")
        val winningCells = buildList {
            for (i in 0 until winArr.length()) {
                val cell = winArr.getJSONArray(i)
                add(cell.getInt(0) to cell.getInt(1))
            }
        }
        val winnerIdx = obj.optInt("winnerIndex", -1).let { if (it >= 0) it else null }
        val lastR = obj.optInt("lastDropRow", -1).let { if (it >= 0) it else null }
        val lastC = obj.optInt("lastDropCol", -1).let { if (it >= 0) it else null }
        return DropFourState(
            players = players,
            board = board,
            currentTurnIndex = obj.optInt("currentTurnIndex", 0),
            winnerIndex = winnerIdx,
            isDraw = obj.optBoolean("isDraw", false),
            winningCells = winningCells,
            lastDropRow = lastR,
            lastDropCol = lastC,
            moveSequence = obj.optLong("moveSequence", 0L)
        )
    }

    private fun playersToJson(players: List<PlayerSlot>): JSONArray =
        JSONArray().apply {
            players.forEach { p ->
                put(JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("color", p.color.name)
                    put("isHost", p.isHost)
                    put("isBot", p.isBot)
                    put("isReady", p.isReady)
                    put("isConnected", p.isConnected)
                })
            }
        }
}
