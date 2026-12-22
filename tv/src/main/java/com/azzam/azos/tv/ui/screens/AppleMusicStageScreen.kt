package com.azzam.azos.tv.ui.screens

import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azzam.azos.shared.lyrics.LrcLibClient
import com.azzam.azos.shared.lyrics.LyricLine
import com.azzam.azos.tv.data.AzosRuntime
import com.azzam.azos.tv.data.LiveMediaState
import kotlinx.coroutines.delay

@Composable
fun AppleMusicStageScreen(
    media: LiveMediaState,
    fallbackQuote: String,
    onExitToHome: () -> Unit
) {
    val context = LocalContext.current
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    val dominantColor by animateColorAsState(
        targetValue = Color(media.dominantColorHex),
        animationSpec = tween(durationMillis = 900),
        label = "musicDominant"
    )
    val secondaryColor by animateColorAsState(
        targetValue = Color(media.secondaryColorHex),
        animationSpec = tween(durationMillis = 900),
        label = "musicSecondary"
    )

    var lyrics by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var isLoadingLyrics by remember { mutableStateOf(false) }
    var livePositionMs by remember { mutableLongStateOf(media.positionMs) }
    var volumeFraction by remember { mutableFloatStateOf(readVolumeFraction(audioManager)) }

    // Fetch free synced lyrics whenever track changes
    LaunchedEffect(media.title, media.artist) {
        livePositionMs = media.positionMs
        if (media.title.isBlank()) {
            lyrics = emptyList()
            return@LaunchedEffect
        }
        isLoadingLyrics = true
        lyrics = LrcLibClient.fetchLyrics(media.title, media.artist)
        isLoadingLyrics = false
    }

    // Sync position when system pushes an update
    LaunchedEffect(media.positionMs, media.isPlaying) {
        livePositionMs = media.positionMs
    }

    // Lightweight 500ms ticker while playing (minimal CPU/RAM)
    LaunchedEffect(media.isPlaying, media.title) {
        while (media.isPlaying) {
            delay(500L)
            livePositionMs += 500L
            if (media.durationMs > 0 && livePositionMs > media.durationMs) {
                livePositionMs = media.durationMs
            }
            volumeFraction = readVolumeFraction(audioManager)
        }
    }

    val activeLyricIndex = remember(lyrics, livePositionMs) {
        if (lyrics.isEmpty()) -1
        else lyrics.indexOfLast { it.timeMs <= livePositionMs + 350L }.coerceAtLeast(0)
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activeLyricIndex) {
        if (activeLyricIndex >= 0 && lyrics.isNotEmpty()) {
            val target = (activeLyricIndex - 1).coerceAtLeast(0)
            runCatching { listState.animateScrollToItem(target) }
        }
    }

    // Force LTR layout inside the Apple TV Music stage so Album Art sits cleanly on the Left
    // and Synced Lyrics sit cleanly on the Right, matching Apple TV Music exactly.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            secondaryColor,
                            dominantColor.copy(alpha = 0.88f),
                            secondaryColor.copy(alpha = 0.96f)
                        )
                    )
                )
        ) {
            // Soft cinematic vignette for readability
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.22f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.36f)
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 54.dp, vertical = 36.dp),
                horizontalArrangement = Arrangement.spacedBy(56.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // LEFT SIDE: Album Art, Track Meta, Progress, Transport Controls & Volume
                Column(
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.Start
                ) {
                    // Crisp Rounded Square Album Art
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .aspectRatio(1f)
                            .shadow(24.dp, RoundedCornerShape(18.dp), clip = false)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black.copy(alpha = 0.35f))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        val art = media.albumArt
                        if (art != null && !art.isRecycled) {
                            Image(
                                bitmap = art.asImageBitmap(),
                                contentDescription = media.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.65f),
                                modifier = Modifier.size(92.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(22.dp))

                    // Title & Artist — Album
                    Text(
                        text = media.title.ifBlank { "لا توجد أغنية مشغّلة" },
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    val subtitle = buildString {
                        append(media.artist.ifBlank { "مشغّل الموسيقى" })
                        if (media.album.isNotBlank() && !media.album.equals(media.title, ignoreCase = true)) {
                            append("  —  ")
                            append(media.album)
                        }
                    }
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Progress Bar
                    val duration = media.durationMs.coerceAtLeast(1L)
                    val progress = (livePositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.86f)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.24f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(0.86f),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatTime(livePositionMs),
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 11.sp
                        )
                        val remaining = (media.durationMs - livePositionMs).coerceAtLeast(0L)
                        Text(
                            text = if (media.durationMs > 0) "-${formatTime(remaining)}" else "--:--",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 11.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Transport Controls (Previous / Play-Pause / Next)
                    Row(
                        modifier = Modifier.fillMaxWidth(0.86f),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MusicControlIconButton(
                            icon = Icons.Rounded.SkipPrevious,
                            contentDescription = "السابق",
                            sizeDp = 44
                        ) { AzosRuntime.mediaPrevious() }

                        MusicControlIconButton(
                            icon = if (media.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (media.isPlaying) "إيقاف مؤقت" else "تشغيل",
                            sizeDp = 56,
                            isPrimary = true
                        ) { AzosRuntime.mediaPlayPause() }

                        MusicControlIconButton(
                            icon = Icons.Rounded.SkipNext,
                            contentDescription = "التالي",
                            sizeDp = 44
                        ) { AzosRuntime.mediaNext() }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Subtle Volume Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(0.86f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VolumeDown,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(16.dp)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.22f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(volumeFraction)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.9f))
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.VolumeUp,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // RIGHT SIDE: Apple Music Synced Lyrics (or Artistic Poetry Fallback)
                Box(
                    modifier = Modifier
                        .weight(0.58f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (lyrics.isNotEmpty()) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(vertical = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(26.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(lyrics) { idx, line ->
                                val isActive = idx == activeLyricIndex
                                val distance = kotlin.math.abs(idx - activeLyricIndex)
                                val alpha = when {
                                    isActive -> 1f
                                    distance == 1 -> 0.44f
                                    distance == 2 -> 0.28f
                                    else -> 0.16f
                                }
                                Text(
                                    text = line.text,
                                    color = Color.White.copy(alpha = alpha),
                                    fontSize = if (isActive) 30.sp else 25.sp,
                                    lineHeight = if (isActive) 40.sp else 34.sp,
                                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(end = 24.dp)
                        ) {
                            if (isLoadingLyrics) {
                                Text(
                                    text = "جاري جلب كلمات الأغنية...",
                                    color = Color.White.copy(alpha = 0.55f),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            } else {
                                Text(
                                    text = fallbackQuote.ifBlank { "الموسيقى لغة الروح حين تعجز الكلمات" },
                                    color = Color.White.copy(alpha = 0.90f),
                                    fontSize = 30.sp,
                                    lineHeight = 44.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (media.title.isNotBlank()) "${media.title}  •  ${media.artist}" else "AZOS Music Stage",
                                    color = Color.White.copy(alpha = 0.45f),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // Bottom-Right discreet button to jump back to Classic Apps Home
            var backFocused by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 28.dp, bottom = 18.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = if (backFocused) 0.62f else 0.28f))
                    .border(
                        width = if (backFocused) 1.5.dp else 1.dp,
                        color = Color.White.copy(alpha = if (backFocused) 0.9f else 0.18f),
                        shape = RoundedCornerShape(50)
                    )
                    .onFocusChanged { backFocused = it.isFocused }
                    .focusable()
                    .clickable { onExitToHome() }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Apps,
                    contentDescription = "التطبيقات",
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "التطبيقات",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun MusicControlIconButton(
    icon: ImageVector,
    contentDescription: String,
    sizeDp: Int,
    isPrimary: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(
                when {
                    focused -> Color.White.copy(alpha = 0.28f)
                    isPrimary -> Color.White.copy(alpha = 0.14f)
                    else -> Color.Transparent
                }
            )
            .border(
                width = if (focused) 1.8.dp else 0.dp,
                color = if (focused) Color.White else Color.Transparent,
                shape = CircleShape
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size((sizeDp * 0.62f).dp)
        )
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}

private fun readVolumeFraction(am: AudioManager): Float {
    val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
    return (cur.toFloat() / max.toFloat()).coerceIn(0f, 1f)
}
