package com.example.chess.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chess.model.BoardTheme
import com.example.chess.model.Move
import com.example.chess.model.Piece
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceSet
import com.example.chess.model.SquareUtil
import com.example.chess.rules.ChessBoard
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

data class BoardThemeColors(
    val lightSquare: Color,
    val darkSquare: Color,
    val lastMoveLight: Color,
    val lastMoveDark: Color,
    val selectedSquare: Color,
    val frameColor: Color,
    val legalDot: Color,
    val captureRing: Color
)

fun BoardTheme.colors(): BoardThemeColors = when (this) {
    BoardTheme.MIDNIGHT_SLATE -> BoardThemeColors(
        lightSquare = Color(0xFF475569),
        darkSquare = Color(0xFF232B3A),
        lastMoveLight = Color(0xFF887236),
        lastMoveDark = Color(0xFF5D4E23),
        selectedSquare = Color(0xFFE5A93B).copy(alpha = 0.55f),
        frameColor = Color(0xFF141A24),
        legalDot = Color(0xFFE5A93B).copy(alpha = 0.55f),
        captureRing = Color(0xFFE5A93B).copy(alpha = 0.72f)
    )
    BoardTheme.TOURNAMENT_GREEN -> BoardThemeColors(
        lightSquare = Color(0xFFEEEED2),
        darkSquare = Color(0xFF769656),
        lastMoveLight = Color(0xFFF6F669).copy(alpha = 0.78f),
        lastMoveDark = Color(0xFFBACA44),
        selectedSquare = Color(0xFFF6F669).copy(alpha = 0.75f),
        frameColor = Color(0xFF1D2919),
        legalDot = Color(0xFF1B2418).copy(alpha = 0.30f),
        captureRing = Color(0xFF1B2418).copy(alpha = 0.38f)
    )
    BoardTheme.CLASSIC_WOOD -> BoardThemeColors(
        lightSquare = Color(0xFFF0D9B5),
        darkSquare = Color(0xFFB58863),
        lastMoveLight = Color(0xFFCDD26A).copy(alpha = 0.8f),
        lastMoveDark = Color(0xFFAAA23A),
        selectedSquare = Color(0xFFE5A93B).copy(alpha = 0.65f),
        frameColor = Color(0xFF362417),
        legalDot = Color(0xFF2B1C11).copy(alpha = 0.28f),
        captureRing = Color(0xFF2B1C11).copy(alpha = 0.36f)
    )
}

@Composable
fun ChessBoardView(
    board: ChessBoard,
    boardTheme: BoardTheme,
    pieceSet: PieceSet,
    flipped: Boolean,
    selectedSquare: Int?,
    legalMovesForSelected: List<Move>,
    lastMove: Move?,
    hintMove: Move?,
    showLegalMoves: Boolean,
    showCoordinates: Boolean,
    interactive: Boolean,
    onSquareTap: (Int) -> Unit,
    onDragMove: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = boardTheme.colors()
    val textMeasurer = rememberTextMeasurer()

    var draggingSquare by remember { mutableStateOf<Int?>(null) }
    var dragPosition by remember { mutableStateOf<Offset?>(null) }

    val checkSquare = remember(board) {
        if (board.isInCheck(board.turn)) board.kingSquare(board.turn) else -1
    }
    val legalTargets = remember(legalMovesForSelected) {
        legalMovesForSelected.associateBy { it.to }
    }

    fun offsetToSquare(pos: Offset, boardSizePx: Float): Int? {
        if (boardSizePx <= 0f) return null
        val sqSize = boardSizePx / 8f
        val col = (pos.x / sqSize).toInt().coerceIn(0, 7)
        val row = (pos.y / sqSize).toInt().coerceIn(0, 7)
        val file = if (flipped) 7 - col else col
        val rank = if (flipped) row else 7 - row
        return SquareUtil.index(file, rank)
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.frameColor)
            .border(1.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
            .padding(3.dp)
            .testTag("chess_board")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(8.dp))
                .pointerInput(flipped, interactive, board) {
                    if (!interactive) return@pointerInput
                    detectTapGestures { offset ->
                        val sq = offsetToSquare(offset, size.width.toFloat())
                        if (sq != null) onSquareTap(sq)
                    }
                }
                .pointerInput(flipped, interactive, board) {
                    if (!interactive) return@pointerInput
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val sq = offsetToSquare(startOffset, size.width.toFloat())
                            val piece = sq?.let { board.pieceAt(it) }
                            if (sq != null && piece != null && piece.color == board.turn) {
                                draggingSquare = sq
                                dragPosition = startOffset
                                onSquareTap(sq)
                            } else {
                                draggingSquare = null
                                dragPosition = null
                            }
                        },
                        onDrag = { change, _ ->
                            if (draggingSquare != null) {
                                change.consume()
                                dragPosition = change.position
                            }
                        },
                        onDragEnd = {
                            val from = draggingSquare
                            val pos = dragPosition
                            draggingSquare = null
                            dragPosition = null
                            if (from != null && pos != null) {
                                val to = offsetToSquare(pos, size.width.toFloat())
                                if (to != null && to != from) {
                                    onDragMove(from, to)
                                }
                            }
                        },
                        onDragCancel = {
                            draggingSquare = null
                            dragPosition = null
                        }
                    )
                }
        ) {
            val sqSize = size.minDimension / 8f

            // 1. Draw squares & highlights
            for (rank in 0..7) {
                for (file in 0..7) {
                    val sq = SquareUtil.index(file, rank)
                    val col = if (flipped) 7 - file else file
                    val row = if (flipped) rank else 7 - rank
                    val topLeft = Offset(col * sqSize, row * sqSize)
                    val isLight = SquareUtil.isLightSquare(sq)
                    val isLastMove = lastMove != null && (lastMove.from == sq || lastMove.to == sq)

                    val squareColor = when {
                        selectedSquare == sq -> palette.selectedSquare
                        isLastMove && isLight -> palette.lastMoveLight
                        isLastMove && !isLight -> palette.lastMoveDark
                        isLight -> palette.lightSquare
                        else -> palette.darkSquare
                    }

                    drawRect(
                        color = squareColor,
                        topLeft = topLeft,
                        size = Size(sqSize + 0.5f, sqSize + 0.5f)
                    )

                    // Check radial crimson glow
                    if (sq == checkSquare) {
                        val center = Offset(topLeft.x + sqSize / 2f, topLeft.y + sqSize / 2f)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFFEF4444).copy(alpha = 0.85f),
                                    Color(0xFFEF4444).copy(alpha = 0.25f),
                                    Color.Transparent
                                ),
                                center = center,
                                radius = sqSize * 0.65f
                            ),
                            center = center,
                            radius = sqSize * 0.65f
                        )
                    }

                    // Coordinates on outer left file and bottom rank
                    if (showCoordinates) {
                        val coordColor = if (isLight) palette.darkSquare else palette.lightSquare
                        if (col == 0) {
                            drawCoordText(
                                textMeasurer = textMeasurer,
                                text = ('1' + rank).toString(),
                                color = coordColor,
                                topLeft = Offset(topLeft.x + sqSize * 0.07f, topLeft.y + sqSize * 0.05f),
                                fontSizePx = sqSize * 0.20f
                            )
                        }
                        if (row == 7) {
                            drawCoordText(
                                textMeasurer = textMeasurer,
                                text = ('a' + file).toString(),
                                color = coordColor,
                                topLeft = Offset(topLeft.x + sqSize * 0.77f, topLeft.y + sqSize * 0.72f),
                                fontSizePx = sqSize * 0.20f
                            )
                        }
                    }
                }
            }

            // 2. Draw static pieces (skip currently dragged piece)
            for (sq in 0..63) {
                if (sq == draggingSquare) continue
                val piece = board.pieceAt(sq) ?: continue
                val file = SquareUtil.file(sq)
                val rank = SquareUtil.rank(sq)
                val col = if (flipped) 7 - file else file
                val row = if (flipped) rank else 7 - rank
                drawChessPiece(
                    piece = piece,
                    pieceSet = pieceSet,
                    topLeft = Offset(col * sqSize, row * sqSize),
                    squareSize = sqSize
                )
            }

            // 3. Draw legal move indicators
            if (showLegalMoves && selectedSquare != null) {
                for ((targetSq, _) in legalTargets) {
                    val file = SquareUtil.file(targetSq)
                    val rank = SquareUtil.rank(targetSq)
                    val col = if (flipped) 7 - file else file
                    val row = if (flipped) rank else 7 - rank
                    val center = Offset((col + 0.5f) * sqSize, (row + 0.5f) * sqSize)
                    val hasEnemyPiece = board.pieceAt(targetSq) != null
                    if (hasEnemyPiece) {
                        drawCircle(
                            color = palette.captureRing,
                            radius = sqSize * 0.43f,
                            center = center,
                            style = Stroke(width = sqSize * 0.09f)
                        )
                    } else {
                        drawCircle(
                            color = palette.legalDot,
                            radius = sqSize * 0.16f,
                            center = center
                        )
                    }
                }
            }

            // 4. Draw hint arrow if requested
            if (hintMove != null) {
                drawArrowBetweenSquares(
                    fromSq = hintMove.from,
                    toSq = hintMove.to,
                    flipped = flipped,
                    sqSize = sqSize,
                    color = Color(0xFF4ADE80).copy(alpha = 0.85f)
                )
            }

            // 5. Draw floating dragged piece slightly lifted above finger
            val dragSq = draggingSquare
            val dragPos = dragPosition
            if (dragSq != null && dragPos != null) {
                val draggedPiece: Piece? = board.pieceAt(dragSq)
                if (draggedPiece != null) {
                    val liftedSize = sqSize * 1.18f
                    val drawOrigin = Offset(
                        x = dragPos.x - liftedSize / 2f,
                        y = dragPos.y - liftedSize * 0.72f
                    )
                    drawChessPiece(
                        piece = draggedPiece,
                        pieceSet = pieceSet,
                        topLeft = drawOrigin,
                        squareSize = liftedSize,
                        alpha = 0.95f
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawCoordText(
    textMeasurer: TextMeasurer,
    text: String,
    color: Color,
    topLeft: Offset,
    fontSizePx: Float
) {
    val style = TextStyle(
        color = color.copy(alpha = 0.9f),
        fontSize = (fontSizePx / density).sp,
        fontWeight = FontWeight.Bold,
        fontFamily = JetBrainsMonoFontFamily
    )
    drawText(textMeasurer = textMeasurer, text = text, topLeft = topLeft, style = style)
}

private fun DrawScope.drawArrowBetweenSquares(
    fromSq: Int,
    toSq: Int,
    flipped: Boolean,
    sqSize: Float,
    color: Color
) {
    fun sqCenter(sq: Int): Offset {
        val f = SquareUtil.file(sq)
        val r = SquareUtil.rank(sq)
        val col = if (flipped) 7 - f else f
        val row = if (flipped) r else 7 - r
        return Offset((col + 0.5f) * sqSize, (row + 0.5f) * sqSize)
    }

    val start = sqCenter(fromSq)
    val end = sqCenter(toSq)
    val angle = atan2(end.y - start.y, end.x - start.x)
    val headLen = sqSize * 0.34f
    val shaftEnd = Offset(
        end.x - cos(angle) * (headLen * 0.6f),
        end.y - sin(angle) * (headLen * 0.6f)
    )

    drawLine(
        color = color,
        start = start,
        end = shaftEnd,
        strokeWidth = sqSize * 0.14f,
        cap = StrokeCap.Round
    )

    val p1 = Offset(
        end.x - headLen * cos(angle - 0.52f),
        end.y - headLen * sin(angle - 0.52f)
    )
    val p2 = Offset(
        end.x - headLen * cos(angle + 0.52f),
        end.y - headLen * sin(angle + 0.52f)
    )
    val head = Path().apply {
        moveTo(end.x, end.y)
        lineTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        close()
    }
    drawPath(head, color)
}

@Composable
fun EvaluationBar(
    evalCpWhite: Int,
    mateInMoves: Int?,
    flipped: Boolean,
    modifier: Modifier = Modifier
) {
    val targetWhiteFraction = remember(evalCpWhite, mateInMoves) {
        when {
            mateInMoves != null -> if (mateInMoves > 0) 0.98f else 0.02f
            else -> {
                val pawns = evalCpWhite / 100.0
                (0.5 + 0.46 * tanh(pawns / 3.8)).toFloat().coerceIn(0.04f, 0.96f)
            }
        }
    }
    val whiteFraction by animateFloatAsState(
        targetValue = targetWhiteFraction,
        animationSpec = tween(durationMillis = 360),
        label = "eval_bar_anim"
    )

    val labelText = remember(evalCpWhite, mateInMoves) {
        when {
            mateInMoves != null -> "M${kotlin.math.abs(mateInMoves)}"
            else -> {
                val pawns = kotlin.math.abs(evalCpWhite) / 100.0
                if (pawns >= 10.0) String.format(java.util.Locale.US, "%.0f", pawns)
                else String.format(java.util.Locale.US, "%.1f", pawns)
            }
        }
    }

    val whiteLeading = (mateInMoves != null && mateInMoves > 0) || (mateInMoves == null && evalCpWhite >= 0)

    Column(
        modifier = modifier
            .width(22.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .background(Color(0xFF1A202C))
    ) {
        val topFraction = if (flipped) whiteFraction else 1f - whiteFraction
        val topColor = if (flipped) Color(0xFFF1F5F9) else Color(0xFF1A202C)
        val bottomColor = if (flipped) Color(0xFF1A202C) else Color(0xFFF1F5F9)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(topFraction.coerceAtLeast(0.02f))
                .background(topColor),
            contentAlignment = Alignment.TopCenter
        ) {
            if ((flipped && whiteLeading) || (!flipped && !whiteLeading)) {
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = if (topColor == Color(0xFFF1F5F9)) Color(0xFF0F172A) else Color(0xFFF8FAFC),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight((1f - topFraction).coerceAtLeast(0.02f))
                .background(bottomColor),
            contentAlignment = Alignment.BottomCenter
        ) {
            if ((flipped && !whiteLeading) || (!flipped && whiteLeading)) {
                Text(
                    text = labelText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                    color = if (bottomColor == Color(0xFFF1F5F9)) Color(0xFF0F172A) else Color(0xFFF8FAFC),
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
    }
}
