package com.example.wallgo2.domain

import java.util.ArrayDeque

/**
 * 보드 규격 (7x7)
 */
const val BOARD_SIZE = 7

/**
 * 기물(말) 형태: 사각 말(직진 1~2칸), 원형 말(1칸 직진 후 90도 꺾어 1칸 이동)
 */
enum class PieceShape {
    SQUARE, CIRCLE
}

/**
 * 플레이어 타입 (사람 vs AI)
 */
enum class PlayerControl {
    HUMAN, AI
}

/**
 * AI 난이도
 */
enum class AiDifficulty(val label: String) {
    EASY("초급"),
    NORMAL("중급"),
    HARD("고급")
}

/**
 * 게임 전체 설정
 */
data class GameConfig(
    val playerCount: Int = 2, // 2인전 또는 3인전
    val playerControls: List<PlayerControl> = listOf(PlayerControl.HUMAN, PlayerControl.AI),
    val aiDifficulty: AiDifficulty = AiDifficulty.NORMAL,
    val allowWallBreak: Boolean = true // 벽 부수기 허용 여부
)

/**
 * 격자 좌표 (row: 0..6, col: 0..6)
 */
data class Pos(val r: Int, val c: Int) {
    fun isValid(): Boolean = r in 0 until BOARD_SIZE && c in 0 until BOARD_SIZE
}

/**
 * 벽 위치 표현: 인접한 두 칸(a, b) 사이의 경계선.
 * 정규화(a < b)하여 중복을 방지함.
 */
data class Wall(val a: Pos, val b: Pos) {
    companion object {
        fun of(p1: Pos, p2: Pos): Wall {
            return if (p1.r < p2.r || (p1.r == p2.r && p1.c <= p2.c)) {
                Wall(p1, p2)
            } else {
                Wall(p2, p1)
            }
        }
    }
}

/**
 * 보드 위 기물 객체
 */
data class Piece(
    val id: Int,
    val owner: Int, // 0: 1P(Red), 1: 2P(Blue), 2: 3P(Amber)
    val shape: PieceShape,
    val pos: Pos
)

/**
 * 이동 가능한 목표 칸 정보 (벽 부수기 필요 여부 포함)
 */
data class MoveOption(
    val target: Pos,
    val brokenWall: Wall? = null // null이면 일반 이동, 값이 있으면 해당 벽을 파괴하고 이동
)

/**
 * 턴 진행 단계
 */
enum class TurnPhase {
    PLACEMENT,       // 0단계: 게임 시작 전 플레이어가 직접 말 배치
    SELECT_AND_MOVE, // 1단계: 기물 선택 후 1칸 이상 이동
    PLACE_WALL,      // 2단계: 이동한 기물 상하좌우 인접 면에 벽 설치
    GAME_OVER        // 게임 종료
}

/**
 * 전체 게임 상태 스냅샷
 */
data class GameState(
    val config: GameConfig,
    val pieces: List<Piece>,
    val walls: Map<Wall, Int>, // Wall -> 설치한 플레이어 인덱스 (0, 1, 2)
    val currentPlayer: Int = 0,
    val phase: TurnPhase = TurnPhase.PLACEMENT,
    val placementQueue: List<Pair<Int, PieceShape>> = emptyList(), // 남은 배치 순서 및 기물 모양
    val selectedPieceId: Int? = null,
    val wallBreakUsed: List<Boolean>, // 플레이어별 벽 부수기 사용 여부
    val wallBreakModeActive: Boolean = false, // 현재 턴에 벽 부수기 버튼 활성화 여부
    val scores: List<Int> = emptyList(),
    val winnerIndices: List<Int> = emptyList(),
    val statusMessage: String = ""
)

/**
 * 벽바둑 2 규칙 판별 및 상태 전이 엔진
 */
object WallGoEngine {

    private val DIRS = listOf(
        Pos(-1, 0), // 상
        Pos(1, 0),  // 하
        Pos(0, -1), // 좌
        Pos(0, 1)   // 우
    )

    /**
     * 설정에 따른 초기 게임 상태 생성 (빈 보드 + 스네이크 배치 큐 생성)
     */
    fun createInitialState(config: GameConfig): GameState {
        // 플레이어별 보유 기물 목록 (2인전: 각 4말 [사각2+원형2], 3인전: 각 2말 [사각1+원형1])
        val playerShapes = if (config.playerCount == 2) {
            listOf(PieceShape.SQUARE, PieceShape.CIRCLE, PieceShape.SQUARE, PieceShape.CIRCLE)
        } else {
            listOf(PieceShape.SQUARE, PieceShape.CIRCLE)
        }

        // 공정성을 위한 스네이크 드래프트 방식 배치 순서 생성
        // 2인전: 0, 1, 1, 0, 0, 1, 1, 0
        // 3인전: 0, 1, 2, 2, 1, 0
        val queue = mutableListOf<Pair<Int, PieceShape>>()
        val rounds = playerShapes.size
        for (round in 0 until rounds) {
            val shape = playerShapes[round]
            val order = if (round % 2 == 0) {
                (0 until config.playerCount).toList()
            } else {
                (config.playerCount - 1 downTo 0).toList()
            }
            for (p in order) {
                queue.add(p to shape)
            }
        }

        val firstPlayer = queue.first().first
        val firstShapeLabel = if (queue.first().second == PieceShape.SQUARE) "사각 말(■)" else "원형 말(●)"
        val isAi = config.playerControls[firstPlayer] == PlayerControl.AI

        return GameState(
            config = config,
            pieces = emptyList(),
            walls = emptyMap(),
            currentPlayer = firstPlayer,
            phase = TurnPhase.PLACEMENT,
            placementQueue = queue,
            wallBreakUsed = List(config.playerCount) { false },
            scores = List(config.playerCount) { 0 },
            statusMessage = if (isAi) {
                "${firstPlayer + 1}P (AI) 말 배치 중..."
            } else {
                "${firstPlayer + 1}P: 빈 칸을 눌러 $firstShapeLabel 을 배치하세요. (남은 말 ${queue.count { it.first == firstPlayer }}개)"
            }
        )
    }

    /**
     * 초기 배치 단계에서 빈 칸에 기물 배치
     */
    fun applyPlacement(state: GameState, pos: Pos): GameState {
        if (state.phase != TurnPhase.PLACEMENT || state.placementQueue.isEmpty()) return state
        if (!pos.isValid() || state.pieces.any { it.pos == pos }) return state

        val (playerIdx, shape) = state.placementQueue.first()
        val newPiece = Piece(
            id = state.pieces.size + 1,
            owner = playerIdx,
            shape = shape,
            pos = pos
        )
        val updatedPieces = state.pieces + newPiece
        val remainingQueue = state.placementQueue.drop(1)

        // 모든 말 배치가 끝났으면 본 게임(SELECT_AND_MOVE) 시작
        if (remainingQueue.isEmpty()) {
            val isFirstMoveAi = state.config.playerControls[0] == PlayerControl.AI
            val startedState = state.copy(
                pieces = updatedPieces,
                placementQueue = emptyList(),
                currentPlayer = 0,
                phase = TurnPhase.SELECT_AND_MOVE,
                statusMessage = if (isFirstMoveAi) "배치 완료! 1P (AI) 생각 중..." else "배치 완료! 1P 차례: 이동할 말을 선택하세요."
            )
            return updateScoresAndCheckEnd(startedState)
        }

        val nextPlayer = remainingQueue.first().first
        val nextShapeLabel = if (remainingQueue.first().second == PieceShape.SQUARE) "사각 말(■)" else "원형 말(●)"
        val isNextAi = state.config.playerControls[nextPlayer] == PlayerControl.AI
        val leftCount = remainingQueue.count { it.first == nextPlayer }

        return state.copy(
            pieces = updatedPieces,
            placementQueue = remainingQueue,
            currentPlayer = nextPlayer,
            statusMessage = if (isNextAi) {
                "${nextPlayer + 1}P (AI) 말 배치 중..."
            } else {
                "${nextPlayer + 1}P: 빈 칸을 눌러 $nextShapeLabel 을 배치하세요. (남은 말 ${leftCount}개)"
            }
        )
    }

    /**
     * 특정 기물이 현재 상태에서 이동할 수 있는 모든 유효 경로 계산
     */
    fun getValidMoves(state: GameState, piece: Piece, useWallBreak: Boolean): List<MoveOption> {
        val occupied = state.pieces.map { it.pos }.toSet()
        val results = mutableListOf<MoveOption>()

        if (piece.shape == PieceShape.SQUARE) {
            // 사각 말: 상하좌우 한 방향으로 1~2칸 직진
            for (d in DIRS) {
                val step1 = Pos(piece.pos.r + d.r, piece.pos.c + d.c)
                if (!step1.isValid() || step1 in occupied) continue

                val wall1 = Wall.of(piece.pos, step1)
                val hasWall1 = state.walls.containsKey(wall1)

                if (!hasWall1) {
                    // 1칸 직진 성공
                    results.add(MoveOption(step1, null))

                    // 2칸 직진 시도
                    val step2 = Pos(step1.r + d.r, step1.c + d.c)
                    if (step2.isValid() && step2 !in occupied) {
                        val wall2 = Wall.of(step1, step2)
                        val hasWall2 = state.walls.containsKey(wall2)
                        if (!hasWall2) {
                            results.add(MoveOption(step2, null))
                        } else if (useWallBreak) {
                            results.add(MoveOption(step2, wall2))
                        }
                    }
                } else if (useWallBreak) {
                    // 첫 번째 벽을 부수고 1칸 이동
                    results.add(MoveOption(step1, wall1))

                    // 이미 벽을 1개 부쉈으므로 두 번째 칸은 벽이 없어야 이동 가능
                    val step2 = Pos(step1.r + d.r, step1.c + d.c)
                    if (step2.isValid() && step2 !in occupied) {
                        val wall2 = Wall.of(step1, step2)
                        if (!state.walls.containsKey(wall2)) {
                            results.add(MoveOption(step2, wall1))
                        }
                    }
                }
            }
        } else {
            // 원형 말: 1칸 직진 후 좌/우 90도 꺾어 1칸 이동 (L자 이동)
            for (d1 in DIRS) {
                val mid = Pos(piece.pos.r + d1.r, piece.pos.c + d1.c)
                if (!mid.isValid() || mid in occupied) continue

                val wall1 = Wall.of(piece.pos, mid)
                val hasWall1 = state.walls.containsKey(wall1)
                if (hasWall1 && !useWallBreak) continue

                // 진행 방향의 좌우 90도 회전 방향
                val perpDirs = if (d1.r != 0) {
                    listOf(Pos(0, -1), Pos(0, 1))
                } else {
                    listOf(Pos(-1, 0), Pos(1, 0))
                }

                for (d2 in perpDirs) {
                    val dest = Pos(mid.r + d2.r, mid.c + d2.c)
                    if (!dest.isValid() || dest in occupied) continue

                    val wall2 = Wall.of(mid, dest)
                    val hasWall2 = state.walls.containsKey(wall2)

                    if (!hasWall1 && !hasWall2) {
                        results.add(MoveOption(dest, null))
                    } else if (useWallBreak && (hasWall1 xor hasWall2)) {
                        // 경로상 벽이 정확히 1개일 때만 벽 부수기로 통과 가능
                        val broken = if (hasWall1) wall1 else wall2
                        results.add(MoveOption(dest, broken))
                    }
                }
            }
        }

        // 동일 목표 칸 중복 제거 (벽을 안 부수는 경로 우선)
        return results
            .groupBy { it.target }
            .map { (_, list) -> list.minByOrNull { if (it.brokenWall == null) 0 else 1 }!! }
    }

    /**
     * 이동 실행 및 다음 단계(벽 설치)로 전이
     */
    fun applyMove(state: GameState, pieceId: Int, option: MoveOption): GameState {
        val updatedPieces = state.pieces.map {
            if (it.id == pieceId) it.copy(pos = option.target) else it
        }
        val updatedWalls = state.walls.toMutableMap()
        val updatedBreakUsed = state.wallBreakUsed.toMutableList()

        if (option.brokenWall != null) {
            updatedWalls.remove(option.brokenWall)
            updatedBreakUsed[state.currentPlayer] = true
        }

        val nextState = state.copy(
            pieces = updatedPieces,
            walls = updatedWalls,
            selectedPieceId = pieceId,
            wallBreakUsed = updatedBreakUsed,
            wallBreakModeActive = false,
            phase = TurnPhase.PLACE_WALL,
            statusMessage = "${state.currentPlayer + 1}P: 이동한 말 주변에 벽을 세우세요."
        )

        // 만약 이동한 말 주변 4면이 이미 모두 벽이나 보드 외곽이라 벽을 세울 곳이 없다면 즉시 턴 종료
        val availableWalls = getAvailableWallsAround(nextState, option.target)
        return if (availableWalls.isEmpty()) {
            advanceTurn(nextState)
        } else {
            nextState
        }
    }

    /**
     * 특정 칸의 상하좌우 인접 면 중 새로 벽을 설치할 수 있는 위치 목록 반환
     */
    fun getAvailableWallsAround(state: GameState, pos: Pos): List<Wall> {
        val list = mutableListOf<Wall>()
        for (d in DIRS) {
            val adj = Pos(pos.r + d.r, pos.c + d.c)
            if (adj.isValid()) {
                val wall = Wall.of(pos, adj)
                if (!state.walls.containsKey(wall)) {
                    list.add(wall)
                }
            }
        }
        return list
    }

    /**
     * 벽 설치 실행 및 다음 플레이어로 턴 넘김
     */
    fun applyPlaceWall(state: GameState, wall: Wall): GameState {
        val updatedWalls = state.walls.toMutableMap()
        updatedWalls[wall] = state.currentPlayer
        val nextState = state.copy(walls = updatedWalls)
        return advanceTurn(nextState)
    }

    /**
     * 턴 전환 및 게임 종료 여부 판별
     */
    private fun advanceTurn(state: GameState): GameState {
        val evaluated = updateScoresAndCheckEnd(state)
        if (evaluated.phase == TurnPhase.GAME_OVER) {
            return evaluated
        }

        var nextPlayer = (state.currentPlayer + 1) % state.config.playerCount
        // 만약 다음 플레이어가 움직일 수 있는 말이 전혀 없다면 그 다음 플레이어로 패스
        var checked = 0
        while (checked < state.config.playerCount) {
            val canMove = hasAnyValidMove(evaluated, nextPlayer)
            if (canMove) break
            nextPlayer = (nextPlayer + 1) % state.config.playerCount
            checked++
        }

        if (checked == state.config.playerCount) {
            // 모든 플레이어가 더 이상 움직일 수 없는 경우 강제 종료
            return evaluated.copy(
                phase = TurnPhase.GAME_OVER,
                statusMessage = "모든 말이 고립되어 게임이 종료되었습니다!"
            )
        }

        val isAi = state.config.playerControls[nextPlayer] == PlayerControl.AI
        return evaluated.copy(
            currentPlayer = nextPlayer,
            phase = TurnPhase.SELECT_AND_MOVE,
            selectedPieceId = null,
            wallBreakModeActive = false,
            statusMessage = if (isAi) "${nextPlayer + 1}P (AI) 생각 중..." else "${nextPlayer + 1}P 차례: 말을 선택하세요."
        )
    }

    /**
     * 특정 플레이어가 움직일 수 있는 수가 하나라도 있는지 확인
     */
    fun hasAnyValidMove(state: GameState, playerIndex: Int): Boolean {
        val canUseBreak = state.config.allowWallBreak && !state.wallBreakUsed[playerIndex]
        return state.pieces
            .filter { it.owner == playerIndex }
            .any { getValidMoves(state, it, canUseBreak).isNotEmpty() }
    }

    /**
     * BFS 탐색으로 각 연결 영역(Connected Component)을 분석하여
     * 1) 모든 말이 서로 다른 플레이어의 말과 분리되었는지(종료 조건) 확인
     * 2) 각 플레이어의 영토 점수 계산
     */
    fun updateScoresAndCheckEnd(state: GameState): GameState {
        val visited = Array(BOARD_SIZE) { BooleanArray(BOARD_SIZE) }
        val playerScores = IntArray(state.config.playerCount)
        var isSeparated = true

        for (r in 0 until BOARD_SIZE) {
            for (c in 0 until BOARD_SIZE) {
                if (!visited[r][c]) {
                    val componentCells = mutableListOf<Pos>()
                    val queue = ArrayDeque<Pos>()
                    val start = Pos(r, c)
                    queue.add(start)
                    visited[r][c] = true

                    while (queue.isNotEmpty()) {
                        val curr = queue.removeFirst()
                        componentCells.add(curr)

                        for (d in DIRS) {
                            val next = Pos(curr.r + d.r, curr.c + d.c)
                            if (next.isValid() && !visited[next.r][next.c]) {
                                val wallBetween = Wall.of(curr, next)
                                if (!state.walls.containsKey(wallBetween)) {
                                    visited[next.r][next.c] = true
                                    queue.add(next)
                                }
                            }
                        }
                    }

                    // 이 영역 안에 속한 말들의 소유자 확인
                    val ownersInRegion = state.pieces
                        .filter { it.pos in componentCells }
                        .map { it.owner }
                        .distinct()

                    if (ownersInRegion.size > 1) {
                        // 서로 다른 플레이어의 말이 같은 영역에 섞여 있음 -> 게임 계속 진행
                        isSeparated = false
                    } else if (ownersInRegion.size == 1) {
                        // 단독 점유 영역 -> 해당 플레이어 점수에 영역 칸 수 합산
                        playerScores[ownersInRegion.first()] += componentCells.size
                    }
                }
            }
        }

        val scoreList = playerScores.toList()
        return if (isSeparated) {
            val maxScore = scoreList.maxOrNull() ?: 0
            val winners = scoreList.mapIndexedNotNull { idx, score -> if (score == maxScore) idx else null }
            val winnerText = winners.joinToString(", ") { "${it + 1}P" }
            state.copy(
                scores = scoreList,
                winnerIndices = winners,
                phase = TurnPhase.GAME_OVER,
                statusMessage = "게임 종료! 승리: $winnerText (${maxScore}칸)"
            )
        } else {
            state.copy(scores = scoreList)
        }
    }
}
