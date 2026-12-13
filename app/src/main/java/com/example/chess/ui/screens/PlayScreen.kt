package com.example.chess.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.model.GameMode
import com.example.chess.model.Piece
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceSet
import com.example.chess.model.PieceType
import com.example.chess.model.PlayedMove
import com.example.chess.model.SideChoice
import com.example.chess.ui.ChessUiState
import com.example.chess.ui.ChessViewModel
import com.example.chess.ui.components.ChessBoardView
import com.example.chess.ui.components.ChessPieceIcon
import com.example.chess.ui.components.DrawOfferDialog
import com.example.chess.ui.components.EvaluationBar
import com.example.chess.ui.components.GameOverDialog
import com.example.chess.ui.components.NewGameSheet
import com.example.chess.ui.components.PromotionPickerDialog
import com.example.chess.ui.components.SettingsSheet
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayScreen(
    state: ChessUiState,
    viewModel: ChessViewModel,
    snackbarHostState: SnackbarHostState
) {
    val context = LocalContext.current
    var showNewGameSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showGameOverDialog by remember { mutableStateOf(false) }

    // Automatically open result dialog once when game finishes
    LaunchedEffect(state.status) {
        if (state.status.isFinished) {
            showGameOverDialog = true
        }
    }

    val legalMovesForSelected = remember(state.selectedSquare, state.legalMoves, state.isHumanTurn) {
        val sq = state.selectedSquare
        if (sq != null && state.isHumanTurn) {
            state.legalMoves.filter { it.from == sq }
        } else {
            emptyList()
        }
    }

    val material = remember(state.displayedBoard) {
        state.displayedBoard.materialSummary()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            PlayTopBar(
                state = state,
                onToggleMute = { viewModel.toggleSound() },
                onOpenHistory = { viewModel.openHistory() },
                onOpenSettings = { showSettingsSheet = true }
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp)
        ) {
            val isWide = maxWidth >= 680.dp
            val topColor = if (state.boardFlipped) PieceColor.WHITE else PieceColor.BLACK
            val bottomColor = topColor.opponent()

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1.15f)
                            .fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (state.settings.showEvalBar) {
                            EvaluationBar(
                                evalCpWhite = state.currentEvalCp,
                                mateInMoves = state.currentMateIn,
                                flipped = state.boardFlipped,
                                modifier = Modifier
                                    .fillMaxHeight(0.86f)
                                    .padding(end = 8.dp)
                            )
                        }
                        ChessBoardView(
                            board = state.displayedBoard,
                            boardTheme = state.settings.boardTheme,
                            pieceSet = state.settings.pieceSet,
                            flipped = state.boardFlipped,
                            selectedSquare = state.selectedSquare,
                            legalMovesForSelected = legalMovesForSelected,
                            lastMove = state.lastMove,
                            hintMove = state.hintMove,
                            showLegalMoves = state.settings.showLegalMoves,
                            showCoordinates = state.settings.showCoordinates,
                            interactive = state.isHumanTurn,
                            onSquareTap = { viewModel.onSquareTapped(it) },
                            onDragMove = { from, to -> viewModel.onDragMoveAttempt(from, to) },
                            modifier = Modifier.fillMaxHeight(0.92f)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.85f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        PlayerBanner(
                            color = topColor,
                            state = state,
                            captured = if (topColor == PieceColor.WHITE) material.capturedByWhite else material.capturedByBlack,
                            advantage = if (topColor == PieceColor.WHITE) material.whiteAdvantage else -material.whiteAdvantage
                        )

                        MoveNotationStrip(
                            moves = state.playedMoves,
                            inspectPly = state.inspectPlyIndex,
                            onSelectPly = { viewModel.jumpToPly(it) },
                            onJumpLive = { viewModel.jumpToLive() },
                            modifier = Modifier.fillMaxWidth()
                        )

                        PlayerBanner(
                            color = bottomColor,
                            state = state,
                            captured = if (bottomColor == PieceColor.WHITE) material.capturedByWhite else material.capturedByBlack,
                            advantage = if (bottomColor == PieceColor.WHITE) material.whiteAdvantage else -material.whiteAdvantage
                        )

                        BottomActionBar(
                            state = state,
                            onNewGame = { showNewGameSheet = true },
                            onHint = { viewModel.requestHint() },
                            onUndo = { viewModel.undoMove() },
                            onFlip = { viewModel.toggleFlipBoard() },
                            onOfferDraw = { viewModel.offerDraw() },
                            onResign = { viewModel.resign() },
                            onCopyPgn = { viewModel.copyPgnToClipboard(viewModel.buildCurrentPgn()) },
                            onSharePgn = { viewModel.sharePgn(context, viewModel.buildCurrentPgn()) },
                            onReview = { viewModel.openReviewForCurrentGame() }
                        )
                    }
                }
            } else {
                // Compact Portrait Phone Layout (one-handed optimized)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    MoveNotationStrip(
                        moves = state.playedMoves,
                        inspectPly = state.inspectPlyIndex,
                        onSelectPly = { viewModel.jumpToPly(it) },
                        onJumpLive = { viewModel.jumpToLive() },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    PlayerBanner(
                        color = topColor,
                        state = state,
                        captured = if (topColor == PieceColor.WHITE) material.capturedByWhite else material.capturedByBlack,
                        advantage = if (topColor == PieceColor.WHITE) material.whiteAdvantage else -material.whiteAdvantage
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (state.settings.showEvalBar) {
                            EvaluationBar(
                                evalCpWhite = state.currentEvalCp,
                                mateInMoves = state.currentMateIn,
                                flipped = state.boardFlipped,
                                modifier = Modifier
                                    .height(290.dp)
                                    .padding(end = 6.dp)
                            )
                        }
                        ChessBoardView(
                            board = state.displayedBoard,
                            boardTheme = state.settings.boardTheme,
                            pieceSet = state.settings.pieceSet,
                            flipped = state.boardFlipped,
                            selectedSquare = state.selectedSquare,
                            legalMovesForSelected = legalMovesForSelected,
                            lastMove = state.lastMove,
                            hintMove = state.hintMove,
                            showLegalMoves = state.settings.showLegalMoves,
                            showCoordinates = state.settings.showCoordinates,
                            interactive = state.isHumanTurn,
                            onSquareTap = { viewModel.onSquareTapped(it) },
                            onDragMove = { from, to -> viewModel.onDragMoveAttempt(from, to) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    PlayerBanner(
                        color = bottomColor,
                        state = state,
                        captured = if (bottomColor == PieceColor.WHITE) material.capturedByWhite else material.capturedByBlack,
                        advantage = if (bottomColor == PieceColor.WHITE) material.whiteAdvantage else -material.whiteAdvantage
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    BottomActionBar(
                        state = state,
                        onNewGame = { showNewGameSheet = true },
                        onHint = { viewModel.requestHint() },
                        onUndo = { viewModel.undoMove() },
                        onFlip = { viewModel.toggleFlipBoard() },
                        onOfferDraw = { viewModel.offerDraw() },
                        onResign = { viewModel.resign() },
                        onCopyPgn = { viewModel.copyPgnToClipboard(viewModel.buildCurrentPgn()) },
                        onSharePgn = { viewModel.sharePgn(context, viewModel.buildCurrentPgn()) },
                        onReview = { viewModel.openReviewForCurrentGame() }
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }
            }
        }
    }

    // Modals & Sheets
    val promo = state.pendingPromotion
    if (promo != null) {
        PromotionPickerDialog(
            color = state.liveBoard.turn,
            pieceSet = state.settings.pieceSet,
            onSelect = { viewModel.completePromotion(it) },
            onDismiss = { viewModel.cancelPromotion() }
        )
    }

    val drawOffer = state.drawOfferedBy
    if (drawOffer != null) {
        DrawOfferDialog(
            offeredBy = drawOffer,
            onRespond = { viewModel.respondToDrawOffer(it) }
        )
    }

    if (showNewGameSheet) {
        NewGameSheet(
            currentMode = state.mode,
            currentElo = state.aiElo,
            currentTimeControl = state.timeControl,
            autoFlipPassAndPlay = state.settings.autoFlipPassAndPlay,
            engineLabel = state.engineLabel,
            onToggleAutoFlip = { viewModel.setAutoFlipPassAndPlay(it) },
            onStartGame = { mode, side, elo, tc ->
                showNewGameSheet = false
                viewModel.startNewGame(mode, side, elo, tc)
            },
            onDismiss = { showNewGameSheet = false }
        )
    }

    if (showSettingsSheet) {
        SettingsSheet(
            settings = state.settings,
            engineLabel = state.engineLabel,
            isNativeStockfish = state.isNativeStockfish,
            onBoardThemeChange = { viewModel.setBoardTheme(it) },
            onPieceSetChange = { viewModel.setPieceSet(it) },
            onSoundChange = { viewModel.setSoundEnabled(it) },
            onHapticsChange = { viewModel.setHapticsEnabled(it) },
            onAutoFlipChange = { viewModel.setAutoFlipPassAndPlay(it) },
            onLegalMovesChange = { viewModel.setShowLegalMoves(it) },
            onCoordinatesChange = { viewModel.setShowCoordinates(it) },
            onEvalBarChange = { viewModel.setShowEvalBar(it) },
            onTakebackChange = { viewModel.setAllowTakebackVsAi(it) },
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showGameOverDialog && state.status.isFinished) {
        GameOverDialog(
            status = state.status,
            whiteName = state.whiteName,
            blackName = state.blackName,
            moveCount = state.playedMoves.size,
            onRematch = {
                showGameOverDialog = false
                viewModel.startNewGame(
                    mode = state.mode,
                    sideChoice = if (state.playerSide == PieceColor.WHITE) SideChoice.WHITE else SideChoice.BLACK,
                    aiElo = state.aiElo,
                    timeControl = state.timeControl
                )
            },
            onReview = {
                showGameOverDialog = false
                viewModel.openReviewForCurrentGame()
            },
            onCopyPgn = { viewModel.copyPgnToClipboard(viewModel.buildCurrentPgn()) },
            onSharePgn = { viewModel.sharePgn(context, viewModel.buildCurrentPgn()) },
            onDismiss = { showGameOverDialog = false }
        )
    }
}

@Composable
private fun PlayTopBar(
    state: ChessUiState,
    onToggleMute: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.WorkspacePremium,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "CrownChess",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = if (state.mode == GameMode.VS_COMPUTER) {
                        "${state.timeControl.label} · ${if (state.aiElo >= 3000) "3000+" else state.aiElo} Elo"
                    } else {
                        "${state.timeControl.label} · Pass & Play"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("mute_toggle_button")
            ) {
                Icon(
                    imageVector = if (state.settings.soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    contentDescription = if (state.settings.soundEnabled) "Mute Sound" else "Unmute Sound",
                    tint = if (state.settings.soundEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onOpenHistory,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("history_button")
            ) {
                Icon(Icons.Default.History, contentDescription = "Game History")
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("settings_button")
            ) {
                Icon(Icons.Default.Settings, contentDescription = "Settings")
            }
        }
    }
}

@Composable
private fun MoveNotationStrip(
    moves: List<PlayedMove>,
    inspectPly: Int?,
    onSelectPly: (Int) -> Unit,
    onJumpLive: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val activePly = inspectPly ?: moves.size

    LaunchedEffect(moves.size) {
        if (moves.isNotEmpty() && inspectPly == null) {
            listState.animateScrollToItem((moves.size - 1).coerceAtLeast(0))
        }
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .height(38.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
    ) {
        if (moves.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "Make a move to begin · Tap or drag pieces",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LazyRow(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(moves) { idx, pm ->
                        val ply = idx + 1
                        val isSelected = activePly == ply
                        val moveNumberPrefix = if (idx % 2 == 0) "${(idx / 2) + 1}. " else ""
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelectPly(ply) }
                        ) {
                            Text(
                                text = "$moveNumberPrefix${pm.san}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                AnimatedVisibility(visible = inspectPly != null && inspectPly < moves.size) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onJumpLive() }
                    ) {
                        Text(
                            text = "LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerBanner(
    color: PieceColor,
    state: ChessUiState,
    captured: List<PieceType>,
    advantage: Int
) {
    val isTurn = !state.status.isFinished && state.liveBoard.turn == color && !state.isInspectingPast
    val name = if (color == PieceColor.WHITE) state.whiteName else state.blackName
    val isAiSide = state.mode == GameMode.VS_COMPUTER && color != state.playerSide
    val timeMs = if (color == PieceColor.WHITE) state.whiteTimeMs else state.blackTimeMs
    val lowTime = state.timeControl.isTimed && timeMs in 1L..19_999L

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isTurn) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isTurn) 1.5.dp else 1.dp,
                color = if (isTurn) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                shape = RoundedCornerShape(14.dp)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (color == PieceColor.WHITE) Color(0xFFF1F5F9) else Color(0xFF1E293B))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isAiSide) {
                        Icon(
                            imageVector = Icons.Default.SmartToy,
                            contentDescription = null,
                            tint = if (color == PieceColor.WHITE) Color(0xFF0F172A) else Color(0xFFE5A93B),
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        ChessPieceIcon(
                            piece = Piece(color, PieceType.KING),
                            pieceSet = state.settings.pieceSet,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isAiSide && state.isEngineThinking && isTurn) {
                            Spacer(modifier = Modifier.width(8.dp))
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        val opponentColor = color.opponent()
                        captured.take(10).forEach { capType ->
                            ChessPieceIcon(
                                piece = Piece(opponentColor, capType),
                                pieceSet = PieceSet.MINIMAL,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (advantage > 0) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "+$advantage",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            if (state.timeControl.isTimed) {
                val clockBg = when {
                    lowTime && isTurn -> MaterialTheme.colorScheme.errorContainer
                    isTurn -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                val clockTextColor = when {
                    lowTime && isTurn -> MaterialTheme.colorScheme.error
                    isTurn -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = clockBg
                ) {
                    Text(
                        text = formatClock(timeMs),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = com.example.ui.theme.JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = clockTextColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomActionBar(
    state: ChessUiState,
    onNewGame: () -> Unit,
    onHint: () -> Unit,
    onUndo: () -> Unit,
    onFlip: () -> Unit,
    onOfferDraw: () -> Unit,
    onResign: () -> Unit,
    onCopyPgn: () -> Unit,
    onSharePgn: () -> Unit,
    onReview: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ActionBarButton(
                icon = Icons.Default.Add,
                label = "New",
                enabled = true,
                onClick = onNewGame,
                testTag = "new_game_button"
            )
            ActionBarButton(
                icon = Icons.Default.Lightbulb,
                label = "Hint",
                enabled = state.isHumanTurn && !state.isEngineThinking,
                onClick = onHint,
                testTag = "hint_button"
            )
            ActionBarButton(
                icon = Icons.AutoMirrored.Filled.Undo,
                label = "Undo",
                enabled = state.playedMoves.isNotEmpty() && !state.isEngineThinking &&
                    (state.mode == GameMode.PASS_AND_PLAY || state.settings.allowTakebackVsAi),
                onClick = onUndo,
                testTag = "undo_button"
            )
            ActionBarButton(
                icon = Icons.Default.SwapVert,
                label = "Flip",
                enabled = true,
                onClick = onFlip,
                testTag = "flip_button"
            )
            Box {
                ActionBarButton(
                    icon = Icons.Default.MoreVert,
                    label = "More",
                    enabled = true,
                    onClick = { menuExpanded = true },
                    testTag = "more_actions_button"
                )
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    if (!state.status.isFinished) {
                        DropdownMenuItem(
                            text = { Text("Offer Draw") },
                            leadingIcon = { Icon(Icons.Default.Handshake, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOfferDraw()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Resign", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuExpanded = false
                                onResign()
                            }
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("Review Game") },
                            leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onReview()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Copy PGN") },
                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onCopyPgn()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Share PGN") },
                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                        onClick = {
                            menuExpanded = false
                            onSharePgn()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionBarButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
            color = tint
        )
    }
}

fun formatClock(ms: Long): String {
    val clamped = ms.coerceAtLeast(0L)
    if (clamped < 20_000L && clamped > 0L) {
        val secs = clamped / 1000
        val tenths = (clamped % 1000) / 100
        return String.format(Locale.US, "0:%02d.%d", secs, tenths)
    }
    val totalSecs = (clamped + 999) / 1000
    val mins = totalSecs / 60
    val secs = totalSecs % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
