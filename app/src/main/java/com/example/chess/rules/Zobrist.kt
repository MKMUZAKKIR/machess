package com.example.chess.rules

/**
 * Deterministic Zobrist hashing tables for fast position deduplication,
 * threefold repetition detection, and engine transposition table lookup.
 */
object Zobrist {
    // 12 piece indices: 0..5 = White P,N,B,R,Q,K; 6..11 = Black P,N,B,R,Q,K
    val pieceKeys = Array(12) { LongArray(64) }
    val castlingKeys = LongArray(16)
    val epFileKeys = LongArray(8)
    val sideToMoveKey: Long

    init {
        var seed = 0x9E3779B97F4A7C15UL.toLong()
        fun nextLong(): Long {
            seed += 0x9E3779B97F4A7C15UL.toLong()
            var z = seed
            z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9UL.toLong()
            z = (z xor (z ushr 27)) * 0x94D049BB133111EBUL.toLong()
            return z xor (z ushr 31)
        }

        for (p in 0 until 12) {
            for (sq in 0 until 64) {
                pieceKeys[p][sq] = nextLong()
            }
        }
        for (c in 0 until 16) {
            castlingKeys[c] = nextLong()
        }
        for (f in 0 until 8) {
            epFileKeys[f] = nextLong()
        }
        sideToMoveKey = nextLong()
    }

    fun pieceIndex(encodedPiece: Int): Int {
        return if (encodedPiece > 0) encodedPiece - 1 else 5 + (-encodedPiece)
    }
}
