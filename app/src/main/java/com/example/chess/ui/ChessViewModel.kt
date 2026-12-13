package com.example.chess.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.chess.ai.ChessEngineBridge
import com.example.chess.ai.HybridUciEngineBridge
import com.example.chess.data.GameRepository
import com.example.chess.data.PersistedGame
import com.example.chess.data.SettingsRepository
import com.example.chess.data.UserSettings
import com.example.chess.data.local.ChessDatabase
import com.example.chess.media.ChessFeedbackManager
import com.example.chess.media.ChessSoundEvent
import com.example.chess.model.BoardTheme
import com.example.chess.model.GameMode
import com.example.chess.model.GameStatus
import com.example.chess.model.Move
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceSet
import com.example.chess.model.PieceType
import com.example.chess.model.PlayedMove
import com.example.chess.model.SideChoice
import com.example.chess.model.TimeControl
import com.example.chess.rules.ChessBoard
import com.example.chess.rules.PgnCodec
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class AppScreen {
    PLAY,
    HISTORY,
    REVIEW
}

data class ChessUiState(
    val activeGameId: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis(),
    val initialFen: String = ChessBoard.INITIAL_FEN,
    val liveBoard: ChessBoard = ChessBoard.initial(),
    val displayedBoard: ChessBoard = ChessBoard.initial(),
    val legalMoves: List<Move> = ChessBoard.initial().generateLegalMoves(),
    val mode: GameMode = GameMode.VS_COMPUTER,
    val playerSide: PieceColor = PieceColor.WHITE,
    val aiElo: Int = 1600,
    val timeControl: TimeControl = TimeControl.RAPID_10_0,
    val whiteName: String = "You",
    val blackName: String = "Kronos (1600)",
    val status: GameStatus = GameStatus.IN_PROGRESS,
    val playedMoves: List<PlayedMove> = emptyList(),
    val inspectPlyIndex: Int? = null, // null = live head
    val manualFlip: Boolean = false,
    val selectedSquare: Int? = null,
    val pendingPromotion: Pair<Int, Int>? = null,
    val hintMove: Move? = null,
    val isEngineThinking: Boolean = false,
    val currentEvalCp: Int = 0,
    val currentMateIn: Int? = null,
    val whiteTimeMs: Long = TimeControl.RAPID_10_0.initialMs,
    val blackTimeMs: Long = TimeControl.RAPID_10_0.initialMs,
    val drawOfferedBy: PieceColor? = null,
    val engineLabel: String = "Kronos Engine (Offline)",
    val isNativeStockfish: Boolean = false,
    val settings: UserSettings = UserSettings(),
    val historyGames: List<PersistedGame> = emptyList(),
    val activeScreen: AppScreen = AppScreen.PLAY,
    val reviewedGame: PersistedGame? = null,
    val reviewedPlyIndex: Int = 0,
    val reviewFlipped: Boolean = false
) {
    val isInspectingPast: Boolean
        get() = inspectPlyIndex != null && inspectPlyIndex < playedMoves.size

    val boardFlipped: Boolean
        get() = when {
            mode == GameMode.PASS_AND_PLAY && settings.autoFlipPassAndPlay -> {
                val base = displayedBoard.turn == PieceColor.BLACK
                if (manualFlip) !base else base
            }
            mode == GameMode.VS_COMPUTER && playerSide == PieceColor.BLACK -> !manualFlip
            else -> manualFlip
        }

    val lastMove: Move?
        get() {
            val idx = inspectPlyIndex ?: playedMoves.size
            return if (idx > 0 && idx <= playedMoves.size) playedMoves[idx - 1].move else null
        }

    val isHumanTurn: Boolean
        get() = !status.isFinished &&
            !isInspectingPast &&
            (mode == GameMode.PASS_AND_PLAY || liveBoard.turn == playerSide)
}

class ChessViewModel(application: Application) : AndroidViewModel(application) {

    private val database = ChessDatabase.getInstance(application)
    private val gameRepository = GameRepository(database.savedGameDao())
    private val settingsRepository = SettingsRepository(application)
    private val engineBridge: ChessEngineBridge = HybridUciEngineBridge(application)
    private val feedbackManager = ChessFeedbackManager(application)

    private val _uiState = MutableStateFlow(
        ChessUiState(
            engineLabel = engineBridge.engineLabel,
            isNativeStockfish = engineBridge.isNativeStockfishAvailable
        )
    )
    val uiState: StateFlow<ChessUiState> = _uiState.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val positionCounts = mutableMapOf<Long, Int>()
    private var engineJob: Job? = null
    private var evalJob: Job? = null
    private var clockJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepository.settings.collect { loadedSettings ->
                _uiState.update { it.copy(settings = loadedSettings) }
            }
        }
        viewModelScope.launch {
            gameRepository.completedGames.collect { games ->
                _uiState.update { it.copy(historyGames = games) }
            }
        }
        viewModelScope.launch {
            val initialSettings = settingsRepository.settings.first()
            val ongoing = gameRepository.loadOngoingGame()
            if (ongoing != null && !ongoing.status.isFinished) {
                restoreOngoingGame(ongoing, initialSettings)
            } else {
                startNewGame(
                    mode = GameMode.VS_COMPUTER,
                    sideChoice = SideChoice.WHITE,
                    aiElo = initialSettings.defaultAiElo,
                    timeControl = TimeControl.RAPID_10_0
                )
            }
        }
    }

    private fun restoreOngoingGame(saved: PersistedGame, settings: UserSettings) {
        positionCounts.clear()
        var board = ChessBoard.fromFen(saved.initialFen)
        positionCounts[board.zobristHash] = 1
        for (pm in saved.moves) {
            board = board.makeMove(pm.move)
            positionCounts[board.zobristHash] = (positionCounts[board.zobristHash] ?: 0) + 1
        }
        val lastEval = saved.moves.lastOrNull()
        _uiState.value = ChessUiState(
            activeGameId = saved.id,
            createdAtMs = saved.createdAtMs,
            initialFen = saved.initialFen,
            liveBoard = board,
            displayedBoard = board,
            legalMoves = board.generateLegalMoves(),
            mode = saved.mode,
            playerSide = saved.playerSide,
            aiElo = saved.aiElo,
            timeControl = saved.timeControl,
            whiteName = saved.whiteName,
            blackName = saved.blackName,
            status = saved.status,
            playedMoves = saved.moves,
            whiteTimeMs = saved.whiteTimeMs,
            blackTimeMs = saved.blackTimeMs,
            currentEvalCp = lastEval?.evalCp ?: 0,
            currentMateIn = lastEval?.mateIn,
            engineLabel = engineBridge.engineLabel,
            isNativeStockfish = engineBridge.isNativeStockfishAvailable,
            settings = settings
        )
        startClockLoopIfNeeded()
        triggerAiIfNeeded()
    }

    fun startNewGame(
        mode: GameMode,
        sideChoice: SideChoice,
        aiElo: Int,
        timeControl: TimeControl,
        whiteCustomName: String? = null,
        blackCustomName: String? = null
    ) {
        engineJob?.cancel()
        evalJob?.cancel()
        clockJob?.cancel()
        engineBridge.stopSearch()

        val resolvedPlayerSide = when (sideChoice) {
            SideChoice.WHITE -> PieceColor.WHITE
            SideChoice.BLACK -> PieceColor.BLACK
            SideChoice.RANDOM -> if (Random.nextBoolean()) PieceColor.WHITE else PieceColor.BLACK
        }

        val engineShort = if (engineBridge.isNativeStockfishAvailable) "Stockfish" else "Kronos"
        val wName = when {
            mode == GameMode.PASS_AND_PLAY -> whiteCustomName?.takeIf { it.isNotBlank() } ?: "White"
            resolvedPlayerSide == PieceColor.WHITE -> "You"
            else -> "$engineShort ($aiElo)"
        }
        val bName = when {
            mode == GameMode.PASS_AND_PLAY -> blackCustomName?.takeIf { it.isNotBlank() } ?: "Black"
            resolvedPlayerSide == PieceColor.BLACK -> "You"
            else -> "$engineShort ($aiElo)"
        }

        val board = ChessBoard.initial()
        positionCounts.clear()
        positionCounts[board.zobristHash] = 1

        val now = System.currentTimeMillis()
        _uiState.update { cur ->
            cur.copy(
                activeGameId = 0L,
                createdAtMs = now,
                initialFen = ChessBoard.INITIAL_FEN,
                liveBoard = board,
                displayedBoard = board,
                legalMoves = board.generateLegalMoves(),
                mode = mode,
                playerSide = resolvedPlayerSide,
                aiElo = aiElo,
                timeControl = timeControl,
                whiteName = wName,
                blackName = bName,
                status = GameStatus.IN_PROGRESS,
                playedMoves = emptyList(),
                inspectPlyIndex = null,
                manualFlip = false,
                selectedSquare = null,
                pendingPromotion = null,
                hintMove = null,
                isEngineThinking = false,
                currentEvalCp = 0,
                currentMateIn = null,
                whiteTimeMs = timeControl.initialMs,
                blackTimeMs = timeControl.initialMs,
                drawOfferedBy = null,
                activeScreen = AppScreen.PLAY
            )
        }

        viewModelScope.launch {
            settingsRepository.setDefaultAiElo(aiElo)
            persistCurrentState()
        }
        startClockLoopIfNeeded()
        triggerAiIfNeeded()
    }

    fun onSquareTapped(square: Int) {
        val state = _uiState.value
        if (!state.isHumanTurn) {
            if (state.isInspectingPast) {
                jumpToLive()
            }
            return
        }

        val selected = state.selectedSquare
        if (selected == null) {
            val piece = state.liveBoard.pieceAt(square)
            if (piece != null && piece.color == state.liveBoard.turn) {
                _uiState.update { it.copy(selectedSquare = square) }
            }
            return
        }

        if (selected == square) {
            _uiState.update { it.copy(selectedSquare = null) }
            return
        }

        // Check if tapped another friendly piece -> switch selection cleanly
        val tappedPiece = state.liveBoard.pieceAt(square)
        if (tappedPiece != null && tappedPiece.color == state.liveBoard.turn) {
            _uiState.update { it.copy(selectedSquare = square) }
            return
        }

        attemptMove(selected, square)
    }

    fun onDragMoveAttempt(fromSquare: Int, toSquare: Int) {
        val state = _uiState.value
        if (!state.isHumanTurn) return
        if (fromSquare == toSquare) {
            onSquareTapped(fromSquare)
            return
        }
        attemptMove(fromSquare, toSquare)
    }

    private fun attemptMove(fromSq: Int, toSq: Int) {
        val state = _uiState.value
        if (!state.isHumanTurn) return

        if (state.liveBoard.isPromotionMove(fromSq, toSq)) {
            _uiState.update {
                it.copy(
                    pendingPromotion = fromSq to toSq,
                    selectedSquare = null
                )
            }
            return
        }

        val legal = state.liveBoard.findLegalMove(fromSq, toSq, null)
        if (legal != null) {
            applyMove(legal)
        } else {
            _uiState.update { it.copy(selectedSquare = null) }
        }
    }

    fun completePromotion(pieceType: PieceType) {
        val state = _uiState.value
        val (fromSq, toSq) = state.pendingPromotion ?: return
        val legal = state.liveBoard.findLegalMove(fromSq, toSq, pieceType)
        _uiState.update { it.copy(pendingPromotion = null) }
        if (legal != null) {
            applyMove(legal)
        }
    }

    fun cancelPromotion() {
        _uiState.update { it.copy(pendingPromotion = null, selectedSquare = null) }
    }

    private fun applyMove(move: Move) {
        val state = _uiState.value
        if (state.status.isFinished) return

        val movingSide = state.liveBoard.turn
        val san = state.liveBoard.toSan(move)
        val nextBoard = state.liveBoard.makeMove(move)
        positionCounts[nextBoard.zobristHash] = (positionCounts[nextBoard.zobristHash] ?: 0) + 1

        // Apply increment if timed & at least 1 move already played by this side or after move
        var nextWhiteMs = state.whiteTimeMs
        var nextBlackMs = state.blackTimeMs
        if (state.timeControl.isTimed && state.playedMoves.isNotEmpty()) {
            if (movingSide == PieceColor.WHITE) {
                nextWhiteMs += state.timeControl.incrementMs
            } else {
                nextBlackMs += state.timeControl.incrementMs
            }
        }

        val nextStatus = nextBoard.evaluateGameStatus(positionCounts)
        val playedMove = PlayedMove(
            move = move,
            san = san,
            fenAfter = nextBoard.toFen(),
            evalCp = state.currentEvalCp,
            mateIn = state.currentMateIn,
            whiteTimeMsAfter = nextWhiteMs,
            blackTimeMsAfter = nextBlackMs
        )

        val updatedMoves = state.playedMoves + playedMove
        _uiState.update { cur ->
            cur.copy(
                liveBoard = nextBoard,
                displayedBoard = nextBoard,
                legalMoves = nextBoard.generateLegalMoves(),
                playedMoves = updatedMoves,
                inspectPlyIndex = null,
                selectedSquare = null,
                pendingPromotion = null,
                hintMove = null,
                status = nextStatus,
                whiteTimeMs = nextWhiteMs,
                blackTimeMs = nextBlackMs,
                drawOfferedBy = null
            )
        }

        playFeedbackForMove(move, nextBoard, nextStatus)

        if (nextStatus.isFinished) {
            clockJob?.cancel()
            engineJob?.cancel()
            evalJob?.cancel()
        } else {
            startClockLoopIfNeeded()
            triggerEvalUpdate(nextBoard.toFen(), updatedMoves.size - 1)
            triggerAiIfNeeded()
        }

        viewModelScope.launch {
            persistCurrentState()
        }
    }

    private fun playFeedbackForMove(move: Move, boardAfter: ChessBoard, status: GameStatus) {
        val settings = _uiState.value.settings
        val event = when {
            status.isFinished -> ChessSoundEvent.GAME_END
            boardAfter.isInCheck(boardAfter.turn) -> ChessSoundEvent.CHECK
            move.capturedPiece != null || move.isEnPassant -> ChessSoundEvent.CAPTURE
            move.isCastleKingSide || move.isCastleQueenSide -> ChessSoundEvent.CASTLE
            else -> ChessSoundEvent.MOVE
        }
        feedbackManager.play(event, settings.soundEnabled, settings.hapticsEnabled)
    }

    private fun triggerAiIfNeeded() {
        val state = _uiState.value
        if (state.mode != GameMode.VS_COMPUTER) return
        if (state.status.isFinished) return
        if (state.liveBoard.turn == state.playerSide) return

        engineJob?.cancel()
        engineJob = viewModelScope.launch {
            _uiState.update { it.copy(isEngineThinking = true) }
            val startMs = System.currentTimeMillis()
            // Brief natural delay in opening book so move feels smooth visually
            val fen = state.liveBoard.toFen()
            val uciHistory = state.playedMoves.map { it.move.toUci() }
            val eval = engineBridge.findBestMove(
                fen = fen,
                moveHistoryUci = uciHistory,
                targetElo = state.aiElo
            )
            val elapsed = System.currentTimeMillis() - startMs
            if (elapsed < 180L) delay(180L - elapsed)

            val current = _uiState.value
            if (current.status.isFinished || current.liveBoard.toFen() != fen) {
                _uiState.update { it.copy(isEngineThinking = false) }
                return@launch
            }

            _uiState.update {
                it.copy(
                    isEngineThinking = false,
                    currentEvalCp = eval.centipawnsWhite,
                    currentMateIn = eval.mateInMoves
                )
            }

            val move = eval.bestMoveUci?.let { current.liveBoard.fromUciMove(it) }
                ?: current.legalMoves.firstOrNull()
            if (move != null) {
                applyMove(move)
            }
        }
    }

    private fun triggerEvalUpdate(fen: String, plyIdx: Int) {
        val state = _uiState.value
        if (!state.settings.showEvalBar) return
        // Skip redundant eval if AI is immediately about to search this exact position
        if (state.mode == GameMode.VS_COMPUTER && state.liveBoard.turn != state.playerSide) return

        evalJob?.cancel()
        evalJob = viewModelScope.launch {
            val eval = engineBridge.evaluatePosition(fen, depthLimit = 6)
            _uiState.update { cur ->
                if (cur.liveBoard.toFen() != fen) cur
                else {
                    val patchedMoves = cur.playedMoves.toMutableList()
                    if (plyIdx in patchedMoves.indices) {
                        patchedMoves[plyIdx] = patchedMoves[plyIdx].copy(
                            evalCp = eval.centipawnsWhite,
                            mateIn = eval.mateInMoves
                        )
                    }
                    cur.copy(
                        currentEvalCp = eval.centipawnsWhite,
                        currentMateIn = eval.mateInMoves,
                        playedMoves = patchedMoves
                    )
                }
            }
        }
    }

    fun requestHint() {
        val state = _uiState.value
        if (!state.isHumanTurn || state.isEngineThinking) return

        engineJob?.cancel()
        engineJob = viewModelScope.launch {
            _uiState.update { it.copy(isEngineThinking = true, hintMove = null) }
            val fen = state.liveBoard.toFen()
            val eval = engineBridge.findBestMove(
                fen = fen,
                moveHistoryUci = state.playedMoves.map { it.move.toUci() },
                targetElo = 3000,
                moveTimeMs = 550L
            )
            val current = _uiState.value
            val hint = eval.bestMoveUci?.let { current.liveBoard.fromUciMove(it) }
            _uiState.update {
                it.copy(
                    isEngineThinking = false,
                    hintMove = hint,
                    currentEvalCp = eval.centipawnsWhite,
                    currentMateIn = eval.mateInMoves
                )
            }
            if (hint == null) {
                _snackbarEvents.tryEmit("No hint available for this position.")
            }
        }
    }

    fun undoMove() {
        val state = _uiState.value
        if (state.playedMoves.isEmpty()) return
        if (state.mode == GameMode.VS_COMPUTER && !state.settings.allowTakebackVsAi) {
            _snackbarEvents.tryEmit("Takebacks are disabled in Settings.")
            return
        }

        engineJob?.cancel()
        evalJob?.cancel()
        engineBridge.stopSearch()

        val pliesToPop = when {
            state.mode == GameMode.PASS_AND_PLAY -> 1
            state.status.isFinished && state.liveBoard.turn == state.playerSide -> 2.coerceAtMost(state.playedMoves.size)
            state.liveBoard.turn == state.playerSide -> 2.coerceAtMost(state.playedMoves.size)
            else -> 1
        }

        val remainingMoves = state.playedMoves.dropLast(pliesToPop)
        positionCounts.clear()
        var board = ChessBoard.fromFen(state.initialFen)
        positionCounts[board.zobristHash] = 1
        for (pm in remainingMoves) {
            board = board.makeMove(pm.move)
            positionCounts[board.zobristHash] = (positionCounts[board.zobristHash] ?: 0) + 1
        }

        val lastMove = remainingMoves.lastOrNull()
        val restoredWhiteMs = lastMove?.whiteTimeMsAfter ?: state.timeControl.initialMs
        val restoredBlackMs = lastMove?.blackTimeMsAfter ?: state.timeControl.initialMs

        _uiState.update {
            it.copy(
                liveBoard = board,
                displayedBoard = board,
                legalMoves = board.generateLegalMoves(),
                playedMoves = remainingMoves,
                inspectPlyIndex = null,
                selectedSquare = null,
                pendingPromotion = null,
                hintMove = null,
                isEngineThinking = false,
                status = GameStatus.IN_PROGRESS,
                whiteTimeMs = restoredWhiteMs,
                blackTimeMs = restoredBlackMs,
                currentEvalCp = lastMove?.evalCp ?: 0,
                currentMateIn = lastMove?.mateIn,
                drawOfferedBy = null
            )
        }
        startClockLoopIfNeeded()
        viewModelScope.launch { persistCurrentState() }
    }

    fun resign() {
        val state = _uiState.value
        if (state.status.isFinished) return
        val loser = if (state.mode == GameMode.VS_COMPUTER) state.playerSide else state.liveBoard.turn
        val endStatus = if (loser == PieceColor.WHITE) {
            GameStatus.RESIGNED_BLACK_WINS
        } else {
            GameStatus.RESIGNED_WHITE_WINS
        }
        finishGame(endStatus)
    }

    fun offerDraw() {
        val state = _uiState.value
        if (state.status.isFinished) return
        if (state.mode == GameMode.PASS_AND_PLAY) {
            _uiState.update { it.copy(drawOfferedBy = state.liveBoard.turn) }
        } else {
            // Engine accepts draw if evaluation is nearly balanced after move 20 or behind
            val aiIsWhite = state.playerSide == PieceColor.BLACK
            val aiEvalCp = if (aiIsWhite) state.currentEvalCp else -state.currentEvalCp
            if (state.playedMoves.size >= 40 && aiEvalCp <= 15) {
                finishGame(GameStatus.DRAW_AGREEMENT)
            } else {
                _snackbarEvents.tryEmit("${state.engineLabel} declined the draw offer.")
            }
        }
    }

    fun respondToDrawOffer(accept: Boolean) {
        if (accept) {
            finishGame(GameStatus.DRAW_AGREEMENT)
        } else {
            _uiState.update { it.copy(drawOfferedBy = null) }
            _snackbarEvents.tryEmit("Draw offer declined.")
        }
    }

    private fun finishGame(endStatus: GameStatus) {
        clockJob?.cancel()
        engineJob?.cancel()
        evalJob?.cancel()
        engineBridge.stopSearch()
        _uiState.update {
            it.copy(
                status = endStatus,
                isEngineThinking = false,
                selectedSquare = null,
                pendingPromotion = null,
                hintMove = null,
                drawOfferedBy = null
            )
        }
        val settings = _uiState.value.settings
        feedbackManager.play(ChessSoundEvent.GAME_END, settings.soundEnabled, settings.hapticsEnabled)
        viewModelScope.launch { persistCurrentState() }
    }

    fun toggleFlipBoard() {
        _uiState.update { it.copy(manualFlip = !it.manualFlip) }
    }

    fun jumpToPly(plyIndex: Int) {
        val state = _uiState.value
        val clamped = plyIndex.coerceIn(0, state.playedMoves.size)
        val boardAtPly = if (clamped == 0) {
            ChessBoard.fromFen(state.initialFen)
        } else {
            ChessBoard.fromFen(state.playedMoves[clamped - 1].fenAfter)
        }
        _uiState.update {
            it.copy(
                displayedBoard = boardAtPly,
                inspectPlyIndex = if (clamped == state.playedMoves.size) null else clamped,
                selectedSquare = null,
                hintMove = null
            )
        }
    }

    fun jumpToLive() {
        val state = _uiState.value
        _uiState.update {
            it.copy(
                displayedBoard = state.liveBoard,
                inspectPlyIndex = null,
                selectedSquare = null
            )
        }
    }

    private fun startClockLoopIfNeeded() {
        clockJob?.cancel()
        val state = _uiState.value
        if (!state.timeControl.isTimed || state.status.isFinished || state.playedMoves.isEmpty()) return

        clockJob = viewModelScope.launch {
            var lastTick = System.currentTimeMillis()
            while (isActive) {
                delay(100L)
                val now = System.currentTimeMillis()
                val delta = now - lastTick
                lastTick = now

                val cur = _uiState.value
                if (cur.status.isFinished || !cur.timeControl.isTimed) break

                if (cur.liveBoard.turn == PieceColor.WHITE) {
                    val remaining = (cur.whiteTimeMs - delta).coerceAtLeast(0L)
                    _uiState.update { it.copy(whiteTimeMs = remaining) }
                    if (remaining == 0L) {
                        finishGame(GameStatus.TIMEOUT_BLACK_WINS)
                        break
                    }
                } else {
                    val remaining = (cur.blackTimeMs - delta).coerceAtLeast(0L)
                    _uiState.update { it.copy(blackTimeMs = remaining) }
                    if (remaining == 0L) {
                        finishGame(GameStatus.TIMEOUT_WHITE_WINS)
                        break
                    }
                }
            }
        }
    }

    private suspend fun persistCurrentState() {
        val state = _uiState.value
        val pgn = PgnCodec.exportPgn(
            whiteName = state.whiteName,
            blackName = state.blackName,
            status = state.status,
            timeControl = state.timeControl,
            moves = state.playedMoves,
            initialFen = state.initialFen,
            timestampMs = state.createdAtMs
        )
        val persisted = PersistedGame(
            id = state.activeGameId,
            isOngoing = !state.status.isFinished,
            mode = state.mode,
            playerSide = state.playerSide,
            aiElo = state.aiElo,
            timeControl = state.timeControl,
            whiteName = state.whiteName,
            blackName = state.blackName,
            status = state.status,
            initialFen = state.initialFen,
            currentFen = state.liveBoard.toFen(),
            whiteTimeMs = state.whiteTimeMs,
            blackTimeMs = state.blackTimeMs,
            moves = state.playedMoves,
            pgn = pgn,
            createdAtMs = state.createdAtMs,
            updatedAtMs = System.currentTimeMillis()
        )
        val savedId = gameRepository.saveGame(persisted)
        if (state.activeGameId == 0L) {
            _uiState.update { it.copy(activeGameId = savedId) }
        }
    }

    fun persistOnPause() {
        viewModelScope.launch { persistCurrentState() }
    }

    // Navigation & Review
    fun openHistory() {
        _uiState.update { it.copy(activeScreen = AppScreen.HISTORY) }
    }

    fun backToPlay() {
        _uiState.update { it.copy(activeScreen = AppScreen.PLAY, reviewedGame = null) }
    }

    fun openReviewForCurrentGame() {
        val state = _uiState.value
        val pgn = buildCurrentPgn()
        val game = PersistedGame(
            id = state.activeGameId,
            isOngoing = false,
            mode = state.mode,
            playerSide = state.playerSide,
            aiElo = state.aiElo,
            timeControl = state.timeControl,
            whiteName = state.whiteName,
            blackName = state.blackName,
            status = state.status,
            initialFen = state.initialFen,
            currentFen = state.liveBoard.toFen(),
            whiteTimeMs = state.whiteTimeMs,
            blackTimeMs = state.blackTimeMs,
            moves = state.playedMoves,
            pgn = pgn,
            createdAtMs = state.createdAtMs,
            updatedAtMs = System.currentTimeMillis()
        )
        openReview(game)
    }

    fun openReview(game: PersistedGame) {
        _uiState.update {
            it.copy(
                activeScreen = AppScreen.REVIEW,
                reviewedGame = game,
                reviewedPlyIndex = game.moves.size,
                reviewFlipped = game.mode == GameMode.VS_COMPUTER && game.playerSide == PieceColor.BLACK
            )
        }
    }

    fun setReviewPly(ply: Int) {
        val game = _uiState.value.reviewedGame ?: return
        _uiState.update { it.copy(reviewedPlyIndex = ply.coerceIn(0, game.moves.size)) }
    }

    fun toggleReviewFlip() {
        _uiState.update { it.copy(reviewFlipped = !it.reviewFlipped) }
    }

    fun deleteSavedGame(id: Long) {
        viewModelScope.launch { gameRepository.deleteGame(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { gameRepository.clearHistory() }
    }

    // PGN Clipboard & Share
    fun buildCurrentPgn(): String {
        val state = _uiState.value
        return PgnCodec.exportPgn(
            whiteName = state.whiteName,
            blackName = state.blackName,
            status = state.status,
            timeControl = state.timeControl,
            moves = state.playedMoves,
            initialFen = state.initialFen,
            timestampMs = state.createdAtMs
        )
    }

    fun copyPgnToClipboard(pgn: String) {
        val ctx = getApplication<Application>()
        val clipboard = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("CrownChess PGN", pgn))
        _snackbarEvents.tryEmit("PGN copied to clipboard")
    }

    fun sharePgn(context: Context, pgn: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "CrownChess Game PGN")
            putExtra(Intent.EXTRA_TEXT, pgn)
        }
        context.startActivity(Intent.createChooser(intent, "Export PGN"))
    }

    // Settings toggles
    fun setBoardTheme(theme: BoardTheme) = viewModelScope.launch { settingsRepository.updateBoardTheme(theme) }
    fun setPieceSet(pieceSet: PieceSet) = viewModelScope.launch { settingsRepository.updatePieceSet(pieceSet) }
    fun toggleSound() = viewModelScope.launch { settingsRepository.setSoundEnabled(!_uiState.value.settings.soundEnabled) }
    fun setSoundEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepository.setSoundEnabled(enabled) }
    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepository.setHapticsEnabled(enabled) }
    fun setAutoFlipPassAndPlay(enabled: Boolean) = viewModelScope.launch { settingsRepository.setAutoFlipPassAndPlay(enabled) }
    fun setShowLegalMoves(enabled: Boolean) = viewModelScope.launch { settingsRepository.setShowLegalMoves(enabled) }
    fun setShowCoordinates(enabled: Boolean) = viewModelScope.launch { settingsRepository.setShowCoordinates(enabled) }
    fun setShowEvalBar(enabled: Boolean) = viewModelScope.launch { settingsRepository.setShowEvalBar(enabled) }
    fun setAllowTakebackVsAi(enabled: Boolean) = viewModelScope.launch { settingsRepository.setAllowTakebackVsAi(enabled) }

    override fun onCleared() {
        super.onCleared()
        engineBridge.stopSearch()
        feedbackManager.release()
    }
}
