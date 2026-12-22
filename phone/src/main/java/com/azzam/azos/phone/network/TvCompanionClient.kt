package com.azzam.azos.phone.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.azzam.azos.shared.model.AzosConfig
import com.azzam.azos.shared.model.AzosProtocol
import com.azzam.azos.shared.model.TvStatusSnapshot
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class TvCompanionClient(private val context: Context) {
    private val gson = Gson()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val binaryType = "application/octet-stream".toMediaType()
    private val http = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private var nsdManager: NsdManager? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    fun startDiscovery(onFound: (String) -> Unit) {
        runCatching {
            val mgr = context.getSystemService(Context.NSD_SERVICE) as NsdManager
            nsdManager = mgr
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String?) = Unit
                override fun onServiceFound(service: NsdServiceInfo) {
                    if (service.serviceType.contains("azos")) {
                        mgr.resolveService(service, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(serviceInfo: NsdServiceInfo?, errorCode: Int) = Unit
                            override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                                val host = serviceInfo.host?.hostAddress ?: return
                                onFound(host)
                            }
                        })
                    }
                }
                override fun onServiceLost(service: NsdServiceInfo?) = Unit
                override fun onDiscoveryStopped(serviceType: String?) = Unit
                override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit
                override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) = Unit
            }
            discoveryListener = listener
            mgr.discoverServices(AzosProtocol.NSD_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    fun stopDiscovery() {
        runCatching { discoveryListener?.let { nsdManager?.stopServiceDiscovery(it) } }
    }

    suspend fun fetchStatus(host: String): Result<TvStatusSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url("http://$host:${AzosProtocol.SERVER_PORT}/api/status").build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                gson.fromJson(resp.body?.string().orEmpty(), TvStatusSnapshot::class.java)
            }
        }
    }

    suspend fun fetchConfig(host: String): Result<AzosConfig> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url("http://$host:${AzosProtocol.SERVER_PORT}/api/config").build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                gson.fromJson(resp.body?.string().orEmpty(), AzosConfig::class.java)
            }
        }
    }

    suspend fun pushConfig(host: String, config: AzosConfig): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("http://$host:${AzosProtocol.SERVER_PORT}/api/config")
                .post(gson.toJson(config).toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
            }
        }
    }

    suspend fun sendCommand(host: String, command: String, text: String = ""): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = gson.toJson(mapOf("command" to command, "text" to text))
            val req = Request.Builder()
                .url("http://$host:${AzosProtocol.SERVER_PORT}/api/command")
                .post(payload.toRequestBody(jsonType))
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
            }
        }
    }

    suspend fun uploadFile(host: String, type: String, fileName: String, bytes: ByteArray): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("http://$host:${AzosProtocol.SERVER_PORT}/api/upload/$type")
                    .header("X-AZOS-Filename", fileName)
                    .post(bytes.toRequestBody(binaryType))
                    .build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                }
            }
        }
}
