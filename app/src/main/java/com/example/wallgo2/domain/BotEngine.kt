package com.example.wallgo2.domain

import kotlin.random.Random

data class AiAction(
    val pieceId: Int,
    val moveOption: MoveOption,
    val wallToPlace: Wall?
)

object WallGoBot {

    fun choosePlacementPos(state: GameState): Pos? {
        val occupied = state.pieces.map { it.pos }.toSet()
        val emptyCells = mutableListOf<Pos>()
        for (r in 0 until BOARD_SIZE) {
            for (c in 0 until BOARD_SIZE) {
                val p = Pos(r, c)
                if (p !in occupied) emptyCells.add(p)
            }
        }
        if (emptyCells.isEmpty()) return null

        if (state.config.aiDifficulty == AiDifficulty.EASY) {
            return emptyCells.random(Random)
        }

        return emptyCells.maxByOrNull { cell ->
            val centerDist = kotlin.math.abs(cell.r - 3) + kotlin.math.abs(cell.c - 3)
            var score = (6 - centerDist) * 2.0

            if (cell.r == 0 || cell.r == BOARD_SIZE - 1) score -= 2.5
            if (cell.c == 0 || cell.c == BOARD_SIZE - 1) score -= 2.5

            for (other in state.pieces) {
                val dist = kotlin.math.abs(cell.r - other.pos.r) + kotlin.math.abs(cell.c - other.pos.c)
                if (dist == 1) score -= 2.0
                else if (dist in 2..3) score += 1.2
            }

            score + Random.nextDouble(-1.0, 1.0)
        }
    }

    fun chooseBestAction(state: GameState): AiAction? {
        val aiPlayer = state.currentPlayer
        val canUseBreak = state.config.allowWallBreak && !state.wallBreakUsed[aiPlayer]
        val myPieces = state.pieces.filter { it.owner == aiPlayer }

        val allActions = mutableListOf<AiAction>()
        for (piece in myPieces) {
            val moves = WallGoEngine.getValidMoves(state, piece, canUseBreak)
            for (move in moves) {
                val movedState = WallGoEngine.applyMove(state, piece.id, move)
                if (movedState.phase == TurnPhase.GAME_OVER || movedState.currentPlayer != aiPlayer) {
                    allActions.add(AiAction(piece.id, move, null))
                } else {
                    val walls = WallGoEngine.getAvailableWallsAround(movedState, move.target)
                    for (w in walls) {
                        allActions.add(AiAction(piece.id, move, w))
                    }
                }
            }
        }

        if (allActions.isEmpty()) return null

        return when (state.config.aiDifficulty) {
            AiDifficulty.EASY -> {
                val normalActions = allActions.filter { it.moveOption.brokenWall == null }
                (normalActions.ifEmpty { allActions }).random(Random)
            }
            AiDifficulty.NORMAL -> {
                allActions.maxByOrNull { action ->
                    evaluateAction(state, aiPlayer, action) + Random.nextDouble(-1.5, 1.5)
                }
            }
            AiDifficulty.HARD -> {
                val scored = allActions.map { action ->
                    action to evaluateAction(state, aiPlayer, action)
                }.sortedByDescending { it.second }

                val topCandidates = scored.take(14)
                var bestAction = topCandidates.first().first
                var bestValue = Double.NEGATIVE_INFINITY

                for ((action, _) in topCandidates) {
                    val nextState = simulateFullAction(state, action)
                    val value = if (nextState.phase == TurnPhase.GAME_OVER) {
                        evaluateBoardState(nextState, aiPlayer)
                    } else {
                        evaluateOpponentWorstCase(nextState, aiPlayer)
                    }
                    if (value > bestValue) {
                        bestValue = value
                        bestAction = action
                    }
                }
                bestAction
            }
        }
    }

    private fun simulateFullAction(state: GameState, action: AiAction): GameState {
        val afterMove = WallGoEngine.applyMove(state, action.pieceId, action.moveOption)
        return if (action.wallToPlace != null && afterMove.phase == TurnPhase.PLACE_WALL) {
            WallGoEngine.applyPlaceWall(afterMove, action.wallToPlace)
        } else {
            afterMove
        }
    }

    private fun evaluateAction(state: GameState, aiPlayer: Int, action: AiAction): Double {
        val nextState = simulateFullAction(state, action)
        var score = evaluateBoardState(nextState, aiPlayer)

        if (action.moveOption.brokenWall != null) {
            score -= 3.5
        }
        return score
    }

    private fun evaluateOpponentWorstCase(state: GameState, aiPlayer: Int): Double {
        val opp = state.currentPlayer
        val oppPieces = state.pieces.filter { it.owner == opp }
        val oppActions = mutableListOf<AiAction>()

        for (p in oppPieces) {
            val moves = WallGoEngine.getValidMoves(state, p, false)
            for (m in moves.take(4)) {
                val moved = WallGoEngine.applyMove(state, p.id, m)
                val walls = WallGoEngine.getAvailableWallsAround(moved, m.target)
                if (walls.isEmpty()) {
                    oppActions.add(AiAction(p.id, m, null))
                } else {
                    walls.forEach { w -> oppActions.add(AiAction(p.id, m, w)) }
                }
            }
        }

        if (oppActions.isEmpty()) return evaluateBoardState(state, aiPlayer)

        val sampled = oppActions.shuffled().take(8)
        return sampled.minOf { oppAct ->
            val afterOpp = simulateFullAction(state, oppAct)
            evaluateBoardState(afterOpp, aiPlayer)
        }
    }

    private fun evaluateBoardState(state: GameState, aiPlayer: Int): Double {
        if (state.phase == TurnPhase.GAME_OVER) {
            return if (aiPlayer in state.winnerIndices) 1000.0 else -1000.0
        }

        val myScore = state.scores.getOrElse(aiPlayer) { 0 }
        val maxOppScore = state.scores.filterIndexed { idx, _ -> idx != aiPlayer }.maxOrNull() ?: 0

        var myMobility = 0
        var oppMobility = 0

        for (piece in state.pieces) {
            val movesCount = WallGoEngine.getValidMoves(state, piece, false).size
            if (piece.owner == aiPlayer) {
                myMobility += movesCount
            } else {
                oppMobility += movesCount
            }
        }

        return (myScore - maxOppScore) * 4.5 + (myMobility - oppMobility) * 0.8
    }
}
