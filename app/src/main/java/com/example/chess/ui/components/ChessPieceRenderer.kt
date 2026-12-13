package com.example.chess.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.chess.model.Piece
import com.example.chess.model.PieceColor
import com.example.chess.model.PieceSet
import com.example.chess.model.PieceType

@Composable
fun ChessPieceIcon(
    piece: Piece,
    pieceSet: PieceSet,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        drawChessPiece(
            piece = piece,
            pieceSet = pieceSet,
            topLeft = Offset.Zero,
            squareSize = size.minDimension
        )
    }
}

fun DrawScope.drawChessPiece(
    piece: Piece,
    pieceSet: PieceSet,
    topLeft: Offset,
    squareSize: Float,
    alpha: Float = 1f
) {
    val isWhite = piece.color == PieceColor.WHITE
    val fill = when (pieceSet) {
        PieceSet.STAUNTON -> if (isWhite) Color(0xFFFDF8EE) else Color(0xFF1E242E)
        PieceSet.NEO -> if (isWhite) Color(0xFFFFFFFF) else Color(0xFF28303D)
        PieceSet.MINIMAL -> if (isWhite) Color(0xFFF3F6FA) else Color(0xFF1A202C)
    }.copy(alpha = alpha)

    val stroke = when (pieceSet) {
        PieceSet.STAUNTON -> if (isWhite) Color(0xFF242933) else Color(0xFFDCE2EC)
        PieceSet.NEO -> if (isWhite) Color(0xFF344054) else Color(0xFFE2E8F0)
        PieceSet.MINIMAL -> if (isWhite) Color(0xFF334155) else Color(0xFFE5A93B)
    }.copy(alpha = alpha)

    val innerAccent = when (pieceSet) {
        PieceSet.STAUNTON -> if (isWhite) Color(0xFF3B4252) else Color(0xFFAAB4C4)
        PieceSet.NEO -> if (isWhite) Color(0xFF64748B) else Color(0xFF94A3B8)
        PieceSet.MINIMAL -> if (isWhite) Color(0xFF475569) else Color(0xFFE5A93B)
    }.copy(alpha = alpha)

    val shadowColor = Color.Black.copy(alpha = 0.25f * alpha)

    fun px(nx: Float): Float = topLeft.x + nx * squareSize
    fun py(ny: Float): Float = topLeft.y + ny * squareSize

    val strokeWidth = (squareSize * when (pieceSet) {
        PieceSet.STAUNTON -> 0.032f
        PieceSet.NEO -> 0.026f
        PieceSet.MINIMAL -> 0.030f
    }).coerceAtLeast(1.2f)

    // Subtle ground shadow under base
    drawOval(
        color = shadowColor,
        topLeft = Offset(px(0.20f), py(0.84f)),
        size = Size(squareSize * 0.60f, squareSize * 0.09f)
    )

    when (piece.type) {
        PieceType.PAWN -> drawPawn(::px, ::py, squareSize, fill, stroke, strokeWidth, pieceSet)
        PieceType.ROOK -> drawRook(::px, ::py, squareSize, fill, stroke, innerAccent, strokeWidth, pieceSet)
        PieceType.KNIGHT -> drawKnight(::px, ::py, squareSize, fill, stroke, innerAccent, strokeWidth, pieceSet)
        PieceType.BISHOP -> drawBishop(::px, ::py, squareSize, fill, stroke, innerAccent, strokeWidth, pieceSet)
        PieceType.QUEEN -> drawQueen(::px, ::py, squareSize, fill, stroke, innerAccent, strokeWidth, pieceSet)
        PieceType.KING -> drawKing(::px, ::py, squareSize, fill, stroke, innerAccent, strokeWidth, pieceSet)
    }
}

private fun DrawScope.drawPawn(
    px: (Float) -> Float,
    py: (Float) -> Float,
    s: Float,
    fill: Color,
    stroke: Color,
    sw: Float,
    pieceSet: PieceSet
) {
    if (pieceSet == PieceSet.MINIMAL) {
        drawCircle(fill, radius = s * 0.145f, center = Offset(px(0.5f), py(0.32f)))
        drawCircle(stroke, radius = s * 0.145f, center = Offset(px(0.5f), py(0.32f)), style = Stroke(sw))
        val body = Path().apply {
            moveTo(px(0.41f), py(0.47f))
            lineTo(px(0.59f), py(0.47f))
            lineTo(px(0.71f), py(0.83f))
            lineTo(px(0.29f), py(0.83f))
            close()
        }
        drawPath(body, fill)
        drawPath(body, stroke, style = Stroke(sw, join = StrokeJoin.Round))
        return
    }

    val body = Path().apply {
        moveTo(px(0.26f), py(0.85f))
        lineTo(px(0.74f), py(0.85f))
        quadraticTo(px(0.72f), py(0.74f), px(0.62f), py(0.71f))
        quadraticTo(px(0.57f), py(0.58f), px(0.56f), py(0.47f))
        lineTo(px(0.62f), py(0.47f))
        lineTo(px(0.57f), py(0.42f))
        lineTo(px(0.43f), py(0.42f))
        lineTo(px(0.38f), py(0.47f))
        lineTo(px(0.44f), py(0.47f))
        quadraticTo(px(0.43f), py(0.58f), px(0.38f), py(0.71f))
        quadraticTo(px(0.28f), py(0.74f), px(0.26f), py(0.85f))
        close()
    }
    drawPath(body, fill)
    drawPath(body, stroke, style = Stroke(sw, join = StrokeJoin.Round))

    val headR = if (pieceSet == PieceSet.NEO) s * 0.155f else s * 0.14f
    drawCircle(fill, radius = headR, center = Offset(px(0.5f), py(0.30f)))
    drawCircle(stroke, radius = headR, center = Offset(px(0.5f), py(0.30f)), style = Stroke(sw))
}

private fun DrawScope.drawRook(
    px: (Float) -> Float,
    py: (Float) -> Float,
    s: Float,
    fill: Color,
    stroke: Color,
    accent: Color,
    sw: Float,
    pieceSet: PieceSet
) {
    if (pieceSet == PieceSet.MINIMAL) {
        val path = Path().apply {
            moveTo(px(0.27f), py(0.84f))
            lineTo(px(0.73f), py(0.84f))
            lineTo(px(0.68f), py(0.40f))
            lineTo(px(0.74f), py(0.40f))
            lineTo(px(0.74f), py(0.22f))
            lineTo(px(0.61f), py(0.22f))
            lineTo(px(0.61f), py(0.31f))
            lineTo(px(0.55f), py(0.31f))
            lineTo(px(0.55f), py(0.22f))
            lineTo(px(0.45f), py(0.22f))
            lineTo(px(0.45f), py(0.31f))
            lineTo(px(0.39f), py(0.31f))
            lineTo(px(0.39f), py(0.22f))
            lineTo(px(0.26f), py(0.22f))
            lineTo(px(0.26f), py(0.40f))
            lineTo(px(0.32f), py(0.40f))
            close()
        }
        drawPath(path, fill)
        drawPath(path, stroke, style = Stroke(sw, join = StrokeJoin.Round))
        return
    }

    val rook = Path().apply {
        moveTo(px(0.22f), py(0.85f))
        lineTo(px(0.78f), py(0.85f))
        lineTo(px(0.74f), py(0.75f))
        lineTo(px(0.66f), py(0.71f))
        lineTo(px(0.64f), py(0.40f))
        lineTo(px(0.72f), py(0.35f))
        lineTo(px(0.72f), py(0.20f))
        lineTo(px(0.61f), py(0.20f))
        lineTo(px(0.61f), py(0.28f))
        lineTo(px(0.55f), py(0.28f))
        lineTo(px(0.55f), py(0.20f))
        lineTo(px(0.45f), py(0.20f))
        lineTo(px(0.45f), py(0.28f))
        lineTo(px(0.39f), py(0.28f))
        lineTo(px(0.39f), py(0.20f))
        lineTo(px(0.28f), py(0.20f))
        lineTo(px(0.28f), py(0.35f))
        lineTo(px(0.36f), py(0.40f))
        lineTo(px(0.34f), py(0.71f))
        lineTo(px(0.26f), py(0.75f))
        close()
    }
    drawPath(rook, fill)
    drawPath(rook, stroke, style = Stroke(sw, join = StrokeJoin.Round))
    drawLine(accent, Offset(px(0.35f), py(0.40f)), Offset(px(0.65f), py(0.40f)), strokeWidth = sw * 0.8f)
    drawLine(accent, Offset(px(0.32f), py(0.72f)), Offset(px(0.68f), py(0.72f)), strokeWidth = sw * 0.8f)
}

private fun DrawScope.drawKnight(
    px: (Float) -> Float,
    py: (Float) -> Float,
    s: Float,
    fill: Color,
    stroke: Color,
    accent: Color,
    sw: Float,
    pieceSet: PieceSet
) {
    if (pieceSet == PieceSet.MINIMAL) {
        val minimal = Path().apply {
            moveTo(px(0.24f), py(0.84f))
            lineTo(px(0.76f), py(0.84f))
            lineTo(px(0.71f), py(0.42f))
            lineTo(px(0.56f), py(0.18f))
            lineTo(px(0.45f), py(0.24f))
            lineTo(px(0.23f), py(0.45f))
            lineTo(px(0.31f), py(0.53f))
            lineTo(px(0.48f), py(0.45f))
            lineTo(px(0.34f), py(0.68f))
            close()
        }
        drawPath(minimal, fill)
        drawPath(minimal, stroke, style = Stroke(sw, join = StrokeJoin.Round))
        return
    }

    val knight = Path().apply {
        moveTo(px(0.23f), py(0.85f))
        lineTo(px(0.77f), py(0.85f))
        lineTo(px(0.74f), py(0.74f))
        quadraticTo(px(0.77f), py(0.42f), px(0.62f), py(0.22f))
        lineTo(px(0.56f), py(0.14f))
        lineTo(px(0.49f), py(0.22f))
        lineTo(px(0.41f), py(0.17f))
        lineTo(px(0.38f), py(0.27f))
        quadraticTo(px(0.25f), py(0.36f), px(0.21f), py(0.50f))
        lineTo(px(0.29f), py(0.56f))
        quadraticTo(px(0.38f), py(0.51f), px(0.46f), py(0.47f))
        quadraticTo(px(0.40f), py(0.61f), px(0.29f), py(0.73f))
        close()
    }
    drawPath(knight, fill)
    drawPath(knight, stroke, style = Stroke(sw, join = StrokeJoin.Round))

    // Eye & mane detail
    drawCircle(accent, radius = s * 0.025f, center = Offset(px(0.39f), py(0.35f)))
    if (pieceSet == PieceSet.STAUNTON) {
        val mane = Path().apply {
            moveTo(px(0.59f), py(0.28f))
            quadraticTo(px(0.68f), py(0.45f), px(0.66f), py(0.70f))
        }
        drawPath(mane, accent, style = Stroke(sw * 0.75f, cap = StrokeCap.Round))
    }
    drawLine(accent, Offset(px(0.27f), py(0.75f)), Offset(px(0.73f), py(0.75f)), strokeWidth = sw * 0.8f)
}

private fun DrawScope.drawBishop(
    px: (Float) -> Float,
    py: (Float) -> Float,
    s: Float,
    fill: Color,
    stroke: Color,
    accent: Color,
    sw: Float,
    pieceSet: PieceSet
) {
    if (pieceSet == PieceSet.MINIMAL) {
        drawCircle(fill, radius = s * 0.055f, center = Offset(px(0.5f), py(0.17f)))
        drawCircle(stroke, radius = s * 0.055f, center = Offset(px(0.5f), py(0.17f)), style = Stroke(sw))
        val path = Path().apply {
            moveTo(px(0.27f), py(0.84f))
            lineTo(px(0.73f), py(0.84f))
            lineTo(px(0.60f), py(0.45f))
            lineTo(px(0.50f), py(0.24f))
            lineTo(px(0.40f), py(0.45f))
            close()
        }
        drawPath(path, fill)
        drawPath(path, stroke, style = Stroke(sw, join = StrokeJoin.Round))
        drawLine(accent, Offset(px(0.45f), py(0.40f)), Offset(px(0.56f), py(0.50f)), strokeWidth = sw)
        return
    }

    val body = Path().apply {
        moveTo(px(0.22f), py(0.85f))
        lineTo(px(0.78f), py(0.85f))
        quadraticTo(px(0.70f), py(0.75f), px(0.60f), py(0.72f))
        quadraticTo(px(0.69f), py(0.52f), px(0.63f), py(0.36f))
        quadraticTo(px(0.56f), py(0.23f), px(0.50f), py(0.21f))
        quadraticTo(px(0.44f), py(0.23f), px(0.37f), py(0.36f))
        quadraticTo(px(0.31f), py(0.52f), px(0.40f), py(0.72f))
        quadraticTo(px(0.30f), py(0.75f), px(0.22f), py(0.85f))
        close()
    }
    drawPath(body, fill)
    drawPath(body, stroke, style = Stroke(sw, join = StrokeJoin.Round))

    // Top finial
    drawCircle(fill, radius = s * 0.055f, center = Offset(px(0.5f), py(0.16f)))
    drawCircle(stroke, radius = s * 0.055f, center = Offset(px(0.5f), py(0.16f)), style = Stroke(sw))

    // Miter slash & cross
    drawLine(accent, Offset(px(0.44f), py(0.36f)), Offset(px(0.56f), py(0.48f)), strokeWidth = sw * 0.9f, cap = StrokeCap.Round)
    drawLine(accent, Offset(px(0.37f), py(0.71f)), Offset(px(0.63f), py(0.71f)), strokeWidth = sw * 0.8f)
}

private fun DrawScope.drawQueen(
    px: (Float) -> Float,
    py: (Float) -> Float,
    s: Float,
    fill: Color,
    stroke: Color,
    accent: Color,
    sw: Float,
    pieceSet: PieceSet
) {
    val crown = Path().apply {
        moveTo(px(0.23f), py(0.85f))
        lineTo(px(0.77f), py(0.85f))
        lineTo(px(0.71f), py(0.72f))
        lineTo(px(0.82f), py(0.32f))
        lineTo(px(0.64f), py(0.52f))
        lineTo(px(0.62f), py(0.24f))
        lineTo(px(0.50f), py(0.48f))
        lineTo(px(0.38f), py(0.24f))
        lineTo(px(0.36f), py(0.52f))
        lineTo(px(0.18f), py(0.32f))
        lineTo(px(0.29f), py(0.72f))
        close()
    }
    drawPath(crown, fill)
    drawPath(crown, stroke, style = Stroke(sw, join = StrokeJoin.Round))

    val tips = listOf(
        Offset(px(0.17f), py(0.29f)),
        Offset(px(0.37f), py(0.21f)),
        Offset(px(0.50f), py(0.19f)),
        Offset(px(0.63f), py(0.21f)),
        Offset(px(0.83f), py(0.29f))
    )
    // Center tip orb when Neo/Staunton
    if (pieceSet != PieceSet.MINIMAL) {
        drawLine(accent, Offset(px(0.29f), py(0.72f)), Offset(px(0.71f), py(0.72f)), strokeWidth = sw * 0.85f)
    }
    for ((idx, pos) in tips.withIndex()) {
        if (idx == 2) continue // middle valley doesn't need floating orb unless drawn at spike
        drawCircle(fill, radius = s * 0.042f, center = pos)
        drawCircle(stroke, radius = s * 0.042f, center = pos, style = Stroke(sw * 0.9f))
    }
}

private fun DrawScope.drawKing(
    px: (Float) -> Float,
    py: (Float) -> Float,
    s: Float,
    fill: Color,
    stroke: Color,
    accent: Color,
    sw: Float,
    pieceSet: PieceSet
) {
    // Cross finial
    drawLine(stroke, Offset(px(0.50f), py(0.11f)), Offset(px(0.50f), py(0.29f)), strokeWidth = sw * 1.45f, cap = StrokeCap.Round)
    drawLine(stroke, Offset(px(0.41f), py(0.18f)), Offset(px(0.59f), py(0.18f)), strokeWidth = sw * 1.45f, cap = StrokeCap.Round)

    if (pieceSet == PieceSet.MINIMAL) {
        val body = Path().apply {
            moveTo(px(0.25f), py(0.84f))
            lineTo(px(0.75f), py(0.84f))
            lineTo(px(0.77f), py(0.44f))
            lineTo(px(0.61f), py(0.32f))
            lineTo(px(0.50f), py(0.38f))
            lineTo(px(0.39f), py(0.32f))
            lineTo(px(0.23f), py(0.44f))
            close()
        }
        drawPath(body, fill)
        drawPath(body, stroke, style = Stroke(sw, join = StrokeJoin.Round))
        return
    }

    val king = Path().apply {
        moveTo(px(0.22f), py(0.85f))
        lineTo(px(0.78f), py(0.85f))
        lineTo(px(0.71f), py(0.71f))
        cubicTo(px(0.86f), py(0.52f), px(0.77f), py(0.31f), px(0.60f), py(0.35f))
        lineTo(px(0.50f), py(0.43f))
        lineTo(px(0.40f), py(0.35f))
        cubicTo(px(0.23f), py(0.31f), px(0.14f), py(0.52f), px(0.29f), py(0.71f))
        close()
    }
    drawPath(king, fill)
    drawPath(king, stroke, style = Stroke(sw, join = StrokeJoin.Round))
    drawLine(accent, Offset(px(0.28f), py(0.71f)), Offset(px(0.72f), py(0.71f)), strokeWidth = sw * 0.85f)
    drawLine(accent, Offset(px(0.50f), py(0.43f)), Offset(px(0.50f), py(0.69f)), strokeWidth = sw * 0.75f)
}
