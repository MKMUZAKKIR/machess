package com.example.chess.rules

import com.example.chess.model.GameStatus
import com.example.chess.model.MaterialSummary
import com.example.chess.model.Move
import com.example.chess.model.Piece
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceType
import com.example.chess.model.SquareUtil
import kotlin.math.abs

/**
 * Full FIDE-compliant chess position representation and move generator.
 * Squares are indexed 0..63 where 0 = a1, 7 = h1, 56 = a8, 63 = h8.
 */
class ChessBoard private constructor(
    private val squares: IntArray,
    val turn: PieceColor,
    val castlingRights: Int,
    val enPassantSquare: Int,
    val halfMoveClock: Int,
    val fullMoveNumber: Int,
    val zobristHash: Long
) {
    companion object {
        const val CASTLE_WK = 1
        const val CASTLE_WQ = 2
        const val CASTLE_BK = 4
        const val CASTLE_BQ = 8

        const val INITIAL_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        private val KNIGHT_OFFSETS = arrayOf(
            intArrayOf(-2, -1), intArrayOf(-2, 1), intArrayOf(-1, -2), intArrayOf(-1, 2),
            intArrayOf(1, -2), intArrayOf(1, 2), intArrayOf(2, -1), intArrayOf(2, 1)
        )

        private val KING_OFFSETS = arrayOf(
            intArrayOf(-1, -1), intArrayOf(-1, 0), intArrayOf(-1, 1),
            intArrayOf(0, -1), intArrayOf(0, 1),
            intArrayOf(1, -1), intArrayOf(1, 0), intArrayOf(1, 1)
        )

        private val BISHOP_DIRS = arrayOf(
            intArrayOf(-1, -1), intArrayOf(-1, 1), intArrayOf(1, -1), intArrayOf(1, 1)
        )

        private val ROOK_DIRS = arrayOf(
            intArrayOf(-1, 0), intArrayOf(1, 0), intArrayOf(0, -1), intArrayOf(0, 1)
        )

        private val QUEEN_DIRS = BISHOP_DIRS + ROOK_DIRS

        fun initial(): ChessBoard = fromFen(INITIAL_FEN)

        fun fromFen(fen: String): ChessBoard {
            val parts = fen.trim().split(Regex("\\s+"))
            require(parts.size >= 4) { "Invalid FEN: $fen" }

            val squares = IntArray(64)
            val ranks = parts[0].split("/")
            require(ranks.size == 8) { "Invalid FEN board ranks: $fen" }

            for (fenRankIdx in 0 until 8) {
                val rank = 7 - fenRankIdx
                var file = 0
                for (ch in ranks[fenRankIdx]) {
                    if (ch.isDigit()) {
                        file += ch.digitToInt()
                    } else {
                        val color = if (ch.isUpperCase()) PieceColor.WHITE else PieceColor.BLACK
                        val type = when (ch.uppercaseChar()) {
                            'P' -> PieceType.PAWN
                            'N' -> PieceType.KNIGHT
                            'B' -> PieceType.BISHOP
                            'R' -> PieceType.ROOK
                            'Q' -> PieceType.QUEEN
                            'K' -> PieceType.KING
                            else -> throw IllegalArgumentException("Invalid FEN piece: $ch")
                        }
                        if (file in 0..7) {
                            squares[SquareUtil.index(file, rank)] = Piece(color, type).encode()
                        }
                        file++
                    }
                }
            }

            val turn = if (parts[1] == "b") PieceColor.BLACK else PieceColor.WHITE
            var castling = 0
            val castlingPart = parts[2]
            if (castlingPart.contains('K')) castling = castling or CASTLE_WK
            if (castlingPart.contains('Q')) castling = castling or CASTLE_WQ
            if (castlingPart.contains('k')) castling = castling or CASTLE_BK
            if (castlingPart.contains('q')) castling = castling or CASTLE_BQ

            val epSq = if (parts[3] == "-") -1 else SquareUtil.fromAlgebraic(parts[3])
            val halfMove = parts.getOrNull(4)?.toIntOrNull() ?: 0
            val fullMove = parts.getOrNull(5)?.toIntOrNull() ?: 1

            val hash = computeHash(squares, turn, castling, epSq)
            return ChessBoard(squares, turn, castling, epSq, halfMove, fullMove, hash)
        }

        private fun computeHash(
            squares: IntArray,
            turn: PieceColor,
            castling: Int,
            epSq: Int
        ): Long {
            var h = 0L
            for (sq in 0 until 64) {
                val code = squares[sq]
                if (code != 0) {
                    h = h xor Zobrist.pieceKeys[Zobrist.pieceIndex(code)][sq]
                }
            }
            h = h xor Zobrist.castlingKeys[castling and 0xF]
            if (epSq in 0..63) {
                h = h xor Zobrist.epFileKeys[SquareUtil.file(epSq)]
            }
            if (turn == PieceColor.BLACK) {
                h = h xor Zobrist.sideToMoveKey
            }
            return h
        }
    }

    fun pieceAt(sq: Int): Piece? {
        if (sq !in 0..63) return null
        return Piece.decode(squares[sq])
    }

    fun rawCodeAt(sq: Int): Int = squares[sq]

    fun rawSquaresCopy(): IntArray = squares.copyOf()

    fun kingSquare(color: PieceColor): Int {
        val target = if (color == PieceColor.WHITE) 6 else -6
        for (sq in 0 until 64) {
            if (squares[sq] == target) return sq
        }
        return -1
    }

    fun isInCheck(color: PieceColor): Boolean {
        val kSq = kingSquare(color)
        if (kSq == -1) return false
        return isSquareAttacked(kSq, color.opponent())
    }

    fun isSquareAttacked(sq: Int, byColor: PieceColor): Boolean {
        val f = SquareUtil.file(sq)
        val r = SquareUtil.rank(sq)
        val sign = if (byColor == PieceColor.WHITE) 1 else -1

        // Pawns: if attacked by WHITE pawn, pawn is at rank - 1; if BLACK pawn, pawn is at rank + 1
        val pawnRank = if (byColor == PieceColor.WHITE) r - 1 else r + 1
        val pawnCode = 1 * sign
        if (pawnRank in 0..7) {
            if (f - 1 >= 0 && squares[SquareUtil.index(f - 1, pawnRank)] == pawnCode) return true
            if (f + 1 <= 7 && squares[SquareUtil.index(f + 1, pawnRank)] == pawnCode) return true
        }

        // Knights
        val knightCode = 2 * sign
        for (d in KNIGHT_OFFSETS) {
            val nf = f + d[0]
            val nr = r + d[1]
            if (nf in 0..7 && nr in 0..7 && squares[SquareUtil.index(nf, nr)] == knightCode) {
                return true
            }
        }

        // King
        val kingCode = 6 * sign
        for (d in KING_OFFSETS) {
            val kf = f + d[0]
            val kr = r + d[1]
            if (kf in 0..7 && kr in 0..7 && squares[SquareUtil.index(kf, kr)] == kingCode) {
                return true
            }
        }

        // Diagonals (Bishop / Queen)
        val bishopCode = 3 * sign
        val queenCode = 5 * sign
        for (d in BISHOP_DIRS) {
            var cf = f + d[0]
            var cr = r + d[1]
            while (cf in 0..7 && cr in 0..7) {
                val code = squares[SquareUtil.index(cf, cr)]
                if (code != 0) {
                    if (code == bishopCode || code == queenCode) return true
                    break
                }
                cf += d[0]
                cr += d[1]
            }
        }

        // Orthogonals (Rook / Queen)
        val rookCode = 4 * sign
        for (d in ROOK_DIRS) {
            var cf = f + d[0]
            var cr = r + d[1]
            while (cf in 0..7 && cr in 0..7) {
                val code = squares[SquareUtil.index(cf, cr)]
                if (code != 0) {
                    if (code == rookCode || code == queenCode) return true
                    break
                }
                cf += d[0]
                cr += d[1]
            }
        }

        return false
    }

    fun generateLegalMoves(): List<Move> {
        val pseudo = generatePseudoLegalMoves()
        val legal = ArrayList<Move>(pseudo.size)
        for (move in pseudo) {
            val next = makeMoveUnchecked(move)
            if (!next.isInCheck(turn)) {
                legal.add(move)
            }
        }
        return legal
    }

    fun legalMovesFrom(fromSq: Int): List<Move> {
        val piece = pieceAt(fromSq) ?: return emptyList()
        if (piece.color != turn) return emptyList()
        return generateLegalMoves().filter { it.from == fromSq }
    }

    fun findLegalMove(fromSq: Int, toSq: Int, promotion: PieceType? = null): Move? {
        return generateLegalMoves().firstOrNull {
            it.from == fromSq && it.to == toSq && it.promotion == promotion
        }
    }

    fun isPromotionMove(fromSq: Int, toSq: Int): Boolean {
        val piece = pieceAt(fromSq) ?: return false
        if (piece.type != PieceType.PAWN || piece.color != turn) return false
        val targetRank = SquareUtil.rank(toSq)
        val promoRank = if (turn == PieceColor.WHITE) 7 else 0
        if (targetRank != promoRank) return false
        return generateLegalMoves().any { it.from == fromSq && it.to == toSq && it.promotion != null }
    }

    fun fromUciMove(uci: String): Move? {
        if (uci.length < 4) return null
        val from = SquareUtil.fromAlgebraic(uci.substring(0, 2))
        val to = SquareUtil.fromAlgebraic(uci.substring(2, 4))
        if (from == -1 || to == -1) return null
        val promo = when (uci.getOrNull(4)?.lowercaseChar()) {
            'q' -> PieceType.QUEEN
            'r' -> PieceType.ROOK
            'b' -> PieceType.BISHOP
            'n' -> PieceType.KNIGHT
            else -> null
        }
        return findLegalMove(from, to, promo)
    }

    private fun generatePseudoLegalMoves(): List<Move> {
        val moves = ArrayList<Move>(48)
        val us = turn
        val them = us.opponent()
        val usSign = if (us == PieceColor.WHITE) 1 else -1

        for (sq in 0 until 64) {
            val code = squares[sq]
            if (code == 0 || (code > 0) != (us == PieceColor.WHITE)) continue
            val typeAbs = abs(code)
            val f = SquareUtil.file(sq)
            val r = SquareUtil.rank(sq)

            when (typeAbs) {
                1 -> { // Pawn
                    val dir = if (us == PieceColor.WHITE) 1 else -1
                    val startRank = if (us == PieceColor.WHITE) 1 else 6
                    val promoRank = if (us == PieceColor.WHITE) 7 else 0
                    val oneStepR = r + dir
                    if (oneStepR in 0..7) {
                        val oneSq = SquareUtil.index(f, oneStepR)
                        if (squares[oneSq] == 0) {
                            if (oneStepR == promoRank) {
                                addPromotions(moves, sq, oneSq, null)
                            } else {
                                moves.add(Move(sq, oneSq))
                                if (r == startRank) {
                                    val twoSq = SquareUtil.index(f, r + 2 * dir)
                                    if (squares[twoSq] == 0) {
                                        moves.add(Move(sq, twoSq))
                                    }
                                }
                            }
                        }
                        // Captures
                        for (df in intArrayOf(-1, 1)) {
                            val cf = f + df
                            if (cf in 0..7) {
                                val capSq = SquareUtil.index(cf, oneStepR)
                                val target = squares[capSq]
                                if (target != 0 && (target > 0) != (us == PieceColor.WHITE)) {
                                    val capPiece = Piece.decode(target)
                                    if (oneStepR == promoRank) {
                                        addPromotions(moves, sq, capSq, capPiece)
                                    } else {
                                        moves.add(Move(sq, capSq, capturedPiece = capPiece))
                                    }
                                } else if (capSq == enPassantSquare) {
                                    val epPawnSq = SquareUtil.index(cf, r)
                                    val epPawn = Piece.decode(squares[epPawnSq])
                                    if (epPawn != null && epPawn.color == them && epPawn.type == PieceType.PAWN) {
                                        moves.add(
                                            Move(
                                                from = sq,
                                                to = capSq,
                                                isEnPassant = true,
                                                capturedPiece = epPawn
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> { // Knight
                    for (d in KNIGHT_OFFSETS) {
                        val nf = f + d[0]
                        val nr = r + d[1]
                        if (nf in 0..7 && nr in 0..7) {
                            val toSq = SquareUtil.index(nf, nr)
                            val target = squares[toSq]
                            if (target == 0 || (target > 0) != (us == PieceColor.WHITE)) {
                                moves.add(Move(sq, toSq, capturedPiece = Piece.decode(target)))
                            }
                        }
                    }
                }
                3 -> addSlidingMoves(moves, sq, f, r, BISHOP_DIRS, us)
                4 -> addSlidingMoves(moves, sq, f, r, ROOK_DIRS, us)
                5 -> addSlidingMoves(moves, sq, f, r, QUEEN_DIRS, us)
                6 -> { // King
                    for (d in KING_OFFSETS) {
                        val kf = f + d[0]
                        val kr = r + d[1]
                        if (kf in 0..7 && kr in 0..7) {
                            val toSq = SquareUtil.index(kf, kr)
                            val target = squares[toSq]
                            if (target == 0 || (target > 0) != (us == PieceColor.WHITE)) {
                                moves.add(Move(sq, toSq, capturedPiece = Piece.decode(target)))
                            }
                        }
                    }
                    // Castling
                    if (us == PieceColor.WHITE && sq == 4 && !isSquareAttacked(4, PieceColor.BLACK)) {
                        if ((castlingRights and CASTLE_WK) != 0 &&
                            squares[5] == 0 && squares[6] == 0 && squares[7] == 4 * usSign &&
                            !isSquareAttacked(5, PieceColor.BLACK) &&
                            !isSquareAttacked(6, PieceColor.BLACK)
                        ) {
                            moves.add(Move(4, 6, isCastleKingSide = true))
                        }
                        if ((castlingRights and CASTLE_WQ) != 0 &&
                            squares[3] == 0 && squares[2] == 0 && squares[1] == 0 && squares[0] == 4 * usSign &&
                            !isSquareAttacked(3, PieceColor.BLACK) &&
                            !isSquareAttacked(2, PieceColor.BLACK)
                        ) {
                            moves.add(Move(4, 2, isCastleQueenSide = true))
                        }
                    } else if (us == PieceColor.BLACK && sq == 60 && !isSquareAttacked(60, PieceColor.WHITE)) {
                        if ((castlingRights and CASTLE_BK) != 0 &&
                            squares[61] == 0 && squares[62] == 0 && squares[63] == 4 * usSign &&
                            !isSquareAttacked(61, PieceColor.WHITE) &&
                            !isSquareAttacked(62, PieceColor.WHITE)
                        ) {
                            moves.add(Move(60, 62, isCastleKingSide = true))
                        }
                        if ((castlingRights and CASTLE_BQ) != 0 &&
                            squares[59] == 0 && squares[58] == 0 && squares[57] == 0 && squares[56] == 4 * usSign &&
                            !isSquareAttacked(59, PieceColor.WHITE) &&
                            !isSquareAttacked(58, PieceColor.WHITE)
                        ) {
                            moves.add(Move(60, 58, isCastleQueenSide = true))
                        }
                    }
                }
            }
        }
        return moves
    }

    private fun addPromotions(moves: MutableList<Move>, from: Int, to: Int, captured: Piece?) {
        moves.add(Move(from, to, promotion = PieceType.QUEEN, capturedPiece = captured))
        moves.add(Move(from, to, promotion = PieceType.ROOK, capturedPiece = captured))
        moves.add(Move(from, to, promotion = PieceType.BISHOP, capturedPiece = captured))
        moves.add(Move(from, to, promotion = PieceType.KNIGHT, capturedPiece = captured))
    }

    private fun addSlidingMoves(
        moves: MutableList<Move>,
        sq: Int,
        f: Int,
        r: Int,
        dirs: Array<IntArray>,
        us: PieceColor
    ) {
        for (d in dirs) {
            var cf = f + d[0]
            var cr = r + d[1]
            while (cf in 0..7 && cr in 0..7) {
                val toSq = SquareUtil.index(cf, cr)
                val target = squares[toSq]
                if (target == 0) {
                    moves.add(Move(sq, toSq))
                } else {
                    if ((target > 0) != (us == PieceColor.WHITE)) {
                        moves.add(Move(sq, toSq, capturedPiece = Piece.decode(target)))
                    }
                    break
                }
                cf += d[0]
                cr += d[1]
            }
        }
    }

    fun makeMove(move: Move): ChessBoard = makeMoveUnchecked(move)

    private fun makeMoveUnchecked(move: Move): ChessBoard {
        val nextSq = squares.copyOf()
        val movingCode = nextSq[move.from]
        val capturedCode = nextSq[move.to]

        nextSq[move.from] = 0

        if (move.isEnPassant) {
            val capSq = SquareUtil.index(SquareUtil.file(move.to), SquareUtil.rank(move.from))
            nextSq[capSq] = 0
        }

        if (move.promotion != null) {
            nextSq[move.to] = Piece(turn, move.promotion).encode()
        } else {
            nextSq[move.to] = movingCode
        }

        if (move.isCastleKingSide) {
            if (turn == PieceColor.WHITE) {
                nextSq[5] = nextSq[7]
                nextSq[7] = 0
            } else {
                nextSq[61] = nextSq[63]
                nextSq[63] = 0
            }
        } else if (move.isCastleQueenSide) {
            if (turn == PieceColor.WHITE) {
                nextSq[3] = nextSq[0]
                nextSq[0] = 0
            } else {
                nextSq[59] = nextSq[56]
                nextSq[56] = 0
            }
        }

        var nextCastling = castlingRights
        // Moving king or rook revokes castling rights
        if (move.from == 4 || move.to == 4) nextCastling = nextCastling and (CASTLE_WK or CASTLE_WQ).inv()
        if (move.from == 60 || move.to == 60) nextCastling = nextCastling and (CASTLE_BK or CASTLE_BQ).inv()
        if (move.from == 0 || move.to == 0) nextCastling = nextCastling and CASTLE_WQ.inv()
        if (move.from == 7 || move.to == 7) nextCastling = nextCastling and CASTLE_WK.inv()
        if (move.from == 56 || move.to == 56) nextCastling = nextCastling and CASTLE_BQ.inv()
        if (move.from == 63 || move.to == 63) nextCastling = nextCastling and CASTLE_BK.inv()

        // En passant square only set on double pawn push
        val nextEp = if (abs(movingCode) == 1 && abs(SquareUtil.rank(move.to) - SquareUtil.rank(move.from)) == 2) {
            val midRank = (SquareUtil.rank(move.from) + SquareUtil.rank(move.to)) / 2
            SquareUtil.index(SquareUtil.file(move.from), midRank)
        } else {
            -1
        }

        val isPawnMoveOrCapture = abs(movingCode) == 1 || capturedCode != 0 || move.isEnPassant
        val nextHalfMove = if (isPawnMoveOrCapture) 0 else halfMoveClock + 1
        val nextTurn = turn.opponent()
        val nextFullMove = if (turn == PieceColor.BLACK) fullMoveNumber + 1 else fullMoveNumber
        val nextHash = computeHash(nextSq, nextTurn, nextCastling, nextEp)

        return ChessBoard(
            squares = nextSq,
            turn = nextTurn,
            castlingRights = nextCastling,
            enPassantSquare = nextEp,
            halfMoveClock = nextHalfMove,
            fullMoveNumber = nextFullMove,
            zobristHash = nextHash
        )
    }

    /**
     * Computes Standard Algebraic Notation (SAN) for [move] from the current position.
     */
    fun toSan(move: Move): String {
        if (move.isCastleKingSide) {
            val next = makeMove(move)
            val suffix = when {
                next.isInCheck(next.turn) && next.generateLegalMoves().isEmpty() -> "#"
                next.isInCheck(next.turn) -> "+"
                else -> ""
            }
            return "O-O$suffix"
        }
        if (move.isCastleQueenSide) {
            val next = makeMove(move)
            val suffix = when {
                next.isInCheck(next.turn) && next.generateLegalMoves().isEmpty() -> "#"
                next.isInCheck(next.turn) -> "+"
                else -> ""
            }
            return "O-O-O$suffix"
        }

        val piece = pieceAt(move.from) ?: return move.toUci()
        val isCapture = move.capturedPiece != null || move.isEnPassant || squares[move.to] != 0
        val sb = StringBuilder()

        if (piece.type == PieceType.PAWN) {
            if (isCapture) {
                sb.append('a' + SquareUtil.file(move.from))
                sb.append('x')
            }
            sb.append(SquareUtil.toAlgebraic(move.to))
            if (move.promotion != null) {
                sb.append('=').append(move.promotion.sanLetter)
            }
        } else {
            sb.append(piece.type.sanLetter)
            val ambiguous = generateLegalMoves().filter {
                it.from != move.from &&
                    it.to == move.to &&
                    pieceAt(it.from)?.type == piece.type
            }
            if (ambiguous.isNotEmpty()) {
                val sameFile = ambiguous.any { SquareUtil.file(it.from) == SquareUtil.file(move.from) }
                val sameRank = ambiguous.any { SquareUtil.rank(it.from) == SquareUtil.rank(move.from) }
                if (!sameFile) {
                    sb.append('a' + SquareUtil.file(move.from))
                } else if (!sameRank) {
                    sb.append('1' + SquareUtil.rank(move.from))
                } else {
                    sb.append(SquareUtil.toAlgebraic(move.from))
                }
            }
            if (isCapture) sb.append('x')
            sb.append(SquareUtil.toAlgebraic(move.to))
        }

        val next = makeMove(move)
        if (next.isInCheck(next.turn)) {
            if (next.generateLegalMoves().isEmpty()) {
                sb.append('#')
            } else {
                sb.append('+')
            }
        }
        return sb.toString()
    }

    fun evaluateGameStatus(positionCounts: Map<Long, Int>): GameStatus {
        val legal = generateLegalMoves()
        if (legal.isEmpty()) {
            return if (isInCheck(turn)) {
                if (turn == PieceColor.WHITE) GameStatus.CHECKMATE_BLACK_WINS
                else GameStatus.CHECKMATE_WHITE_WINS
            } else {
                GameStatus.STALEMATE
            }
        }
        if (isInsufficientMaterial()) {
            return GameStatus.DRAW_INSUFFICIENT_MATERIAL
        }
        if (halfMoveClock >= 100) {
            return GameStatus.DRAW_FIFTY_MOVE
        }
        if ((positionCounts[zobristHash] ?: 0) >= 3) {
            return GameStatus.DRAW_THREEFOLD
        }
        return GameStatus.IN_PROGRESS
    }

    fun isInsufficientMaterial(): Boolean {
        var whiteKnights = 0
        var whiteBishops = 0
        var blackKnights = 0
        var blackBishops = 0
        var whiteBishopSquareColor = -1
        var blackBishopSquareColor = -1

        for (sq in 0 until 64) {
            val code = squares[sq]
            if (code == 0 || abs(code) == 6) continue
            when (code) {
                2 -> whiteKnights++
                3 -> {
                    whiteBishops++
                    whiteBishopSquareColor = if (SquareUtil.isLightSquare(sq)) 1 else 0
                }
                -2 -> blackKnights++
                -3 -> {
                    blackBishops++
                    blackBishopSquareColor = if (SquareUtil.isLightSquare(sq)) 1 else 0
                }
                else -> return false // Any pawn, rook, or queen means sufficient material
            }
        }

        val whiteMinors = whiteKnights + whiteBishops
        val blackMinors = blackKnights + blackBishops
        if (whiteMinors == 0 && blackMinors == 0) return true
        if (whiteMinors == 1 && blackMinors == 0) return true
        if (blackMinors == 1 && whiteMinors == 0) return true
        if (whiteBishops == 1 && blackBishops == 1 && whiteKnights == 0 && blackKnights == 0 &&
            whiteBishopSquareColor == blackBishopSquareColor
        ) {
            return true
        }
        return false
    }

    fun materialSummary(): MaterialSummary {
        // Count remaining pieces on board vs standard starting material
        val startWhite = mutableMapOf(
            PieceType.QUEEN to 1,
            PieceType.ROOK to 2,
            PieceType.BISHOP to 2,
            PieceType.KNIGHT to 2,
            PieceType.PAWN to 8
        )
        val startBlack = startWhite.toMutableMap()

        var whiteScore = 0
        var blackScore = 0

        for (sq in 0 until 64) {
            val piece = pieceAt(sq) ?: continue
            if (piece.type == PieceType.KING) continue
            if (piece.color == PieceColor.WHITE) {
                whiteScore += piece.type.value
                val cur = startWhite[piece.type] ?: 0
                if (cur > 0) startWhite[piece.type] = cur - 1
            } else {
                blackScore += piece.type.value
                val cur = startBlack[piece.type] ?: 0
                if (cur > 0) startBlack[piece.type] = cur - 1
            }
        }

        val order = listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT, PieceType.PAWN)
        val capturedByWhite = mutableListOf<PieceType>()
        val capturedByBlack = mutableListOf<PieceType>()
        for (t in order) {
            repeat(startBlack[t] ?: 0) { capturedByWhite.add(t) }
            repeat(startWhite[t] ?: 0) { capturedByBlack.add(t) }
        }
        return MaterialSummary(
            capturedByWhite = capturedByWhite,
            capturedByBlack = capturedByBlack,
            whiteAdvantage = whiteScore - blackScore
        )
    }

    fun toFen(): String {
        val sb = StringBuilder()
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0 until 8) {
                val p = pieceAt(SquareUtil.index(file, rank))
                if (p == null) {
                    empty++
                } else {
                    if (empty > 0) {
                        sb.append(empty)
                        empty = 0
                    }
                    sb.append(p.type.fenChar(p.color))
                }
            }
            if (empty > 0) sb.append(empty)
            if (rank > 0) sb.append('/')
        }
        sb.append(if (turn == PieceColor.WHITE) " w " else " b ")
        val castlingSb = StringBuilder()
        if ((castlingRights and CASTLE_WK) != 0) castlingSb.append('K')
        if ((castlingRights and CASTLE_WQ) != 0) castlingSb.append('Q')
        if ((castlingRights and CASTLE_BK) != 0) castlingSb.append('k')
        if ((castlingRights and CASTLE_BQ) != 0) castlingSb.append('q')
        sb.append(if (castlingSb.isEmpty()) "-" else castlingSb.toString())
        sb.append(' ')
        sb.append(if (enPassantSquare in 0..63) SquareUtil.toAlgebraic(enPassantSquare) else "-")
        sb.append(' ').append(halfMoveClock).append(' ').append(fullMoveNumber)
        return sb.toString()
    }
}
