package com.azzam.azos.tv.ui.components

import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.azzam.azos.shared.model.AzosConfig
import com.azzam.azos.shared.model.WallpaperFitMode
import com.azzam.azos.shared.model.WallpaperMode
import com.azzam.azos.tv.data.AzosRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

private val wallpaperHttp = OkHttpClient()

@Composable
fun WallpaperLayer(
    config: AzosConfig,
    isScreenActive: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }

    val effectiveMode = if (config.turboMode &&
        (config.wallpaperMode == WallpaperMode.LOCAL_VIDEO || config.wallpaperMode == WallpaperMode.CLOUD_VIDEO)
    ) {
        WallpaperMode.SOLID_DARK
    } else {
        config.wallpaperMode
    }

    LaunchedEffect(
        config.wallpaperMode,
        config.wallpaperUri,
        config.wallpaperRotationDegrees,
        config.turboMode
    ) {
        if (effectiveMode == WallpaperMode.LOCAL_IMAGE && config.wallpaperUri.isNotBlank()) {
            val (bmp, colors) = AzosRuntime.loadOptimized1080pBitmap(
                File(config.wallpaperUri),
                config.wallpaperRotationDegrees,
                config.turboMode
            )
            bitmap = bmp
            if (colors != null) AzosRuntime.updateDynamicColors(colors.first, colors.second)
        } else if (effectiveMode == WallpaperMode.CLOUD_IMAGE && config.wallpaperUri.startsWith("http")) {
            val cached = withContext(Dispatchers.IO) {
                runCatching {
                    val out = File(context.cacheDir, "cloud_wallpaper_${config.wallpaperUri.hashCode()}.jpg")
                    if (!out.exists()) {
                        val req = Request.Builder().url(config.wallpaperUri).build()
                        wallpaperHttp.newCall(req).execute().use { resp ->
                            if (resp.isSuccessful) resp.body?.bytes()?.let { out.writeBytes(it) }
                        }
                    }
                    out
                }.getOrNull()
            }
            if (cached != null && cached.exists()) {
                val (bmp, colors) = AzosRuntime.loadOptimized1080pBitmap(
                    cached,
                    config.wallpaperRotationDegrees,
                    config.turboMode
                )
                bitmap = bmp
                if (colors != null) AzosRuntime.updateDynamicColors(colors.first, colors.second)
            }
        } else {
            bitmap = null
        }
    }

    Box(modifier = modifier.fillMaxSize().background(Color(0xFF070A10))) {
        when {
            (effectiveMode == WallpaperMode.LOCAL_VIDEO || effectiveMode == WallpaperMode.CLOUD_VIDEO) &&
                config.wallpaperUri.isNotBlank() && isScreenActive -> {
                HardwareVideoWallpaper(
                    uriString = config.wallpaperUri,
                    fitMode = config.wallpaperFitMode,
                    modifier = Modifier.fillMaxSize()
                )
            }
            bitmap != null -> {
                val contentScale = when (config.wallpaperFitMode) {
                    WallpaperFitMode.CENTER_CROP -> ContentScale.Crop
                    WallpaperFitMode.AMBIENT_BLUR_FILL, WallpaperFitMode.FIT_ORIGINAL -> ContentScale.Fit
                }
                if (config.wallpaperFitMode == WallpaperFitMode.AMBIENT_BLUR_FILL) {
                    Image(
                        bitmap = bitmap!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.28f,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = null,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color(config.glassTintHex).copy(alpha = 0.9f),
                                    Color(0xFF070A10)
                                )
                            )
                        )
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = (config.wallpaperDimAlpha + 0.14f).coerceIn(0.1f, 0.85f)),
                            Color.Black.copy(alpha = config.wallpaperDimAlpha.coerceIn(0.05f, 0.75f)),
                            Color.Black.copy(alpha = (config.wallpaperDimAlpha + 0.12f).coerceIn(0.1f, 0.85f))
                        )
                    )
                )
        )
    }
}

@Composable
private fun HardwareVideoWallpaper(
    uriString: String,
    fitMode: WallpaperFitMode,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val exoPlayer = remember(uriString) {
        ExoPlayer.Builder(context).build().apply {
            val uri = if (uriString.startsWith("http")) Uri.parse(uriString) else Uri.fromFile(File(uriString))
            setMediaItem(MediaItem.fromUri(uri))
            repeatMode = Player.REPEAT_MODE_ALL
            volume = 0f
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.stop()
            exoPlayer.release()
        }
    }

    val resizeMode = when (fitMode) {
        WallpaperFitMode.CENTER_CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        WallpaperFitMode.AMBIENT_BLUR_FILL, WallpaperFitMode.FIT_ORIGINAL -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }

    AndroidView(
        modifier = modifier,
        update = { view -> view.resizeMode = resizeMode },
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                this.resizeMode = resizeMode
                player = exoPlayer
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        }
    )
}
