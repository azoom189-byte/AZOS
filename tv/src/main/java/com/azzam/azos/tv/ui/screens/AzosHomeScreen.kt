package com.azzam.azos.tv.ui.screens

import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.azzam.azos.shared.model.AzosConfig
import com.azzam.azos.tv.data.InstalledAppInfo
import com.azzam.azos.tv.data.LiveMediaState
import com.azzam.azos.tv.ui.components.WallpaperLayer
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AzosHomeScreen(
    config: AzosConfig,
    apps: List<InstalledAppInfo>,
    currentQuote: String,
    liveMedia: LiveMediaState,
    reactionText: String?,
    isScreenActive: Boolean,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onOpenMusicStage: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRemoteMapper: () -> Unit,
    onRefreshQuote: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val glassTint = Color(config.glassTintHex)

    var clockText by remember { mutableStateOf(currentClock()) }
    var dateText by remember { mutableStateOf(currentArabicDate()) }

    LaunchedEffect(Unit) {
        while (true) {
            clockText = currentClock()
            dateText = currentArabicDate()
            delay(30_000L)
        }
    }

    val visibleApps = remember(apps, config.pinnedPackages, config.hiddenPackages) {
        val filtered = apps.filterNot { config.hiddenPackages.contains(it.packageName) }
        val pinned = config.pinnedPackages.mapNotNull { pkg -> filtered.firstOrNull { it.packageName == pkg } }
        val rest = filtered.filterNot { config.pinnedPackages.contains(it.packageName) }
        pinned + rest
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Clean Wallpaper Layer (Solid dark, local image/video, or cloud)
        WallpaperLayer(
            config = config,
            isScreenActive = isScreenActive,
            modifier = Modifier.fillMaxSize()
        )

        // Subtle classic gallery vignette so text & icons are always crisp with zero heavy blur
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.42f),
                            Color.Black.copy(alpha = 0.14f),
                            Color.Black.copy(alpha = 0.68f)
                        )
                    )
                )
        )

        // 2. Classic Minimalist Top Bar: Clock & Date on Start, Now Playing & Settings on End
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 42.dp, vertical = 28.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = clockText,
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = 1.sp
                )
                Text(
                    text = dateText,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Normal
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Live Apple Music Stage pill whenever music is active (or available)
                if (liveMedia.title.isNotBlank()) {
                    ClassicMusicPill(
                        media = liveMedia,
                        accent = primary,
                        glassTint = glassTint,
                        onClick = onOpenMusicStage
                    )
                }

                ClassicTopButton(
                    label = "الريموت",
                    icon = Icons.Rounded.Gamepad,
                    accent = primary,
                    glassTint = glassTint,
                    glassOpacity = config.glassOpacity,
                    onClick = onOpenRemoteMapper
                )
                ClassicTopButton(
                    label = "الإعدادات",
                    icon = Icons.Rounded.Settings,
                    accent = primary,
                    glassTint = glassTint,
                    glassOpacity = config.glassOpacity,
                    onClick = onOpenSettings
                )
            }
        }

        // 3. Calm Artistic Center: Quote / Poetry in user's custom font (clickable to refresh)
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 84.dp)
                .padding(bottom = 52.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            var quoteFocused by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (quoteFocused) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                    .border(
                        width = if (quoteFocused) 1.dp else 0.dp,
                        color = if (quoteFocused) Color.White.copy(alpha = 0.28f) else Color.Transparent,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .onFocusChanged { quoteFocused = it.isFocused }
                    .focusable()
                    .clickable { onRefreshQuote() }
                    .padding(horizontal = 24.dp, vertical = 14.dp)
            ) {
                Text(
                    text = currentQuote,
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 24.sp,
                    lineHeight = 36.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!reactionText.isNullOrBlank()) {
                Text(
                    text = reactionText,
                    color = primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.50f))
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }

        // 4. Classic Horizontal Apple-TV-Style App Dock (Ultra-Low RAM LazyRow)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 34.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 42.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(visibleApps, key = { it.packageName }) { app ->
                    ClassicAppTile(
                        app = app,
                        accent = primary,
                        glassTint = glassTint,
                        glassOpacity = config.glassOpacity,
                        onClick = { onLaunchApp(app) }
                    )
                }
            }
        }

        // 5. Single subtle signature on bottom-end (zero overlap with apps)
        Text(
            text = "AZOS  •  صُنع بواسطة عزام المطيري",
            color = Color.White.copy(alpha = 0.45f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 42.dp, bottom = 10.dp)
        )
    }
}

@Composable
private fun ClassicAppTile(
    app: InstalledAppInfo,
    accent: Color,
    glassTint: Color,
    glassOpacity: Float,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.09f else 1f,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessLow),
        label = "classicAppScale"
    )
    val iconBitmap = remember(app.packageName) {
        runCatching { app.icon?.toBitmap(112, 112)?.asImageBitmap() }.getOrNull()
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(106.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(
                    glassTint.copy(
                        alpha = if (focused) (glassOpacity + 0.30f).coerceIn(0.55f, 0.94f)
                        else glassOpacity.coerceIn(0.28f, 0.72f)
                    )
                )
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) Color.White else Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(22.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = app.label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
            } else {
                Text(
                    text = app.label.take(1).uppercase(),
                    color = accent,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = app.label,
            color = if (focused) Color.White else Color.White.copy(alpha = 0.76f),
            fontSize = 12.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ClassicMusicPill(
    media: LiveMediaState,
    accent: Color,
    glassTint: Color,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (focused) Color(media.dominantColorHex).copy(alpha = 0.92f)
                else glassTint.copy(alpha = 0.65f)
            )
            .border(
                width = if (focused) 1.8.dp else 1.dp,
                color = if (focused) Color.White else accent.copy(alpha = 0.65f),
                shape = RoundedCornerShape(50)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val art = media.albumArt
        if (art != null && !art.isRecycled) {
            Image(
                bitmap = art.asImageBitmap(),
                contentDescription = media.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = media.title.take(22),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ClassicTopButton(
    label: String,
    icon: ImageVector,
    accent: Color,
    glassTint: Color,
    glassOpacity: Float,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                glassTint.copy(
                    alpha = if (focused) (glassOpacity + 0.26f).coerceIn(0.50f, 0.92f)
                    else glassOpacity.coerceIn(0.24f, 0.72f)
                )
            )
            .border(
                width = if (focused) 1.8.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.18f),
                shape = RoundedCornerShape(50)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (focused) accent else Color.White.copy(alpha = 0.9f),
            modifier = Modifier.size(17.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium
        )
    }
}

private fun currentClock(): String =
    SimpleDateFormat("hh:mm", Locale.US).format(Date())

private fun currentArabicDate(): String =
    SimpleDateFormat("EEEE، d MMMM", Locale("ar")).format(Date())
