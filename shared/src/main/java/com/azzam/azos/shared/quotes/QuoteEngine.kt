package com.azzam.azos.shared.quotes

import com.azzam.azos.shared.model.AzosConfig
import com.azzam.azos.shared.model.QuoteMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.random.Random

object QuoteEngine {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    val builtInArabicQuotes: List<String> = listOf(
        "والليلُ ينسجُ من سكونِكَ نغمةً .. تُبقي ضياءَ الروحِ في وجدانِنا",
        "على قدرِ أهلِ العزمِ تأتي العزائمُ .. وتأتي على قدرِ الكرامِ المكارمُ",
        "إذا غامرتَ في شرفٍ مرومِ .. فلا تقنعْ بما دونَ النجومِ",
        "في هدوء الليلِ تتضحُ التفاصيلُ التي يُخفيها صخبُ النهار",
        "الأشياء الجميلة لا تطلب انتباهاً؛ حضورها الهادئ يكفي",
        "ذوقك في التفاصيل هو توقيعك الذي لا يُشبه أحداً",
        "ما كلُّ ما يتمنى المرءُ يدركُهُ .. تجري الرياحُ بما لا تشتهي السفنُ",
        "ومن لم يعانقْهُ شوقُ الحياةِ .. تبخّرَ في جوّها واندثرْ",
        "تأنَّ في خطوتِكَ، فالعظمةُ تُبنى على مهلٍ وثبات",
        "سكونُ الشاشةِ وصفاءُ الفكرةِ بدايةُ كل إبداعٍ حقيقي",
        "وما نيلُ المطالبِ بالتمني .. ولكن تُؤخذُ الدنيا غلابا",
        "كن كالغيمِ أينما حلَّ نفع، وأينما مرَّ ترك أثراً جميلاً"
    )

    fun parseCustomQuotes(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.lines()
            .map { it.trim() }
            .filter { it.length >= 6 }
            .distinct()
    }

    fun pickQuote(config: AzosConfig, previous: String = ""): String {
        val userList = parseCustomQuotes(config.customQuotesText)
        val webList = config.cachedWebQuotes.filter { it.length >= 8 }

        val pool = when (config.quoteMode) {
            QuoteMode.USER_CUSTOM -> userList.ifEmpty { builtInArabicQuotes }
            QuoteMode.WEB_SOURCE -> webList.ifEmpty { builtInArabicQuotes }
            QuoteMode.SMART_AUTO -> builtInArabicQuotes
            QuoteMode.MIXED -> (userList + webList + builtInArabicQuotes).distinct()
        }

        if (pool.isEmpty()) return builtInArabicQuotes.first()
        if (pool.size == 1) return pool.first()

        val candidates = pool.filterNot { it == previous }
        return candidates[Random.nextInt(candidates.size)]
    }

    suspend fun fetchQuotesFromUrls(urls: List<String>): List<String> = withContext(Dispatchers.IO) {
        val collected = mutableListOf<String>()
        for (rawUrl in urls.map { it.trim() }.filter { it.startsWith("http") }.take(5)) {
            runCatching {
                val request = Request.Builder()
                    .url(rawUrl)
                    .header("User-Agent", "Mozilla/5.0 (Android 14; AZOS)")
                    .build()
                httpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string().orEmpty().take(120_000)
                    val extracted = extractCleanLinesFromHtml(body)
                    collected.addAll(extracted.take(25))
                }
            }
        }
        collected.distinct().take(80)
    }

    private fun extractCleanLinesFromHtml(html: String): List<String> {
        val noScripts = html
            .replace(Regex("(?is)<script.*?</script>"), " ")
            .replace(Regex("(?is)<style.*?</style>"), " ")
            .replace(Regex("(?is)<nav.*?</nav>"), " ")
            .replace(Regex("(?is)<footer.*?</footer>"), " ")
        val withBreaks = noScripts
            .replace(Regex("(?i)</?(p|br|div|li|h[1-6]|blockquote)[^>]*>"), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&quot;", "\"")
            .replace("&amp;", "&")

        return withBreaks.lines()
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { line ->
                line.length in 18..140 &&
                    !line.contains("cookie", ignoreCase = true) &&
                    !line.contains("copyright", ignoreCase = true) &&
                    !line.startsWith("http") &&
                    line.any { ch -> ch in '\u0600'..'\u06FF' || ch.isLetter() }
            }
            .distinct()
    }
}
