package com.azzam.azos.shared.model

enum class WallpaperMode {
    SOLID_DARK,
    LOCAL_IMAGE,
    CLOUD_IMAGE,
    LOCAL_VIDEO,
    CLOUD_VIDEO
}

enum class WallpaperFitMode {
    CENTER_CROP,
    AMBIENT_BLUR_FILL,
    FIT_ORIGINAL
}

enum class AccentMode {
    DYNAMIC_WALLPAPER,
    REACTIVE_MEDIA,
    CUSTOM_MANUAL
}

enum class QuoteMode {
    SMART_AUTO,
    USER_CUSTOM,
    WEB_SOURCE,
    MIXED
}

enum class AiProvider {
    LOCAL_OFFLINE,
    GEMINI_FREE,
    GROQ_FREE,
    OPENROUTER_FREE
}

enum class XiaomiRemoteButton(val labelAr: String, val keyCodeHint: Int) {
    MIC("زر المايك (Hey Google)", 219),
    XIAOMI_TV_PLUS("زر Xiaomi TV+", 170),
    NETFLIX("زر Netflix", 191),
    PRIME_VIDEO("زر Prime Video", 192),
    YOUTUBE("زر YouTube", 193),
    APPS("زر التطبيقات (Apps)", 284)
}

enum class RemoteActionType(val labelAr: String) {
    DEFAULT_SYSTEM("الوظيفة الافتراضية للنظام"),
    OPEN_AI_ASSISTANT("تشغيل مساعد AZOS الذكي"),
    TOGGLE_TURBO_MODE("تفعيل / إيقاف وضع السرعة القصوى"),
    OPEN_APP("فتح تطبيق محدد"),
    NEXT_QUOTE("تحديث العبارة الآن"),
    OPEN_SETTINGS("فتح إعدادات AZOS"),
    ROTATE_WALLPAPER("تدوير الخلفية 90 درجة"),
    OPEN_REMOTE_MAPPER("فتح صفحة تخصيص الريموت")
}

data class RemoteButtonMapping(
    val button: XiaomiRemoteButton,
    val actionType: RemoteActionType = RemoteActionType.DEFAULT_SYSTEM,
    val targetPackage: String = "",
    val targetLabel: String = ""
)

data class AzosConfig(
    val userName: String = "عزام",
    val overrideSystemHome: Boolean = true,
    val turboMode: Boolean = false,
    val wallpaperMode: WallpaperMode = WallpaperMode.SOLID_DARK,
    val wallpaperUri: String = "",
    val wallpaperFitMode: WallpaperFitMode = WallpaperFitMode.CENTER_CROP,
    val wallpaperRotationDegrees: Int = 0,
    val wallpaperDimAlpha: Float = 0.40f,
    val glassTintHex: Long = 0xFF0C121CL,
    val glassOpacity: Float = 0.58f,
    val accentMode: AccentMode = AccentMode.DYNAMIC_WALLPAPER,
    val primaryAccentHex: Long = 0xFF38BDF8L,
    val secondaryAccentHex: Long = 0xFFF59E0BL,
    val customFontPath: String = "",
    val quoteMode: QuoteMode = QuoteMode.MIXED,
    val customQuotesText: String = "",
    val webQuoteUrls: List<String> = emptyList(),
    val cachedWebQuotes: List<String> = emptyList(),
    val aiProvider: AiProvider = AiProvider.LOCAL_OFFLINE,
    val apiKey: String = "",
    val openRouterModel: String = "google/gemini-2.0-flash-exp:free",
    val reactiveMediaEnabled: Boolean = true,
    val showRibbonOverlay: Boolean = true,
    val weatherCity: String = "Al-Kharj",
    val pinnedPackages: List<String> = emptyList(),
    val hiddenPackages: List<String> = emptyList(),
    val remoteMappings: Map<String, RemoteButtonMapping> = defaultRemoteMappings(),
    val githubToken: String = "",
    val githubGistId: String = "",
    val githubMediaRepo: String = "",
    val phoneBridgeEnabled: Boolean = true
) {
    companion object {
        fun defaultRemoteMappings(): Map<String, RemoteButtonMapping> = mapOf(
            XiaomiRemoteButton.XIAOMI_TV_PLUS.name to RemoteButtonMapping(
                button = XiaomiRemoteButton.XIAOMI_TV_PLUS,
                actionType = RemoteActionType.OPEN_AI_ASSISTANT,
                targetLabel = "مساعد AZOS"
            ),
            XiaomiRemoteButton.MIC.name to RemoteButtonMapping(
                button = XiaomiRemoteButton.MIC,
                actionType = RemoteActionType.OPEN_AI_ASSISTANT,
                targetLabel = "مساعد AZOS"
            ),
            XiaomiRemoteButton.NETFLIX.name to RemoteButtonMapping(
                button = XiaomiRemoteButton.NETFLIX,
                actionType = RemoteActionType.DEFAULT_SYSTEM
            ),
            XiaomiRemoteButton.PRIME_VIDEO.name to RemoteButtonMapping(
                button = XiaomiRemoteButton.PRIME_VIDEO,
                actionType = RemoteActionType.DEFAULT_SYSTEM
            ),
            XiaomiRemoteButton.YOUTUBE.name to RemoteButtonMapping(
                button = XiaomiRemoteButton.YOUTUBE,
                actionType = RemoteActionType.DEFAULT_SYSTEM
            ),
            XiaomiRemoteButton.APPS.name to RemoteButtonMapping(
                button = XiaomiRemoteButton.APPS,
                actionType = RemoteActionType.OPEN_SETTINGS
            )
        )
    }
}

data class MediaNowPlaying(
    val title: String = "",
    val artist: String = "",
    val packageName: String = "",
    val isPlaying: Boolean = false,
    val dominantColorHex: Long? = null,
    val secondaryColorHex: Long? = null
)

data class TvStatusSnapshot(
    val deviceName: String = "AZOS TV",
    val appRamMb: Int = 52,
    val totalRamMb: Int = 2048,
    val freeRamMb: Int = 1024,
    val turboMode: Boolean = false,
    val currentQuote: String = "",
    val nowPlayingTitle: String = "",
    val ipAddress: String = ""
)

data class AiActionResult(
    val replyText: String,
    val action: String = "reply",
    val target: String = "",
    val extra: String = ""
)

object AzosProtocol {
    const val SERVER_PORT = 8765
    const val NSD_SERVICE_TYPE = "_azos._tcp."
    const val NSD_SERVICE_NAME = "AZOS-TV"
}
