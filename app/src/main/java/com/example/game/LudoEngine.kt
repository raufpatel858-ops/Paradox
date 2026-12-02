package com.example.game

import com.example.model.LudoGameState
import com.example.model.LudoToken
import com.example.model.PlayerColor
import com.example.model.PlayerSlot
import kotlin.random.Random

object LudoEngine {

    val SAFE_TRACK_INDICES = setOf(0, 8, 13, 21, 26, 34, 39, 47)
    val START_OFFSET_BY_COLOR = mapOf(
        PlayerColor.RED to 0,
        PlayerColor.GREEN to 13,
        PlayerColor.YELLOW to 26,
        PlayerColor.BLUE to 39
    )

    // 52-cell outer clockwise loop in (row, col) coordinates on a 15x15 grid
    val OUTER_TRACK: List<Pair<Int, Int>> = listOf(
        13 to 6, 12 to 6, 11 to 6, 10 to 6, 9 to 6, // 0..4 (0 = Red start)
        8 to 5, 8 to 4, 8 to 3, 8 to 2, 8 to 1, 8 to 0, // 5..10 (8 = Star)
        7 to 0, // 11
        6 to 0, 6 to 1, 6 to 2, 6 to 3, 6 to 4, 6 to 5, // 12..17 (13 = Green start)
        5 to 6, 4 to 6, 3 to 6, 2 to 6, 1 to 6, 0 to 6, // 18..23 (21 = Star)
        0 to 7, // 24
        0 to 8, 1 to 8, 2 to 8, 3 to 8, 4 to 8, 5 to 8, // 25..30 (26 = Yellow start)
        6 to 9, 6 to 10, 6 to 11, 6 to 12, 6 to 13, 6 to 14, // 31..36 (34 = Star)
        7 to 14, // 37
        8 to 14, 8 to 13, 8 to 12, 8 to 11, 8 to 10, 8 to 9, // 38..43 (39 = Blue start)
        9 to 8, 10 to 8, 11 to 8, 12 to 8, 13 to 8, 14 to 8, // 44..49 (47 = Star)
        14 to 7, 14 to 6 // 50..51
    )

    fun createInitialState(players: List<PlayerSlot>): LudoGameState {
        val tokens = players.associate { player ->
            player.color to List(4) { idx -> LudoToken(id = idx, progress = -1) }
        }
        return LudoGameState(
            players = players,
            tokensByColor = tokens,
            currentTurnIndex = 0,
            diceValue = null,
            hasRolled = false,
            consecutiveSixes = 0,
            winnerOrder = emptyList(),
            lastActionBanner = "${players.firstOrNull()?.name ?: "Player 1"}'s turn! Tap Roll Dice.",
            movableTokenIds = emptyList(),
            moveSequence = 0L
        )
    }

    fun toGlobalTrackIndex(color: PlayerColor, progress: Int): Int? {
        if (progress !in 0..50) return null
        val start = START_OFFSET_BY_COLOR[color] ?: 0
        return (start + progress) % 52
    }

    fun getGridPosition(color: PlayerColor, tokenId: Int, progress: Int): Pair<Float, Float> {
        if (progress < 0) {
            // Base yard positions (centered inside the 4 inner slots of each 6x6 corner)
            val baseOrigin = when (color) {
                PlayerColor.RED -> 9.5f to 0.5f
                PlayerColor.GREEN -> 0.5f to 0.5f
                PlayerColor.YELLOW -> 0.5f to 9.5f
                PlayerColor.BLUE -> 9.5f to 9.5f
            }
            val rowOff = if (tokenId < 2) 1.5f else 3.5f
            val colOff = if (tokenId % 2 == 0) 1.5f else 3.5f
            return (baseOrigin.first + rowOff) to (baseOrigin.second + colOff)
        }
        if (progress in 0..50) {
            val globalIdx = toGlobalTrackIndex(color, progress) ?: 0
            val (r, c) = OUTER_TRACK[globalIdx]
            return (r + 0.5f) to (c + 0.5f)
        }
        if (progress in 51..55) {
            val step = progress - 50 // 1..5
            return when (color) {
                PlayerColor.RED -> (14 - step + 0.5f) to 7.5f
                PlayerColor.GREEN -> 7.5f to (step + 0.5f)
                PlayerColor.YELLOW -> (step + 0.5f) to 7.5f
                PlayerColor.BLUE -> 7.5f to (14 - step + 0.5f)
            }
        }
        // Finished in center home triangle
        return when (color) {
            PlayerColor.RED -> 8.15f to 7.5f
            PlayerColor.GREEN -> 7.5f to 6.85f
            PlayerColor.YELLOW -> 6.85f to 7.5f
            PlayerColor.BLUE -> 7.5f to 8.15f
        }
    }

    fun getMovableTokens(tokens: List<LudoToken>, dice: Int): List<Int> {
        return tokens.filter { token ->
            when {
                token.progress == -1 -> dice == 6
                token.progress in 0..55 -> token.progress + dice <= 56
                else -> false
            }
        }.map { it.id }
    }

    data class TurnResult(
        val newState: LudoGameState,
        val systemChatEvent: String? = null
    )

    fun rollDice(state: LudoGameState, forcedDice: Int? = null): TurnResult {
        if (state.isGameOver || state.hasRolled) return TurnResult(state)
        val player = state.currentPlayer ?: return TurnResult(state)
        val dice = forcedDice ?: Random.nextInt(1, 7)

        val newSixes = if (dice == 6) state.consecutiveSixes + 1 else 0
        if (newSixes >= 3) {
            val nextIdx = nextActivePlayerIndex(state, state.currentTurnIndex)
            val nextPlayer = state.players.getOrNull(nextIdx)
            val updated = state.copy(
                diceValue = dice,
                hasRolled = false,
                consecutiveSixes = 0,
                currentTurnIndex = nextIdx,
                movableTokenIds = emptyList(),
                lastActionBanner = "${player.name} rolled three 6s! Turn passes to ${nextPlayer?.name}.",
                moveSequence = state.moveSequence + 1
            )
            return TurnResult(updated, "${player.name} rolled three 6s in a row — turn skipped!")
        }

        val myTokens = state.tokensByColor[player.color].orEmpty()
        val movable = getMovableTokens(myTokens, dice)

        if (movable.isEmpty()) {
            val nextIdx = if (dice == 6) state.currentTurnIndex else nextActivePlayerIndex(state, state.currentTurnIndex)
            val nextPlayer = state.players.getOrNull(nextIdx)
            val banner = if (dice == 6) {
                "${player.name} rolled 6 — no moves, roll again!"
            } else {
                "${player.name} rolled $dice — no moves. ${nextPlayer?.name}'s turn."
            }
            return TurnResult(
                state.copy(
                    diceValue = dice,
                    hasRolled = false,
                    consecutiveSixes = if (dice == 6) newSixes else 0,
                    currentTurnIndex = nextIdx,
                    movableTokenIds = emptyList(),
                    lastActionBanner = banner,
                    moveSequence = state.moveSequence + 1
                )
            )
        }

        // If only one distinct option (e.g., all movable tokens at same progress like yard), auto-move?
        // Better: highlight movable tokens so user sees & taps, OR auto-move if all movable tokens have identical progress?
        // Keeping user tap makes it feel tactile, while bot picks immediately.
        return TurnResult(
            state.copy(
                diceValue = dice,
                hasRolled = true,
                consecutiveSixes = newSixes,
                movableTokenIds = movable,
                lastActionBanner = "${player.name} rolled $dice! Choose a highlighted token.",
                moveSequence = state.moveSequence + 1
            )
        )
    }

    fun moveToken(state: LudoGameState, tokenId: Int): TurnResult {
        if (state.isGameOver || !state.hasRolled) return TurnResult(state)
        val dice = state.diceValue ?: return TurnResult(state)
        val player = state.currentPlayer ?: return TurnResult(state)
        if (tokenId !in state.movableTokenIds) return TurnResult(state)

        val currentTokens = state.tokensByColor[player.color].orEmpty()
        val movingToken = currentTokens.firstOrNull { it.id == tokenId } ?: return TurnResult(state)

        val newProgress = if (movingToken.progress == -1) 0 else movingToken.progress + dice
        if (newProgress > 56) return TurnResult(state)

        val updatedMap = state.tokensByColor.toMutableMap()
        updatedMap[player.color] = currentTokens.map {
            if (it.id == tokenId) it.copy(progress = newProgress) else it
        }

        var capturedSomeone = false
        var capturedName: String? = null
        val reachedHome = newProgress == 56

        // Check capture on main track (0..50) if not a safe square
        val targetGlobal = toGlobalTrackIndex(player.color, newProgress)
        if (targetGlobal != null && targetGlobal !in SAFE_TRACK_INDICES) {
            for (other in state.players) {
                if (other.color == player.color) continue
                val otherTokens = updatedMap[other.color].orEmpty()
                val victims = otherTokens.filter { t ->
                    toGlobalTrackIndex(other.color, t.progress) == targetGlobal
                }
                if (victims.size == 1) {
                    // Single opponent token on non-safe square gets captured! (2+ stacked tokens form a shield)
                    val victimId = victims.first().id
                    updatedMap[other.color] = otherTokens.map { t ->
                        if (t.id == victimId) t.copy(progress = -1) else t
                    }
                    capturedSomeone = true
                    capturedName = other.name
                }
            }
        }

        val allFinished = updatedMap[player.color].orEmpty().all { it.progress == 56 }
        val newWinners = if (allFinished && player.color !in state.winnerOrder) {
            state.winnerOrder + player.color
        } else {
            state.winnerOrder
        }

        val grantBonusRoll = (dice == 6 || capturedSomeone || reachedHome) && !allFinished
        val nextIdx = if (grantBonusRoll) {
            state.currentTurnIndex
        } else {
            nextActivePlayerIndex(state.copy(winnerOrder = newWinners), state.currentTurnIndex)
        }
        val nextPlayer = state.players.getOrNull(nextIdx)

        val eventMsg = when {
            allFinished -> "${player.name} finished all tokens! 🏆"
            capturedSomeone -> "${player.name} captured $capturedName's token! 💥"
            reachedHome -> "${player.name} got a token home! ✨"
            else -> null
        }

        val banner = when {
            allFinished && newWinners.size >= (state.players.size - 1).coerceAtLeast(1) ->
                "Game Over! ${state.players.firstOrNull { it.color == newWinners.first() }?.name} wins!"
            capturedSomeone -> "${player.name} captured $capturedName! Bonus roll!"
            reachedHome -> "${player.name} reached Home! Bonus roll!"
            dice == 6 -> "${player.name} rolled 6! Roll again!"
            else -> "${nextPlayer?.name}'s turn!"
        }

        return TurnResult(
            state.copy(
                tokensByColor = updatedMap,
                currentTurnIndex = nextIdx,
                diceValue = dice,
                hasRolled = false,
                consecutiveSixes = if (grantBonusRoll && dice == 6) state.consecutiveSixes else 0,
                winnerOrder = newWinners,
                movableTokenIds = emptyList(),
                lastActionBanner = banner,
                moveSequence = state.moveSequence + 1
            ),
            systemChatEvent = eventMsg
        )
    }

    fun chooseBotToken(state: LudoGameState): Int? {
        val player = state.currentPlayer ?: return null
        val dice = state.diceValue ?: return null
        val tokens = state.tokensByColor[player.color].orEmpty()
        val movable = state.movableTokenIds
        if (movable.isEmpty()) return null

        var bestId = movable.first()
        var bestScore = Int.MIN_VALUE

        for (id in movable) {
            val token = tokens.first { it.id == id }
            val nextProg = if (token.progress == -1) 0 else token.progress + dice
            var score = 0

            // 1. Entering home is great
            if (nextProg == 56) score += 120
            // 2. Leaving base yard on 6
            if (token.progress == -1) score += 85
            // 3. Capturing opponent
            val targetGlobal = toGlobalTrackIndex(player.color, nextProg)
            if (targetGlobal != null && targetGlobal !in SAFE_TRACK_INDICES) {
                val canCapture = state.players.any { other ->
                    other.color != player.color &&
                        state.tokensByColor[other.color].orEmpty().count {
                            toGlobalTrackIndex(other.color, it.progress) == targetGlobal
                        } == 1
                }
                if (canCapture) score += 150
            }
            // 4. Landing on a safe square
            if (targetGlobal != null && targetGlobal in SAFE_TRACK_INDICES) score += 40
            // 5. Entering safe home stretch
            if (token.progress <= 50 && nextProg > 50) score += 65
            // 6. Prefer advancing furthest token
            score += nextProg

            if (score > bestScore) {
                bestScore = score
                bestId = id
            }
        }
        return bestId
    }

    private fun nextActivePlayerIndex(state: LudoGameState, fromIndex: Int): Int {
        if (state.players.isEmpty()) return 0
        for (offset in 1..state.players.size) {
            val idx = (fromIndex + offset) % state.players.size
            if (state.players[idx].color !in state.winnerOrder) {
                return idx
            }
        }
        return fromIndex
    }
}
