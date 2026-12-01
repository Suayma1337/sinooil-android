package com.example.startupazs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ============================ ФИРМЕННЫЙ СТИЛЬ SINOOIL ============================

val SinoRed = Color(0xFFD32027)
val SinoRedDark = Color(0xFFA5141A)
val SinoGraphite = Color(0xFF3B3B3F)
val SinoYellow = Color(0xFFF2B600)
val SinoLight = Color(0xFFF4F2EF)
val SinoPink = Color(0xFFFFE3E1)

val SinoColors = lightColorScheme(
    primary = SinoRed,
    onPrimary = Color.White,
    primaryContainer = SinoPink,
    onPrimaryContainer = SinoRedDark,
    secondary = SinoGraphite,
    onSecondary = Color.White,
    secondaryContainer = SinoPink,
    onSecondaryContainer = SinoRedDark,
    tertiary = SinoYellow,
    background = Color.White,
    surface = Color.White,
    surfaceVariant = SinoLight,
    onSurfaceVariant = Color(0xFF2B2B2E)
)

@Composable
fun SinoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SinoColors, content = content)
}

/** Логотип в стиле козырька: красная плашка, белая надпись, круглый знак с жёлтым центром */
@Composable
fun SinoLogo(modifier: Modifier = Modifier, height: Dp = 56.dp) {
    Row(
        modifier
            .height(height)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.horizontalGradient(listOf(SinoRed, SinoRedDark)))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(height * 0.5f)
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier
                    .size(height * 0.34f)
                    .clip(CircleShape)
                    .background(SinoYellow)
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            "SINOOIL",
            color = Color.White,
            fontWeight = FontWeight.Black,
            fontSize = (height.value * 0.42f).sp,
            letterSpacing = 1.sp
        )
    }
}

@Composable
fun RatingBadge(rating: Double, reviews: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Star, null, tint = SinoYellow, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(2.dp))
        Text(
            if (reviews > 0) "${ratingText(rating)} ($reviews)" else "Нет отзывов",
            fontSize = 13.sp, fontWeight = FontWeight.SemiBold
        )
    }
}
