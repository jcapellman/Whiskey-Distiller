package com.whiskeydistiller

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    Box(Modifier.fillMaxWidth().height(116.dp)) {
        DistilleryPhoto(Modifier.fillMaxSize())
        Column(Modifier.align(Alignment.CenterStart).padding(20.dp)) {
            Text(artwork.caption, color = Color(0xFFFFD49B), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            Text(title, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}
