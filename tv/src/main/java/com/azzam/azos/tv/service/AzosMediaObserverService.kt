package com.azzam.azos.tv.service

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import androidx.palette.graphics.Palette
import com.azzam.azos.tv.data.AzosRuntime
import com.azzam.azos.tv.data.LiveMediaState

class AzosMediaObserverService : NotificationListenerService() {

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
        } ?: controllers.firstOrNull()

        AzosRuntime.setActiveMediaController(active)
        if (active == null) return

        publishState(active)
        active.registerCallback(object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) {
                publishState(active)
            }

            override fun onPlaybackStateChanged(state: PlaybackState?) {
                publishState(active)
            }
        })
    }

    private fun publishState(controller: MediaController) {
        val meta = controller.metadata
        val pb = controller.playbackState
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().trim()
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty().trim()
        val album = meta?.getString(MediaMetadata.METADATA_KEY_ALBUM).orEmpty().trim()
        val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val position = pb?.position ?: 0L
        val isPlaying = pb?.state == PlaybackState.STATE_PLAYING
        val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)

        var domHex = 0xFF1D3B20L
        var secHex = 0xFF0A160CL
        if (art != null) {
            runCatching {
                val pal = Palette.from(art).maximumColorCount(8).generate()
                domHex = (pal.getDarkVibrantColor(pal.getVibrantColor(0xFF1D3B20.toInt())).toLong() and 0xFFFFFFFFL)
                secHex = (pal.getDarkMutedColor(0xFF0A160C.toInt()).toLong() and 0xFFFFFFFFL)
            }
        }

        AzosRuntime.updateLiveMedia(
            LiveMediaState(
                title = title,
                artist = artist,
                album = album,
                packageName = controller.packageName,
                isPlaying = isPlaying,
                positionMs = position,
                durationMs = duration,
                albumArt = art,
                dominantColorHex = domHex,
                secondaryColorHex = secHex
            )
        )
    }
}
