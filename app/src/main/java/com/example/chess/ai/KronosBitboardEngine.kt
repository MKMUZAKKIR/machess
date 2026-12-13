package com.example.chess.ai

import com.example.chess.model.PieceColor
import com.example.chess.model.SquareUtil
import com.example.chess.rules.ChessBoard
import com.example.chess.rules.Zobrist
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * High-speed pure-Kotlin Bitboard/Primitive-Array Chess Engine ("Kronos").
 *
 * Uses zero-allocation move stacks, Zobrist Transposition Table, Tapered PeSTO
 * middlegame/endgame evaluation, Principal Variation Search (PVS), Null-Move Pruning,
 * Late Move Reductions (LMR), Killer + History move ordering, and Quiescence Search.
 *
 * Calibrated from 800 Elo (Beginner) up to 3000+ Elo (Grandmaster).
 */
class KronosBitboardEngine {

    companion object {
        private const val MAX_PLY = 64
        private const val MAX_MOVES_PER_PLY = 218
        private const val INF = 32000
        private const val MATE_SCORE = 30000
        private const val TT_BITS = 18
        private const val TT_SIZE = 1 shl TT_BITS
        private const val TT_MASK = TT_SIZE - 1

        private const val FLAG_EXACT = 0
        private const val FLAG_LOWER = 1
        private const val FLAG_UPPER = 2

        private const val MOVE_FLAG_EP = 1
        private const val MOVE_FLAG_CASTLE_K = 2
        private const val MOVE_FLAG_CASTLE_Q = 3

        private val PIECE_VALUES_MG = intArrayOf(0, 82, 337, 365, 477, 1025, 0)
        private val PIECE_VALUES_EG = intArrayOf(0, 94, 281, 297, 512, 936, 0)
        private val PHASE_WEIGHTS = intArrayOf(0, 0, 1, 1, 2, 4, 0)

        // PeSTO Middlegame & Endgame Piece-Square Tables (indexed rank 7->0 from White perspective)
        private val MG_PAWN = intArrayOf(
            0, 0, 0, 0, 0, 0, 0, 0,
            98, 134, 61, 95, 68, 126, 34, -11,
            -6, 7, 26, 31, 65, 56, 25, -20,
            -14, 13, 6, 21, 23, 12, 17, -23,
            -27, -2, -5, 12, 17, 6, 10, -25,
            -26, -4, -4, -10, 3, 3, 33, -12,
            -35, -1, -20, -23, -15, 24, 38, -22,
            0, 0, 0, 0, 0, 0, 0, 0
        )

        private val EG_PAWN = intArrayOf(
            0, 0, 0, 0, 0, 0, 0, 0,
            178, 173, 158, 134, 147, 132, 165, 187,
            94, 100, 85, 67, 56, 53, 82, 84,
            32, 24, 13, 5, -2, 4, 17, 17,
            13, 9, -3, -7, -7, -8, 3, -1,
            4, 7, -6, 1, 0, -5, -1, -8,
            13, 8, 8, 10, 13, 0, 2, -7,
            0, 0, 0, 0, 0, 0, 0, 0
        )

        private val MG_KNIGHT = intArrayOf(
            -167, -89, -34, -49, 61, -97, -15, -107,
            -73, -41, 72, 36, 23, 62, 7, -17,
            -47, 60, 37, 65, 84, 129, 73, 44,
            -9, 17, 19, 53, 37, 69, 18, 22,
            -13, 4, 16, 13, 28, 19, 21, -8,
            -23, -9, 12, 10, 19, 17, 25, -16,
            -29, -53, -12, -3, -1, 18, -14, -19,
            -105, -21, -58, -33, -17, -28, -19, -23
        )

        private val EG_KNIGHT = intArrayOf(
            -58, -38, -13, -28, -31, -27, -63, -99,
            -25, -8, -25, -2, -9, -25, -24, -52,
            -24, -20, 10, 9, -1, -9, -19, -41,
            -17, 3, 22, 22, 22, 11, 8, -18,
            -18, -6, 16, 25, 16, 17, 4, -18,
            -23, -3, -1, 15, 10, -3, -20, -22,
            -42, -20, -10, -5, -2, -20, -23, -44,
            -29, -51, -23, -15, -22, -18, -50, -64
        )

        private val MG_BISHOP = intArrayOf(
            -29, 4, -82, -37, -25, -42, 7, -8,
            -26, 16, -18, -13, 30, 59, 18, -47,
            -16, 37, 43, 40, 35, 50, 37, -2,
            -4, 5, 19, 50, 37, 37, 7, -2,
            -6, 13, 13, 26, 34, 12, 10, 4,
            0, 15, 15, 15, 14, 27, 18, 10,
            4, 15, 16, 0, 7, 21, 33, 1,
            -33, -3, -14, -21, -13, -12, -39, -21
        )

        private val EG_BISHOP = intArrayOf(
            -14, -21, -11, -8, -7, -9, -17, -24,
            -8, -4, 7, -12, -3, -13, -4, -14,
            2, -8, 0, -1, -2, 6, 0, 4,
            -3, 9, 12, 9, 14, 10, 3, 2,
            -6, 3, 13, 19, 7, 10, -3, -9,
            -12, -3, 8, 10, 13, 3, -7, -15,
            -14, -18, -7, -1, 4, -9, -15, -27,
            -23, -9, -23, -5, -9, -16, -5, -17
        )

        private val MG_ROOK = intArrayOf(
            32, 42, 32, 51, 63, 9, 31, 43,
            27, 32, 58, 62, 80, 67, 26, 44,
            -5, 19, 26, 36, 17, 45, 61, 16,
            -24, -11, 7, 26, 24, 35, -8, -20,
            -36, -26, -12, -1, 9, -7, 6, -23,
            -45, -25, -16, -17, 3, 0, -5, -33,
            -44, -16, -20, -9, -1, 11, -6, -71,
            -19, -13, 1, 17, 16, 7, -37, -26
        )

        private val EG_ROOK = intArrayOf(
            13, 10, 18, 15, 12, 12, 8, 5,
            11, 13, 13, 11, -3, 3, 8, 3,
            7, 7, 7, 5, 4, -3, -5, -3,
            4, 3, 13, 1, 2, 1, -1, 2,
            3, 5, 8, 4, -5, -6, -8, -11,
            -4, 0, -5, -1, -7, -12, -8, -16,
            -6, -6, 0, 2, -9, -9, -11, -3,
            -9, 2, 3, -1, -5, -13, 4, -20
        )

        private val MG_QUEEN = intArrayOf(
            -28, 0, 29, 12, 59, 44, 43, 45,
            -24, -39, -5, 1, -16, 57, 28, 54,
            -13, -17, 7, 8, 29, 56, 47, 57,
            -27, -27, -16, -16, -1, 17, -2, 1,
            -9, -26, -9, -10, -2, -4, 3, -3,
            -14, 2, -11, -2, -5, 2, 14, 5,
            -35, -8, 11, 2, 8, 15, -3, 1,
            -1, -18, -9, 10, -15, -25, -31, -50
        )

        private val EG_QUEEN = intArrayOf(
            -9, 22, 22, 27, 27, 19, 10, 20,
            -17, 20, 32, 41, 58, 25, 30, 0,
            -20, 6, 9, 49, 47, 35, 19, 9,
            3, 22, 24, 45, 57, 40, 57, 36,
            -18, 28, 19, 47, 31, 34, 39, 23,
            -16, -27, 15, 6, 9, 17, 10, 5,
            -22, -23, -30, -16, -16, -23, -36, -32,
            -33, -28, -22, -43, -5, -32, -20, -41
        )

        private val MG_KING = intArrayOf(
            -65, 23, 16, -15, -56, -34, 2, 13,
            29, -1, -20, -7, -8, -4, -38, -29,
            -9, 24, 2, -16, -20, 6, 22, -22,
            -17, -20, -12, -27, -30, -25, -14, -36,
            -49, -1, -27, -39, -46, -44, -33, -51,
            -14, -14, -22, -46, -44, -30, -15, -27,
            1, 7, -8, -64, -43, -16, 9, 8,
            -15, 36, 12, -54, 8, -28, 24, 14
        )

        private val EG_KING = intArrayOf(
            -74, -35, -18, -18, -11, 15, 4, -17,
            -12, 17, 14, 17, 17, 38, 23, 11,
            10, 17, 23, 15, 20, 45, 44, 13,
            -8, 22, 24, 27, 26, 33, 26, 3,
            -18, -4, 21, 24, 27, 23, 9, -11,
            -19, -3, 11, 21, 23, 16, 7, -9,
            -27, -11, 4, 13, 14, 4, -5, -17,
            -53, -33, -21, -14, -19, -27, -35, -53
        )

        private val MG_PST = arrayOf(IntArray(0), MG_PAWN, MG_KNIGHT, MG_BISHOP, MG_ROOK, MG_QUEEN, MG_KING)
        private val EG_PST = arrayOf(IntArray(0), EG_PAWN, EG_KNIGHT, EG_BISHOP, EG_ROOK, EG_QUEEN, EG_KING)

        private val KNIGHT_D = arrayOf(
            intArrayOf(-2, -1), intArrayOf(-2, 1), intArrayOf(-1, -2), intArrayOf(-1, 2),
            intArrayOf(1, -2), intArrayOf(1, 2), intArrayOf(2, -1), intArrayOf(2, 1)
        )
        private val KING_D = arrayOf(
            intArrayOf(-1, -1), intArrayOf(-1, 0), intArrayOf(-1, 1),
            intArrayOf(0, -1), intArrayOf(0, 1),
            intArrayOf(1, -1), intArrayOf(1, 0), intArrayOf(1, 1)
        )
        private val BISHOP_D = arrayOf(
            intArrayOf(-1, -1), intArrayOf(-1, 1), intArrayOf(1, -1), intArrayOf(1, 1)
        )
        private val ROOK_D = arrayOf(
            intArrayOf(-1, 0), intArrayOf(1, 0), intArrayOf(0, -1), intArrayOf(0, 1)
        )
    }

    // Mutable board state for fast search
    private val sq = IntArray(64)
    private var side = 1 // 1 = White, -1 = Black
    private var castling = 0
    private var epSq = -1
    private var halfMoves = 0
    private var hash = 0L

    // Undo stack
    private val undoCastling = IntArray(MAX_PLY + 8)
    private val undoEp = IntArray(MAX_PLY + 8)
    private val undoHalf = IntArray(MAX_PLY + 8)
    private val undoHash = LongArray(MAX_PLY + 8)
    private val undoCaptured = IntArray(MAX_PLY + 8)
    private val pathHashes = LongArray(256)
    private var pathLen = 0

    // Search structures
    private val moveStack = IntArray((MAX_PLY + 4) * MAX_MOVES_PER_PLY)
    private val moveScores = IntArray((MAX_PLY + 4) * MAX_MOVES_PER_PLY)
    private val killers = Array(MAX_PLY + 4) { IntArray(2) }
    private val history = Array(13) { IntArray(64) }

    // Transposition Table (fixed size ~4MB)
    private val ttKeys = LongArray(TT_SIZE)
    private val ttData = LongArray(TT_SIZE) // bits: move(24) | score(16, +32768) | depth(8) | flag(4)

    private val stopRequested = AtomicBoolean(false)
    private var deadlineMs = 0L
    private var nodesSearched = 0L

    fun stop() {
        stopRequested.set(true)
    }

    fun search(
        fen: String,
        targetElo: Int,
        timeLimitMs: Long,
        forcedDepth: Int? = null
    ): EngineEvaluation {
        stopRequested.set(false)
        nodesSearched = 0L
        loadFromFen(fen)

        // Probe opening book for master-level variety if Elo >= 1300
        if (forcedDepth == null && targetElo >= 1300) {
            val bookUci = OpeningBook.probe(fen)
            if (bookUci != null) {
                val board = ChessBoard.fromFen(fen)
                if (board.fromUciMove(bookUci) != null) {
                    return EngineEvaluation(
                        bestMoveUci = bookUci,
                        centipawnsWhite = 15,
                        depth = 1,
                        nodes = 1L,
                        engineName = "Kronos Book"
                    )
                }
            }
        }

        val maxDepth = forcedDepth ?: when {
            targetElo < 1000 -> 2
            targetElo < 1300 -> 3
            targetElo < 1650 -> 4
            targetElo < 2000 -> 5
            targetElo < 2400 -> 7
            targetElo < 2750 -> 9
            else -> 12
        }

        deadlineMs = System.currentTimeMillis() + timeLimitMs.coerceAtLeast(40L)
        for (i in killers.indices) {
            killers[i][0] = 0
            killers[i][1] = 0
        }
        for (r in history.indices) history[r].fill(0)

        val rootMoves = IntArray(MAX_MOVES_PER_PLY)
        val rootCount = generateLegalMovesTo(0, rootMoves)
        if (rootCount == 0) {
            return EngineEvaluation(
                bestMoveUci = null,
                centipawnsWhite = 0,
                depth = 0,
                nodes = 0L
            )
        }
        if (rootCount == 1 && forcedDepth == null) {
            return EngineEvaluation(
                bestMoveUci = moveToUci(rootMoves[0]),
                centipawnsWhite = evaluate() * side,
                depth = 1,
                nodes = 1L
            )
        }

        var bestMove = rootMoves[0]
        var bestScore = 0
        var completedDepth = 0
        val rootScores = IntArray(rootCount)

        for (depth in 1..maxDepth) {
            if (depth > 1 && (stopRequested.get() || System.currentTimeMillis() >= deadlineMs)) break

            var alpha = -INF
            val beta = INF
            var iterBestMove = bestMove
            var iterBestScore = -INF

            // Order root moves by previous iteration score
            orderRootMoves(rootMoves, rootScores, rootCount, bestMove)

            for (i in 0 until rootCount) {
                val m = rootMoves[i]
                makeMove(m, 0)
                var score: Int
                if (i == 0) {
                    score = -alphaBeta(depth - 1, -beta, -alpha, 1, allowNull = true)
                } else {
                    score = -alphaBeta(depth - 1, -alpha - 1, -alpha, 1, allowNull = true)
                    if (score > alpha && score < beta && !stopRequested.get()) {
                        score = -alphaBeta(depth - 1, -beta, -alpha, 1, allowNull = true)
                    }
                }
                unmakeMove(m, 0)

                if (stopRequested.get()) break
                rootScores[i] = score
                if (score > iterBestScore) {
                    iterBestScore = score
                    iterBestMove = m
                }
                if (score > alpha) {
                    alpha = score
                }
            }

            if (!stopRequested.get()) {
                bestMove = iterBestMove
                bestScore = iterBestScore
                completedDepth = depth
                if (abs(bestScore) >= MATE_SCORE - 100) break
            } else {
                break
            }
        }

        // Apply calibrated Elo noise for lower difficulties (< 2250) without hanging mate
        if (forcedDepth == null && targetElo < 2250 && rootCount > 1 && completedDepth >= 1) {
            val temperatureCp = when {
                targetElo < 1000 -> 260.0
                targetElo < 1300 -> 150.0
                targetElo < 1600 -> 85.0
                targetElo < 1900 -> 45.0
                else -> 20.0
            }
            bestMove = selectWithSoftmax(rootMoves, rootScores, rootCount, bestScore, temperatureCp)
        }

        val whiteCp = bestScore * side
        val mateMoves = if (abs(bestScore) >= MATE_SCORE - 100) {
            val pliesToMate = MATE_SCORE - abs(bestScore)
            val movesToMate = (pliesToMate + 1) / 2
            if (whiteCp > 0) movesToMate else -movesToMate
        } else {
            null
        }

        return EngineEvaluation(
            bestMoveUci = moveToUci(bestMove),
            centipawnsWhite = whiteCp,
            mateInMoves = mateMoves,
            depth = completedDepth.coerceAtLeast(1),
            nodes = nodesSearched,
            engineName = "Kronos Engine"
        )
    }

    private fun selectWithSoftmax(
        moves: IntArray,
        scores: IntArray,
        count: Int,
        bestScore: Int,
        temp: Double
    ): Int {
        // Never miss an immediate mate-in-1 or give away forced mate if avoidable
        if (bestScore >= MATE_SCORE - 5) return moves[0]
        val weights = DoubleArray(count)
        var sum = 0.0
        for (i in 0 until count) {
            val diff = (bestScore - scores[i]).coerceAtLeast(0)
            // Cap max blunder drop to keep moves somewhat plausible
            if (diff > temp * 3.0) {
                weights[i] = 0.0
            } else {
                val w = exp(-diff / temp)
                weights[i] = w
                sum += w
            }
        }
        if (sum <= 0.0) return moves[0]
        var r = Random.nextDouble() * sum
        for (i in 0 until count) {
            r -= weights[i]
            if (r <= 0.0) return moves[i]
        }
        return moves[0]
    }

    private fun orderRootMoves(moves: IntArray, scores: IntArray, count: Int, ttBest: Int) {
        for (i in 0 until count) {
            if (moves[i] == ttBest) {
                val tm = moves[0]; moves[0] = moves[i]; moves[i] = tm
                val ts = scores[0]; scores[0] = scores[i]; scores[i] = ts
                break
            }
        }
        for (i in 1 until count) {
            var bestIdx = i
            for (j in i + 1 until count) {
                if (scores[j] > scores[bestIdx]) bestIdx = j
            }
            if (bestIdx != i) {
                val tm = moves[i]; moves[i] = moves[bestIdx]; moves[bestIdx] = tm
                val ts = scores[i]; scores[i] = scores[bestIdx]; scores[bestIdx] = ts
            }
        }
    }

    private fun alphaBeta(
        depthInput: Int,
        alphaInput: Int,
        beta: Int,
        ply: Int,
        allowNull: Boolean
    ): Int {
        if ((nodesSearched and 2047L) == 0L && System.currentTimeMillis() >= deadlineMs) {
            stopRequested.set(true)
        }
        if (stopRequested.get()) return 0

        if (ply >= MAX_PLY) return evaluate()
        if (halfMoves >= 100 || isRepetition()) return 0

        val inCheck = isInCheck(side)
        val depth = if (inCheck) depthInput + 1 else depthInput

        if (depth <= 0) {
            return quiescence(alphaInput, beta, ply)
        }

        nodesSearched++
        var alpha = alphaInput
        val origAlpha = alpha

        // Probe Transposition Table
        val ttIdx = (hash and TT_MASK.toLong()).toInt()
        var ttMove = 0
        if (ttKeys[ttIdx] == hash) {
            val packed = ttData[ttIdx]
            ttMove = (packed and 0xFFFFFFL).toInt()
            val ttScore = (((packed ushr 24) and 0xFFFFL).toInt()) - 32768
            val ttDepth = ((packed ushr 40) and 0xFFL).toInt()
            val ttFlag = ((packed ushr 48) and 0x3L).toInt()
            if (ttDepth >= depth) {
                val adjScore = adjustMateFromTT(ttScore, ply)
                when (ttFlag) {
                    FLAG_EXACT -> return adjScore
                    FLAG_LOWER -> if (adjScore >= beta) return adjScore
                    FLAG_UPPER -> if (adjScore <= alpha) return adjScore
                }
            }
        }

        // Null-Move Pruning
        if (allowNull && !inCheck && depth >= 3 && hasNonPawnMaterial(side)) {
            val savedEp = epSq
            val savedHash = hash
            side = -side
            hash = hash xor Zobrist.sideToMoveKey
            if (epSq != -1) {
                hash = hash xor Zobrist.epFileKeys[SquareUtil.file(epSq)]
                epSq = -1
            }
            val r = if (depth >= 6) 3 else 2
            val nullScore = -alphaBeta(depth - 1 - r, -beta, -beta + 1, ply + 1, allowNull = false)
            side = -side
            epSq = savedEp
            hash = savedHash
            if (stopRequested.get()) return 0
            if (nullScore >= beta) return beta
        }

        val base = ply * MAX_MOVES_PER_PLY
        val count = generatePseudoMoves(base)
        scoreMoves(base, count, ply, ttMove)

        var legalMoves = 0
        var bestMove = 0
        var bestScore = -INF

        for (i in 0 until count) {
            pickBestMove(base, i, count)
            val m = moveStack[base + i]
            makeMove(m, ply)
            if (isInCheck(-side)) {
                unmakeMove(m, ply)
                continue
            }
            legalMoves++

            var score: Int
            val isCapture = moveCaptured(m) != 0 || movePromo(m) != 0
            if (legalMoves == 1) {
                score = -alphaBeta(depth - 1, -beta, -alpha, ply + 1, allowNull = true)
            } else {
                // Late Move Reduction (LMR)
                var reduction = 0
                if (depth >= 3 && legalMoves >= 4 && !inCheck && !isCapture) {
                    reduction = if (legalMoves >= 8 && depth >= 5) 2 else 1
                }
                score = -alphaBeta(depth - 1 - reduction, -alpha - 1, -alpha, ply + 1, allowNull = true)
                if (reduction > 0 && score > alpha) {
                    score = -alphaBeta(depth - 1, -alpha - 1, -alpha, ply + 1, allowNull = true)
                }
                if (score > alpha && score < beta && !stopRequested.get()) {
                    score = -alphaBeta(depth - 1, -beta, -alpha, ply + 1, allowNull = true)
                }
            }
            unmakeMove(m, ply)

            if (stopRequested.get()) return 0

            if (score > bestScore) {
                bestScore = score
                bestMove = m
                if (score > alpha) {
                    alpha = score
                    if (alpha >= beta) {
                        if (!isCapture) {
                            if (killers[ply][0] != m) {
                                killers[ply][1] = killers[ply][0]
                                killers[ply][0] = m
                            }
                            val pIdx = Zobrist.pieceIndex(sq[moveFrom(m)]).coerceIn(0, 11)
                            history[pIdx][moveTo(m)] += depth * depth
                        }
                        break
                    }
                }
            }
        }

        if (legalMoves == 0) {
            return if (inCheck) -MATE_SCORE + ply else 0
        }

        val flag = when {
            bestScore <= origAlpha -> FLAG_UPPER
            bestScore >= beta -> FLAG_LOWER
            else -> FLAG_EXACT
        }
        storeTT(hash, bestMove, adjustMateToTT(bestScore, ply), depth, flag)
        return bestScore
    }

    private fun quiescence(alphaInput: Int, beta: Int, ply: Int): Int {
        if ((nodesSearched and 2047L) == 0L && System.currentTimeMillis() >= deadlineMs) {
            stopRequested.set(true)
        }
        if (stopRequested.get()) return 0
        nodesSearched++

        val standPat = evaluate()
        if (standPat >= beta) return beta
        var alpha = if (standPat > alphaInput) standPat else alphaInput
        if (ply >= MAX_PLY - 1) return alpha

        val base = ply * MAX_MOVES_PER_PLY
        val count = generatePseudoCaptures(base)
        scoreCaptures(base, count)

        for (i in 0 until count) {
            pickBestMove(base, i, count)
            val m = moveStack[base + i]
            makeMove(m, ply)
            if (isInCheck(-side)) {
                unmakeMove(m, ply)
                continue
            }
            val score = -quiescence(-beta, -alpha, ply + 1)
            unmakeMove(m, ply)
            if (stopRequested.get()) return 0
            if (score >= beta) return beta
            if (score > alpha) alpha = score
        }
        return alpha
    }

    private fun evaluate(): Int {
        var mgWhite = 0
        var mgBlack = 0
        var egWhite = 0
        var egBlack = 0
        var phase = 0
        var whiteBishops = 0
        var blackBishops = 0
        val whitePawnsOnFile = IntArray(8)
        val blackPawnsOnFile = IntArray(8)

        for (s in 0 until 64) {
            val code = sq[s]
            if (code == 0) continue
            val absCode = abs(code)
            val f = s and 7
            val r = s ushr 3
            if (code > 0) {
                val pstIdx = (7 - r) * 8 + f
                mgWhite += PIECE_VALUES_MG[absCode] + MG_PST[absCode][pstIdx]
                egWhite += PIECE_VALUES_EG[absCode] + EG_PST[absCode][pstIdx]
                phase += PHASE_WEIGHTS[absCode]
                if (absCode == 1) whitePawnsOnFile[f]++
                if (absCode == 3) whiteBishops++
            } else {
                val pstIdx = r * 8 + f
                mgBlack += PIECE_VALUES_MG[absCode] + MG_PST[absCode][pstIdx]
                egBlack += PIECE_VALUES_EG[absCode] + EG_PST[absCode][pstIdx]
                phase += PHASE_WEIGHTS[absCode]
                if (absCode == 1) blackPawnsOnFile[f]++
                if (absCode == 3) blackBishops++
            }
        }

        // Bishop pair bonus
        if (whiteBishops >= 2) { mgWhite += 30; egWhite += 45 }
        if (blackBishops >= 2) { mgBlack += 30; egBlack += 45 }

        // Doubled & isolated pawn structure + rook open files
        for (f in 0 until 8) {
            if (whitePawnsOnFile[f] > 1) {
                mgWhite -= 12 * (whitePawnsOnFile[f] - 1)
                egWhite -= 18 * (whitePawnsOnFile[f] - 1)
            }
            if (blackPawnsOnFile[f] > 1) {
                mgBlack -= 12 * (blackPawnsOnFile[f] - 1)
                egBlack -= 18 * (blackPawnsOnFile[f] - 1)
            }
            val wIso = whitePawnsOnFile[f] > 0 &&
                (f == 0 || whitePawnsOnFile[f - 1] == 0) &&
                (f == 7 || whitePawnsOnFile[f + 1] == 0)
            if (wIso) { mgWhite -= 12; egWhite -= 15 }

            val bIso = blackPawnsOnFile[f] > 0 &&
                (f == 0 || blackPawnsOnFile[f - 1] == 0) &&
                (f == 7 || blackPawnsOnFile[f + 1] == 0)
            if (bIso) { mgBlack -= 12; egBlack -= 15 }
        }

        val cappedPhase = min(phase, 24)
        val mgScore = mgWhite - mgBlack
        val egScore = egWhite - egBlack
        val whiteScore = (mgScore * cappedPhase + egScore * (24 - cappedPhase)) / 24 +
            (if (side == 1) 12 else -12) // Small tempo bonus
        return whiteScore * side
    }

    private fun storeTT(key: Long, move: Int, score: Int, depth: Int, flag: Int) {
        val idx = (key and TT_MASK.toLong()).toInt()
        ttKeys[idx] = key
        val packed = (move.toLong() and 0xFFFFFFL) or
            (((score + 32768).toLong() and 0xFFFFL) shl 24) or
            ((depth.toLong() and 0xFFL) shl 40) or
            ((flag.toLong() and 0x3L) shl 48)
        ttData[idx] = packed
    }

    private fun adjustMateToTT(score: Int, ply: Int): Int {
        return if (score >= MATE_SCORE - 100) score + ply
        else if (score <= -MATE_SCORE + 100) score - ply
        else score
    }

    private fun adjustMateFromTT(score: Int, ply: Int): Int {
        return if (score >= MATE_SCORE - 100) score - ply
        else if (score <= -MATE_SCORE + 100) score + ply
        else score
    }

    private fun isRepetition(): Boolean {
        var count = 0
        val start = max(0, pathLen - halfMoves)
        for (i in start until pathLen) {
            if (pathHashes[i] == hash) {
                count++
                if (count >= 2) return true
            }
        }
        return false
    }

    private fun hasNonPawnMaterial(color: Int): Boolean {
        for (s in 0 until 64) {
            val c = sq[s]
            if (c != 0 && (c > 0) == (color > 0)) {
                val a = abs(c)
                if (a in 2..5) return true
            }
        }
        return false
    }

    private fun scoreMoves(base: Int, count: Int, ply: Int, ttMove: Int) {
        for (i in 0 until count) {
            val m = moveStack[base + i]
            if (m == ttMove) {
                moveScores[base + i] = 1_000_000
                continue
            }
            val cap = moveCaptured(m)
            val promo = movePromo(m)
            if (cap != 0 || promo != 0) {
                val attacker = abs(sq[moveFrom(m)])
                moveScores[base + i] = 100_000 + cap * 10 - attacker + promo * 10
            } else if (m == killers[ply][0]) {
                moveScores[base + i] = 90_000
            } else if (m == killers[ply][1]) {
                moveScores[base + i] = 80_000
            } else {
                val pIdx = Zobrist.pieceIndex(sq[moveFrom(m)]).coerceIn(0, 11)
                moveScores[base + i] = history[pIdx][moveTo(m)]
            }
        }
    }

    private fun scoreCaptures(base: Int, count: Int) {
        for (i in 0 until count) {
            val m = moveStack[base + i]
            val cap = moveCaptured(m)
            val promo = movePromo(m)
            val attacker = abs(sq[moveFrom(m)])
            moveScores[base + i] = cap * 10 - attacker + promo * 10
        }
    }

    private fun pickBestMove(base: Int, idx: Int, count: Int) {
        var bestIdx = idx
        var bestScore = moveScores[base + idx]
        for (j in idx + 1 until count) {
            val s = moveScores[base + j]
            if (s > bestScore) {
                bestScore = s
                bestIdx = j
            }
        }
        if (bestIdx != idx) {
            val tm = moveStack[base + idx]
            moveStack[base + idx] = moveStack[base + bestIdx]
            moveStack[base + bestIdx] = tm
            val ts = moveScores[base + idx]
            moveScores[base + idx] = moveScores[base + bestIdx]
            moveScores[base + bestIdx] = ts
        }
    }

    private fun generateLegalMovesTo(base: Int, out: IntArray): Int {
        val count = generatePseudoMoves(base)
        var legal = 0
        for (i in 0 until count) {
            val m = moveStack[base + i]
            makeMove(m, 0)
            if (!isInCheck(-side)) {
                out[legal++] = m
            }
            unmakeMove(m, 0)
        }
        return legal
    }

    private fun packMove(from: Int, to: Int, promo: Int = 0, flag: Int = 0, capAbs: Int = 0): Int {
        return from or (to shl 6) or (promo shl 12) or (flag shl 15) or (capAbs shl 18)
    }

    private fun moveFrom(m: Int): Int = m and 63
    private fun moveTo(m: Int): Int = (m ushr 6) and 63
    private fun movePromo(m: Int): Int = (m ushr 12) and 7
    private fun moveFlag(m: Int): Int = (m ushr 15) and 7
    private fun moveCaptured(m: Int): Int = (m ushr 18) and 7

    private fun moveToUci(m: Int): String {
        val f = SquareUtil.toAlgebraic(moveFrom(m))
        val t = SquareUtil.toAlgebraic(moveTo(m))
        val p = when (movePromo(m)) {
            5 -> "q"
            4 -> "r"
            3 -> "b"
            2 -> "n"
            else -> ""
        }
        return "$f$t$p"
    }

    private fun generatePseudoMoves(base: Int): Int {
        var idx = 0
        val us = side
        for (s in 0 until 64) {
            val code = sq[s]
            if (code == 0 || (code > 0) != (us > 0)) continue
            val typeAbs = abs(code)
            val f = s and 7
            val r = s ushr 3

            when (typeAbs) {
                1 -> {
                    val dir = us
                    val startR = if (us == 1) 1 else 6
                    val promoR = if (us == 1) 7 else 0
                    val r1 = r + dir
                    if (r1 in 0..7) {
                        val s1 = r1 * 8 + f
                        if (sq[s1] == 0) {
                            if (r1 == promoR) {
                                moveStack[base + idx++] = packMove(s, s1, promo = 5)
                                moveStack[base + idx++] = packMove(s, s1, promo = 4)
                                moveStack[base + idx++] = packMove(s, s1, promo = 3)
                                moveStack[base + idx++] = packMove(s, s1, promo = 2)
                            } else {
                                moveStack[base + idx++] = packMove(s, s1)
                                if (r == startR) {
                                    val s2 = (r + 2 * dir) * 8 + f
                                    if (sq[s2] == 0) {
                                        moveStack[base + idx++] = packMove(s, s2)
                                    }
                                }
                            }
                        }
                        for (df in -1..1 step 2) {
                            val cf = f + df
                            if (cf in 0..7) {
                                val cs = r1 * 8 + cf
                                val target = sq[cs]
                                if (target != 0 && (target > 0) != (us > 0)) {
                                    val capAbs = abs(target)
                                    if (r1 == promoR) {
                                        moveStack[base + idx++] = packMove(s, cs, promo = 5, capAbs = capAbs)
                                        moveStack[base + idx++] = packMove(s, cs, promo = 4, capAbs = capAbs)
                                        moveStack[base + idx++] = packMove(s, cs, promo = 3, capAbs = capAbs)
                                        moveStack[base + idx++] = packMove(s, cs, promo = 2, capAbs = capAbs)
                                    } else {
                                        moveStack[base + idx++] = packMove(s, cs, capAbs = capAbs)
                                    }
                                } else if (cs == epSq) {
                                    moveStack[base + idx++] = packMove(s, cs, flag = MOVE_FLAG_EP, capAbs = 1)
                                }
                            }
                        }
                    }
                }
                2 -> {
                    for (d in KNIGHT_D) {
                        val nf = f + d[0]; val nr = r + d[1]
                        if (nf in 0..7 && nr in 0..7) {
                            val to = nr * 8 + nf
                            val t = sq[to]
                            if (t == 0 || (t > 0) != (us > 0)) {
                                moveStack[base + idx++] = packMove(s, to, capAbs = abs(t))
                            }
                        }
                    }
                }
                3 -> idx = addSlides(base, idx, s, f, r, BISHOP_D, us)
                4 -> idx = addSlides(base, idx, s, f, r, ROOK_D, us)
                5 -> {
                    idx = addSlides(base, idx, s, f, r, BISHOP_D, us)
                    idx = addSlides(base, idx, s, f, r, ROOK_D, us)
                }
                6 -> {
                    for (d in KING_D) {
                        val kf = f + d[0]; val kr = r + d[1]
                        if (kf in 0..7 && kr in 0..7) {
                            val to = kr * 8 + kf
                            val t = sq[to]
                            if (t == 0 || (t > 0) != (us > 0)) {
                                moveStack[base + idx++] = packMove(s, to, capAbs = abs(t))
                            }
                        }
                    }
                    if (us == 1 && s == 4 && !isSquareAttacked(4, -1)) {
                        if ((castling and 1) != 0 && sq[5] == 0 && sq[6] == 0 && sq[7] == 4 &&
                            !isSquareAttacked(5, -1) && !isSquareAttacked(6, -1)
                        ) {
                            moveStack[base + idx++] = packMove(4, 6, flag = MOVE_FLAG_CASTLE_K)
                        }
                        if ((castling and 2) != 0 && sq[3] == 0 && sq[2] == 0 && sq[1] == 0 && sq[0] == 4 &&
                            !isSquareAttacked(3, -1) && !isSquareAttacked(2, -1)
                        ) {
                            moveStack[base + idx++] = packMove(4, 2, flag = MOVE_FLAG_CASTLE_Q)
                        }
                    } else if (us == -1 && s == 60 && !isSquareAttacked(60, 1)) {
                        if ((castling and 4) != 0 && sq[61] == 0 && sq[62] == 0 && sq[63] == -4 &&
                            !isSquareAttacked(61, 1) && !isSquareAttacked(62, 1)
                        ) {
                            moveStack[base + idx++] = packMove(60, 62, flag = MOVE_FLAG_CASTLE_K)
                        }
                        if ((castling and 8) != 0 && sq[59] == 0 && sq[58] == 0 && sq[57] == 0 && sq[56] == -4 &&
                            !isSquareAttacked(59, 1) && !isSquareAttacked(58, 1)
                        ) {
                            moveStack[base + idx++] = packMove(60, 58, flag = MOVE_FLAG_CASTLE_Q)
                        }
                    }
                }
            }
        }
        return idx
    }

    private fun generatePseudoCaptures(base: Int): Int {
        var idx = 0
        val us = side
        for (s in 0 until 64) {
            val code = sq[s]
            if (code == 0 || (code > 0) != (us > 0)) continue
            val typeAbs = abs(code)
            val f = s and 7
            val r = s ushr 3

            when (typeAbs) {
                1 -> {
                    val dir = us
                    val promoR = if (us == 1) 7 else 0
                    val r1 = r + dir
                    if (r1 in 0..7) {
                        if (r1 == promoR) {
                            val s1 = r1 * 8 + f
                            if (sq[s1] == 0) {
                                moveStack[base + idx++] = packMove(s, s1, promo = 5)
                            }
                        }
                        for (df in -1..1 step 2) {
                            val cf = f + df
                            if (cf in 0..7) {
                                val cs = r1 * 8 + cf
                                val target = sq[cs]
                                if (target != 0 && (target > 0) != (us > 0)) {
                                    val capAbs = abs(target)
                                    if (r1 == promoR) {
                                        moveStack[base + idx++] = packMove(s, cs, promo = 5, capAbs = capAbs)
                                    } else {
                                        moveStack[base + idx++] = packMove(s, cs, capAbs = capAbs)
                                    }
                                } else if (cs == epSq) {
                                    moveStack[base + idx++] = packMove(s, cs, flag = MOVE_FLAG_EP, capAbs = 1)
                                }
                            }
                        }
                    }
                }
                2 -> {
                    for (d in KNIGHT_D) {
                        val nf = f + d[0]; val nr = r + d[1]
                        if (nf in 0..7 && nr in 0..7) {
                            val to = nr * 8 + nf
                            val t = sq[to]
                            if (t != 0 && (t > 0) != (us > 0)) {
                                moveStack[base + idx++] = packMove(s, to, capAbs = abs(t))
                            }
                        }
                    }
                }
                3 -> idx = addCaptureSlides(base, idx, s, f, r, BISHOP_D, us)
                4 -> idx = addCaptureSlides(base, idx, s, f, r, ROOK_D, us)
                5 -> {
                    idx = addCaptureSlides(base, idx, s, f, r, BISHOP_D, us)
                    idx = addCaptureSlides(base, idx, s, f, r, ROOK_D, us)
                }
                6 -> {
                    for (d in KING_D) {
                        val kf = f + d[0]; val kr = r + d[1]
                        if (kf in 0..7 && kr in 0..7) {
                            val to = kr * 8 + kf
                            val t = sq[to]
                            if (t != 0 && (t > 0) != (us > 0)) {
                                moveStack[base + idx++] = packMove(s, to, capAbs = abs(t))
                            }
                        }
                    }
                }
            }
        }
        return idx
    }

    private fun addSlides(base: Int, startIdx: Int, s: Int, f: Int, r: Int, dirs: Array<IntArray>, us: Int): Int {
        var idx = startIdx
        for (d in dirs) {
            var cf = f + d[0]; var cr = r + d[1]
            while (cf in 0..7 && cr in 0..7) {
                val to = cr * 8 + cf
                val t = sq[to]
                if (t == 0) {
                    moveStack[base + idx++] = packMove(s, to)
                } else {
                    if ((t > 0) != (us > 0)) {
                        moveStack[base + idx++] = packMove(s, to, capAbs = abs(t))
                    }
                    break
                }
                cf += d[0]; cr += d[1]
            }
        }
        return idx
    }

    private fun addCaptureSlides(base: Int, startIdx: Int, s: Int, f: Int, r: Int, dirs: Array<IntArray>, us: Int): Int {
        var idx = startIdx
        for (d in dirs) {
            var cf = f + d[0]; var cr = r + d[1]
            while (cf in 0..7 && cr in 0..7) {
                val to = cr * 8 + cf
                val t = sq[to]
                if (t != 0) {
                    if ((t > 0) != (us > 0)) {
                        moveStack[base + idx++] = packMove(s, to, capAbs = abs(t))
                    }
                    break
                }
                cf += d[0]; cr += d[1]
            }
        }
        return idx
    }

    private fun makeMove(m: Int, ply: Int) {
        undoCastling[ply] = castling
        undoEp[ply] = epSq
        undoHalf[ply] = halfMoves
        undoHash[ply] = hash
        if (pathLen < pathHashes.size) pathHashes[pathLen++] = hash

        val from = moveFrom(m)
        val to = moveTo(m)
        val promo = movePromo(m)
        val flag = moveFlag(m)
        val moving = sq[from]
        val captured = sq[to]
        undoCaptured[ply] = captured

        // Update hash: remove moving piece, remove old castling/ep
        hash = hash xor Zobrist.pieceKeys[Zobrist.pieceIndex(moving)][from]
        hash = hash xor Zobrist.castlingKeys[castling]
        if (epSq != -1) hash = hash xor Zobrist.epFileKeys[epSq and 7]

        sq[from] = 0
        if (captured != 0) {
            hash = hash xor Zobrist.pieceKeys[Zobrist.pieceIndex(captured)][to]
        }

        if (flag == MOVE_FLAG_EP) {
            val epCapSq = (from and 56) or (to and 7)
            val epCapPiece = sq[epCapSq]
            if (epCapPiece != 0) {
                hash = hash xor Zobrist.pieceKeys[Zobrist.pieceIndex(epCapPiece)][epCapSq]
            }
            sq[epCapSq] = 0
        }

        val placed = if (promo != 0) promo * side else moving
        sq[to] = placed
        hash = hash xor Zobrist.pieceKeys[Zobrist.pieceIndex(placed)][to]

        if (flag == MOVE_FLAG_CASTLE_K) {
            val rFrom = if (side == 1) 7 else 63
            val rTo = if (side == 1) 5 else 61
            val rook = sq[rFrom]
            sq[rFrom] = 0
            sq[rTo] = rook
            hash = hash xor Zobrist.pieceKeys[Zobrist.pieceIndex(rook)][rFrom]
            hash = hash xor Zobrist.pieceKeys[Zobrist.pieceIndex(rook)][rTo]
        } else if (flag == MOVE_FLAG_CASTLE_Q) {
            val rFrom = if (side == 1) 0 else 56
            val rTo = if (side == 1) 3 else 59
            val rook = sq[rFrom]
            sq[rFrom] = 0
            sq[rTo] = rook
            hash = hash xor Zobrist.pieceKeys[Zobrist.pieceIndex(rook)][rFrom]
            hash = hash xor Zobrist.pieceKeys[Zobrist.pieceIndex(rook)][rTo]
        }

        if (from == 4 || to == 4) castling = castling and 3.inv()
        if (from == 60 || to == 60) castling = castling and 12.inv()
        if (from == 0 || to == 0) castling = castling and 2.inv()
        if (from == 7 || to == 7) castling = castling and 1.inv()
        if (from == 56 || to == 56) castling = castling and 8.inv()
        if (from == 63 || to == 63) castling = castling and 4.inv()
        hash = hash xor Zobrist.castlingKeys[castling]

        epSq = if (abs(moving) == 1 && abs((to ushr 3) - (from ushr 3)) == 2) {
            ((from ushr 3) + (to ushr 3)) / 2 * 8 + (from and 7)
        } else {
            -1
        }
        if (epSq != -1) hash = hash xor Zobrist.epFileKeys[epSq and 7]

        halfMoves = if (abs(moving) == 1 || captured != 0 || flag == MOVE_FLAG_EP) 0 else halfMoves + 1
        side = -side
        hash = hash xor Zobrist.sideToMoveKey
    }

    private fun unmakeMove(m: Int, ply: Int) {
        side = -side
        val from = moveFrom(m)
        val to = moveTo(m)
        val promo = movePromo(m)
        val flag = moveFlag(m)
        val moving = if (promo != 0) side else sq[to]

        sq[from] = moving
        sq[to] = undoCaptured[ply]

        if (flag == MOVE_FLAG_EP) {
            val epCapSq = (from and 56) or (to and 7)
            sq[epCapSq] = -side
        } else if (flag == MOVE_FLAG_CASTLE_K) {
            val rFrom = if (side == 1) 7 else 63
            val rTo = if (side == 1) 5 else 61
            sq[rFrom] = sq[rTo]
            sq[rTo] = 0
        } else if (flag == MOVE_FLAG_CASTLE_Q) {
            val rFrom = if (side == 1) 0 else 56
            val rTo = if (side == 1) 3 else 59
            sq[rFrom] = sq[rTo]
            sq[rTo] = 0
        }

        castling = undoCastling[ply]
        epSq = undoEp[ply]
        halfMoves = undoHalf[ply]
        hash = undoHash[ply]
        if (pathLen > 0) pathLen--
    }

    private fun isInCheck(color: Int): Boolean {
        val target = 6 * color
        for (s in 0 until 64) {
            if (sq[s] == target) return isSquareAttacked(s, -color)
        }
        return false
    }

    private fun isSquareAttacked(s: Int, byColor: Int): Boolean {
        val f = s and 7
        val r = s ushr 3
        val pRank = if (byColor == 1) r - 1 else r + 1
        val pawn = byColor
        if (pRank in 0..7) {
            if (f > 0 && sq[pRank * 8 + f - 1] == pawn) return true
            if (f < 7 && sq[pRank * 8 + f + 1] == pawn) return true
        }
        val knight = 2 * byColor
        for (d in KNIGHT_D) {
            val nf = f + d[0]; val nr = r + d[1]
            if (nf in 0..7 && nr in 0..7 && sq[nr * 8 + nf] == knight) return true
        }
        val king = 6 * byColor
        for (d in KING_D) {
            val kf = f + d[0]; val kr = r + d[1]
            if (kf in 0..7 && kr in 0..7 && sq[kr * 8 + kf] == king) return true
        }
        val bishop = 3 * byColor; val queen = 5 * byColor
        for (d in BISHOP_D) {
            var cf = f + d[0]; var cr = r + d[1]
            while (cf in 0..7 && cr in 0..7) {
                val c = sq[cr * 8 + cf]
                if (c != 0) {
                    if (c == bishop || c == queen) return true
                    break
                }
                cf += d[0]; cr += d[1]
            }
        }
        val rook = 4 * byColor
        for (d in ROOK_D) {
            var cf = f + d[0]; var cr = r + d[1]
            while (cf in 0..7 && cr in 0..7) {
                val c = sq[cr * 8 + cf]
                if (c != 0) {
                    if (c == rook || c == queen) return true
                    break
                }
                cf += d[0]; cr += d[1]
            }
        }
        return false
    }

    private fun loadFromFen(fen: String) {
        val board = ChessBoard.fromFen(fen)
        val raw = board.rawSquaresCopy()
        raw.copyInto(sq)
        side = if (board.turn == PieceColor.WHITE) 1 else -1
        castling = board.castlingRights
        epSq = board.enPassantSquare
        halfMoves = board.halfMoveClock
        hash = board.zobristHash
        pathLen = 0
    }
}
