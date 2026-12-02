package com.example

import com.example.game.DropFourEngine
import com.example.game.LudoEngine
import com.example.model.PlayerColor
import com.example.model.PlayerSlot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameAndProtocolUnitTest {

    private val twoPlayers = listOf(
        PlayerSlot("p1", "Rauf", PlayerColor.RED, isHost = true),
        PlayerSlot("p2", "Aman", PlayerColor.GREEN, isHost = false)
    )

    @Test
    fun ludoRequiresSixToExitYardAndCapturesOpponent() {
        var state = LudoEngine.createInitialState(twoPlayers)
        // Rolling 4 with all tokens in yard passes turn
        state = LudoEngine.rollDice(state, forcedDice = 4).newState
        assertFalse(state.hasRolled)
        assertEquals(1, state.currentTurnIndex)

        // Green rolls 6, exits yard to progress 0 (global track 13)
        state = LudoEngine.rollDice(state, forcedDice = 6).newState
        assertTrue(state.hasRolled)
        assertEquals(listOf(0, 1, 2, 3), state.movableTokenIds)
        state = LudoEngine.moveToken(state, 0).newState
        assertEquals(0, state.tokensByColor[PlayerColor.GREEN]?.first()?.progress)
        // Bonus roll for rolling 6 keeps turn at index 1
        assertEquals(1, state.currentTurnIndex)

        // Green moves 1 step off safe start square to global 14 (progress 1), passes turn to Red
        state = LudoEngine.rollDice(state, forcedDice = 1).newState
        state = LudoEngine.moveToken(state, 0).newState
        assertEquals(1, state.tokensByColor[PlayerColor.GREEN]?.first()?.progress)
        assertEquals(0, state.currentTurnIndex)

        // Red rolls 6 -> exits yard (progress 0), rolls 6 -> progress 6, rolls 5 -> progress 11
        state = LudoEngine.rollDice(state, forcedDice = 6).newState
        state = LudoEngine.moveToken(state, 0).newState
        state = LudoEngine.rollDice(state, forcedDice = 6).newState
        state = LudoEngine.moveToken(state, 0).newState
        state = LudoEngine.rollDice(state, forcedDice = 5).newState
        state = LudoEngine.moveToken(state, 0).newState
        assertEquals(11, state.tokensByColor[PlayerColor.RED]?.first()?.progress)
        assertEquals(1, state.currentTurnIndex)

        // Green moves token 0 by 1 (progress 2 = global 15)
        state = LudoEngine.rollDice(state, forcedDice = 1).newState
        state = LudoEngine.moveToken(state, 0).newState
        assertEquals(0, state.currentTurnIndex)

        // Red rolls 4 -> progress 15 (global 15), capturing Green!
        state = LudoEngine.rollDice(state, forcedDice = 4).newState
        val captureRes = LudoEngine.moveToken(state, 0)
        state = captureRes.newState

        assertEquals(-1, state.tokensByColor[PlayerColor.GREEN]?.first()?.progress)
        assertNotNull(captureRes.systemChatEvent)
        // Red gets a bonus roll for capturing
        assertEquals(0, state.currentTurnIndex)
    }

    @Test
    fun ludoThreeConsecutiveSixesSkipsTurn() {
        var state = LudoEngine.createInitialState(twoPlayers)
        state = LudoEngine.rollDice(state, forcedDice = 6).newState
        state = LudoEngine.moveToken(state, 0).newState
        state = LudoEngine.rollDice(state, forcedDice = 6).newState
        state = LudoEngine.moveToken(state, 0).newState

        val thirdSix = LudoEngine.rollDice(state, forcedDice = 6)
        assertFalse(thirdSix.newState.hasRolled)
        assertEquals(1, thirdSix.newState.currentTurnIndex)
        assertNotNull(thirdSix.systemChatEvent)
    }

    @Test
    fun dropFourDetectsHorizontalWinAndBotBlocks() {
        var state = DropFourEngine.createInitialState(twoPlayers)
        state = DropFourEngine.dropDisc(state, 0) // P0
        state = DropFourEngine.dropDisc(state, 6) // P1
        state = DropFourEngine.dropDisc(state, 1) // P0
        state = DropFourEngine.dropDisc(state, 6) // P1
        state = DropFourEngine.dropDisc(state, 2) // P0
        // Bot at P1 turn should choose col 3 to block P0's 4-in-a-row
        val botCol = DropFourEngine.chooseBotColumn(state)
        assertEquals(3, botCol)

        // If P1 plays col 5 instead, P0 wins on col 3
        state = DropFourEngine.dropDisc(state, 5) // P1
        state = DropFourEngine.dropDisc(state, 3) // P0 wins
        assertEquals(0, state.winnerIndex)
        assertEquals(4, state.winningCells.size)
        assertTrue(state.isGameOver)
    }
}
