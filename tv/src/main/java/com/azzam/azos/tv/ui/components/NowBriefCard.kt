package com.azzam.azos.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azzam.azos.shared.model.MediaNowPlaying
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun NowBriefCard(
    userName: String,
    quote: String,
    nowPlaying: MediaNowPlaying,
    primaryColor: Color,
    secondaryColor: Color,
    glassTint: Color,
    glassOpacity: Float,
    turboMode: Boolean,
    onRefreshQuote: () -> Unit,
    modifier: Modifier = Modifier
) {
    var timeText by remember { mutableStateOf("") }
    var periodText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }
    var greetingText by remember { mutableStateOf("مساء الخير") }
    var isFocused by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val timeFmt = SimpleDateFormat("hh:mm", Locale.US)
        val dateFmt = SimpleDateFormat("EEEE، d MMMM", Locale("ar"))
        while (true) {
            val cal = Calendar.getInstance()
            val now = Date()
            timeText = timeFmt.format(now)
            periodText = if (cal.get(Calendar.AM_PM) == Calendar.AM) "ص" else "م"
            dateText = dateFmt.format(now)
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            greetingText = when (hour) {
                in 5..11 -> "صباح الخير يا $userName"
                in 12..16 -> "طاب يومك يا $userName"
                else -> "مساء الخير يا $userName"
            }
            delay(15_000)
        }
    }

    Column(
        modifier = modifier
            .width(340.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(glassTint.copy(alpha = glassOpacity.coerceIn(0.25f, 0.88f)))
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                brush = Brush.linearGradient(
                    if (isFocused) listOf(primaryColor, secondaryColor)
                    else listOf(Color.White.copy(alpha = 0.25f), Color.White.copy(alpha = 0.08f))
                ),
                shape = RoundedCornerShape(26.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clickable { onRefreshQuote() }
            .padding(24.dp),
        horizontalAlignment = Alignment.End
    ) {
        Text(
            text = greetingText,
            color = secondaryColor,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.End
        ) {
            Text(
                text = periodText,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 22.sp,
                modifier = Modifier.padding(bottom = 8.dp, end = 6.dp)
            )
            Text(
                text = timeText,
                color = Color.White,
                fontSize = 54.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = if (turboMode) "$dateText  •  وضع السرعة نشط" else dateText,
            color = Color.White.copy(alpha = 0.72f),
            fontSize = 14.sp
        )

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = quote,
            color = Color.White.copy(alpha = 0.94f),
            fontSize = 15.sp,
            lineHeight = 23.sp,
            textAlign = TextAlign.End
        )

        if (nowPlaying.title.isNotBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "يعمل الآن: ${nowPlaying.title}",
                color = primaryColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}
