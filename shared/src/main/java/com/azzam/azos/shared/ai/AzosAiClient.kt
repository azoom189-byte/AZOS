package com.azzam.azos.shared.ai

import com.azzam.azos.shared.model.AiActionResult
import com.azzam.azos.shared.model.AiProvider
import com.azzam.azos.shared.model.AzosConfig
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

object AzosAiClient {
    private val gson = Gson()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()

    private val localReactions = listOf(
        "أغنية ممتازة، ذوقك رايق الليلة",
        "اختيار فخم، استمتع بالجو",
        "المقطع هذا يضبط المزاج صح",
        "اختيارك دايم في محله يا عزام",
        "جو هادي ورايق مع هالمقطع",
        "نغمة تليق بسكون الشاشة"
    )

    suspend fun handleCommand(
        userText: String,
        config: AzosConfig,
        installedApps: List<Pair<String, String>>
    ): AiActionResult {
        val local = tryLocalCommand(userText, installedApps)
        if (local != null) return local

        if (config.aiProvider == AiProvider.LOCAL_OFFLINE || config.apiKey.isBlank()) {
            return AiActionResult(
                replyText = "سمعتك يا ${config.userName}: \"$userText\" — أضف مفتاح API مجاني (Gemini أو Groq) من خانة المساعد عشان أجاوبك بذكاء كامل.",
                action = "reply"
            )
        }

        val appListHint = installedApps.take(25).joinToString(", ") { "${it.first} (${it.second})" }
        val systemPrompt = """
            أنت مساعد AZOS الذكي المدمج في نظام تلفزيون عزام المطيري.
            تحدث بلهجة سعودية ذكية ومختصرة وراقية (سطر أو سطرين فقط).
            أجب دائماً بصيغة JSON فقط بدون أي نص خارج JSON:
            {"reply":"ردك القصير بالعربي","action":"reply|open_app|toggle_turbo|next_quote|rotate_wallpaper|volume_up|volume_down|volume_mute|open_settings|remap_button","target":"اسم الحزمة أو اسم الزر مثل NETFLIX أو XIAOMI_TV_PLUS أو YOUTUBE","extra":"اسم التطبيق أو الإجراء عند remap_button"}
            التطبيقات المثبتة: $appListHint
        """.trimIndent()

        return runCatching {
            val rawReply = when (config.aiProvider) {
                AiProvider.GEMINI_FREE -> callGeminiFree(config.apiKey, systemPrompt, userText)
                AiProvider.GROQ_FREE -> callOpenAiCompatible(
                    url = "https://api.groq.com/openai/v1/chat/completions",
                    apiKey = config.apiKey,
                    model = "llama-3.3-70b-versatile",
                    systemPrompt = systemPrompt,
                    userText = userText
                )
                AiProvider.OPENROUTER_FREE -> callOpenAiCompatible(
                    url = "https://openrouter.ai/api/v1/chat/completions",
                    apiKey = config.apiKey,
                    model = config.openRouterModel.ifBlank { "google/gemini-2.0-flash-exp:free" },
                    systemPrompt = systemPrompt,
                    userText = userText
                )
                AiProvider.LOCAL_OFFLINE -> ""
            }
            parseJsonAction(rawReply)
        }.getOrElse {
            AiActionResult(
                replyText = "تعذر الاتصال بالسحابة حالياً، لكن الأوامر المحلية شغالة معك.",
                action = "reply"
            )
        }
    }

    suspend fun generateMediaReaction(
        title: String,
        artist: String,
        config: AzosConfig
    ): String {
        if (title.isBlank()) return localReactions.random()
        if (config.aiProvider == AiProvider.LOCAL_OFFLINE || config.apiKey.isBlank()) {
            val shortTitle = title.take(28)
            return when {
                artist.isNotBlank() -> "أغنية ممتازة — $shortTitle"
                else -> "${localReactions.random()} • $shortTitle"
            }
        }
        val prompt = "المستخدم شغّل الآن: \"$title\" ${if (artist.isNotBlank()) "لـ $artist" else ""}. اكتب تعليقاً عربياً سعودياً ذكياً ونابضاً بالحياة قصيراً جداً (من 4 إلى 8 كلمات فقط بدون علامات تنصيص)."
        return runCatching {
            val raw = when (config.aiProvider) {
                AiProvider.GEMINI_FREE -> callGeminiFree(config.apiKey, "أنت مساعد ذكي حي في تلفزيون AZOS.", prompt)
                AiProvider.GROQ_FREE -> callOpenAiCompatible(
                    "https://api.groq.com/openai/v1/chat/completions",
                    config.apiKey,
                    "llama-3.1-8b-instant",
                    "أنت مساعد ذكي حي في تلفزيون AZOS.",
                    prompt
                )
                AiProvider.OPENROUTER_FREE -> callOpenAiCompatible(
                    "https://openrouter.ai/api/v1/chat/completions",
                    config.apiKey,
                    config.openRouterModel.ifBlank { "google/gemini-2.0-flash-exp:free" },
                    "أنت مساعد ذكي حي في تلفزيون AZOS.",
                    prompt
                )
                AiProvider.LOCAL_OFFLINE -> ""
            }.trim().replace("\"", "")
            raw.ifBlank { localReactions.random() }.take(70)
        }.getOrElse { localReactions.random() }
    }

    private fun tryLocalCommand(
        text: String,
        installedApps: List<Pair<String, String>>
    ): AiActionResult? {
        val q = text.trim().lowercase()

        if (q.contains("وضع السرعة") || q.contains("تيربو") || q.contains("turbo") || q.contains("سرع النظام")) {
            return AiActionResult("أبشر، فعّلت وضع السرعة القصوى ونزّلت استهلاك الرام.", "toggle_turbo")
        }
        if (q.contains("ارفع الصوت") || q.contains("علي الصوت") || q.contains("volume up")) {
            return AiActionResult("رفعت الصوت لك.", "volume_up")
        }
        if (q.contains("خفض الصوت") || q.contains("نزل الصوت") || q.contains("وطي الصوت") || q.contains("volume down")) {
            return AiActionResult("خفّضت الصوت لك.", "volume_down")
        }
        if (q.contains("اكتم") || q.contains("كتم") || q.contains("mute")) {
            return AiActionResult("كتمت الصوت.", "volume_mute")
        }
        if (q.contains("اضبط الخلفية") || q.contains("تدوير الخلفية") || q.contains("ابعاد الخلفية") || q.contains("أبعاد الخلفية")) {
            return AiActionResult("ضبطت أبعاد الخلفية لـ 1080p.", "rotate_wallpaper")
        }
        if (q.contains("عبارة") || q.contains("بيت شعر") || q.contains("اقتباس")) {
            return AiActionResult("تفضل عبارة جديدة على شاشتك.", "next_quote")
        }
        if (q.contains("الاعدادات") || q.contains("الإعدادات") || q.contains("settings")) {
            return AiActionResult("فتحت لك لوحة إعدادات AZOS.", "open_settings")
        }
        if ((q.contains("زر") && (q.contains("نتفلكس") || q.contains("نتفليكس") || q.contains("netflix"))) &&
            (q.contains("bitchord") || q.contains("بتكورد") || q.contains("بيت كورد"))
        ) {
            val pkg = installedApps.firstOrNull { it.first.contains("bitchord", true) }?.second ?: "com.dev.bitchord"
            return AiActionResult("تم، ربطت زر Netflix يفتح لك BitChord مباشرة.", "remap_button", "NETFLIX", pkg)
        }

        if (q.startsWith("افتح") || q.startsWith("شغل") || q.startsWith("open")) {
            val cleanTarget = q
                .removePrefix("افتح").removePrefix("شغل").removePrefix("open")
                .replace("لي", "").replace("تطبيق", "").trim()
            if (cleanTarget.isNotBlank()) {
                val alias = when {
                    cleanTarget.contains("يوتيوب") || cleanTarget.contains("يوت") -> "youtube"
                    cleanTarget.contains("نتفلكس") || cleanTarget.contains("نتفليكس") -> "netflix"
                    cleanTarget.contains("بتكورد") || cleanTarget.contains("بيت كورد") || cleanTarget.contains("bitchord") -> "bitchord"
                    cleanTarget.contains("برايم") -> "prime"
                    else -> cleanTarget
                }
                val match = installedApps.firstOrNull { (label, pkg) ->
                    label.lowercase().contains(alias) || pkg.lowercase().contains(alias)
                }
                if (match != null) {
                    return AiActionResult("جاري فتح ${match.first}.", "open_app", match.second)
                }
            }
        }
        return null
    }

    private suspend fun callGeminiFree(apiKey: String, systemPrompt: String, userText: String): String =
        withContext(Dispatchers.IO) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey"
            val payload = JsonObject().apply {
                add("contents", gson.toJsonTree(listOf(
                    mapOf("role" to "user", "parts" to listOf(mapOf("text" to "$systemPrompt\n\nالمستخدم: $userText")))
                )))
            }
            val req = Request.Builder()
                .url(url)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val root = JsonParser.parseString(body).asJsonObject
                root.getAsJsonArray("candidates")
                    ?.firstOrNull()?.asJsonObject
                    ?.getAsJsonObject("content")
                    ?.getAsJsonArray("parts")
                    ?.firstOrNull()?.asJsonObject
                    ?.get("text")?.asString.orEmpty()
            }
        }

    private suspend fun callOpenAiCompatible(
        url: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userText: String
    ): String = withContext(Dispatchers.IO) {
        val payload = mapOf(
            "model" to model,
            "temperature" to 0.5,
            "messages" to listOf(
                mapOf("role" to "system", "content" to systemPrompt),
                mapOf("role" to "user", "content" to userText)
            )
        )
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(gson.toJson(payload).toRequestBody(jsonMediaType))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            val root = JsonParser.parseString(body).asJsonObject
            root.getAsJsonArray("choices")
                ?.firstOrNull()?.asJsonObject
                ?.getAsJsonObject("message")
                ?.get("content")?.asString.orEmpty()
        }
    }

    private fun parseJsonAction(raw: String): AiActionResult {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start in 0 until end) {
            runCatching {
                val obj = JsonParser.parseString(raw.substring(start, end + 1)).asJsonObject
                return AiActionResult(
                    replyText = obj.get("reply")?.asString.orEmpty().ifBlank { raw.trim() },
                    action = obj.get("action")?.asString.orEmpty().ifBlank { "reply" },
                    target = obj.get("target")?.asString.orEmpty(),
                    extra = obj.get("extra")?.asString.orEmpty()
                )
            }
        }
        return AiActionResult(replyText = raw.trim().ifBlank { "تم." }, action = "reply")
    }
}
