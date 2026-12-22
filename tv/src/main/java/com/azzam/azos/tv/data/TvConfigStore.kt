package com.azzam.azos.tv.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.drawable.Drawable
import android.media.session.MediaController
import android.net.Uri
import android.os.Environment
import androidx.palette.graphics.Palette
import com.azzam.azos.shared.model.AzosConfig
import com.azzam.azos.shared.model.MediaNowPlaying
import com.azzam.azos.shared.model.TvStatusSnapshot
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface

data class InstalledAppInfo(
    val label: String,
    val packageName: String,
    val icon: Drawable? = null
)

data class LiveMediaState(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val packageName: String = "",
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val albumArt: Bitmap? = null,
    val dominantColorHex: Long = 0xFF1A3A1EL,
    val secondaryColorHex: Long = 0xFF0A160CL
)

sealed class AzosBusEvent {
    data object OpenAssistant : AzosBusEvent()
    data object ToggleTurbo : AzosBusEvent()
    data object NextQuote : AzosBusEvent()
    data object OpenSettings : AzosBusEvent()
    data object OpenRemoteMapper : AzosBusEvent()
    data object OpenMusicStage : AzosBusEvent()
    data object RotateWallpaper : AzosBusEvent()
    data class RunAiTextCommand(val text: String) : AzosBusEvent()
    data class ShowReaction(val text: String, val accentHex: Long? = null) : AzosBusEvent()
}

object AzosRuntime {
    private const val PREFS_NAME = "azos_launcher_prefs"
    private const val KEY_CONFIG = "azos_config_json"
    private val gson = Gson()

    private val _config = MutableStateFlow(AzosConfig())
    val config = _config.asStateFlow()

    private val _nowPlaying = MutableStateFlow(MediaNowPlaying())
    val nowPlaying = _nowPlaying.asStateFlow()

    private val _liveMedia = MutableStateFlow(LiveMediaState())
    val liveMedia = _liveMedia.asStateFlow()

    private val _dynamicColors = MutableStateFlow(Pair(0xFF38BDF8L, 0xFFF59E0BL))
    val dynamicColors = _dynamicColors.asStateFlow()

    private val _events = MutableSharedFlow<AzosBusEvent>(extraBufferCapacity = 16)
    val events = _events.asSharedFlow()

    @Volatile
    private var activeMediaController: MediaController? = null

    @Volatile
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_CONFIG, null)
            if (!raw.isNullOrBlank()) {
                runCatching {
                    val loaded = gson.fromJson(raw, AzosConfig::class.java)
                    if (loaded != null) {
                        _config.value = loaded.copy(
                            remoteMappings = loaded.remoteMappings.ifEmpty { AzosConfig.defaultRemoteMappings() }
                        )
                    }
                }
            }
            initialized = true
        }
    }

    fun updateConfig(context: Context, transform: (AzosConfig) -> AzosConfig) {
        val updated = transform(_config.value)
        _config.value = updated
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_CONFIG, gson.toJson(updated)).apply()
    }

    fun replaceConfig(context: Context, newConfig: AzosConfig) {
        _config.value = newConfig
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_CONFIG, gson.toJson(newConfig)).apply()
    }

    fun setActiveMediaController(controller: MediaController?) {
        activeMediaController = controller
    }

    fun mediaPlayPause() {
        val ctrl = activeMediaController ?: return
        runCatching {
            if (_liveMedia.value.isPlaying) ctrl.transportControls.pause()
            else ctrl.transportControls.play()
        }
    }

    fun mediaNext() {
        runCatching { activeMediaController?.transportControls?.skipToNext() }
    }

    fun mediaPrevious() {
        runCatching { activeMediaController?.transportControls?.skipToPrevious() }
    }

    fun updateLiveMedia(state: LiveMediaState) {
        _liveMedia.value = state
        _nowPlaying.value = MediaNowPlaying(
            title = state.title,
            artist = state.artist,
            packageName = state.packageName,
            isPlaying = state.isPlaying,
            dominantColorHex = state.dominantColorHex,
            secondaryColorHex = state.secondaryColorHex
        )
    }

    fun updateNowPlaying(media: MediaNowPlaying) {
        _nowPlaying.value = media
    }

    fun updateDynamicColors(primary: Long, secondary: Long) {
        _dynamicColors.value = Pair(primary, secondary)
    }

    fun emitEvent(event: AzosBusEvent) {
        _events.tryEmit(event)
    }

    fun copyPickedUriToMediaDir(context: Context, uri: Uri, fileName: String): File? {
        return runCatching {
            val dir = File(context.filesDir, "azos_media").apply { mkdirs() }
            val out = File(dir, fileName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            }
            if (out.exists() && out.length() > 0) out else null
        }.getOrNull()
    }

    fun loadInstalledApps(context: Context): List<InstalledAppInfo> {
        val pm = context.packageManager
        val seen = LinkedHashMap<String, InstalledAppInfo>()

        val intents = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        )
        for (intent in intents) {
            val resolved = runCatching {
                pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            }.getOrDefault(emptyList())
            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == context.packageName) continue
                if (!seen.containsKey(pkg)) {
                    val label = runCatching { ri.loadLabel(pm).toString() }.getOrDefault(pkg)
                    val icon = runCatching { ri.loadIcon(pm) }.getOrNull()
                    seen[pkg] = InstalledAppInfo(label = label, packageName = pkg, icon = icon)
                }
            }
        }
        return seen.values.sortedBy { it.label.lowercase() }
    }

    fun scanLocalFiles(context: Context, extensions: Set<String>): List<File> {
        val dirs = mutableListOf<File>()
        dirs.add(File(context.filesDir, "azos_media"))
        dirs.add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS))
        dirs.add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES))
        dirs.add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES))
        dirs.add(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS))
        dirs.add(File("/sdcard/Fonts"))
        dirs.add(File("/sdcard/Download"))

        val storageRoot = File("/storage")
        storageRoot.listFiles()?.forEach { vol ->
            if (vol.isDirectory && vol.name != "self" && vol.name != "emulated") {
                dirs.add(vol)
                dirs.add(File(vol, "Fonts"))
                dirs.add(File(vol, "Download"))
            }
        }

        val results = LinkedHashMap<String, File>()
        for (dir in dirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            runCatching {
                dir.listFiles()?.forEach { f ->
                    if (f.isFile && extensions.contains(f.extension.lowercase())) {
                        results[f.absolutePath] = f
                    }
                }
            }
        }
        return results.values.sortedBy { it.name.lowercase() }
    }

    suspend fun loadOptimized1080pBitmap(
        pathOrFile: File,
        rotationDegrees: Int,
        turboMode: Boolean
    ): Pair<Bitmap?, Pair<Long, Long>?> = withContext(Dispatchers.IO) {
        if (!pathOrFile.exists()) return@withContext Pair(null, null)
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(pathOrFile.absolutePath, bounds)
            val targetW = if (turboMode) 960 else 1920
            val targetH = if (turboMode) 540 else 1080
            var sample = 1
            while ((bounds.outWidth / sample) > targetW * 2 || (bounds.outHeight / sample) > targetH * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = if (turboMode) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
            }
            var bmp = BitmapFactory.decodeFile(pathOrFile.absolutePath, opts) ?: return@withContext Pair(null, null)

            val deg = ((rotationDegrees % 360) + 360) % 360
            if (deg != 0) {
                val matrix = Matrix().apply { postRotate(deg.toFloat()) }
                val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
                if (rotated != bmp) bmp.recycle()
                bmp = rotated
            }

            val palette = Palette.from(bmp).maximumColorCount(8).generate()
            val primary = palette.getVibrantColor(palette.getLightVibrantColor(0xFF38BDF8.toInt())).toLong() and 0xFFFFFFFFL
            val secondary = palette.getMutedColor(palette.getDarkVibrantColor(0xFFF59E0B.toInt())).toLong() and 0xFFFFFFFFL
            Pair(bmp, Pair(primary, secondary))
        }.getOrElse { Pair(null, null) }
    }

    fun getMemorySnapshot(context: Context, currentQuote: String): TvStatusSnapshot {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val totalMb = (mi.totalMem / (1024 * 1024)).toInt().coerceAtLeast(1024)
        val freeMb = (mi.availMem / (1024 * 1024)).toInt()

        val rt = Runtime.getRuntime()
        val appHeapMb = ((rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)).toInt()
        val nativeMb = (android.os.Debug.getNativeHeapAllocatedSize() / (1024 * 1024)).toInt()
        val estimatedAppRam = (appHeapMb + nativeMb).coerceIn(22, 180)

        return TvStatusSnapshot(
            deviceName = "AZOS TV",
            appRamMb = estimatedAppRam,
            totalRamMb = totalMb,
            freeRamMb = freeMb,
            turboMode = _config.value.turboMode,
            currentQuote = currentQuote,
            nowPlayingTitle = _nowPlaying.value.title,
            ipAddress = getLocalIpAddress()
        )
    }

    fun runTurboCleanup(context: Context) {
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val apps = loadInstalledApps(context)
            for (app in apps) {
                if (app.packageName != context.packageName) {
                    runCatching { am.killBackgroundProcesses(app.packageName) }
                }
            }
            System.gc()
        }
    }

    fun getLocalIpAddress(): String {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return@runCatching addr.hostAddress.orEmpty()
                    }
                }
            }
            "127.0.0.1"
        }.getOrDefault("127.0.0.1")
    }
}
