package com.azzam.azos.tv.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azzam.azos.tv.data.InstalledAppInfo
import kotlin.math.abs

/**
 * Curved left-edge arc of translucent glass app cards with silky, weighted spring motion.
 */
@Composable
fun CurvedAppArc(
    apps: List<InstalledAppInfo>,
    primaryColor: Color,
    secondaryColor: Color,
    glassTint: Color,
    glassOpacity: Float,
    turboMode: Boolean,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    var focusedIndex by remember { mutableIntStateOf(0) }

    val motionStiffness = if (turboMode) Spring.StiffnessMediumLow else Spring.StiffnessLow

    LazyColumn(
        state = listState,
        modifier = modifier.width(214.dp),
        contentPadding = PaddingValues(top = 68.dp, bottom = 52.dp, start = 10.dp, end = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        itemsIndexed(apps, key = { _, item -> item.packageName }) { index, app ->
            var isFocused by remember { mutableStateOf(false) }
            val distance = abs(index - focusedIndex).coerceAtMost(4)
            val targetArcOffset = when (distance) {
                0 -> 46.dp
                1 -> 26.dp
                2 -> 10.dp
                else -> 0.dp
            }
            val arcOffset by animateDpAsState(
                targetValue = targetArcOffset,
                animationSpec = spring(
                    dampingRatio = 0.80f,
                    stiffness = motionStiffness
                ),
                label = "arc_offset"
            )
            val scale by animateFloatAsState(
                targetValue = if (isFocused) 1.10f else (1f - distance * 0.04f).coerceAtLeast(0.86f),
                animationSpec = spring(
                    dampingRatio = 0.80f,
                    stiffness = motionStiffness
                ),
                label = "arc_scale"
            )

            val iconBitmap = remember(app.packageName) {
                app.icon?.let { drawable ->
                    runCatching {
                        val bmp = Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888)
                        val c = Canvas(bmp)
                        drawable.setBounds(0, 0, c.width, c.height)
                        drawable.draw(c)
                        bmp
                    }.getOrNull()
                }
            }

            Box(
                modifier = Modifier
                    .offset(x = arcOffset)
                    .scale(scale)
                    .width(126.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        glassTint.copy(
                            alpha = if (isFocused) (glassOpacity + 0.22f).coerceIn(0.45f, 0.92f)
                            else glassOpacity.coerceIn(0.25f, 0.80f)
                        )
                    )
                    .border(
                        width = if (isFocused) 2.dp else 1.dp,
                        brush = if (isFocused) {
                            Brush.linearGradient(listOf(primaryColor, secondaryColor))
                        } else {
                            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.08f)))
                        },
                        shape = RoundedCornerShape(22.dp)
                    )
                    .onFocusChanged { state ->
                        isFocused = state.isFocused
                        if (state.isFocused) focusedIndex = index
                    }
                    .focusable()
                    .clickable { onLaunchApp(app) }
                    .padding(vertical = 12.dp, horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (iconBitmap != null) {
                        Image(
                            bitmap = iconBitmap.asImageBitmap(),
                            contentDescription = app.label,
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(primaryColor.copy(alpha = 0.35f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = app.label.take(1).uppercase(),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = app.label,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
