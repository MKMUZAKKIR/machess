package com.example.chess.ai

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlin.math.roundToInt

data class EngineEvaluation(
    val bestMoveUci: String?,
    val ponderUci: String? = null,
    val centipawnsWhite: Int = 0,
    val mateInMoves: Int? = null,
    val depth: Int = 0,
    val nodes: Long = 0L,
    val engineName: String = "Kronos NN-Eval"
)

interface ChessEngineBridge {
    val engineLabel: String
    val isNativeStockfishAvailable: Boolean

    suspend fun findBestMove(
        fen: String,
        moveHistoryUci: List<String>,
        targetElo: Int,
        moveTimeMs: Long? = null
    ): EngineEvaluation

    suspend fun evaluatePosition(fen: String, depthLimit: Int = 7): EngineEvaluation

    fun stopSearch()
}

/**
 * Hybrid UCI Engine Bridge running completely offline on a background thread.
 *
 * Automatically detects if a native Stockfish binary (`libstockfish.so`) is bundled
 * in `jniLibs/<abi>/`. If present, communicates via standard UCI over stdin/stdout with
 * `UCI_LimitStrength` and `UCI_Elo` (800..3190). Otherwise, uses the built-in
 * high-speed Kronos Bitboard Alpha-Beta engine running on Dispatchers.Default.
 */
class HybridUciEngineBridge(private val context: Context) : ChessEngineBridge {

    private val kronosEngine = KronosBitboardEngine()
    private val searchMutex = Mutex()
    private var nativeProcess: Process? = null
    private var nativeWriter: BufferedWriter? = null
    private var nativeReader: BufferedReader? = null

    private val stockfishBinary: File? by lazy {
        val libDir = File(context.applicationInfo.nativeLibraryDir)
        val candidate = File(libDir, "libstockfish.so")
        if (candidate.exists() && candidate.canExecute()) candidate else null
    }

    override val isNativeStockfishAvailable: Boolean
        get() = stockfishBinary != null

    override val engineLabel: String
        get() = if (isNativeStockfishAvailable) "Stockfish NNUE (UCI)" else "Kronos Engine (Offline)"

    override suspend fun findBestMove(
        fen: String,
        moveHistoryUci: List<String>,
        targetElo: Int,
        moveTimeMs: Long?
    ): EngineEvaluation = searchMutex.withLock {
        val native = stockfishBinary
        if (native != null) {
            try {
                return@withLock runNativeUciSearch(
                    binary = native,
                    fen = fen,
                    targetElo = targetElo,
                    moveTimeMs = moveTimeMs ?: defaultMoveTimeForElo(targetElo)
                )
            } catch (e: Exception) {
                Log.w("HybridUciEngineBridge", "Native Stockfish fallback to Kronos", e)
            }
        }
        return@withLock withContext(Dispatchers.Default) {
            kronosEngine.search(
                fen = fen,
                targetElo = targetElo,
                timeLimitMs = moveTimeMs ?: defaultMoveTimeForElo(targetElo)
            )
        }
    }

    override suspend fun evaluatePosition(fen: String, depthLimit: Int): EngineEvaluation =
        searchMutex.withLock {
            val native = stockfishBinary
            if (native != null) {
                try {
                    return@withLock runNativeUciSearch(
                        binary = native,
                        fen = fen,
                        targetElo = 3000,
                        moveTimeMs = 260L,
                        fixedDepth = depthLimit
                    )
                } catch (_: Exception) {
                }
            }
            return@withLock withContext(Dispatchers.Default) {
                kronosEngine.search(
                    fen = fen,
                    targetElo = 3000,
                    timeLimitMs = 240L,
                    forcedDepth = depthLimit
                )
            }
        }

    override fun stopSearch() {
        kronosEngine.stop()
        try {
            nativeWriter?.apply {
                write("stop\n")
                flush()
            }
        } catch (_: Exception) {
        }
    }

    private suspend fun runNativeUciSearch(
        binary: File,
        fen: String,
        targetElo: Int,
        moveTimeMs: Long,
        fixedDepth: Int? = null
    ): EngineEvaluation = withContext(Dispatchers.IO) {
        ensureNativeProcess(binary)
        val writer = nativeWriter ?: error("Native writer unavailable")
        val reader = nativeReader ?: error("Native reader unavailable")

        val clampedElo = targetElo.coerceIn(800, 3190)
        val skillLevel = (((clampedElo - 800) / 2200.0) * 20.0).roundToInt().coerceIn(0, 20)

        writer.write("setoption name UCI_LimitStrength value ${clampedElo < 3000}\n")
        if (clampedElo < 3000) {
            writer.write("setoption name UCI_Elo value ${clampedElo.coerceAtLeast(1320)}\n")
        }
        writer.write("setoption name Skill Level value $skillLevel\n")
        writer.write("position fen $fen\n")
        if (fixedDepth != null) {
            writer.write("go depth $fixedDepth movetime $moveTimeMs\n")
        } else {
            writer.write("go movetime $moveTimeMs\n")
        }
        writer.flush()

        val sideIsBlack = fen.split(" ").getOrNull(1) == "b"
        var lastCp = 0
        var lastMate: Int? = null
        var lastDepth = 0
        var lastNodes = 0L
        var bestMove: String? = null
        var ponderMove: String? = null

        while (true) {
            val line = reader.readLine() ?: break
            if (line.startsWith("info ")) {
                val tokens = line.split(" ")
                var idx = 1
                while (idx < tokens.size) {
                    when (tokens[idx]) {
                        "depth" -> lastDepth = tokens.getOrNull(idx + 1)?.toIntOrNull() ?: lastDepth
                        "nodes" -> lastNodes = tokens.getOrNull(idx + 1)?.toLongOrNull() ?: lastNodes
                        "score" -> {
                            val kind = tokens.getOrNull(idx + 1)
                            val value = tokens.getOrNull(idx + 2)?.toIntOrNull()
                            if (kind == "cp" && value != null) {
                                lastCp = if (sideIsBlack) -value else value
                                lastMate = null
                            } else if (kind == "mate" && value != null) {
                                lastMate = if (sideIsBlack) -value else value
                                lastCp = if (lastMate > 0) 30000 else -30000
                            }
                        }
                    }
                    idx++
                }
            } else if (line.startsWith("bestmove ")) {
                val parts = line.split(" ")
                bestMove = parts.getOrNull(1)?.takeIf { it != "(none)" }
                val ponderIdx = parts.indexOf("ponder")
                if (ponderIdx != -1) {
                    ponderMove = parts.getOrNull(ponderIdx + 1)
                }
                break
            }
        }

        EngineEvaluation(
            bestMoveUci = bestMove,
            ponderUci = ponderMove,
            centipawnsWhite = lastCp,
            mateInMoves = lastMate,
            depth = lastDepth,
            nodes = lastNodes,
            engineName = "Stockfish NNUE"
        )
    }

    private fun ensureNativeProcess(binary: File) {
        if (nativeProcess?.isAlive == true) return
        val proc = ProcessBuilder(binary.absolutePath)
            .redirectErrorStream(true)
            .start()
        val writer = BufferedWriter(OutputStreamWriter(proc.outputStream))
        val reader = BufferedReader(InputStreamReader(proc.inputStream))
        writer.write("uci\n")
        writer.flush()
        while (true) {
            val line = reader.readLine() ?: break
            if (line == "uciok") break
        }
        writer.write("isready\n")
        writer.flush()
        while (true) {
            val line = reader.readLine() ?: break
            if (line == "readyok") break
        }
        nativeProcess = proc
        nativeWriter = writer
        nativeReader = reader
    }

    private fun defaultMoveTimeForElo(elo: Int): Long = when {
        elo < 1100 -> 140L
        elo < 1500 -> 260L
        elo < 1900 -> 450L
        elo < 2300 -> 750L
        elo < 2700 -> 1100L
        else -> 1500L
    }
}
