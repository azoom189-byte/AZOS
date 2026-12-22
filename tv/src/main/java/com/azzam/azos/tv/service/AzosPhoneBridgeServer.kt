package com.azzam.azos.tv.service

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.azzam.azos.shared.model.AzosConfig
import com.azzam.azos.shared.model.AzosProtocol
import com.azzam.azos.shared.model.WallpaperMode
import com.azzam.azos.tv.data.AzosBusEvent
import com.azzam.azos.tv.data.AzosRuntime
import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.ServerSocket
import java.net.Socket

/**
 * Ultra-lightweight (<2 MB RAM) local HTTP/JSON bridge server + NSD broadcaster
 * allowing the AZOS Phone Companion APK to auto-discover and control the TV over Wi-Fi.
 */
class AzosPhoneBridgeServer(
    private val context: Context,
    private val currentQuoteProvider: () -> String
) {
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var nsdManager: NsdManager? = null
    private var nsdListener: NsdManager.RegistrationListener? = null

    fun start() {
        if (serverSocket != null) return
        scope.launch {
            runCatching {
                val ss = ServerSocket(AzosProtocol.SERVER_PORT)
                serverSocket = ss
                registerNsd()
                while (isActive && !ss.isClosed) {
                    val client = ss.accept()
                    launch { handleClient(client) }
                }
            }
        }
    }

    fun stop() {
        runCatching { nsdListener?.let { nsdManager?.unregisterService(it) } }
        runCatching { serverSocket?.close() }
        serverSocket = null
        scope.cancel()
    }

    private fun registerNsd() {
        runCatching {
            val mgr = context.getSystemService(Context.NSD_SERVICE) as NsdManager
            nsdManager = mgr
            val info = NsdServiceInfo().apply {
                serviceName = AzosProtocol.NSD_SERVICE_NAME
                serviceType = AzosProtocol.NSD_SERVICE_TYPE
                port = AzosProtocol.SERVER_PORT
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(serviceInfo: NsdServiceInfo?) = Unit
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) = Unit
                override fun onServiceUnregistered(serviceInfo: NsdServiceInfo?) = Unit
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) = Unit
            }
            nsdListener = listener
            mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            val input = BufferedInputStream(s.getInputStream())
            val headerBytes = ByteArrayOutputStream()
            var prev = -1
            var state = 0
            while (true) {
                val b = input.read()
                if (b == -1) break
                headerBytes.write(b)
                state = when {
                    b == '\r'.code && (state == 0 || state == 2) -> state + 1
                    b == '\n'.code && (state == 1 || state == 3) -> state + 1
                    else -> 0
                }
                prev = b
                if (state == 4) break
                if (headerBytes.size() > 16384) break
            }
            val headerText = headerBytes.toString(Charsets.UTF_8.name())
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull().orEmpty().split(" ")
            if (requestLine.size < 2) return
            val method = requestLine[0]
            val path = requestLine[1]

            var contentLength = 0
            var uploadName = "upload.bin"
            for (line in lines.drop(1)) {
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val k = line.substring(0, idx).trim().lowercase()
                    val v = line.substring(idx + 1).trim()
                    if (k == "content-length") contentLength = v.toIntOrNull() ?: 0
                    if (k == "x-azos-filename") uploadName = v.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                }
            }

            val bodyBytes = if (contentLength > 0 && contentLength < 45 * 1024 * 1024) {
                val buf = ByteArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                    val r = input.read(buf, readTotal, contentLength - readTotal)
                    if (r <= 0) break
                    readTotal += r
                }
                buf.copyOf(readTotal)
            } else {
                ByteArray(0)
            }

            val responseJson = when {
                method == "GET" && path == "/api/status" -> {
                    gson.toJson(AzosRuntime.getMemorySnapshot(context, currentQuoteProvider()))
                }
                method == "GET" && path == "/api/config" -> {
                    gson.toJson(AzosRuntime.config.value)
                }
                method == "POST" && path == "/api/config" -> {
                    val updated = gson.fromJson(bodyBytes.toString(Charsets.UTF_8), AzosConfig::class.java)
                    if (updated != null) AzosRuntime.replaceConfig(context, updated)
                    """{"ok":true}"""
                }
                method == "POST" && path == "/api/command" -> {
                    val obj = JsonParser.parseString(bodyBytes.toString(Charsets.UTF_8)).asJsonObject
                    val cmd = obj.get("command")?.asString.orEmpty()
                    val text = obj.get("text")?.asString.orEmpty()
                    when (cmd) {
                        "turbo" -> AzosRuntime.emitEvent(AzosBusEvent.ToggleTurbo)
                        "next_quote" -> AzosRuntime.emitEvent(AzosBusEvent.NextQuote)
                        "rotate_wallpaper" -> AzosRuntime.emitEvent(AzosBusEvent.RotateWallpaper)
                        "open_settings" -> AzosRuntime.emitEvent(AzosBusEvent.OpenSettings)
                        "open_assistant" -> AzosRuntime.emitEvent(AzosBusEvent.OpenAssistant)
                        "ai_text" -> if (text.isNotBlank()) AzosRuntime.emitEvent(AzosBusEvent.RunAiTextCommand(text))
                    }
                    """{"ok":true}"""
                }
                method == "POST" && path.startsWith("/api/upload/") -> {
                    val type = path.removePrefix("/api/upload/")
                    val dir = File(context.filesDir, "azos_media").apply { mkdirs() }
                    val outFile = File(dir, uploadName)
                    outFile.writeBytes(bodyBytes)
                    AzosRuntime.updateConfig(context) { cfg ->
                        when (type) {
                            "font" -> cfg.copy(customFontPath = outFile.absolutePath)
                            "video" -> cfg.copy(wallpaperMode = WallpaperMode.LOCAL_VIDEO, wallpaperUri = outFile.absolutePath)
                            else -> cfg.copy(wallpaperMode = WallpaperMode.LOCAL_IMAGE, wallpaperUri = outFile.absolutePath)
                        }
                    }
                    """{"ok":true,"path":"${outFile.absolutePath}"}"""
                }
                else -> """{"ok":false,"error":"not_found"}"""
            }

            val respBytes = responseJson.toByteArray(Charsets.UTF_8)
            val httpResp = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${respBytes.size}\r\nConnection: close\r\n\r\n"
            s.getOutputStream().write(httpResp.toByteArray(Charsets.UTF_8))
            s.getOutputStream().write(respBytes)
            s.getOutputStream().flush()
        }
    }
}
