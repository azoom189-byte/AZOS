package com.azzam.azos.shared.cloud

import com.azzam.azos.shared.model.AzosConfig
import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

object GitHubCloudSync {
    private val gson = Gson()
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    /**
     * Pushes AzosConfig (without leaking secrets) to a private GitHub Gist.
     * Returns the Gist ID on success.
     */
    suspend fun pushConfigToGist(config: AzosConfig): Result<String> = withContext(Dispatchers.IO) {
        if (config.githubToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("أضف GitHub Token أولاً في خانة السحابة"))
        }
        runCatching {
            val safeConfig = config.copy(githubToken = "")
            val payload = mapOf(
                "description" to "AZOS TV Launcher Cloud Sync Backup",
                "public" to false,
                "files" to mapOf(
                    "azos_config.json" to mapOf("content" to gson.toJson(safeConfig))
                )
            )
            val isUpdate = config.githubGistId.isNotBlank()
            val url = if (isUpdate) {
                "https://api.github.com/gists/${config.githubGistId.trim()}"
            } else {
                "https://api.github.com/gists"
            }
            val builder = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer ${config.githubToken.trim()}")
                .header("Accept", "application/vnd.github+json")
            val body = gson.toJson(payload).toRequestBody(jsonType)
            val req = if (isUpdate) builder.patch(body).build() else builder.post(body).build()

            client.newCall(req).execute().use { resp ->
                val respStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("فشل الرفع للسحابة (${resp.code})")
                val obj = JsonParser.parseString(respStr).asJsonObject
                obj.get("id").asString
            }
        }
    }

    suspend fun pullConfigFromGist(token: String, gistId: String): Result<AzosConfig> = withContext(Dispatchers.IO) {
        if (gistId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("أدخل Gist ID أولاً"))
        }
        runCatching {
            val reqBuilder = Request.Builder()
                .url("https://api.github.com/gists/${gistId.trim()}")
                .header("Accept", "application/vnd.github+json")
            if (token.isNotBlank()) {
                reqBuilder.header("Authorization", "Bearer ${token.trim()}")
            }
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val respStr = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("فشل الاسترجاع من السحابة (${resp.code})")
                val obj = JsonParser.parseString(respStr).asJsonObject
                val content = obj.getAsJsonObject("files")
                    ?.getAsJsonObject("azos_config.json")
                    ?.get("content")?.asString
                    ?: error("ملف azos_config.json غير موجود")
                gson.fromJson(content, AzosConfig::class.java).copy(
                    githubToken = token,
                    githubGistId = gistId
                )
            }
        }
    }
}
