package com.azzam.azos.tv

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.azzam.azos.shared.ai.AzosAiClient
import com.azzam.azos.shared.model.RemoteActionType
import com.azzam.azos.shared.model.RemoteButtonMapping
import com.azzam.azos.shared.model.WallpaperFitMode
import com.azzam.azos.shared.model.XiaomiRemoteButton
import com.azzam.azos.shared.quotes.QuoteEngine
import com.azzam.azos.tv.data.AzosBusEvent
import com.azzam.azos.tv.data.AzosRuntime
import com.azzam.azos.tv.data.InstalledAppInfo
import com.azzam.azos.tv.service.AzosPhoneBridgeServer
import com.azzam.azos.tv.ui.screens.AzosHomeScreen
import com.azzam.azos.tv.ui.screens.AzosSettingsHub
import com.azzam.azos.tv.ui.screens.RemoteRemapperScreen
import com.azzam.azos.tv.ui.theme.AzosTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class TvOverlayRoute { HOME, SETTINGS, REMOTE_MAPPER }

class TvMainActivity : ComponentActivity() {
    private var phoneBridge: AzosPhoneBridgeServer? = null
    private var speechRecognizer: SpeechRecognizer? = null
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
            val nowPlaying by AzosRuntime.nowPlaying.collectAsState()
            val dynamicColors by AzosRuntime.dynamicColors.collectAsState()
            val isScreenActive by isForegroundState

            val scope = rememberCoroutineScope()
            var route by remember { mutableStateOf(TvOverlayRoute.HOME) }
            var apps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
            var currentQuote by remember { mutableStateOf(QuoteEngine.pickQuote(config)) }
            var reactionText by remember { mutableStateOf<String?>(null) }
            var isListening by remember { mutableStateOf(false) }
            var ramSnapshot by remember { mutableStateOf(AzosRuntime.getMemorySnapshot(this, currentQuote)) }

            fun showTransientReaction(text: String) {
                reactionText = text
                scope.launch {
                    delay(5500)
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
                                val nextFit = if (it.wallpaperFitMode == WallpaperFitMode.AUTO_ROTATE_CROP) {
                                    WallpaperFitMode.AMBIENT_BLUR_FILL
                                } else {
                                    WallpaperFitMode.AUTO_ROTATE_CROP
                                }
                                it.copy(wallpaperFitMode = nextFit)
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

            fun startVoiceListening() {
                if (ContextCompat.checkSelfPermission(this@TvMainActivity, Manifest.permission.RECORD_AUDIO)
                    != PackageManager.PERMISSION_GRANTED
                ) {
                    ActivityCompat.requestPermissions(this@TvMainActivity, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
                    showTransientReaction("فعّل إذن المايكروفون لتشغيل المساعد الصوتي")
                    return
                }
                if (!SpeechRecognizer.isRecognitionAvailable(this@TvMainActivity)) {
                    showTransientReaction("يمكنك إرسال أوامر للمساعد من تطبيق الجوال AZOS")
                    return
                }
                isListening = true
                runCatching {
                    speechRecognizer?.destroy()
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this@TvMainActivity).apply {
                        setRecognitionListener(object : RecognitionListener {
                            override fun onReadyForSpeech(params: Bundle?) = Unit
                            override fun onBeginningOfSpeech() = Unit
                            override fun onRmsChanged(rmsdB: Float) = Unit
                            override fun onBufferReceived(buffer: ByteArray?) = Unit
                            override fun onEndOfSpeech() { isListening = false }
                            override fun onError(error: Int) {
                                isListening = false
                                showTransientReaction("ما سمعتك زين، جرّب مرة ثانية")
                            }
                            override fun onResults(results: Bundle?) {
                                isListening = false
                                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                                if (!spoken.isNullOrBlank()) executeAiQuery(spoken)
                            }
                            override fun onPartialResults(partialResults: Bundle?) = Unit
                            override fun onEvent(eventType: Int, params: Bundle?) = Unit
                        })
                        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
                        }
                        startListening(i)
                    }
                }.onFailure {
                    isListening = false
                }
            }

            LaunchedEffect(Unit) {
                apps = AzosRuntime.loadInstalledApps(this@TvMainActivity)
                currentQuoteCache = currentQuote
                launch {
                    AzosRuntime.events.collect { ev ->
                        when (ev) {
                            AzosBusEvent.OpenAssistant -> startVoiceListening()
                            AzosBusEvent.OpenSettings -> route = TvOverlayRoute.SETTINGS
                            AzosBusEvent.OpenRemoteMapper -> route = TvOverlayRoute.REMOTE_MAPPER
                            AzosBusEvent.ToggleTurbo -> {
                                AzosRuntime.updateConfig(this@TvMainActivity) { it.copy(turboMode = !it.turboMode) }
                                AzosRuntime.runTurboCleanup(this@TvMainActivity)
                                showTransientReaction(if (AzosRuntime.config.value.turboMode) "وضع السرعة القصوى شغال ⚡" else "الوضع العادي مفعّل")
                            }
                            AzosBusEvent.NextQuote -> {
                                currentQuote = QuoteEngine.pickQuote(AzosRuntime.config.value, currentQuote)
                                currentQuoteCache = currentQuote
                            }
                            AzosBusEvent.RotateWallpaper -> {
                                AzosRuntime.updateConfig(this@TvMainActivity) {
                                    val next = if (it.wallpaperFitMode == WallpaperFitMode.AUTO_ROTATE_CROP) {
                                        WallpaperFitMode.AMBIENT_BLUR_FILL
                                    } else {
                                        WallpaperFitMode.AUTO_ROTATE_CROP
                                    }
                                    it.copy(wallpaperFitMode = next)
                                }
                                showTransientReaction("تم ضبط أبعاد الخلفية")
                            }
                            is AzosBusEvent.RunAiTextCommand -> executeAiQuery(ev.text)
                            is AzosBusEvent.ShowReaction -> showTransientReaction(ev.text)
                        }
                    }
                }
                while (true) {
                    ramSnapshot = AzosRuntime.getMemorySnapshot(this@TvMainActivity, currentQuote)
                    delay(8_000)
                }
            }

            AzosTheme(config = config, dynamicColors = dynamicColors) {
                when (route) {
                    TvOverlayRoute.HOME -> AzosHomeScreen(
                        config = config,
                        apps = apps,
                        currentQuote = currentQuote,
                        nowPlaying = nowPlaying,
                        reactionText = reactionText,
                        isListening = isListening,
                        isScreenActive = isScreenActive,
                        appRamMb = ramSnapshot.appRamMb,
                        onLaunchApp = { app ->
                            val launch = packageManager.getLeanbackLaunchIntentForPackage(app.packageName)
                                ?: packageManager.getLaunchIntentForPackage(app.packageName)
                            if (launch != null) startActivity(launch)
                        },
                        onOpenSettings = { route = TvOverlayRoute.SETTINGS },
                        onOpenRemoteMapper = { route = TvOverlayRoute.REMOTE_MAPPER },
                        onOpenAssistant = { startVoiceListening() },
                        onToggleTurbo = {
                            AzosRuntime.updateConfig(this) { it.copy(turboMode = !it.turboMode) }
                            AzosRuntime.runTurboCleanup(this)
                        },
                        onRefreshQuote = {
                            currentQuote = QuoteEngine.pickQuote(config, currentQuote)
                            currentQuoteCache = currentQuote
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
        if (intent?.action == Intent.ACTION_ASSIST) {
            AzosRuntime.emitEvent(AzosBusEvent.OpenAssistant)
            return
        }
        when (intent?.getStringExtra("azos_command")) {
            "OPEN_ASSISTANT" -> AzosRuntime.emitEvent(AzosBusEvent.OpenAssistant)
            "OPEN_SETTINGS" -> AzosRuntime.emitEvent(AzosBusEvent.OpenSettings)
            "OPEN_REMOTE_MAPPER" -> AzosRuntime.emitEvent(AzosBusEvent.OpenRemoteMapper)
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
        // Immediately pause & release any video wallpaper decoder when leaving Home to save RAM!
        isForegroundState.value = false
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        phoneBridge?.stop()
        super.onDestroy()
    }
}
