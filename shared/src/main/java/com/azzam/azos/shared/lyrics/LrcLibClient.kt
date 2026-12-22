package com.azzam.azos.shared.lyrics

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class LyricLine(
    val timeMs: Long,
    val text: String
)

object LrcLibClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val timeRegex = Regex("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?]")

    suspend fun fetchLyrics(title: String, artist: String): List<LyricLine> = withContext(Dispatchers.IO) {
        if (title.isBlank()) return@withContext emptyList()
        runCatching {
            val q = URLEncoder.encode("$title $artist".trim(), "UTF-8")
            val req = Request.Builder()
                .url("https://lrclib.net/api/search?q=$q")
                .header("User-Agent", "AZOS-TV/2.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string().orEmpty()
                val arr = JsonParser.parseString(body).asJsonArray
                if (arr.size() == 0) return@use emptyList()

                val best = arr.firstOrNull { el ->
                    el.asJsonObject.get("syncedLyrics")?.let { !it.isJsonNull && it.asString.isNotBlank() } == true
                }?.asJsonObject ?: arr[0].asJsonObject

                val synced = best.get("syncedLyrics")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                if (synced.isNotBlank()) {
                    return@use parseLrc(synced)
                }
                val plain = best.get("plainLyrics")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
                if (plain.isNotBlank()) {
                    return@use plain.lines()
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .mapIndexed { idx, line -> LyricLine(idx * 4500L, line) }
                }
                emptyList()
            }
        }.getOrDefault(emptyList())
    }

    private fun parseLrc(raw: String): List<LyricLine> {
        val result = mutableListOf<LyricLine>()
        for (line in raw.lines()) {
            val matches = timeRegex.findAll(line).toList()
            if (matches.isEmpty()) continue
            val text = line.replace(timeRegex, "").trim()
            if (text.isBlank()) continue
            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracStr = m.groupValues[3]
                val ms = when (fracStr.length) {
                    1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                    3 -> fracStr.toLongOrNull() ?: 0L
                    else -> 0L
                }
                result.add(LyricLine(min * 60_000L + sec * 1000L + ms, text))
            }
        }
        return result.sortedBy { it.timeMs }
    }
}
