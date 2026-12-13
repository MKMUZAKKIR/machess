package com.example.chess.model

enum class PieceColor {
    WHITE,
    BLACK;

    fun opponent(): PieceColor = if (this == WHITE) BLACK else WHITE
}

enum class PieceType(
    val value: Int,
    val sanLetter: String,
    val fenCharUpper: Char
) {
    PAWN(1, "", 'P'),
    KNIGHT(3, "N", 'N'),
    BISHOP(3, "B", 'B'),
    ROOK(5, "R", 'R'),
    QUEEN(9, "Q", 'Q'),
    KING(0, "K", 'K');

    fun fenChar(color: PieceColor): Char =
        if (color == PieceColor.WHITE) fenCharUpper else fenCharUpper.lowercaseChar()
}

data class Piece(
    val color: PieceColor,
    val type: PieceType
) {
    fun encode(): Int {
        val base = when (type) {
            PieceType.PAWN -> 1
            PieceType.KNIGHT -> 2
            PieceType.BISHOP -> 3
            PieceType.ROOK -> 4
            PieceType.QUEEN -> 5
            PieceType.KING -> 6
        }
        return if (color == PieceColor.WHITE) base else -base
    }

    companion object {
        fun decode(code: Int): Piece? {
            if (code == 0) return null
            val color = if (code > 0) PieceColor.WHITE else PieceColor.BLACK
            val type = when (kotlin.math.abs(code)) {
                1 -> PieceType.PAWN
                2 -> PieceType.KNIGHT
                3 -> PieceType.BISHOP
                4 -> PieceType.ROOK
                5 -> PieceType.QUEEN
                6 -> PieceType.KING
                else -> return null
            }
            return Piece(color, type)
        }
    }
}

object SquareUtil {
    fun index(file: Int, rank: Int): Int = rank * 8 + file
    fun file(sq: Int): Int = sq and 7
    fun rank(sq: Int): Int = sq ushr 3

    fun toAlgebraic(sq: Int): String {
        if (sq !in 0..63) return "-"
        val f = ('a' + file(sq))
        val r = ('1' + rank(sq))
        return "$f$r"
    }

    fun fromAlgebraic(str: String): Int {
        if (str.length != 2) return -1
        val f = str[0] - 'a'
        val r = str[1] - '1'
        if (f !in 0..7 || r !in 0..7) return -1
        return index(f, r)
    }

    fun isLightSquare(sq: Int): Boolean = ((file(sq) + rank(sq)) and 1) == 1
}

data class Move(
    val from: Int,
    val to: Int,
    val promotion: PieceType? = null,
    val isCastleKingSide: Boolean = false,
    val isCastleQueenSide: Boolean = false,
    val isEnPassant: Boolean = false,
    val capturedPiece: Piece? = null
) {
    fun toUci(): String {
        val promo = when (promotion) {
            PieceType.QUEEN -> "q"
            PieceType.ROOK -> "r"
            PieceType.BISHOP -> "b"
            PieceType.KNIGHT -> "n"
            else -> ""
        }
        return "${SquareUtil.toAlgebraic(from)}${SquareUtil.toAlgebraic(to)}$promo"
    }
}

data class PlayedMove(
    val move: Move,
    val san: String,
    val fenAfter: String,
    val evalCp: Int? = null,
    val mateIn: Int? = null,
    val whiteTimeMsAfter: Long = 0L,
    val blackTimeMsAfter: Long = 0L
)

enum class GameMode(val label: String) {
    VS_COMPUTER("vs. Computer"),
    PASS_AND_PLAY("Pass & Play")
}

enum class SideChoice(val label: String) {
    WHITE("White"),
    RANDOM("Random"),
    BLACK("Black")
}

enum class TimeControl(
    val label: String,
    val category: String,
    val initialMs: Long,
    val incrementMs: Long,
    val pgnTag: String
) {
    BULLET_1_0("1 min", "Bullet", 60_000L, 0L, "60"),
    BULLET_1_1("1 | 1", "Bullet", 60_000L, 1_000L, "60+1"),
    BLITZ_3_0("3 min", "Blitz", 180_000L, 0L, "180"),
    BLITZ_3_2("3 | 2", "Blitz", 180_000L, 2_000L, "180+2"),
    BLITZ_5_0("5 min", "Blitz", 300_000L, 0L, "300"),
    RAPID_10_0("10 min", "Rapid", 600_000L, 0L, "600"),
    RAPID_15_10("15 | 10", "Rapid", 900_000L, 10_000L, "900+10"),
    UNLIMITED("Unlimited", "Unlimited", 0L, 0L, "-");

    val isTimed: Boolean get() = initialMs > 0L
}

enum class GameStatus(
    val isFinished: Boolean,
    val pgnResult: String,
    val title: String,
    val subtitle: String
) {
    IN_PROGRESS(false, "*", "Game in Progress", ""),
    CHECKMATE_WHITE_WINS(true, "1-0", "White Wins", "Checkmate"),
    CHECKMATE_BLACK_WINS(true, "0-1", "Black Wins", "Checkmate"),
    TIMEOUT_WHITE_WINS(true, "1-0", "White Wins", "On Time"),
    TIMEOUT_BLACK_WINS(true, "0-1", "Black Wins", "On Time"),
    RESIGNED_WHITE_WINS(true, "1-0", "White Wins", "Black Resigned"),
    RESIGNED_BLACK_WINS(true, "0-1", "Black Wins", "White Resigned"),
    STALEMATE(true, "1/2-1/2", "Draw", "Stalemate"),
    DRAW_THREEFOLD(true, "1/2-1/2", "Draw", "Threefold Repetition"),
    DRAW_FIFTY_MOVE(true, "1/2-1/2", "Draw", "50-Move Rule"),
    DRAW_INSUFFICIENT_MATERIAL(true, "1/2-1/2", "Draw", "Insufficient Material"),
    DRAW_AGREEMENT(true, "1/2-1/2", "Draw", "By Agreement")
}

enum class BoardTheme(val displayName: String) {
    MIDNIGHT_SLATE("Midnight Slate"),
    TOURNAMENT_GREEN("Tournament Green"),
    CLASSIC_WOOD("Classic Wood")
}

enum class PieceSet(val displayName: String) {
    STAUNTON("Staunton"),
    NEO("Neo"),
    MINIMAL("Minimal")
}

data class MaterialSummary(
    val capturedByWhite: List<PieceType>,
    val capturedByBlack: List<PieceType>,
    val whiteAdvantage: Int
)
