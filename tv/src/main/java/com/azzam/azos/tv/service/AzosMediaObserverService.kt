package com.azzam.azos.tv.service

import android.content.ComponentName
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.palette.graphics.Palette
import com.azzam.azos.shared.ai.AzosAiClient
import com.azzam.azos.shared.model.AccentMode
import com.azzam.azos.shared.model.MediaNowPlaying
import com.azzam.azos.tv.data.AzosBusEvent
import com.azzam.azos.tv.data.AzosRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AzosMediaObserverService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastAnnouncedKey: String = ""
    private var activeOverlayView: View? = null

    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attachToControllers(controllers.orEmpty())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        AzosRuntime.init(applicationContext)
        runCatching {
            val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val comp = ComponentName(this, AzosMediaObserverService::class.java)
            msm.addOnActiveSessionsChangedListener(sessionListener, comp)
            attachToControllers(msm.getActiveSessions(comp))
        }
    }

    private fun attachToControllers(controllers: List<MediaController>) {
        val active = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull() ?: return

        handleMetadata(active.packageName, active.metadata, active.playbackState?.state == PlaybackState.STATE_PLAYING)
        active.registerCallback(object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) {
                handleMetadata(active.packageName, metadata, active.playbackState?.state == PlaybackState.STATE_PLAYING)
            }
        })
    }

    private fun handleMetadata(pkg: String, metadata: MediaMetadata?, isPlaying: Boolean) {
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().trim()
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty().trim()
        if (title.isBlank()) return

        var dominantHex: Long? = null
        var secondaryHex: Long? = null
        val art = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        if (art != null) {
            val pal = Palette.from(art).maximumColorCount(6).generate()
            dominantHex = (pal.getVibrantColor(0xFF38BDF8.toInt()).toLong() and 0xFFFFFFFFL)
            secondaryHex = (pal.getLightVibrantColor(0xFFF59E0B.toInt()).toLong() and 0xFFFFFFFFL)
            if (AzosRuntime.config.value.accentMode == AccentMode.REACTIVE_MEDIA) {
                AzosRuntime.updateDynamicColors(dominantHex, secondaryHex)
            }
        }

        AzosRuntime.updateNowPlaying(
            MediaNowPlaying(
                title = title,
                artist = artist,
                packageName = pkg,
                isPlaying = isPlaying,
                dominantColorHex = dominantHex,
                secondaryColorHex = secondaryHex
            )
        )

        val key = "$pkg::$title::$artist"
        if (key == lastAnnouncedKey || !isPlaying) return
        lastAnnouncedKey = key

        val cfg = AzosRuntime.config.value
        if (!cfg.reactiveMediaEnabled) return

        serviceScope.launch {
            val reaction = AzosAiClient.generateMediaReaction(title, artist, cfg)
            AzosRuntime.emitEvent(AzosBusEvent.ShowReaction(reaction, dominantHex))
            if (cfg.showRibbonOverlay && !cfg.turboMode) {
                showReactiveGlassOverlay(reaction, dominantHex ?: cfg.primaryAccentHex)
            }
        }
    }

    private fun showReactiveGlassOverlay(message: String, accentHex: Long) {
        if (!Settings.canDrawOverlays(this)) return
        mainHandler.post {
            dismissOverlay()
            runCatching {
                val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
                val container = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(36, 16, 36, 16)
                    background = GradientDrawable().apply {
                        cornerRadius = 60f
                        setColor(Color.argb(205, 12, 18, 28))
                        setStroke(3, accentHex.toInt())
                    }
                    alpha = 0f
                }

                val pulseDot = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(16, 16).apply { marginEnd = 18 }
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(accentHex.toInt())
                    }
                }

                val label = TextView(this).apply {
                    text = message
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    maxLines = 1
                }

                container.addView(pulseDot)
                container.addView(label)

                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    y = 26
                }

                wm.addView(container, params)
                activeOverlayView = container
                container.animate().alpha(1f).setDuration(350).start()

                mainHandler.postDelayed({
                    container.animate().alpha(0f).setDuration(400).withEndAction {
                        dismissOverlay()
                    }.start()
                }, 4800)
            }
        }
    }

    private fun dismissOverlay() {
        val view = activeOverlayView ?: return
        activeOverlayView = null
        runCatching {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            wm.removeView(view)
        }
    }

    override fun onDestroy() {
        dismissOverlay()
        serviceScope.cancel()
        super.onDestroy()
    }
}
