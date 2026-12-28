package com.whiskeydistiller

import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal enum class Artwork(val caption: String) {
    DISTILLERY("CRAFTED WITH PATIENCE"),
    STILL("A NEW BEGINNING"),
    SAVE("YOUR DISTILLERY JOURNAL"),
    WAREHOUSE("ROOM TO MATURE"),
    BATCH("FROM BARREL TO BOTTLE"),
    MARKETING("SHARE YOUR STORY"),
    COMPETITION("CELEBRATE THE CRAFT"),
    INDUSTRY("BUILD YOUR EMPIRE"),
    LINEAGE("A LEGACY IN EVERY BOTTLE"),
    EVENTS("THE STORY SO FAR"),
    FINANCIALS("KEEPING THE BOOKS"),
    SETTINGS("YOUR DISTILLERY"),
}

@Composable
internal fun DistilleryPhoto(modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(12.dp))) {
        Image(
            painter = painterResource(R.drawable.distillery),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0x330D0B09), Color(0xCC0D0B09))),
        ))
    }
}

@Composable
internal fun ScreenBanner(title: String, artwork: Artwork) {
    Box(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(20.dp)).background(
        Brush.horizontalGradient(listOf(Color(0xFF21170F), Color(0xFF704324))),
    )) {
        Canvas(Modifier.fillMaxSize()) {
            val glow = Color(0xFFFFD49B)
            drawCircle(glow.copy(alpha = .08f), size.height * .9f, Offset(size.width * .86f, size.height * .65f))
            drawCircle(glow.copy(alpha = .12f), size.height * .6f, Offset(size.width * .86f, size.height * .65f), style = Stroke(2.dp.toPx()))
            repeat(6) { index ->
                val x = size.width * .62f + index * 22.dp.toPx()
                drawLine(glow.copy(alpha = .07f), Offset(x, 0f), Offset(x - 40.dp.toPx(), size.height), 1.dp.toPx())
            }
        }
        BannerMark(artwork, Modifier.align(Alignment.CenterEnd).padding(end = 22.dp).size(68.dp))
        Column(Modifier.fillMaxWidth().align(Alignment.CenterStart).padding(start = 20.dp, end = 100.dp)) {
            Text(artwork.caption, color = Color(0xFFFFD49B), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2)
        }
    }
}

@Composable
internal fun BannerMark(artwork: Artwork, modifier: Modifier = Modifier, tint: Color = Color(0xFFFFD49B)) {
    Canvas(modifier) {
        val color = tint
        val stroke = 2.5.dp.toPx()
        val w = size.width
        val h = size.height
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(color, Offset(x1 * w, y1 * h), Offset(x2 * w, y2 * h), stroke)
        }
        when (artwork) {
            Artwork.INDUSTRY -> {
                repeat(3) { index ->
                    val left = .14f + index * .26f
                    val top = .5f - index * .14f
                    drawRoundRect(color, Offset(left * w, top * h), Size(.2f * w, (.85f - top) * h),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()), style = Stroke(stroke))
                }
                line(.1f, .9f, .9f, .9f)
            }
            Artwork.LINEAGE -> {
                drawCircle(color, .13f * w, Offset(.5f * w, .22f * h), style = Stroke(stroke))
                line(.5f, .35f, .5f, .55f); line(.25f, .55f, .75f, .55f)
                line(.25f, .55f, .25f, .68f); line(.75f, .55f, .75f, .68f)
                drawCircle(color, .12f * w, Offset(.25f * w, .8f * h), style = Stroke(stroke))
                drawCircle(color, .12f * w, Offset(.75f * w, .8f * h), style = Stroke(stroke))
            }
            Artwork.WAREHOUSE -> {
                line(.1f, .4f, .5f, .12f); line(.5f, .12f, .9f, .4f)
                line(.2f, .34f, .2f, .87f); line(.8f, .34f, .8f, .87f)
                line(.2f, .87f, .8f, .87f); line(.38f, .87f, .38f, .55f)
                line(.62f, .87f, .62f, .55f); line(.38f, .55f, .62f, .55f)
            }
            Artwork.BATCH -> {
                drawOval(color, Offset(.2f * w, .12f * h), Size(.6f * w, .76f * h), style = Stroke(stroke))
                line(.2f, .36f, .8f, .36f); line(.2f, .64f, .8f, .64f)
                line(.5f, .14f, .5f, .86f)
            }
            Artwork.FINANCIALS -> {
                line(.16f, .85f, .85f, .85f); line(.16f, .85f, .16f, .18f)
                line(.27f, .68f, .42f, .52f); line(.42f, .52f, .56f, .6f)
                line(.56f, .6f, .82f, .27f); line(.68f, .27f, .82f, .27f)
                line(.82f, .27f, .82f, .41f)
            }
            Artwork.MARKETING -> {
                line(.15f, .4f, .38f, .4f); line(.15f, .4f, .15f, .62f)
                line(.15f, .62f, .38f, .62f); line(.38f, .4f, .75f, .2f)
                line(.38f, .62f, .75f, .82f); line(.75f, .2f, .75f, .82f)
                line(.27f, .62f, .33f, .82f); line(.33f, .82f, .44f, .82f)
                line(.44f, .82f, .4f, .65f); line(.83f, .4f, .93f, .35f)
                line(.83f, .62f, .93f, .67f)
            }
            Artwork.COMPETITION -> {
                line(.3f, .18f, .7f, .18f); line(.3f, .18f, .34f, .48f)
                line(.7f, .18f, .66f, .48f); line(.34f, .48f, .5f, .61f)
                line(.66f, .48f, .5f, .61f); line(.5f, .61f, .5f, .8f)
                line(.34f, .84f, .66f, .84f); line(.3f, .28f, .16f, .28f)
                line(.16f, .28f, .2f, .48f); line(.2f, .48f, .34f, .52f)
                line(.7f, .28f, .84f, .28f); line(.84f, .28f, .8f, .48f)
                line(.8f, .48f, .66f, .52f)
            }
            Artwork.STILL, Artwork.DISTILLERY -> {
                val still = Path().apply {
                    moveTo(.4f * w, .14f * h)
                    lineTo(.6f * w, .14f * h)
                    lineTo(.6f * w, .36f * h)
                    quadraticTo(.9f * w, .5f * h, .8f * w, .8f * h)
                    quadraticTo(.5f * w, .94f * h, .2f * w, .8f * h)
                    quadraticTo(.1f * w, .5f * h, .4f * w, .36f * h)
                    close()
                }
                drawPath(still, color, style = Stroke(stroke))
                line(.32f, .14f, .68f, .14f)
            }
            else -> {
                drawRoundRect(color, Offset(.2f * w, .12f * h), Size(.6f * w, .76f * h),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()), style = Stroke(stroke))
                line(.32f, .36f, .68f, .36f); line(.32f, .5f, .68f, .5f)
                line(.32f, .64f, .58f, .64f)
            }
        }
    }
}
