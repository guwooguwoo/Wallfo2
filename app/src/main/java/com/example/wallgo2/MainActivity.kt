package com.example.wallgo2

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.wallgo2.domain.*
import kotlinx.coroutines.delay
import kotlin.math.abs

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            var isDarkTheme by remember { mutableStateOf(true) }
            WallGo2App(
                isDarkTheme = isDarkTheme,
                onToggleTheme = { isDarkTheme = !isDarkTheme }
            )
        }
    }
}

// 플레이어 고유 컬러 (1P: Red, 2P: Blue, 3P: Amber/Gold)
val PlayerColors = listOf(
    Color(0xFFFF5252), // 1P
    Color(0xFF448AFF), // 2P
    Color(0xFFFFB300)  // 3P
)

@Composable
fun WallGo2App(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = if (isDarkTheme) {
        darkColorScheme(
            primary = Color(0xFF448AFF),
            background = Color(0xFF12151C),
            surface = Color(0xFF1C202B),
            onBackground = Color(0xFFF1F5F9),
            onSurface = Color(0xFFF1F5F9),
            surfaceVariant = Color(0xFF282E3D)
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF2962FF),
            background = Color(0xFFF4F6FA),
            surface = Color(0xFFFFFFFF),
            onBackground = Color(0xFF1E293B),
            onSurface = Color(0xFF1E293B),
            surfaceVariant = Color(0xFFE2E8F0)
        )
    }

    MaterialTheme(colorScheme = colorScheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            var gameState by remember { mutableStateOf<GameState?>(null) }
            var showExitAppDialog by remember { mutableStateOf(false) }
            var showBackToLobbyDialog by remember { mutableStateOf(false) }

            // 시스템 뒤로가기 버튼 제어: 게임 중이면 메인 메뉴 확인, 로비면 앱 종료 확인
            BackHandler(enabled = true) {
                if (gameState != null) {
                    showBackToLobbyDialog = true
                } else {
                    showExitAppDialog = true
                }
            }

            // 앱 종료 확인 팝업 (메인 메뉴에서 뒤로가기 시)
            if (showExitAppDialog) {
                AlertDialog(
                    onDismissRequest = { showExitAppDialog = false },
                    title = { Text("앱 종료", fontWeight = FontWeight.Bold) },
                    text = { Text("벽바둑 2를 종료하시겠습니까?") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showExitAppDialog = false
                                (context as? Activity)?.finish()
                            }
                        ) {
                            Text("종료", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showExitAppDialog = false }) {
                            Text("취소")
                        }
                    }
                )
            }

            // 메인 메뉴 복귀 확인 팝업 (게임 중 뒤로가기 시)
            if (showBackToLobbyDialog) {
                AlertDialog(
                    onDismissRequest = { showBackToLobbyDialog = false },
                    title = { Text("메인 메뉴로 이동", fontWeight = FontWeight.Bold) },
                    text = { Text("현재 진행 중인 게임을 종료하고 메인 메뉴로 나가시겠습니까?") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showBackToLobbyDialog = false
                                gameState = null
                            }
                        ) {
                            Text("나가기", fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showBackToLobbyDialog = false }) {
                            Text("계속 플레이")
                        }
                    }
                )
            }

            // 상단 상태바 & 하단 내비게이션 바 영역 안전 패딩 적용
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
            ) {
                if (gameState == null) {
                    LobbyScreen(
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = onToggleTheme,
                        onStartGame = { config ->
                            gameState = WallGoEngine.createInitialState(config)
                        }
                    )
                } else {
                    GameScreen(
                        state = gameState!!,
                        isDarkTheme = isDarkTheme,
                        onToggleTheme = onToggleTheme,
                        onUpdateState = { gameState = it },
                        onRequestExitToLobby = {
                            if (gameState?.phase == TurnPhase.GAME_OVER) {
                                gameState = null
                            } else {
                                showBackToLobbyDialog = true
                            }
                        }
                    )
                }
            }
        }
    }
}

/**
 * 게임 설정 및 로비 화면
 */
@Composable
fun LobbyScreen(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onStartGame: (GameConfig) -> Unit
) {
    var playerCount by remember { mutableIntStateOf(2) }
    var p2Control by remember { mutableStateOf(PlayerControl.AI) }
    var p3Control by remember { mutableStateOf(PlayerControl.AI) }
    var aiDifficulty by remember { mutableStateOf(AiDifficulty.NORMAL) }
    var allowWallBreak by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 상단 헤더 & 테마 전환 버튼
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "WALL GO 2",
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.5.sp
            )
            IconButton(
                onClick = onToggleTheme,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Icon(
                    imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                    contentDescription = "테마 변경"
                )
            }
        }

        // 중앙 옵션 카드
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("게임 설정", fontSize = 18.sp, fontWeight = FontWeight.Bold)

                // 1. 인원수 선택 (2인 / 3인)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("참여 인원 (최대 3인)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(2 to "2인전 (각 4말)", 3 to "3인전 (각 2말)").forEach { (count, label) ->
                            FilterChip(
                                selected = playerCount == count,
                                onClick = { playerCount = count },
                                label = { Text(label, fontSize = 13.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // 2. 플레이어 구성 (사람 vs AI 봇)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("플레이어 구성", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("2P (파랑)", color = PlayerColors[1], fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = p2Control == PlayerControl.AI,
                                onClick = { p2Control = PlayerControl.AI },
                                label = { Text("AI 봇") }
                            )
                            FilterChip(
                                selected = p2Control == PlayerControl.HUMAN,
                                onClick = { p2Control = PlayerControl.HUMAN },
                                label = { Text("사람 (2P)") }
                            )
                        }
                    }

                    if (playerCount == 3) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("3P (골드)", color = PlayerColors[2], fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = p3Control == PlayerControl.AI,
                                    onClick = { p3Control = PlayerControl.AI },
                                    label = { Text("AI 봇") }
                                )
                                FilterChip(
                                    selected = p3Control == PlayerControl.HUMAN,
                                    onClick = { p3Control = PlayerControl.HUMAN },
                                    label = { Text("사람 (3P)") }
                                )
                            }
                        }
                    }
                }

                // 3. AI 난이도 선택
                val hasAi = p2Control == PlayerControl.AI || (playerCount == 3 && p3Control == PlayerControl.AI)
                if (hasAi) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("AI 봇 난이도", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AiDifficulty.entries.forEach { diff ->
                                FilterChip(
                                    selected = aiDifficulty == diff,
                                    onClick = { aiDifficulty = diff },
                                    label = { Text(diff.label) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // 4. 특수 규칙: 벽 부수기 허용 / 금지 모드
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("벽 부수기 허용 (게임당 1회)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (allowWallBreak) "ON: 경로상 벽 1개 파괴 가능" else "OFF: 벽 부수기 금지 모드",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                        )
                    }
                    Switch(
                        checked = allowWallBreak,
                        onCheckedChange = { allowWallBreak = it }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // 하단 시작 버튼
        Button(
            onClick = {
                val controls = if (playerCount == 2) {
                    listOf(PlayerControl.HUMAN, p2Control)
                } else {
                    listOf(PlayerControl.HUMAN, p2Control, p3Control)
                }
                onStartGame(
                    GameConfig(
                        playerCount = playerCount,
                        playerControls = controls,
                        aiDifficulty = aiDifficulty,
                        allowWallBreak = allowWallBreak
                    )
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text("게임 시작하기", fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * 실제 7x7 벽바둑 2 플레이 화면
 */
@Composable
fun GameScreen(
    state: GameState,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onUpdateState: (GameState) -> Unit,
    onRequestExitToLobby: () -> Unit
) {
    val isCurrentAi = state.phase != TurnPhase.GAME_OVER &&
            state.config.playerControls[state.currentPlayer] == PlayerControl.AI

    // AI가 이동 전에 미리 계산해 둔 벽 위치를 저장
    var pendingAiWall by remember { mutableStateOf<Wall?>(null) }

    // 승리 팝업 표시 제어 (게임 종료 시 자동으로 열리고, '보드판 보기'로 잠시 닫을 수 있음)
    var showWinDialog by remember { mutableStateOf(false) }
    LaunchedEffect(state.phase) {
        showWinDialog = state.phase == TurnPhase.GAME_OVER
    }

    // 승리 결과 팝업 다이얼로그
    if (showWinDialog && state.phase == TurnPhase.GAME_OVER) {
        val winnerText = if (state.winnerIndices.isNotEmpty()) {
            state.winnerIndices.joinToString(", ") { idx ->
                val role = if (state.config.playerControls[idx] == PlayerControl.AI) "AI" else "사람"
                "${idx + 1}P ($role)"
            }
        } else {
            "무승부"
        }

        AlertDialog(
            onDismissRequest = { showWinDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = "승리",
                    tint = Color(0xFFFFB300),
                    modifier = Modifier.size(40.dp)
                )
            },
            title = {
                Text(
                    text = "게임 종료!",
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "승리: $winnerText",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (state.winnerIndices.size == 1) {
                            PlayerColors[state.winnerIndices.first()]
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )

                    HorizontalDivider()

                    // 플레이어별 최종 영토 점수 요약
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (i in 0 until state.config.playerCount) {
                            val role = if (state.config.playerControls[i] == PlayerControl.AI) "AI" else "사람"
                            val score = state.scores.getOrElse(i) { 0 }
                            val isWinner = i in state.winnerIndices
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isWinner) PlayerColors[i].copy(alpha = 0.15f)
                                        else Color.Transparent
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${i + 1}P ($role)" + if (isWinner) " 👑" else "",
                                    color = PlayerColors[i],
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${score}칸",
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showWinDialog = false
                        onUpdateState(WallGoEngine.createInitialState(state.config))
                    }
                ) {
                    Text("다시 하기", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showWinDialog = false }) {
                        Text("보드 보기")
                    }
                    TextButton(
                        onClick = {
                            showWinDialog = false
                            onRequestExitToLobby()
                        }
                    ) {
                        Text("메인 메뉴")
                    }
                }
            }
        )
    }

    // [1단계] AI 초기 말 배치 전용 코루틴
    LaunchedEffect(state.phase, state.currentPlayer, state.placementQueue.size) {
        if (isCurrentAi && state.phase == TurnPhase.PLACEMENT) {
            delay(450)
            val pos = WallGoBot.choosePlacementPos(state)
            if (pos != null) {
                onUpdateState(WallGoEngine.applyPlacement(state, pos))
            }
        }
    }

    // [2단계] AI 말 이동 전용 코루틴
    LaunchedEffect(state.phase, state.currentPlayer) {
        if (isCurrentAi && state.phase == TurnPhase.SELECT_AND_MOVE) {
            delay(550)
            val action = WallGoBot.chooseBestAction(state)
            if (action != null) {
                pendingAiWall = action.wallToPlace
                val afterMove = WallGoEngine.applyMove(state, action.pieceId, action.moveOption)
                onUpdateState(afterMove)
            }
        }
    }

    // [3단계] AI 벽 설치 전용 코루틴 (이동 완료 후 PLACE_WALL 상태 진입 시 독립 실행)
    LaunchedEffect(state.phase, state.currentPlayer, state.selectedPieceId) {
        if (isCurrentAi && state.phase == TurnPhase.PLACE_WALL) {
            delay(450)
            val movedPiece = state.pieces.find { it.id == state.selectedPieceId }
            val available = if (movedPiece != null) {
                WallGoEngine.getAvailableWallsAround(state, movedPiece.pos)
            } else {
                emptyList()
            }
            val wallToPlace = if (pendingAiWall != null && pendingAiWall in available) {
                pendingAiWall
            } else {
                available.firstOrNull()
            }
            pendingAiWall = null
            if (wallToPlace != null) {
                onUpdateState(WallGoEngine.applyPlaceWall(state, wallToPlace))
            }
        }
    }

    val selectedPiece = state.pieces.find { it.id == state.selectedPieceId }
    val validMoves = remember(state) {
        if (state.phase == TurnPhase.SELECT_AND_MOVE && selectedPiece != null && !isCurrentAi) {
            WallGoEngine.getValidMoves(state, selectedPiece, state.wallBreakModeActive)
        } else {
            emptyList()
        }
    }
    val availableWalls = remember(state) {
        if (state.phase == TurnPhase.PLACE_WALL && selectedPiece != null && !isCurrentAi) {
            WallGoEngine.getAvailableWallsAround(state, selectedPiece.pos)
        } else {
            emptyList()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // 상단 바 (로비 복귀, 재시작, 테마 전환)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onRequestExitToLobby) {
                Text("← 설정으로", fontWeight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = { onUpdateState(WallGoEngine.createInitialState(state.config)) }) {
                    Icon(Icons.Default.Refresh, contentDescription = "다시 시작")
                }
                IconButton(onClick = onToggleTheme) {
                    Icon(
                        if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                        contentDescription = "테마 변경"
                    )
                }
            }
        }

        // 플레이어별 점수판 & 상태 표시
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (i in 0 until state.config.playerCount) {
                val isTurn = state.currentPlayer == i && state.phase != TurnPhase.GAME_OVER
                val roleLabel = if (state.config.playerControls[i] == PlayerControl.AI) "AI" else "사람"
                val score = state.scores.getOrElse(i) { 0 }

                Card(
                    modifier = Modifier
                        .weight(1f)
                        .border(
                            width = if (isTurn) 2.dp else 0.dp,
                            color = if (isTurn) PlayerColors[i] else Color.Transparent,
                            shape = RoundedCornerShape(12.dp)
                        ),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${i + 1}P ($roleLabel)",
                            color = PlayerColors[i],
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        Text(
                            text = "${score}칸",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        }

        // 현재 진행 안내 배너 (게임 종료 후 팝업을 닫았을 때는 결과 팝업 다시 열기 버튼 제공)
        if (state.phase == TurnPhase.GAME_OVER) {
            TextButton(onClick = { showWinDialog = true }) {
                Text(
                    text = "🏆 ${state.statusMessage} (결과 창 열기)",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            Text(
                text = state.statusMessage,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 2.dp)
            )
        }

        // 중앙 7x7 벽바둑 보드판
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            WallGoBoardCanvas(
                state = state,
                isDarkTheme = isDarkTheme,
                validMoves = validMoves,
                availableWalls = availableWalls,
                onCellTap = { tappedPos ->
                    if (isCurrentAi || state.phase == TurnPhase.GAME_OVER) return@WallGoBoardCanvas

                    if (state.phase == TurnPhase.PLACEMENT) {
                        if (state.pieces.none { it.pos == tappedPos }) {
                            onUpdateState(WallGoEngine.applyPlacement(state, tappedPos))
                        }
                    } else if (state.phase == TurnPhase.SELECT_AND_MOVE) {
                        val moveOption = validMoves.find { it.target == tappedPos }
                        if (moveOption != null && selectedPiece != null) {
                            onUpdateState(WallGoEngine.applyMove(state, selectedPiece.id, moveOption))
                            return@WallGoBoardCanvas
                        }
                        val myPiece = state.pieces.find { it.pos == tappedPos && it.owner == state.currentPlayer }
                        if (myPiece != null) {
                            onUpdateState(
                                state.copy(
                                    selectedPieceId = myPiece.id,
                                    statusMessage = "${state.currentPlayer + 1}P: 이동할 위치를 선택하세요."
                                )
                            )
                        }
                    } else if (state.phase == TurnPhase.PLACE_WALL && selectedPiece != null) {
                        val dr = abs(tappedPos.r - selectedPiece.pos.r)
                        val dc = abs(tappedPos.c - selectedPiece.pos.c)
                        if (dr + dc == 1) {
                            val targetWall = Wall.of(selectedPiece.pos, tappedPos)
                            if (targetWall in availableWalls) {
                                onUpdateState(WallGoEngine.applyPlaceWall(state, targetWall))
                            }
                        }
                    }
                }
            )
        }

        // 하단 컨트롤 영역 (벽 부수기 스킬 버튼 및 규칙 요약)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (state.config.allowWallBreak && !isCurrentAi && state.phase == TurnPhase.SELECT_AND_MOVE) {
                val alreadyUsed = state.wallBreakUsed[state.currentPlayer]
                OutlinedButton(
                    onClick = {
                        onUpdateState(state.copy(wallBreakModeActive = !state.wallBreakModeActive))
                    },
                    enabled = !alreadyUsed,
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (state.wallBreakModeActive) PlayerColors[state.currentPlayer].copy(alpha = 0.2f) else Color.Transparent
                    ),
                    border = BorderStroke(
                        1.5.dp,
                        if (alreadyUsed) Color.Gray else PlayerColors[state.currentPlayer]
                    )
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            alreadyUsed -> "벽 부수기 사용 완료"
                            state.wallBreakModeActive -> "벽 부수기 활성화됨 (취소하려면 클릭)"
                            else -> "특수 스킬: 벽 부수기 사용 (1회)"
                        },
                        fontSize = 13.sp
                    )
                }
            } else {
                Text(
                    text = "■ 사각 말: 직진 1~2칸  |  ● 원형 말: 1칸 직진 후 90도 꺾어 1칸",
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f)
                )
            }
        }
    }
}

/**
 * 7x7 격자 보드, 기물(사각/원형), 벽, 이동 하이라이트를 그리는 커스텀 Canvas
 */
@Composable
fun WallGoBoardCanvas(
    state: GameState,
    isDarkTheme: Boolean,
    validMoves: List<MoveOption>,
    availableWalls: List<Wall>,
    onCellTap: (Pos) -> Unit
) {
    val boardBgColor = if (isDarkTheme) Color(0xFF1E2330) else Color(0xFFE9EEF5)
    val cellColor = if (isDarkTheme) Color(0xFF282F40) else Color(0xFFFFFFFF)
    val gridLineColor = if (isDarkTheme) Color(0xFF384156) else Color(0xFFCBD5E1)

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(16.dp))
            .background(boardBgColor)
            .padding(8.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(state, validMoves, availableWalls) {
                    detectTapGestures { offset ->
                        val cellSize = size.width / BOARD_SIZE.toFloat()
                        val col = (offset.x / cellSize).toInt().coerceIn(0, BOARD_SIZE - 1)
                        val row = (offset.y / cellSize).toInt().coerceIn(0, BOARD_SIZE - 1)
                        onCellTap(Pos(row, col))
                    }
                }
        ) {
            val cellSize = size.width / BOARD_SIZE.toFloat()
            val gap = cellSize * 0.08f

            // 1. 7x7 기본 타일 그리기
            for (r in 0 until BOARD_SIZE) {
                for (c in 0 until BOARD_SIZE) {
                    val left = c * cellSize + gap / 2f
                    val top = r * cellSize + gap / 2f
                    val tileSize = cellSize - gap

                    drawRoundRect(
                        color = cellColor,
                        topLeft = Offset(left, top),
                        size = Size(tileSize, tileSize),
                        cornerRadius = CornerRadius(12f, 12f)
                    )
                    drawRoundRect(
                        color = gridLineColor,
                        topLeft = Offset(left, top),
                        size = Size(tileSize, tileSize),
                        cornerRadius = CornerRadius(12f, 12f),
                        style = Stroke(width = 1.5f)
                    )
                }
            }

            // 2. 이동 가능한 목표 칸 하이라이트
            for (move in validMoves) {
                val center = Offset(
                    (move.target.c + 0.5f) * cellSize,
                    (move.target.r + 0.5f) * cellSize
                )
                val highlightColor = if (move.brokenWall != null) Color(0xFFFF4081) else Color(0xFF00E676)
                drawCircle(
                    color = highlightColor.copy(alpha = 0.35f),
                    radius = cellSize * 0.28f,
                    center = center
                )
                drawCircle(
                    color = highlightColor,
                    radius = cellSize * 0.14f,
                    center = center
                )
            }

            // 3. 벽 설치 가능 위치 가이드 (반투명 바)
            for (wall in availableWalls) {
                drawWallBar(
                    wall = wall,
                    cellSize = cellSize,
                    color = PlayerColors[state.currentPlayer].copy(alpha = 0.45f),
                    thickness = cellSize * 0.14f
                )
            }

            // 4. 이미 설치된 벽 그리기
            for ((wall, owner) in state.walls) {
                drawWallBar(
                    wall = wall,
                    cellSize = cellSize,
                    color = PlayerColors[owner],
                    thickness = cellSize * 0.16f
                )
            }

            // 5. 기물(사각 말 / 원형 말) 그리기
            for (piece in state.pieces) {
                val center = Offset(
                    (piece.pos.c + 0.5f) * cellSize,
                    (piece.pos.r + 0.5f) * cellSize
                )
                val pieceColor = PlayerColors[piece.owner]
                val isSelected = piece.id == state.selectedPieceId

                if (isSelected) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.45f),
                        radius = cellSize * 0.38f,
                        center = center
                    )
                }

                if (piece.shape == PieceShape.SQUARE) {
                    val half = cellSize * 0.25f
                    drawRoundRect(
                        color = pieceColor,
                        topLeft = Offset(center.x - half, center.y - half),
                        size = Size(half * 2, half * 2),
                        cornerRadius = CornerRadius(10f, 10f)
                    )
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(center.x - half, center.y - half),
                        size = Size(half * 2, half * 2),
                        cornerRadius = CornerRadius(10f, 10f),
                        style = Stroke(width = 3f)
                    )
                } else {
                    val radius = cellSize * 0.26f
                    drawCircle(
                        color = pieceColor,
                        radius = radius,
                        center = center
                    )
                    drawCircle(
                        color = Color.White,
                        radius = radius,
                        center = center,
                        style = Stroke(width = 3f)
                    )
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWallBar(
    wall: Wall,
    cellSize: Float,
    color: Color,
    thickness: Float
) {
    val isVerticalWall = wall.a.r == wall.b.r // 좌우 인접 칸 사이의 세로 벽
    val barLength = cellSize * 0.82f

    if (isVerticalWall) {
        val x = (wall.b.c) * cellSize - thickness / 2f
        val y = (wall.a.r + 0.5f) * cellSize - barLength / 2f
        drawRoundRect(
            color = color,
            topLeft = Offset(x, y),
            size = Size(thickness, barLength),
            cornerRadius = CornerRadius(thickness / 2f, thickness / 2f)
        )
    } else {
        val x = (wall.a.c + 0.5f) * cellSize - barLength / 2f
        val y = (wall.b.r) * cellSize - thickness / 2f
        drawRoundRect(
            color = color,
            topLeft = Offset(x, y),
            size = Size(barLength, thickness),
            cornerRadius = CornerRadius(thickness / 2f, thickness / 2f)
        )
    }
}
