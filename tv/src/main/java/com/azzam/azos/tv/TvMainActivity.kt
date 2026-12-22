package com.azzam.azos.tv

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.azzam.azos.shared.ai.AzosAiClient
import com.azzam.azos.shared.model.RemoteActionType
import com.azzam.azos.shared.model.RemoteButtonMapping
import com.azzam.azos.shared.model.XiaomiRemoteButton
import com.azzam.azos.shared.quotes.QuoteEngine
import com.azzam.azos.tv.data.AzosBusEvent
import com.azzam.azos.tv.data.AzosRuntime
import com.azzam.azos.tv.data.InstalledAppInfo
import com.azzam.azos.tv.service.AzosPhoneBridgeServer
import com.azzam.azos.tv.ui.screens.AppleMusicStageScreen
import com.azzam.azos.tv.ui.screens.AzosHomeScreen
import com.azzam.azos.tv.ui.screens.AzosSettingsHub
import com.azzam.azos.tv.ui.screens.RemoteRemapperScreen
import com.azzam.azos.tv.ui.theme.AzosTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class TvOverlayRoute { HOME, MUSIC_STAGE, SETTINGS, REMOTE_MAPPER }

class TvMainActivity : ComponentActivity() {
    private var phoneBridge: AzosPhoneBridgeServer? = null
    private val isForegroundState = mutableStateOf(true)
    private var currentQuoteCache: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AzosRuntime.init(applicationContext)

        phoneBridge = AzosPhoneBridgeServer(applicationContext) { currentQuoteCache }.also {
            if (AzosRuntime.config.value.phoneBridgeEnabled) it.start()
        }

        handleIncomingIntent(intent)

        setContent {
            val config by AzosRuntime.config.collectAsState()
            val liveMedia by AzosRuntime.liveMedia.collectAsState()
            val dynamicColors by AzosRuntime.dynamicColors.collectAsState()
            val isScreenActive by isForegroundState

            val scope = rememberCoroutineScope()
            var route by remember { mutableStateOf(TvOverlayRoute.HOME) }
            var dismissedTrackKey by remember { mutableStateOf("") }
            var apps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
            var currentQuote by remember { mutableStateOf(QuoteEngine.pickQuote(config)) }
            var reactionText by remember { mutableStateOf<String?>(null) }
            var ramSnapshot by remember { mutableStateOf(AzosRuntime.getMemorySnapshot(this, currentQuote)) }

            fun showTransientReaction(text: String) {
                reactionText = text
                scope.launch {
                    delay(4500)
                    if (reactionText == text) reactionText = null
                }
            }

            fun executeAiQuery(spoken: String) {
                scope.launch {
                    val appPairs = apps.map { it.label to it.packageName }
                    val result = AzosAiClient.handleCommand(spoken, AzosRuntime.config.value, appPairs)
                    showTransientReaction(result.replyText)
                    when (result.action) {
                        "open_app" -> {
                            val pkg = result.target
                            val launch = packageManager.getLeanbackLaunchIntentForPackage(pkg)
                                ?: packageManager.getLaunchIntentForPackage(pkg)
                            if (launch != null) startActivity(launch)
                        }
                        "toggle_turbo" -> {
                            AzosRuntime.updateConfig(this@TvMainActivity) { it.copy(turboMode = !it.turboMode) }
                            AzosRuntime.runTurboCleanup(this@TvMainActivity)
                        }
                        "next_quote" -> {
                            currentQuote = QuoteEngine.pickQuote(AzosRuntime.config.value, currentQuote)
                            currentQuoteCache = currentQuote
                        }
                        "rotate_wallpaper" -> {
                            AzosRuntime.updateConfig(this@TvMainActivity) {
                                it.copy(wallpaperRotationDegrees = (it.wallpaperRotationDegrees + 90) % 360)
                            }
                        }
                        "open_settings" -> route = TvOverlayRoute.SETTINGS
                        "volume_up" -> adjustVolume(AudioManager.ADJUST_RAISE)
                        "volume_down" -> adjustVolume(AudioManager.ADJUST_LOWER)
                        "volume_mute" -> adjustVolume(AudioManager.ADJUST_TOGGLE_MUTE)
                        "remap_button" -> {
                            val btn = runCatching { XiaomiRemoteButton.valueOf(result.target) }.getOrNull()
                            if (btn != null && result.extra.isNotBlank()) {
                                val matched = apps.firstOrNull { it.packageName == result.extra || it.label.contains(result.extra, true) }
                                AzosRuntime.updateConfig(this@TvMainActivity) { cfg ->
                                    val updatedMap = cfg.remoteMappings.toMutableMap()
                                    updatedMap[btn.name] = RemoteButtonMapping(
                                        button = btn,
                                        actionType = RemoteActionType.OPEN_APP,
                                        targetPackage = matched?.packageName ?: result.extra,
                                        targetLabel = matched?.label ?: result.extra
                                    )
                                    cfg.copy(remoteMappings = updatedMap)
                                }
                            }
                        }
                    }
                }
            }

            // Auto-open Apple TV Music Stage when background music starts playing on Home
            LaunchedEffect(liveMedia.isPlaying, liveMedia.title, route) {
                val trackKey = "${liveMedia.title}|${liveMedia.artist}"
                if (liveMedia.isPlaying && liveMedia.title.isNotBlank() && route == TvOverlayRoute.HOME) {
                    if (dismissedTrackKey != trackKey) {
                        route = TvOverlayRoute.MUSIC_STAGE
                    }
                }
                if (!liveMedia.isPlaying && liveMedia.title.isBlank() && route == TvOverlayRoute.MUSIC_STAGE) {
                    route = TvOverlayRoute.HOME
                }
            }

            // Clean Back key handling on TV remote
            BackHandler(enabled = route != TvOverlayRoute.HOME) {
                if (route == TvOverlayRoute.MUSIC_STAGE) {
                    dismissedTrackKey = "${liveMedia.title}|${liveMedia.artist}"
                }
                route = TvOverlayRoute.HOME
            }

            LaunchedEffect(Unit) {
                apps = AzosRuntime.loadInstalledApps(this@TvMainActivity)
                currentQuoteCache = currentQuote
                launch {
                    AzosRuntime.events.collect { ev ->
                        when (ev) {
                            AzosBusEvent.OpenAssistant -> showTransientReaction("أرسل أوامرك من تطبيق AZOS Remote على جوالك")
                            AzosBusEvent.OpenSettings -> route = TvOverlayRoute.SETTINGS
                            AzosBusEvent.OpenRemoteMapper -> route = TvOverlayRoute.REMOTE_MAPPER
                            AzosBusEvent.OpenMusicStage -> route = TvOverlayRoute.MUSIC_STAGE
                            AzosBusEvent.ToggleTurbo -> {
                                AzosRuntime.updateConfig(this@TvMainActivity) { it.copy(turboMode = !it.turboMode) }
                                AzosRuntime.runTurboCleanup(this@TvMainActivity)
                                showTransientReaction(if (AzosRuntime.config.value.turboMode) "وضع السرعة شغال ⚡" else "الوضع العادي مفعّل")
                            }
                            AzosBusEvent.NextQuote -> {
                                currentQuote = QuoteEngine.pickQuote(AzosRuntime.config.value, currentQuote)
                                currentQuoteCache = currentQuote
                            }
                            AzosBusEvent.RotateWallpaper -> {
                                AzosRuntime.updateConfig(this@TvMainActivity) {
                                    it.copy(wallpaperRotationDegrees = (it.wallpaperRotationDegrees + 90) % 360)
                                }
                                showTransientReaction("تم تدوير الخلفية 90 درجة")
                            }
                            is AzosBusEvent.RunAiTextCommand -> executeAiQuery(ev.text)
                            is AzosBusEvent.ShowReaction -> showTransientReaction(ev.text)
                        }
                    }
                }
                // Low-overhead RAM polling (every 30s) to keep Xiaomi TV Stick 4K super light
                while (true) {
                    ramSnapshot = AzosRuntime.getMemorySnapshot(this@TvMainActivity, currentQuote)
                    delay(30_000L)
                }
            }

            AzosTheme(config = config, dynamicColors = dynamicColors) {
                when (route) {
                    TvOverlayRoute.HOME -> AzosHomeScreen(
                        config = config,
                        apps = apps,
                        currentQuote = currentQuote,
                        liveMedia = liveMedia,
                        reactionText = reactionText,
                        isScreenActive = isScreenActive,
                        onLaunchApp = { app ->
                            val launch = packageManager.getLeanbackLaunchIntentForPackage(app.packageName)
                                ?: packageManager.getLaunchIntentForPackage(app.packageName)
                            if (launch != null) startActivity(launch)
                        },
                        onOpenMusicStage = {
                            dismissedTrackKey = ""
                            route = TvOverlayRoute.MUSIC_STAGE
                        },
                        onOpenSettings = { route = TvOverlayRoute.SETTINGS },
                        onOpenRemoteMapper = { route = TvOverlayRoute.REMOTE_MAPPER },
                        onRefreshQuote = {
                            currentQuote = QuoteEngine.pickQuote(config, currentQuote)
                            currentQuoteCache = currentQuote
                        }
                    )
                    TvOverlayRoute.MUSIC_STAGE -> AppleMusicStageScreen(
                        media = liveMedia,
                        fallbackQuote = currentQuote,
                        onExitToHome = {
                            dismissedTrackKey = "${liveMedia.title}|${liveMedia.artist}"
                            route = TvOverlayRoute.HOME
                        }
                    )
                    TvOverlayRoute.SETTINGS -> AzosSettingsHub(
                        config = config,
                        apps = apps,
                        ramSnapshot = ramSnapshot,
                        onUpdateConfig = { transform -> AzosRuntime.updateConfig(this, transform) },
                        onRunTurboCleanup = { AzosRuntime.runTurboCleanup(this) },
                        onOpenRemoteMapper = { route = TvOverlayRoute.REMOTE_MAPPER },
                        onClose = { route = TvOverlayRoute.HOME }
                    )
                    TvOverlayRoute.REMOTE_MAPPER -> RemoteRemapperScreen(
                        config = config,
                        apps = apps,
                        onUpdateMapping = { mapping ->
                            AzosRuntime.updateConfig(this) { cfg ->
                                val map = cfg.remoteMappings.toMutableMap()
                                map[mapping.button.name] = mapping
                                cfg.copy(remoteMappings = map)
                            }
                        },
                        onClose = { route = TvOverlayRoute.HOME }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        when (intent?.getStringExtra("azos_command")) {
            "OPEN_ASSISTANT" -> AzosRuntime.emitEvent(AzosBusEvent.OpenAssistant)
            "OPEN_SETTINGS" -> AzosRuntime.emitEvent(AzosBusEvent.OpenSettings)
            "OPEN_REMOTE_MAPPER" -> AzosRuntime.emitEvent(AzosBusEvent.OpenRemoteMapper)
            "OPEN_MUSIC_STAGE" -> AzosRuntime.emitEvent(AzosBusEvent.OpenMusicStage)
        }
    }

    private fun adjustVolume(direction: Int) {
        runCatching {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        }
    }

    override fun onStart() {
        super.onStart()
        isForegroundState.value = true
    }

    override fun onStop() {
        super.onStop()
        isForegroundState.value = false
    }

    override fun onDestroy() {
        phoneBridge?.stop()
        super.onDestroy()
    }
}
