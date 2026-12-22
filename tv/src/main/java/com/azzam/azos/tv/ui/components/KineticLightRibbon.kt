package com.azzam.azos.tv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Razor-thin breathing kinetic light ribbon along the top edge, with the AI response pill
 * placed cleanly BELOW the top toolbar so it never overlaps any top buttons.
 */
@Composable
fun KineticLightRibbon(
    primaryColor: Color,
    secondaryColor: Color,
    glassTint: Color,
    glassOpacity: Float,
    turboMode: Boolean,
    reactionText: String?,
    isListening: Boolean,
    modifier: Modifier = Modifier
) {
    val pulse = if (turboMode) {
        0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "azos_ribbon")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (isListening) 900 else 3200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ribbon_pulse"
        )
        value
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isListening) 7.dp else 4.dp)
        ) {
            val width = size.width
            val centerShift = width * (0.25f + 0.5f * pulse)
            val brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    primaryColor.copy(alpha = 0.75f + 0.25f * pulse),
                    secondaryColor.copy(alpha = 0.85f),
                    primaryColor.copy(alpha = 0.75f),
                    Color.Transparent
                ),
                startX = (centerShift - width * 0.45f).coerceAtLeast(0f),
                endX = (centerShift + width * 0.45f).coerceAtMost(width)
            )
            drawLine(
                brush = brush,
                start = Offset(0f, size.height / 2f),
                end = Offset(width, size.height / 2f),
                strokeWidth = size.height
            )
        }

        AnimatedVisibility(
            visible = !reactionText.isNullOrBlank() || isListening,
            enter = fadeIn(tween(260)) + slideInVertically { -it / 2 },
            exit = fadeOut(tween(260)) + slideOutVertically { -it / 2 }
        ) {
            val pillLabel = if (isListening) "أسمعك يا عزام..." else reactionText.orEmpty()
            Row(
                modifier = Modifier
                    .padding(top = 64.dp, start = 24.dp, end = 24.dp)
                    .widthIn(max = 520.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(glassTint.copy(alpha = (glassOpacity + 0.20f).coerceIn(0.45f, 0.92f)))
                    .border(
                        width = 1.2.dp,
                        brush = Brush.horizontalGradient(listOf(primaryColor, secondaryColor)),
                        shape = RoundedCornerShape(24.dp)
                    )
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isListening) 10.dp else 8.dp)
                        .clip(CircleShape)
                        .background(if (isListening) secondaryColor else primaryColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = pillLabel,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
