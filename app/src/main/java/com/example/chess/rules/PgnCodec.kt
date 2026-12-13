package com.example.chess.rules

import com.example.chess.model.GameStatus
import com.example.chess.model.PlayedMove
import com.example.chess.model.TimeControl
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PgnCodec {

    fun exportPgn(
        whiteName: String,
        blackName: String,
        status: GameStatus,
        timeControl: TimeControl,
        moves: List<PlayedMove>,
        initialFen: String = ChessBoard.INITIAL_FEN,
        timestampMs: Long = System.currentTimeMillis()
    ): String {
        val dateStr = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date(timestampMs))
        val sb = StringBuilder()
        sb.append("[Event \"CrownChess Offline Game\"]\n")
        sb.append("[Site \"Mobile Device\"]\n")
        sb.append("[Date \"$dateStr\"]\n")
        sb.append("[Round \"-\"]\n")
        sb.append("[White \"$whiteName\"]\n")
        sb.append("[Black \"$blackName\"]\n")
        sb.append("[Result \"${status.pgnResult}\"]\n")
        sb.append("[TimeControl \"${timeControl.pgnTag}\"]\n")
        if (status.isFinished) {
            sb.append("[Termination \"${status.title} - ${status.subtitle}\"]\n")
        }
        if (initialFen != ChessBoard.INITIAL_FEN) {
            sb.append("[SetUp \"1\"]\n")
            sb.append("[FEN \"$initialFen\"]\n")
        }
        sb.append("\n")

        val moveTokens = mutableListOf<String>()
        for (i in moves.indices) {
            if (i % 2 == 0) {
                val moveNum = (i / 2) + 1
                moveTokens.add("$moveNum. ${moves[i].san}")
            } else {
                moveTokens.add(moves[i].san)
            }
        }
        moveTokens.add(status.pgnResult)

        // Wrap lines around 80 characters per PGN standard
        var lineLen = 0
        for (token in moveTokens) {
            if (lineLen > 0 && lineLen + token.length + 1 > 80) {
                sb.append('\n')
                lineLen = 0
            } else if (lineLen > 0) {
                sb.append(' ')
                lineLen++
            }
            sb.append(token)
            lineLen += token.length
        }
        return sb.toString()
    }
}
