package com.example.wallgo2.domain

import kotlin.random.Random

/**
 * AI의 한 턴 행동(기물 이동 + 벽 설치)을 나타내는 데이터 구조
 */
data class AiAction(
    val pieceId: Int,
    val moveOption: MoveOption,
    val wallToPlace: Wall?
)

/**
 * 난이도별(초급/중급/고급) 전략 AI 봇 엔진
 */
object WallGoBot {

    /**
     * 초기 배치 단계(PLACEMENT)에서 AI가 말을 놓을 최적의 빈 칸 선택
     */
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

        val aiPlayer = state.currentPlayer
        // 중급/고급: 보드 중앙에 가깝고, 기존 말들과 너무 겹치거나 구석에 박히지 않는 전략적 위치 선호
        return emptyCells.maxByOrNull { cell ->
            val centerDist = kotlin.math.abs(cell.r - 3) + kotlin.math.abs(cell.c - 3)
            var score = (6 - centerDist) * 2.0 // 중앙 선호도

            // 가장자리(0열, 6열, 0행, 6행)는 기동성이 떨어지므로 감점
            if (cell.r == 0 || cell.r == BOARD_SIZE - 1) score -= 2.5
            if (cell.c == 0 || cell.c == BOARD_SIZE - 1) score -= 2.5

            // 다른 말들과 적절한 거리(2~3칸) 유지 시 가산점
            for (other in state.pieces) {
                val dist = kotlin.math.abs(cell.r - other.pos.r) + kotlin.math.abs(cell.c - other.pos.c)
                if (dist == 1) score -= 2.0
                else if (dist in 2..3) score += 1.2
            }

            score + Random.nextDouble(-1.0, 1.0)
        }
    }

    /**
     * 현재 게임 상태와 설정된 난이도에 맞춰 최적의 행동을 반환
     */
    fun chooseBestAction(state: GameState): AiAction? {
        val aiPlayer = state.currentPlayer
        val canUseBreak = state.config.allowWallBreak && !state.wallBreakUsed[aiPlayer]
        val myPieces = state.pieces.filter { it.owner == aiPlayer }

        // 모든 가능한 (기물 이동 + 벽 설치) 조합 생성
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
                // 초급: 벽 부수기는 아끼고 무작위 이동 위주
                val normalActions = allActions.filter { it.moveOption.brokenWall == null }
                (normalActions.ifEmpty { allActions }).random(Random)
            }
            AiDifficulty.NORMAL -> {
                // 중급: 1수 앞 휴리스틱 평가 + 약간의 랜덤성
                allActions.maxByOrNull { action ->
                    evaluateAction(state, aiPlayer, action) + Random.nextDouble(-1.5, 1.5)
                }
            }
            AiDifficulty.HARD -> {
                // 고급: 상위 후보군에 대해 2-ply 미니맥스(상대 최선 응수 고려) 탐색
                val scored = allActions.map { action ->
                    action to evaluateAction(state, aiPlayer, action)
                }.sortedByDescending { it.second }

                // 연산 속도를 위해 상위 14개 후보만 심층 탐색
                val topCandidates = scored.take(14)
                var bestAction = topCandidates.first().first
                var bestValue = Double.NEGATIVE_INFINITY

                for ((action, _) in topCandidates) {
                    val nextState = simulateFullAction(state, action)
                    val value = if (nextState.phase == TurnPhase.GAME_OVER) {
                        evaluateBoardState(nextState, aiPlayer)
                    } else {
                        // 다음 턴 플레이어가 AI에게 가장 불리하게 두는 경우를 가정 (Minimax)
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

        // 벽 부수기는 결정적일 때만 쓰도록 소폭 페널티 부여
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

        // 상대방 입장에서 가장 좋은 수 6개만 샘플링하여 최악의 점수 반환
        val sampled = oppActions.shuffled().take(8)
        return sampled.minOf { oppAct ->
            val afterOpp = simulateFullAction(state, oppAct)
            evaluateBoardState(afterOpp, aiPlayer)
        }
    }

    /**
     * 보드 상태 휴리스틱 평가 함수:
     * 1. 단독 확보된 영토 칸 수 차이
     * 2. 내 기물들의 기동성(움직일 수 있는 선택지 수) 확보 vs 상대 기물 봉쇄
     * 3. 게임 종료 시 승패 보너스
     */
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

        // 단독 영역 확보 점수(가중치 높음) + 기동성 차이(상대를 가둘수록 유리)
        return (myScore - maxOppScore) * 4.5 + (myMobility - oppMobility) * 0.8
    }
}
