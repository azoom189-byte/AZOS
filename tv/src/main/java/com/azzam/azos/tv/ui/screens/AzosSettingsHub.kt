package com.azzam.azos.tv.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azzam.azos.shared.cloud.GitHubCloudSync
import com.azzam.azos.shared.model.AccentMode
import com.azzam.azos.shared.model.AiProvider
import com.azzam.azos.shared.model.AzosConfig
import com.azzam.azos.shared.model.AzosProtocol
import com.azzam.azos.shared.model.QuoteMode
import com.azzam.azos.shared.model.TvStatusSnapshot
import com.azzam.azos.shared.model.WallpaperFitMode
import com.azzam.azos.shared.model.WallpaperMode
import com.azzam.azos.shared.quotes.QuoteEngine
import com.azzam.azos.tv.data.AzosRuntime
import com.azzam.azos.tv.data.InstalledAppInfo
import kotlinx.coroutines.launch

private enum class SettingsTab(val titleAr: String) {
    APPEARANCE("المظهر ولون الزجاج"),
    FONTS_QUOTES("الخطوط والعبارات والويب"),
    ASSISTANT("المساعد والتفاعلات"),
    APPS_ARC("التطبيقات والقوس"),
    SPEED_RAM("وضع السرعة والرام"),
    CLOUD_PHONE("السحابة والربط بالجوال"),
    SYSTEM("إعدادات النظام")
}

private val glassTintPresets = listOf(
    "أسود زجاجي (Obsidian)" to 0xFF0C121CL,
    "أزرق ليلي شفاف" to 0xFF0B1F3AL,
    "زمردي زجاجي" to 0xFF0A2A24L,
    "بنفسجي فخم" to 0xFF1F1235L,
    "ذهبي دافئ" to 0xFF2B200CL,
    "عنابي عميق" to 0xFF2D0F18L,
    "زجاجي رمادي صافي" to 0xFF252D3AL
)

private val accentPresets = listOf(
    "سماوي" to 0xFF38BDF8L,
    "ذهبي" to 0xFFF59E0BL,
    "زمردي" to 0xFF10B981L,
    "بنفسجي" to 0xFFA855F7L,
    "وردي" to 0xFFF43F5EL,
    "أبيض نقي" to 0xFFF8FAFCL
)

@Composable
fun AzosSettingsHub(
    config: AzosConfig,
    apps: List<InstalledAppInfo>,
    ramSnapshot: TvStatusSnapshot,
    onUpdateConfig: ((AzosConfig) -> AzosConfig) -> Unit,
    onRunTurboCleanup: () -> Unit,
    onOpenRemoteMapper: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val glassTint = Color(config.glassTintHex)

    var activeTab by remember { mutableStateOf(SettingsTab.APPEARANCE) }
    var statusMessage by remember { mutableStateOf("") }

    // Native Android TV System File Pickers (work on Google TV 14 without scoped storage errors!)
    val pickImageLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val saved = AzosRuntime.copyPickedUriToMediaDir(context, uri, "tv_wall_${System.currentTimeMillis()}.jpg")
            if (saved != null) {
                onUpdateConfig { it.copy(wallpaperMode = WallpaperMode.LOCAL_IMAGE, wallpaperUri = saved.absolutePath, wallpaperRotationDegrees = 0) }
                statusMessage = "تم تعيين الصورة كخلفية!"
            }
        }
    }
    val pickVideoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val saved = AzosRuntime.copyPickedUriToMediaDir(context, uri, "tv_vid_${System.currentTimeMillis()}.mp4")
            if (saved != null) {
                onUpdateConfig { it.copy(wallpaperMode = WallpaperMode.LOCAL_VIDEO, wallpaperUri = saved.absolutePath) }
                statusMessage = "تم تعيين الفيديو كخلفية!"
            }
        }
    }
    val pickFontLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val saved = AzosRuntime.copyPickedUriToMediaDir(context, uri, "tv_font_${System.currentTimeMillis()}.ttf")
            if (saved != null) {
                onUpdateConfig { it.copy(customFontPath = saved.absolutePath) }
                statusMessage = "تم تطبيق الخط الجديد بنجاح!"
            }
        }
    }

    val localFonts = remember(config.customFontPath) { AzosRuntime.scanLocalFiles(context, setOf("ttf", "otf")) }
    val localImages = remember(config.wallpaperUri) { AzosRuntime.scanLocalFiles(context, setOf("jpg", "jpeg", "png", "webp")) }
    val localVideos = remember(config.wallpaperUri) { AzosRuntime.scanLocalFiles(context, setOf("mp4", "mkv", "webm")) }
    val localTxts = remember { AzosRuntime.scanLocalFiles(context, setOf("txt")) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEB06090F))
            .padding(24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("لوحة إعدادات AZOS الكاملة", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                if (statusMessage.isNotBlank()) {
                    Text(statusMessage, color = secondary, fontSize = 13.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SettingsTileButton("تخصيص الريموت", secondary, glassTint, false, onClick = onOpenRemoteMapper)
                SettingsTileButton("إغلاق", primary, glassTint, false, onClick = onClose)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Left: Content Area
            LazyColumn(
                modifier = Modifier
                    .weight(0.70f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(22.dp))
                    .background(glassTint.copy(alpha = 0.68f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (activeTab) {
                    SettingsTab.APPEARANCE -> {
                        item {
                            SectionHeader("اختيار خلفية من ملفات التلفزيون مباشرة", secondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SettingsTileButton("اختر صورة من الجهاز", primary, glassTint, false) {
                                    runCatching { pickImageLauncher.launch(arrayOf("image/*")) }
                                        .onFailure { statusMessage = "ارفع الصورة بضغطة زر من تطبيق AZOS Remote على جوالك" }
                                }
                                SettingsTileButton("اختر فيديو MP4 من الجهاز", secondary, glassTint, false) {
                                    runCatching { pickVideoLauncher.launch(arrayOf("video/*")) }
                                        .onFailure { statusMessage = "ارفع الفيديو بضغطة زر من تطبيق AZOS Remote على جوالك" }
                                }
                                SettingsTileButton("خلفية داكنة صافية", primary, glassTint, config.wallpaperMode == WallpaperMode.SOLID_DARK) {
                                    onUpdateConfig { it.copy(wallpaperMode = WallpaperMode.SOLID_DARK, wallpaperUri = "") }
                                }
                            }
                        }

                        item {
                            SectionHeader("ضبط الأبعاد (1920×1080) وتدوير الصورة (${config.wallpaperRotationDegrees}°)", secondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SettingsTileButton("ملء الشاشة (قص ذكي)", primary, glassTint, config.wallpaperFitMode == WallpaperFitMode.CENTER_CROP) {
                                    onUpdateConfig { it.copy(wallpaperFitMode = WallpaperFitMode.CENTER_CROP) }
                                }
                                SettingsTileButton("كاملة + أطراف ضبابية", primary, glassTint, config.wallpaperFitMode == WallpaperFitMode.AMBIENT_BLUR_FILL) {
                                    onUpdateConfig { it.copy(wallpaperFitMode = WallpaperFitMode.AMBIENT_BLUR_FILL) }
                                }
                                SettingsTileButton("تدوير 90°", secondary, glassTint, false) {
                                    onUpdateConfig { it.copy(wallpaperRotationDegrees = (it.wallpaperRotationDegrees + 90) % 360) }
                                }
                            }
                        }

                        item { SectionHeader("لون الزجاج الشفاف للانشر بالكامل", secondary) }
                        items(glassTintPresets) { (name, hex) ->
                            SettingsColorButton(
                                title = name,
                                swatch = Color(hex),
                                accent = primary,
                                glassTint = glassTint,
                                selected = config.glassTintHex == hex
                            ) {
                                onUpdateConfig { it.copy(glassTintHex = hex) }
                            }
                        }

                        item {
                            SectionHeader("درجة شفافية الزجاج (${(config.glassOpacity * 100).toInt()}%)", secondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0.28f to "شفاف جداً", 0.48f to "شفاف متوازن", 0.65f to "زجاجي داكن", 0.85f to "ثقيل واضح").forEach { (op, lbl) ->
                                    SettingsTileButton(lbl, primary, glassTint, kotlin.math.abs(config.glassOpacity - op) < 0.08f) {
                                        onUpdateConfig { it.copy(glassOpacity = op) }
                                    }
                                }
                            }
                        }

                        item {
                            SectionHeader("مصدر ألوان الشريط النابض والإطارات", secondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SettingsTileButton("من الخلفية", primary, glassTint, config.accentMode == AccentMode.DYNAMIC_WALLPAPER) {
                                    onUpdateConfig { it.copy(accentMode = AccentMode.DYNAMIC_WALLPAPER) }
                                }
                                SettingsTileButton("من الأغنية / الفيديو", primary, glassTint, config.accentMode == AccentMode.REACTIVE_MEDIA) {
                                    onUpdateConfig { it.copy(accentMode = AccentMode.REACTIVE_MEDIA) }
                                }
                                SettingsTileButton("اختياري اليدوي", primary, glassTint, config.accentMode == AccentMode.CUSTOM_MANUAL) {
                                    onUpdateConfig { it.copy(accentMode = AccentMode.CUSTOM_MANUAL) }
                                }
                            }
                        }

                        if (config.accentMode == AccentMode.CUSTOM_MANUAL) {
                            item { SectionHeader("اختر اللون الأساسي يدوياً", primary) }
                            items(accentPresets) { (name, hex) ->
                                SettingsColorButton(name, Color(hex), primary, glassTint, config.primaryAccentHex == hex) {
                                    onUpdateConfig { it.copy(primaryAccentHex = hex) }
                                }
                            }
                        }

                        item {
                            var cloudUrl by remember { mutableStateOf(if (config.wallpaperUri.startsWith("http")) config.wallpaperUri else "") }
                            SectionHeader("رابط خلفية سحابية (صورة أو فيديو MP4)", secondary)
                            AzosInputField(cloudUrl, { cloudUrl = it }, "https://raw.githubusercontent.com/.../wall.jpg")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SettingsTileButton("تعيين كصورة سحابية", primary, glassTint, false) {
                                    if (cloudUrl.startsWith("http")) {
                                        onUpdateConfig { it.copy(wallpaperMode = WallpaperMode.CLOUD_IMAGE, wallpaperUri = cloudUrl.trim(), wallpaperRotationDegrees = 0) }
                                        statusMessage = "تم تفعيل الخلفية السحابية"
                                    }
                                }
                                SettingsTileButton("تعيين كفيديو سحابي MP4", secondary, glassTint, false) {
                                    if (cloudUrl.startsWith("http")) {
                                        onUpdateConfig { it.copy(wallpaperMode = WallpaperMode.CLOUD_VIDEO, wallpaperUri = cloudUrl.trim()) }
                                        statusMessage = "تم تفعيل خلفية الفيديو السحابية"
                                    }
                                }
                            }
                        }

                        if (localImages.isNotEmpty()) {
                            item { SectionHeader("صور محفوظة في AZOS", primary) }
                            items(localImages.take(12)) { img ->
                                SettingsTileButton("صورة: ${img.name}", primary, glassTint, config.wallpaperUri == img.absolutePath, Modifier.fillMaxWidth()) {
                                    onUpdateConfig { it.copy(wallpaperMode = WallpaperMode.LOCAL_IMAGE, wallpaperUri = img.absolutePath, wallpaperRotationDegrees = 0) }
                                }
                            }
                        }

                        if (localVideos.isNotEmpty()) {
                            item { SectionHeader("فيديوهات محفوظة في AZOS", secondary) }
                            items(localVideos.take(8)) { vid ->
                                SettingsTileButton("فيديو: ${vid.name}", secondary, glassTint, config.wallpaperUri == vid.absolutePath, Modifier.fillMaxWidth()) {
                                    onUpdateConfig { it.copy(wallpaperMode = WallpaperMode.LOCAL_VIDEO, wallpaperUri = vid.absolutePath) }
                                }
                            }
                        }
                    }

                    SettingsTab.FONTS_QUOTES -> {
                        item {
                            SectionHeader("الخط المخصص (.ttf / .otf)", secondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SettingsTileButton("اختر خط (.ttf/.otf) من الملفات", secondary, glassTint, false) {
                                    runCatching { pickFontLauncher.launch(arrayOf("*/*")) }
                                        .onFailure { statusMessage = "ارفع ملف الخط .ttf من تطبيق AZOS Remote على جوالك" }
                                }
                                SettingsTileButton("الخط الافتراضي", primary, glassTint, config.customFontPath.isBlank()) {
                                    onUpdateConfig { it.copy(customFontPath = "") }
                                }
                            }
                        }
                        items(localFonts) { fontFile ->
                            SettingsTileButton("خط: ${fontFile.name}", primary, glassTint, config.customFontPath == fontFile.absolutePath, Modifier.fillMaxWidth()) {
                                onUpdateConfig { it.copy(customFontPath = fontFile.absolutePath) }
                                statusMessage = "تم تطبيق الخط: ${fontFile.name}"
                            }
                        }

                        item {
                            SectionHeader("مصدر العبارات على الشاشة الرئيسية", secondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SettingsTileButton("تلقائي ذكي", primary, glassTint, config.quoteMode == QuoteMode.SMART_AUTO) {
                                    onUpdateConfig { it.copy(quoteMode = QuoteMode.SMART_AUTO) }
                                }
                                SettingsTileButton("عباراتي فقط", primary, glassTint, config.quoteMode == QuoteMode.USER_CUSTOM) {
                                    onUpdateConfig { it.copy(quoteMode = QuoteMode.USER_CUSTOM) }
                                }
                                SettingsTileButton("من الويب", primary, glassTint, config.quoteMode == QuoteMode.WEB_SOURCE) {
                                    onUpdateConfig { it.copy(quoteMode = QuoteMode.WEB_SOURCE) }
                                }
                                SettingsTileButton("مزج الكل", primary, glassTint, config.quoteMode == QuoteMode.MIXED) {
                                    onUpdateConfig { it.copy(quoteMode = QuoteMode.MIXED) }
                                }
                            }
                        }

                        item {
                            var customText by remember { mutableStateOf(config.customQuotesText) }
                            SectionHeader("اكتب عباراتك بنفسك (كل سطر عبارة)", secondary)
                            AzosInputField(customText, { customText = it }, "اكتب بيت شعر أو عبارة...")
                            SettingsTileButton("حفظ عباراتي", primary, glassTint, false) {
                                onUpdateConfig { it.copy(customQuotesText = customText) }
                                statusMessage = "تم حفظ عباراتك الخاصة"
                            }
                        }

                        if (localTxts.isNotEmpty()) {
                            item { SectionHeader("استيراد عبارات من ملف .txt", primary) }
                            items(localTxts.take(6)) { f ->
                                SettingsTileButton("استيراد: ${f.name}", primary, glassTint, false, Modifier.fillMaxWidth()) {
                                    runCatching {
                                        val content = f.readText()
                                        onUpdateConfig { it.copy(customQuotesText = content) }
                                        statusMessage = "تم استيراد العبارات من ${f.name}"
                                    }
                                }
                            }
                        }

                        item {
                            var urlsText by remember { mutableStateOf(config.webQuoteUrls.joinToString("\n")) }
                            SectionHeader("روابط مواقع الويب لسحب العبارات تلقائياً (${config.cachedWebQuotes.size} عبارة محفوظة)", secondary)
                            AzosInputField(urlsText, { urlsText = it }, "https://example.com/arabic-poetry")
                            SettingsTileButton("سحب العبارات من المواقع الآن", secondary, glassTint, false) {
                                val urls = urlsText.lines().map { it.trim() }.filter { it.startsWith("http") }
                                onUpdateConfig { it.copy(webQuoteUrls = urls) }
                                statusMessage = "جاري سحب العبارات من الويب..."
                                scope.launch {
                                    val fetched = QuoteEngine.fetchQuotesFromUrls(urls)
                                    onUpdateConfig { it.copy(cachedWebQuotes = fetched) }
                                    statusMessage = "تم سحب ${fetched.size} عبارة نظيفة من الويب!"
                                }
                            }
                        }
                    }

                    SettingsTab.ASSISTANT -> {
                        item {
                            SectionHeader("مزود الذكاء الاصطناعي (كلها مجانية)", secondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SettingsTileButton("محلي بدون نت", primary, glassTint, config.aiProvider == AiProvider.LOCAL_OFFLINE) {
                                    onUpdateConfig { it.copy(aiProvider = AiProvider.LOCAL_OFFLINE) }
                                }
                                SettingsTileButton("Gemini مجاني", primary, glassTint, config.aiProvider == AiProvider.GEMINI_FREE) {
                                    onUpdateConfig { it.copy(aiProvider = AiProvider.GEMINI_FREE) }
                                }
                                SettingsTileButton("Groq مجاني", primary, glassTint, config.aiProvider == AiProvider.GROQ_FREE) {
                                    onUpdateConfig { it.copy(aiProvider = AiProvider.GROQ_FREE) }
                                }
                                SettingsTileButton("OpenRouter مجاني", primary, glassTint, config.aiProvider == AiProvider.OPENROUTER_FREE) {
                                    onUpdateConfig { it.copy(aiProvider = AiProvider.OPENROUTER_FREE) }
                                }
                            }
                        }

                        item {
                            var keyInput by remember { mutableStateOf(config.apiKey) }
                            SectionHeader("مفتاح الـ API المجاني (تقدر ترسله من تطبيق الجوال بسهولة)", secondary)
                            AzosInputField(keyInput, { keyInput = it }, "ألصق API Key هنا...")
                            SettingsTileButton("حفظ المفتاح", primary, glassTint, false) {
                                onUpdateConfig { it.copy(apiKey = keyInput.trim()) }
                                statusMessage = "تم حفظ مفتاح المساعد"
                            }
                        }

                        item {
                            SectionHeader("التفاعلات الحيّة أثناء تشغيل الأغاني ويوتيوب", secondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SettingsTileButton(
                                    if (config.reactiveMediaEnabled) "التفاعلات: مفعّلة" else "التفاعلات: متوقفة",
                                    primary,
                                    glassTint,
                                    config.reactiveMediaEnabled
                                ) {
                                    onUpdateConfig { it.copy(reactiveMediaEnabled = !it.reactiveMediaEnabled) }
                                }
                                SettingsTileButton(
                                    if (config.showRibbonOverlay) "الظهور فوق التطبيقات: مفعّل" else "الظهور فوق التطبيقات: متوقف",
                                    secondary,
                                    glassTint,
                                    config.showRibbonOverlay
                                ) {
                                    onUpdateConfig { it.copy(showRibbonOverlay = !it.showRibbonOverlay) }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SettingsTileButton("إذن الظهور فوق التطبيقات", primary, glassTint, false) {
                                    runCatching {
                                        val i = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                                        context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }
                                SettingsTileButton("إذن مراقبة الأغاني والمقاطع", secondary, glassTint, false) {
                                    runCatching {
                                        context.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }
                            }
                        }
                    }

                    SettingsTab.APPS_ARC -> {
                        item { SectionHeader("تثبيت التطبيقات في أعلى القوس أو إخفاؤها", secondary) }
                        items(apps) { app ->
                            val isPinned = config.pinnedPackages.contains(app.packageName)
                            val isHidden = config.hiddenPackages.contains(app.packageName)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(app.label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SettingsTileButton(if (isPinned) "مثبّت ★" else "تثبيت", secondary, glassTint, isPinned) {
                                        onUpdateConfig { cfg ->
                                            val list = cfg.pinnedPackages.toMutableList()
                                            if (isPinned) list.remove(app.packageName) else list.add(0, app.packageName)
                                            cfg.copy(pinnedPackages = list)
                                        }
                                    }
                                    SettingsTileButton(if (isHidden) "مخفي" else "إخفاء", primary, glassTint, isHidden) {
                                        onUpdateConfig { cfg ->
                                            val list = cfg.hiddenPackages.toMutableList()
                                            if (isHidden) list.remove(app.packageName) else list.add(app.packageName)
                                            cfg.copy(hiddenPackages = list)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SettingsTab.SPEED_RAM -> {
                        item {
                            SectionHeader("مقياس الرام الحيّ لـ Xiaomi TV Stick 4K", secondary)
                            Text(
                                text = "استهلاك AZOS الحالي: ${ramSnapshot.appRamMb} ميجا  •  الرام المتاح للجهاز: ${ramSnapshot.freeRamMb} ميجا من أصل ${ramSnapshot.totalRamMb} ميجا",
                                color = if (ramSnapshot.appRamMb <= 70) Color(0xFF10B981) else Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SettingsTileButton(
                                    if (config.turboMode) "وضع السرعة القصوى (Turbo): شغال ⚡" else "تفعيل وضع السرعة القصوى (Turbo)",
                                    Color(0xFF10B981),
                                    glassTint,
                                    config.turboMode
                                ) {
                                    onUpdateConfig { it.copy(turboMode = !it.turboMode) }
                                    if (!config.turboMode) onRunTurboCleanup()
                                }
                                SettingsTileButton("تنظيف الرام والخلفيات الآن", secondary, glassTint, false) {
                                    onRunTurboCleanup()
                                    statusMessage = "تم تنظيف العمليات الخلفية وتفريغ الذاكرة!"
                                }
                            }
                        }
                    }

                    SettingsTab.CLOUD_PHONE -> {
                        item {
                            SectionHeader("الربط مع تطبيق AZOS على جوالك السامسونج", secondary)
                            Text(
                                text = "عنوان تلفزيونك على الواي فاي: ${ramSnapshot.ipAddress}:${AzosProtocol.SERVER_PORT}\nتطبيق الجوال سيجد تلفزيونك تلقائياً على نفس الشبكة.",
                                color = primary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        item {
                            var tokenInput by remember { mutableStateOf(config.githubToken) }
                            var gistInput by remember { mutableStateOf(config.githubGistId) }
                            SectionHeader("المزامنة السحابية المجانية (GitHub Gist)", secondary)
                            AzosInputField(tokenInput, { tokenInput = it }, "GitHub Personal Access Token (gist)")
                            Spacer(modifier = Modifier.height(6.dp))
                            AzosInputField(gistInput, { gistInput = it }, "Gist ID (اتركه فارغاً عند أول رفع)")
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                SettingsTileButton("رفع الإعدادات للسحابة", primary, glassTint, false) {
                                    val updated = config.copy(githubToken = tokenInput.trim(), githubGistId = gistInput.trim())
                                    onUpdateConfig { updated }
                                    statusMessage = "جاري الرفع إلى السحابة..."
                                    scope.launch {
                                        GitHubCloudSync.pushConfigToGist(updated).onSuccess { newId ->
                                            gistInput = newId
                                            onUpdateConfig { it.copy(githubGistId = newId) }
                                            statusMessage = "تم النسخ السحابي بنجاح! ID: $newId"
                                        }.onFailure { err ->
                                            statusMessage = err.message ?: "فشل الرفع"
                                        }
                                    }
                                }
                                SettingsTileButton("استرجاع من السحابة", secondary, glassTint, false) {
                                    statusMessage = "جاري الاسترجاع من السحابة..."
                                    scope.launch {
                                        GitHubCloudSync.pullConfigFromGist(tokenInput.trim(), gistInput.trim()).onSuccess { restored ->
                                            onUpdateConfig { restored }
                                            statusMessage = "تم استرجاع إعداداتك وعباراتك من السحابة!"
                                        }.onFailure { err ->
                                            statusMessage = err.message ?: "فشل الاسترجاع"
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SettingsTab.SYSTEM -> {
                        item { SectionHeader("اختصارات سريعة لإعدادات النظام", secondary) }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SettingsTileButton(
                                    if (config.overrideSystemHome) "لانشر دائم بدون ADB: مفعّل ✅ (اضغط لتعطيله)" else "تفعيل AZOS كلانشر دائم (بدون ADB)",
                                    Color(0xFF10B981),
                                    glassTint,
                                    config.overrideSystemHome,
                                    Modifier.fillMaxWidth()
                                ) {
                                    onUpdateConfig { it.copy(overrideSystemHome = !it.overrideSystemHome) }
                                    statusMessage = "تأكد فقط من تفعيل خدمة (تخصيص أزرار ريموت AZOS) في إمكانية الوصول!"
                                }
                                SettingsTileButton("فتح إمكانية الوصول (لتفعيل اللانشر الدائم والريموت)", secondary, glassTint, false, Modifier.fillMaxWidth()) {
                                    runCatching {
                                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }
                                SettingsTileButton("تفعيل إذن قراءة الأغاني (لوضع آبل ميوزك)", primary, glassTint, false, Modifier.fillMaxWidth()) {
                                    runCatching {
                                        context.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }.onFailure {
                                        statusMessage = "افتح إعدادات النظام -> التطبيقات -> وصول خاص -> الوصول للإشعارات -> AZOS"
                                    }
                                }
                                SettingsTileButton("إعدادات الشبكة والواي فاي", primary, glassTint, false, Modifier.fillMaxWidth()) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                                SettingsTileButton("إعدادات البلوتوث والريموت", primary, glassTint, false, Modifier.fillMaxWidth()) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                                SettingsTileButton("إعدادات العرض ودقة 1080p", primary, glassTint, false, Modifier.fillMaxWidth()) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                                SettingsTileButton("إعدادات أندرويد الكاملة", secondary, glassTint, false, Modifier.fillMaxWidth()) {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                }
                            }
                        }
                    }
                }
            }

            // Right: 7 Arabic Category Tabs Rail
            LazyColumn(
                modifier = Modifier
                    .weight(0.30f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(22.dp))
                    .background(glassTint.copy(alpha = 0.72f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(SettingsTab.entries) { tab ->
                    SettingsTileButton(
                        title = tab.titleAr,
                        accent = primary,
                        glassTint = glassTint,
                        selected = tab == activeTab,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        activeTab = tab
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, color: Color) {
    Text(
        text = title,
        color = color,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
private fun SettingsTileButton(
    title: String,
    accent: Color,
    glassTint: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) accent.copy(alpha = 0.28f)
                else glassTint.copy(alpha = if (focused) 0.92f else 0.55f)
            )
            .border(
                width = if (focused || selected) 1.6.dp else 1.dp,
                color = if (focused) accent else if (selected) accent.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(14.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun SettingsColorButton(
    title: String,
    swatch: Color,
    accent: Color,
    glassTint: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) accent.copy(alpha = 0.24f) else glassTint.copy(alpha = if (focused) 0.9f else 0.5f))
            .border(
                width = if (focused || selected) 1.8.dp else 1.dp,
                color = if (focused) accent else Color.White.copy(alpha = 0.18f),
                shape = RoundedCornerShape(14.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(swatch)
                .border(1.5.dp, Color.White, CircleShape)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(title, color = Color.White, fontSize = 14.sp)
    }
}

@Composable
private fun AzosInputField(value: String, onValueChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp) },
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = Color(0xFF38BDF8),
            unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
        )
    )
}
