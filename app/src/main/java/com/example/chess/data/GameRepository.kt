package com.example.chess.data

import com.example.chess.data.local.SavedGameDao
import com.example.chess.data.local.SavedGameEntity
import com.example.chess.model.GameMode
import com.example.chess.model.GameStatus
import com.example.chess.model.Move
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceType
import com.example.chess.model.PlayedMove
import com.example.chess.model.SquareUtil
import com.example.chess.model.TimeControl
import com.example.chess.rules.ChessBoard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class PersistedGame(
    val id: Long,
    val isOngoing: Boolean,
    val mode: GameMode,
    val playerSide: PieceColor,
    val aiElo: Int,
    val timeControl: TimeControl,
    val whiteName: String,
    val blackName: String,
    val status: GameStatus,
    val initialFen: String,
    val currentFen: String,
    val whiteTimeMs: Long,
    val blackTimeMs: Long,
    val moves: List<PlayedMove>,
    val pgn: String,
    val createdAtMs: Long,
    val updatedAtMs: Long
)

class GameRepository(private val dao: SavedGameDao) {

    val completedGames: Flow<List<PersistedGame>> =
        dao.observeCompletedGames().map { list -> list.mapNotNull { it.toDomain() } }

    suspend fun loadOngoingGame(): PersistedGame? {
        return dao.getLatestOngoingGame()?.toDomain()
    }

    suspend fun getGameById(id: Long): PersistedGame? {
        return dao.getGameById(id)?.toDomain()
    }

    suspend fun saveGame(game: PersistedGame): Long {
        val id = dao.upsertGame(game.toEntity())
        if (game.isOngoing) {
            dao.archiveOtherOngoingGames(id)
        }
        return id
    }

    suspend fun deleteGame(id: Long) {
        dao.deleteGameById(id)
    }

    suspend fun clearHistory() {
        dao.clearHistory()
    }

    private fun PersistedGame.toEntity(): SavedGameEntity = SavedGameEntity(
        id = id,
        isOngoing = isOngoing,
        mode = mode.name,
        playerSide = playerSide.name,
        aiElo = aiElo,
        timeControl = timeControl.name,
        whiteName = whiteName,
        blackName = blackName,
        status = status.name,
        initialFen = initialFen,
        currentFen = currentFen,
        whiteTimeMs = whiteTimeMs,
        blackTimeMs = blackTimeMs,
        serializedMoves = encodeMoves(moves),
        pgn = pgn,
        createdAtMs = createdAtMs,
        updatedAtMs = updatedAtMs
    )

    private fun SavedGameEntity.toDomain(): PersistedGame? {
        return try {
            val decodedMoves = decodeMoves(initialFen, serializedMoves)
            PersistedGame(
                id = id,
                isOngoing = isOngoing,
                mode = GameMode.valueOf(mode),
                playerSide = PieceColor.valueOf(playerSide),
                aiElo = aiElo,
                timeControl = TimeControl.valueOf(timeControl),
                whiteName = whiteName,
                blackName = blackName,
                status = GameStatus.valueOf(status),
                initialFen = initialFen,
                currentFen = currentFen,
                whiteTimeMs = whiteTimeMs,
                blackTimeMs = blackTimeMs,
                moves = decodedMoves,
                pgn = pgn,
                createdAtMs = createdAtMs,
                updatedAtMs = updatedAtMs
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun encodeMoves(moves: List<PlayedMove>): String {
        return moves.joinToString(separator = "\n") { pm ->
            listOf(
                pm.move.toUci(),
                pm.san.replace("|", ""),
                pm.fenAfter,
                pm.evalCp?.toString() ?: "",
                pm.mateIn?.toString() ?: "",
                pm.whiteTimeMsAfter.toString(),
                pm.blackTimeMsAfter.toString()
            ).joinToString("|")
        }
    }

    private fun decodeMoves(initialFen: String, raw: String): List<PlayedMove> {
        if (raw.isBlank()) return emptyList()
        var board = ChessBoard.fromFen(initialFen)
        val result = mutableListOf<PlayedMove>()
        for (line in raw.split("\n")) {
            if (line.isBlank()) continue
            val cols = line.split("|")
            if (cols.size < 7) continue
            val uci = cols[0]
            val legalMove = board.fromUciMove(uci) ?: run {
                // Fallback direct move reconstruction if needed
                val from = SquareUtil.fromAlgebraic(uci.take(2))
                val to = SquareUtil.fromAlgebraic(uci.drop(2).take(2))
                val promo = when (uci.getOrNull(4)) {
                    'q' -> PieceType.QUEEN
                    'r' -> PieceType.ROOK
                    'b' -> PieceType.BISHOP
                    'n' -> PieceType.KNIGHT
                    else -> null
                }
                Move(from, to, promo)
            }
            board = board.makeMove(legalMove)
            result.add(
                PlayedMove(
                    move = legalMove,
                    san = cols[1],
                    fenAfter = cols[2],
                    evalCp = cols[3].toIntOrNull(),
                    mateIn = cols[4].toIntOrNull(),
                    whiteTimeMsAfter = cols[5].toLongOrNull() ?: 0L,
                    blackTimeMsAfter = cols[6].toLongOrNull() ?: 0L
                )
            )
        }
        return result
    }
}
