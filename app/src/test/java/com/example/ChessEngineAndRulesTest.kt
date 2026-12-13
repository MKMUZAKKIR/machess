package com.example

import com.example.chess.ai.KronosBitboardEngine
import com.example.chess.model.GameStatus
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceType
import com.example.chess.model.PlayedMove
import com.example.chess.model.TimeControl
import com.example.chess.rules.ChessBoard
import com.example.chess.rules.PgnCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessEngineAndRulesTest {

    @Test
    fun initialPositionHas20LegalMoves() {
        val board = ChessBoard.initial()
        assertEquals(20, board.generateLegalMoves().size)
    }

    @Test
    fun foolsMateProducesCheckmateBlackWins() {
        var board = ChessBoard.initial()
        val counts = mutableMapOf(board.zobristHash to 1)
        for (uci in listOf("f2f3", "e7e5", "g2g4", "d8h4")) {
            val move = board.fromUciMove(uci)
            assertNotNull("Expected legal move $uci", move)
            board = board.makeMove(move!!)
            counts[board.zobristHash] = (counts[board.zobristHash] ?: 0) + 1
        }
        assertEquals(GameStatus.CHECKMATE_BLACK_WINS, board.evaluateGameStatus(counts))
    }

    @Test
    fun enPassantCaptureAndPinPrevention() {
        // White pawn on e5, Black plays d7d5 -> White can capture exd6 en passant
        var board = ChessBoard.fromFen("rnbqkbnr/ppp1pppp/8/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 2")
        val epMove = board.fromUciMove("e5d6")
        assertNotNull(epMove)
        assertTrue(epMove!!.isEnPassant)
        val san = board.toSan(epMove)
        assertEquals("exd6", san)
        board = board.makeMove(epMove)
        assertNull(board.pieceAt(com.example.chess.model.SquareUtil.fromAlgebraic("d5")))

        // Horizontal pin: White King on a5, White pawn on d5, Black pawn on e5 (just double pushed), Black Rook on h5 -> exd6 illegal!
        val pinnedEpBoard = ChessBoard.fromFen("4k3/8/8/K2Pp2r/8/8/8/8 w - e6 0 1")
        assertNull(pinnedEpBoard.fromUciMove("d5e6"))
    }

    @Test
    fun castlingChecksRightsAndAttackedSquares() {
        // White can castle both sides
        val board = ChessBoard.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        val wk = board.fromUciMove("e1g1")
        val wq = board.fromUciMove("e1c1")
        assertNotNull(wk)
        assertNotNull(wq)
        assertEquals("O-O", board.toSan(wk!!))
        assertEquals("O-O-O", board.toSan(wq!!))

        // f1 attacked by black rook on f8 -> kingside castling illegal, queenside legal
        val attackedBoard = ChessBoard.fromFen("5r2/8/8/8/8/8/8/R3K2R w KQ - 0 1")
        assertNull(attackedBoard.fromUciMove("e1g1"))
        assertNotNull(attackedBoard.fromUciMove("e1c1"))
    }

    @Test
    fun promotionGeneratesAllFourPieces() {
        val board = ChessBoard.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        val promos = board.generateLegalMoves().filter { it.promotion != null }
        assertEquals(4, promos.size)
        assertEquals(
            setOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT),
            promos.mapNotNull { it.promotion }.toSet()
        )
    }

    @Test
    fun threefoldRepetitionAndFiftyMoveAndInsufficientMaterial() {
        var board = ChessBoard.initial()
        val counts = mutableMapOf(board.zobristHash to 1)
        val cycle = listOf("g1f3", "g8f6", "f3g1", "f6g8")
        repeat(2) {
            for (uci in cycle) {
                board = board.makeMove(board.fromUciMove(uci)!!)
                counts[board.zobristHash] = (counts[board.zobristHash] ?: 0) + 1
            }
        }
        assertEquals(GameStatus.DRAW_THREEFOLD, board.evaluateGameStatus(counts))

        val fiftyBoard = ChessBoard.fromFen("4k3/8/8/8/8/8/8/4K2R w - - 100 60")
        assertEquals(GameStatus.DRAW_FIFTY_MOVE, fiftyBoard.evaluateGameStatus(mapOf(fiftyBoard.zobristHash to 1)))

        val insuffBoard = ChessBoard.fromFen("4k3/8/8/8/3b4/4B3/8/4K3 w - - 0 1")
        assertEquals(GameStatus.DRAW_INSUFFICIENT_MATERIAL, insuffBoard.evaluateGameStatus(mapOf(insuffBoard.zobristHash to 1)))

        val stalemateBoard = ChessBoard.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertEquals(GameStatus.STALEMATE, stalemateBoard.evaluateGameStatus(mapOf(stalemateBoard.zobristHash to 1)))
    }

    @Test
    fun kronosEngineFindsForcedMateInOne() {
        val engine = KronosBitboardEngine()
        // Scholar's mate setup: White Queen on h5, Bishop on c4 -> Qxf7#
        val fen = "r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4"
        val eval = engine.search(fen = fen, targetElo = 2600, timeLimitMs = 600L)
        assertEquals("h5f7", eval.bestMoveUci)
        assertEquals(1, eval.mateInMoves)
    }

    @Test
    fun pgnExportIncludesHeadersAndMoves() {
        var board = ChessBoard.initial()
        val m1 = board.fromUciMove("e2e4")!!
        val san1 = board.toSan(m1)
        board = board.makeMove(m1)
        val m2 = board.fromUciMove("e7e5")!!
        val san2 = board.toSan(m2)
        board = board.makeMove(m2)

        val pgn = PgnCodec.exportPgn(
            whiteName = "You",
            blackName = "Kronos (2400)",
            status = GameStatus.IN_PROGRESS,
            timeControl = TimeControl.BLITZ_3_2,
            moves = listOf(
                PlayedMove(m1, san1, board.toFen()),
                PlayedMove(m2, san2, board.toFen())
            )
        )
        assertTrue(pgn.contains("[TimeControl \"180+2\"]"))
        assertTrue(pgn.contains("1. e4 e5 *"))
    }
}
