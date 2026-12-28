package com.whiskeydistiller

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal enum class Artwork(val tint: Color, val caption: String) {
    DISTILLERY(Color(0xFF3C6153), "CRAFTED WITH PATIENCE"),
    STILL(Color(0xFF98633F), "A NEW BEGINNING"),
    SAVE(Color(0xFF62644B), "YOUR DISTILLERY JOURNAL"),
    WAREHOUSE(Color(0xFF6B5944), "ROOM TO MATURE"),
    BATCH(Color(0xFF8A5031), "FROM BARREL TO BOTTLE"),
    EVENTS(Color(0xFF5C6650), "THE STORY SO FAR"),
    FINANCIALS(Color(0xFF725C3C), "KEEPING THE BOOKS"),
    SETTINGS(Color(0xFF565C58), "MAKE YOURSELF AT HOME"),
}

@Composable
internal fun ScreenBackground(artwork: Artwork) {
    val tint = artwork.tint
    Canvas(Modifier.fillMaxSize()) {
        val unit = size.width * 0.6f
        repeat(5) { row ->
            repeat(3) { column ->
                withTransform({
                    translate(column * unit - unit * 0.55f + (row % 2) * unit * 0.5f, row * unit - unit * 0.25f)
                    scale(unit / 100f, unit / 100f, Offset.Zero)
                }) {
                    drawMotif(artwork, tint.copy(alpha = 0.045f))
                }
            }
        }
    }
}

@Composable
internal fun ScreenBanner(title: String, artwork: Artwork) {
    Box(
        Modifier.fillMaxWidth().height(116.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(artwork.tint, Color(0xFF251E1A)))),
    ) {
        ArtworkIcon(artwork, Modifier.align(Alignment.CenterEnd).padding(end = 22.dp).size(80.dp), Color(0xFFFFD49B).copy(alpha = 0.85f))
        androidx.compose.foundation.layout.Column(Modifier.align(Alignment.CenterStart).padding(start = 20.dp, end = 110.dp)) {
            Text(artwork.caption, color = Color(0xFFFFD49B), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun ArtworkIcon(artwork: Artwork, modifier: Modifier, color: Color) {
    Canvas(modifier) {
        withTransform({ scale(size.width / 100f, size.height / 100f, Offset.Zero) }) {
            drawMotif(artwork, color)
        }
    }
}

private fun DrawScope.drawMotif(artwork: Artwork, color: Color) {
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
        drawLine(color, Offset(x1, y1), Offset(x2, y2), strokeWidth = 5f)
    }
    fun box(x: Float, y: Float, w: Float, h: Float) {
        drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(5f), style = Stroke(5f))
    }
    when (artwork) {
        Artwork.WAREHOUSE, Artwork.DISTILLERY -> {
            val roof = Path().apply { moveTo(10f, 43f); lineTo(50f, 12f); lineTo(90f, 43f) }
            drawPath(roof, color, style = Stroke(5f))
            box(19f, 42f, 62f, 44f)
            box(38f, 58f, 24f, 28f)
            line(50f, 58f, 50f, 86f)
            if (artwork == Artwork.DISTILLERY) {
                line(68f, 25f, 68f, 12f)
                line(68f, 12f, 78f, 12f)
            }
        }
        Artwork.BATCH -> {
            box(23f, 12f, 54f, 76f)
            line(24f, 30f, 76f, 30f)
            line(24f, 70f, 76f, 70f)
            line(40f, 15f, 40f, 85f)
            line(60f, 15f, 60f, 85f)
        }
        Artwork.STILL -> {
            box(27f, 42f, 46f, 38f)
            val neck = Path().apply { moveTo(30f, 42f); lineTo(39f, 27f); lineTo(42f, 13f); lineTo(58f, 13f); lineTo(61f, 27f); lineTo(70f, 42f) }
            drawPath(neck, color, style = Stroke(5f))
            line(58f, 16f, 83f, 16f)
            line(83f, 16f, 83f, 42f)
        }
        Artwork.FINANCIALS -> {
            drawCircle(color, 35f, Offset(50f, 50f), style = Stroke(5f))
            line(50f, 23f, 50f, 77f)
            val dollar = Path().apply { moveTo(65f, 35f); cubicTo(30f, 22f, 30f, 49f, 50f, 49f); cubicTo(70f, 49f, 70f, 75f, 35f, 65f) }
            drawPath(dollar, color, style = Stroke(5f))
        }
        Artwork.EVENTS, Artwork.SAVE -> {
            box(22f, 12f, 58f, 76f)
            line(34f, 32f, 68f, 32f)
            line(34f, 46f, 68f, 46f)
            line(34f, 60f, 59f, 60f)
            if (artwork == Artwork.SAVE) line(34f, 73f, 52f, 73f)
        }
        Artwork.SETTINGS -> {
            drawCircle(color, 30f, Offset(50f, 50f), style = Stroke(5f))
            drawCircle(color, 10f, Offset(50f, 50f), style = Stroke(5f))
            line(50f, 8f, 50f, 20f)
            line(50f, 80f, 50f, 92f)
            line(8f, 50f, 20f, 50f)
            line(80f, 50f, 92f, 50f)
        }
    }
}
