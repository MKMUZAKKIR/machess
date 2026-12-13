package com.example.chess.ai

import kotlin.random.Random

/**
 * Compact grandmaster opening book keyed by normalized FEN prefix
 * (`board turn castling ep`) for instant, varied theory responses.
 */
object OpeningBook {

    private val book: Map<String, List<Pair<String, Int>>> = mapOf(
        // Starting position
        "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq -" to listOf(
            "e2e4" to 40, "d2d4" to 35, "c2c4" to 15, "g1f3" to 10
        ),
        // After 1. e4
        "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq -" to listOf(
            "c7c5" to 35, "e7e5" to 35, "e7e6" to 15, "c7c6" to 15
        ),
        // After 1. d4
        "rnbqkbnr/pppppppp/8/8/3P4/8/PPP1PPPP/RNBQKBNR b KQkq -" to listOf(
            "g8f6" to 40, "d7d5" to 40, "e7e6" to 10, "f7f5" to 10
        ),
        // After 1. c4
        "rnbqkbnr/pppppppp/8/8/2P5/8/PP1PPPPP/RNBQKBNR b KQkq -" to listOf(
            "e7e5" to 35, "g8f6" to 35, "c7c5" to 20, "e7e6" to 10
        ),
        // After 1. Nf3
        "rnbqkbnr/pppppppp/8/8/8/5N2/PPPPPPPP/RNBQKB1R b KQkq -" to listOf(
            "d7d5" to 45, "g8f6" to 40, "c7c5" to 15
        ),
        // 1. e4 e5
        "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq -" to listOf(
            "g1f3" to 75, "f1c4" to 15, "b1c3" to 10
        ),
        // 1. e4 e5 2. Nf3
        "rnbqkbnr/pppp1ppp/8/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R b KQkq -" to listOf(
            "b8c6" to 75, "g8f6" to 25
        ),
        // 1. e4 e5 2. Nf3 Nc6
        "r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq -" to listOf(
            "f1b5" to 55, "f1c4" to 35, "d2d4" to 10
        ),
        // Ruy Lopez 3. Bb5
        "r1bqkbnr/pppp1ppp/2n5/1B2p3/4P3/5N2/PPPP1PPP/RNBQK2R b KQkq -" to listOf(
            "a7a6" to 65, "g8f6" to 25, "f8c5" to 10
        ),
        // Italian 3. Bc4
        "r1bqkbnr/pppp1ppp/2n5/4p3/2B1P3/5N2/PPPP1PPP/RNBQK2R b KQkq -" to listOf(
            "f8c5" to 55, "g8f6" to 45
        ),
        // Sicilian 1. e4 c5
        "rnbqkbnr/pp1ppppp/8/2p5/4P3/8/PPPP1PPP/RNBQKBNR w KQkq -" to listOf(
            "g1f3" to 70, "b1c3" to 15, "c2c3" to 15
        ),
        // Sicilian 2. Nf3
        "rnbqkbnr/pp1ppppp/8/2p5/4P3/5N2/PPPP1PPP/RNBQKB1R b KQkq -" to listOf(
            "d7d6" to 45, "b8c6" to 35, "e7e6" to 20
        ),
        // Sicilian 2... d6 3. d4 cxd4 4. Nxd4 Nf6 5. Nc3
        "rnbqkbnr/pp2pppp/3p4/2p5/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq -" to listOf(
            "d2d4" to 80, "f1b5" to 20
        ),
        // French 1. e4 e6
        "rnbqkbnr/pppp1ppp/4p3/8/4P3/8/PPPP1PPP/RNBQKBNR w KQkq -" to listOf(
            "d2d4" to 85, "d2d3" to 15
        ),
        // French 2. d4 d5
        "rnbqkbnr/ppp2ppp/4p3/3p4/3PP3/8/PPP2PPP/RNBQKBNR w KQkq -" to listOf(
            "b1c3" to 50, "b1d2" to 30, "e4e5" to 20
        ),
        // Caro-Kann 1. e4 c6
        "rnbqkbnr/pp1ppppp/2p5/8/4P3/8/PPPP1PPP/RNBQKBNR w KQkq -" to listOf(
            "d2d4" to 85, "b1c3" to 15
        ),
        // Caro-Kann 2. d4 d5
        "rnbqkbnr/pp2pppp/2p5/3p4/3PP3/8/PPP2PPP/RNBQKBNR w KQkq -" to listOf(
            "b1c3" to 45, "e4e5" to 35, "e4d5" to 20
        ),
        // Queen's Gambit 1. d4 d5
        "rnbqkbnr/ppp1pppp/8/3p4/3P4/8/PPP1PPPP/RNBQKBNR w KQkq -" to listOf(
            "c2c4" to 75, "g1f3" to 15, "c1f4" to 10
        ),
        // 1. d4 d5 2. c4
        "rnbqkbnr/ppp1pppp/8/3p4/2PP4/8/PP2PPPP/RNBQKBNR b KQkq -" to listOf(
            "e7e6" to 45, "c7c6" to 35, "d5c4" to 20
        ),
        // 1. d4 Nf6
        "rnbqkb1r/pppppppp/5n2/8/3P4/8/PPP1PPPP/RNBQKBNR w KQkq -" to listOf(
            "c2c4" to 75, "g1f3" to 15, "c1f4" to 10
        ),
        // 1. d4 Nf6 2. c4
        "rnbqkb1r/pppppppp/5n2/8/2PP4/8/PP2PPPP/RNBQKBNR b KQkq -" to listOf(
            "e7e6" to 45, "g7g6" to 40, "c7c5" to 15
        )
    )

    fun probe(fen: String): String? {
        val parts = fen.trim().split(" ")
        if (parts.size < 4) return null
        // Normalize ep square to '-' unless ep capture is relevant (first few plies never have ep)
        val key = "${parts[0]} ${parts[1]} ${parts[2]} -"
        val exactKey = "${parts[0]} ${parts[1]} ${parts[2]} ${parts[3]}"
        val entries = book[exactKey] ?: book[key] ?: return null
        val totalWeight = entries.sumOf { it.second }
        if (totalWeight <= 0) return null
        var roll = Random.nextInt(totalWeight)
        for ((uci, weight) in entries) {
            roll -= weight
            if (roll < 0) return uci
        }
        return entries.first().first
    }
}
