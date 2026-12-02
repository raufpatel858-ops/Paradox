package com.example.game

import com.example.model.DropFourState
import com.example.model.PlayerSlot

object DropFourEngine {

    const val ROWS = 6
    const val COLS = 7

    fun createInitialState(players: List<PlayerSlot>): DropFourState {
        return DropFourState(
            players = players.take(2),
            board = List(ROWS) { List(COLS) { -1 } },
            currentTurnIndex = 0,
            winnerIndex = null,
            isDraw = false,
            winningCells = emptyList(),
            lastDropRow = null,
            lastDropCol = null,
            moveSequence = 0L
        )
    }

    fun availableRow(board: List<List<Int>>, col: Int): Int? {
        if (col !in 0 until COLS) return null
        for (r in ROWS - 1 downTo 0) {
            if (board[r][col] == -1) return r
        }
        return null
    }

    fun dropDisc(state: DropFourState, col: Int): DropFourState {
        if (state.isGameOver) return state
        val row = availableRow(state.board, col) ?: return state
        val turn = state.currentTurnIndex

        val mutableBoard = state.board.map { it.toMutableList() }
        mutableBoard[row][col] = turn

        val winCells = findWinningLine(mutableBoard, turn)
        val isDraw = winCells.isEmpty() && mutableBoard[0].none { it == -1 }

        return state.copy(
            board = mutableBoard,
            currentTurnIndex = if (winCells.isNotEmpty() || isDraw) turn else (turn + 1) % 2,
            winnerIndex = if (winCells.isNotEmpty()) turn else null,
            isDraw = isDraw,
            winningCells = winCells,
            lastDropRow = row,
            lastDropCol = col,
            moveSequence = state.moveSequence + 1
        )
    }

    fun chooseBotColumn(state: DropFourState): Int? {
        val validCols = (0 until COLS).filter { availableRow(state.board, it) != null }
        if (validCols.isEmpty()) return null

        val botIdx = state.currentTurnIndex
        val humanIdx = (botIdx + 1) % 2

        // 1. Immediate winning move
        for (c in validCols) {
            val r = availableRow(state.board, c) ?: continue
            val copy = state.board.map { it.toMutableList() }
            copy[r][c] = botIdx
            if (findWinningLine(copy, botIdx).isNotEmpty()) return c
        }

        // 2. Block opponent's immediate win
        for (c in validCols) {
            val r = availableRow(state.board, c) ?: continue
            val copy = state.board.map { it.toMutableList() }
            copy[r][c] = humanIdx
            if (findWinningLine(copy, humanIdx).isNotEmpty()) return c
        }

        // 3. Heuristic score preferring center columns and avoiding setting up opponent win
        val centerOrder = listOf(3, 2, 4, 1, 5, 0, 6)
        val safeCols = validCols.filter { c ->
            val r = availableRow(state.board, c) ?: return@filter false
            if (r == 0) return@filter true
            val copy = state.board.map { it.toMutableList() }
            copy[r][c] = botIdx
            copy[r - 1][c] = humanIdx
            findWinningLine(copy, humanIdx).isEmpty()
        }
        val pool = safeCols.ifEmpty { validCols }
        return centerOrder.firstOrNull { it in pool } ?: pool.first()
    }

    private fun findWinningLine(board: List<List<Int>>, playerIdx: Int): List<Pair<Int, Int>> {
        val directions = listOf(
            0 to 1,  // Horizontal
            1 to 0,  // Vertical
            1 to 1,  // Diagonal down-right
            1 to -1  // Diagonal down-left
        )
        for (r in 0 until ROWS) {
            for (c in 0 until COLS) {
                if (board[r][c] != playerIdx) continue
                for ((dr, dc) in directions) {
                    val line = mutableListOf(r to c)
                    for (step in 1..3) {
                        val nr = r + dr * step
                        val nc = c + dc * step
                        if (nr in 0 until ROWS && nc in 0 until COLS && board[nr][nc] == playerIdx) {
                            line.add(nr to nc)
                        } else {
                            break
                        }
                    }
                    if (line.size == 4) return line
                }
            }
        }
        return emptyList()
    }
}
