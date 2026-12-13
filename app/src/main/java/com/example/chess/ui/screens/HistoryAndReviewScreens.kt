package com.example.chess.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.chess.data.PersistedGame
import com.example.chess.data.UserSettings
import com.example.chess.model.GameMode
import com.example.chess.rules.ChessBoard
import com.example.chess.ui.components.ChessBoardView
import com.example.chess.ui.components.EvaluationBar
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    games: List<PersistedGame>,
    onBack: () -> Unit,
    onOpenReview: (PersistedGame) -> Unit,
    onDeleteGame: (Long) -> Unit,
    onClearHistory: () -> Unit
) {
    BackHandler { onBack() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Saved Games", style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("history_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (games.isNotEmpty()) {
                        IconButton(onClick = onClearHistory) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear History")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        if (games.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("No Completed Games Yet", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Finish a match against Kronos or a friend to review moves and export PGN offline.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(games, key = { it.id }) { game ->
                    SavedGameCard(
                        game = game,
                        onClick = { onOpenReview(game) },
                        onDelete = { onDeleteGame(game.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedGameCard(
    game: PersistedGame,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val dateStr = remember(game.updatedAtMs) {
        SimpleDateFormat("MMM d · HH:mm", Locale.US).format(Date(game.updatedAtMs))
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = game.status.pgnResult,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${game.status.title} (${game.status.subtitle})",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${game.whiteName} vs ${game.blackName}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(2.dp))
                val modeTag = if (game.mode == GameMode.VS_COMPUTER) "vs. AI ${game.aiElo}" else "Pass & Play"
                Text(
                    text = "$modeTag · ${game.timeControl.label} · ${(game.moves.size + 1) / 2} moves · $dateStr",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    Icons.Default.Delete,
                    contentDescription = "Delete Game",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewScreen(
    game: PersistedGame,
    plyIndex: Int,
    flipped: Boolean,
    settings: UserSettings,
    onSetPly: (Int) -> Unit,
    onToggleFlip: () -> Unit,
    onCopyPgn: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current

    val board = remember(game.id, plyIndex) {
        if (plyIndex == 0 || game.moves.isEmpty()) {
            ChessBoard.fromFen(game.initialFen)
        } else {
            ChessBoard.fromFen(game.moves[(plyIndex - 1).coerceIn(0, game.moves.lastIndex)].fenAfter)
        }
    }
    val lastMove = remember(game.id, plyIndex) {
        if (plyIndex > 0 && plyIndex <= game.moves.size) game.moves[plyIndex - 1].move else null
    }
    val currentMoveEval = remember(game.id, plyIndex) {
        if (plyIndex > 0 && plyIndex <= game.moves.size) game.moves[plyIndex - 1] else null
    }
    val moveRowState = rememberLazyListState()
    LaunchedEffect(plyIndex) {
        if (plyIndex > 0) {
            moveRowState.animateScrollToItem((plyIndex - 1).coerceAtLeast(0))
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Game Review", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${game.whiteName} vs ${game.blackName} · ${game.status.pgnResult}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("review_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onToggleFlip) {
                        Icon(Icons.Default.SwapVert, contentDescription = "Flip Board")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            LazyRow(
                state = moveRowState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                itemsIndexed(game.moves) { idx, pm ->
                    val ply = idx + 1
                    val selected = plyIndex == ply
                    val prefix = if (idx % 2 == 0) "${(idx / 2) + 1}. " else ""
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSetPly(ply) }
                    ) {
                        Text(
                            text = "$prefix${pm.san}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (settings.showEvalBar) {
                    EvaluationBar(
                        evalCpWhite = currentMoveEval?.evalCp ?: 0,
                        mateInMoves = currentMoveEval?.mateIn,
                        flipped = flipped,
                        modifier = Modifier
                            .height(290.dp)
                            .padding(end = 6.dp)
                    )
                }
                ChessBoardView(
                    board = board,
                    boardTheme = settings.boardTheme,
                    pieceSet = settings.pieceSet,
                    flipped = flipped,
                    selectedSquare = null,
                    legalMovesForSelected = emptyList(),
                    lastMove = lastMove,
                    hintMove = null,
                    showLegalMoves = false,
                    showCoordinates = settings.showCoordinates,
                    interactive = false,
                    onSquareTap = {},
                    onDragMove = { _, _ -> },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Playback controls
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
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onSetPly(0) }, enabled = plyIndex > 0) {
                        Icon(Icons.Default.FirstPage, contentDescription = "Start")
                    }
                    IconButton(onClick = { onSetPly(plyIndex - 1) }, enabled = plyIndex > 0) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Move")
                    }
                    Text(
                        text = "$plyIndex / ${game.moves.size}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    IconButton(onClick = { onSetPly(plyIndex + 1) }, enabled = plyIndex < game.moves.size) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Next Move")
                    }
                    IconButton(onClick = { onSetPly(game.moves.size) }, enabled = plyIndex < game.moves.size) {
                        Icon(Icons.Default.LastPage, contentDescription = "End")
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onCopyPgn(game.pgn) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("review_copy_pgn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Copy PGN")
                }
                OutlinedButton(
                    onClick = {
                        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_SUBJECT, "CrownChess PGN")
                            putExtra(android.content.Intent.EXTRA_TEXT, game.pgn)
                        }
                        context.startActivity(android.content.Intent.createChooser(intent, "Share PGN"))
                    },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("review_share_pgn"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Share PGN")
                }
            }
        }
    }
}
