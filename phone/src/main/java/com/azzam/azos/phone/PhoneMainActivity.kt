package com.azzam.azos.phone

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azzam.azos.phone.network.TvCompanionClient
import com.azzam.azos.shared.model.AiProvider
import com.azzam.azos.shared.model.AzosConfig
import com.azzam.azos.shared.model.TvStatusSnapshot
import kotlinx.coroutines.launch

class PhoneMainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF38BDF8),
                    secondary = Color(0xFFF59E0B),
                    background = Color(0xFF070A10),
                    surface = Color(0xFF0E1624)
                )
            ) {
                PhoneCompanionApp()
            }
        }
    }
}

@Composable
private fun PhoneCompanionApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember { TvCompanionClient(context) }

    var tvIp by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf("جاري البحث عن تلفزيون AZOS على الواي فاي...") }
    var tvStatus by remember { mutableStateOf<TvStatusSnapshot?>(null) }
    var tvConfig by remember { mutableStateOf<AzosConfig?>(null) }

    var aiCommandText by remember { mutableStateOf("") }
    var quotesText by remember { mutableStateOf("") }
    var webUrlsText by remember { mutableStateOf("") }
    var apiKeyText by remember { mutableStateOf("") }

    fun syncWithTv(ip: String) {
        if (ip.isBlank()) return
        scope.launch {
            client.fetchStatus(ip).onSuccess { st ->
                tvStatus = st
                statusMsg = "متصل بـ AZOS TV ($ip) • الرام: ${st.appRamMb} MB"
            }.onFailure {
                statusMsg = "تعذر الاتصال بـ $ip — تأكد إن التلفزيون والجوال على نفس الواي فاي"
            }
            client.fetchConfig(ip).onSuccess { cfg ->
                tvConfig = cfg
                quotesText = cfg.customQuotesText
                webUrlsText = cfg.webQuoteUrls.joinToString("\n")
                apiKeyText = cfg.apiKey
            }
        }
    }

    fun uploadUri(uri: Uri?, type: String, fallbackName: String) {
        if (uri == null || tvIp.isBlank()) return
        scope.launch {
            statusMsg = "جاري الرفع إلى التلفزيون..."
            val bytes = runCatching { context.contentResolver.openInputStream(uri)?.readBytes() }.getOrNull()
            if (bytes != null) {
                client.uploadFile(tvIp, type, fallbackName, bytes).onSuccess {
                    statusMsg = "تم تطبيق الملف على تلفزيون AZOS بنجاح!"
                    syncWithTv(tvIp)
                }.onFailure {
                    statusMsg = "فشل الرفع: ${it.message}"
                }
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uploadUri(uri, "image", "azos_wallpaper_${System.currentTimeMillis()}.jpg")
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uploadUri(uri, "video", "azos_video_${System.currentTimeMillis()}.mp4")
    }
    val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uploadUri(uri, "font", "azos_font_${System.currentTimeMillis()}.ttf")
    }

    DisposableEffect(Unit) {
        client.startDiscovery { foundIp ->
            if (tvIp.isBlank()) {
                tvIp = foundIp
                syncWithTv(foundIp)
            }
        }
        onDispose { client.stopDiscovery() }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070A10))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("AZOS Remote", color = Color(0xFF38BDF8), fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("تحكم كامل بتلفزيون AZOS • صُنع بواسطة عزام المطيري", color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(statusMsg, color = Color(0xFFF59E0B), fontSize = 13.sp)
        }

        // Connection card
        item {
            PhoneGlassCard("الاتصال بالتلفزيون") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhoneInput(tvIp, { tvIp = it }, "IP التلفزيون (مثل 192.168.1.15)", Modifier.weight(1f))
                    Button(onClick = { syncWithTv(tvIp.trim()) }) { Text("اتصال") }
                }
                tvStatus?.let { st ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "رام AZOS: ${st.appRamMb} MB • المتاح: ${st.freeRamMb}/${st.totalRamMb} MB • وضع السرعة: ${if (st.turboMode) "شغال ⚡" else "عادي"}",
                        color = Color(0xFF10B981),
                        fontSize = 13.sp
                    )
                }
            }
        }

        // Quick Controls & AI Command
        item {
            PhoneGlassCard("المساعد الذكي والتحكم السريع") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { scope.launch { client.sendCommand(tvIp, "turbo"); syncWithTv(tvIp) } },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        modifier = Modifier.weight(1f)
                    ) { Text("وضع السرعة ⚡") }
                    Button(
                        onClick = { scope.launch { client.sendCommand(tvIp, "next_quote") } },
                        modifier = Modifier.weight(1f)
                    ) { Text("عبارة جديدة") }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhoneInput(aiCommandText, { aiCommandText = it }, "اكتب أمراً للمساعد (مثل: افتح BitChord)", Modifier.weight(1f))
                    Button(onClick = {
                        if (aiCommandText.isNotBlank() && tvIp.isNotBlank()) {
                            val cmd = aiCommandText
                            aiCommandText = ""
                            scope.launch { client.sendCommand(tvIp, "ai_text", cmd) }
                        }
                    }) { Text("إرسال") }
                }
            }
        }

        // Glass Tint Color + Media Uploader
        item {
            PhoneGlassCard("لون الزجاج الشفاف ورفع الخلفيات والخطوط") {
                val tints = listOf(
                    0xFF0C121CL, 0xFF0B1F3AL, 0xFF0A2A24L, 0xFF1F1235L, 0xFF2B200CL, 0xFF2D0F18L
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    tints.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(2.dp, Color.White, CircleShape)
                                .clickable {
                                    val cfg = (tvConfig ?: AzosConfig()).copy(glassTintHex = hex)
                                    tvConfig = cfg
                                    scope.launch { client.pushConfig(tvIp, cfg) }
                                }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { imagePicker.launch("image/*") }, modifier = Modifier.weight(1f)) { Text("رفع صورة") }
                    Button(onClick = { videoPicker.launch("video/*") }, modifier = Modifier.weight(1f)) { Text("رفع فيديو MP4") }
                    Button(onClick = { fontPicker.launch("*/*") }, modifier = Modifier.weight(1f)) { Text("رفع خط .ttf") }
                }
            }
        }

        // Quotes, Web URLs & Free API Key
        item {
            PhoneGlassCard("العبارات ومواقع الويب ومفتاح المساعد المجاني") {
                PhoneInput(quotesText, { quotesText = it }, "عباراتك الخاصة (كل سطر عبارة)", Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                PhoneInput(webUrlsText, { webUrlsText = it }, "روابط مواقع ويب لسحب العبارات منها", Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                PhoneInput(apiKeyText, { apiKeyText = it }, "مفتاح Gemini / Groq / OpenRouter المجاني", Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        val base = tvConfig ?: AzosConfig()
                        val updated = base.copy(
                            customQuotesText = quotesText,
                            webQuoteUrls = webUrlsText.lines().map { it.trim() }.filter { it.startsWith("http") },
                            apiKey = apiKeyText.trim(),
                            aiProvider = if (apiKeyText.isNotBlank() && base.aiProvider == AiProvider.LOCAL_OFFLINE) {
                                AiProvider.GEMINI_FREE
                            } else base.aiProvider
                        )
                        tvConfig = updated
                        scope.launch {
                            client.pushConfig(tvIp, updated).onSuccess {
                                statusMsg = "تم حفظ وإرسال العبارات والإعدادات للتلفزيون!"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("حفظ وإرسال للتلفزيون")
                }
            }
        }
    }
}

@Composable
private fun PhoneGlassCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF0E1624))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        Text(title, color = Color(0xFF38BDF8), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun PhoneInput(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(placeholder, color = Color.White.copy(alpha = 0.45f), fontSize = 13.sp) },
        modifier = modifier,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = Color(0xFF38BDF8),
            unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
        )
    )
}
