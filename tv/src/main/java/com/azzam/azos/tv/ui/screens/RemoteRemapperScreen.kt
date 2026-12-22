package com.azzam.azos.tv.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.azzam.azos.shared.model.AzosConfig
import com.azzam.azos.shared.model.RemoteActionType
import com.azzam.azos.shared.model.RemoteButtonMapping
import com.azzam.azos.shared.model.XiaomiRemoteButton
import com.azzam.azos.tv.data.InstalledAppInfo

@Composable
fun RemoteRemapperScreen(
    config: AzosConfig,
    apps: List<InstalledAppInfo>,
    onUpdateMapping: (RemoteButtonMapping) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val glassTint = Color(config.glassTintHex)

    var selectedButton by remember { mutableStateOf(XiaomiRemoteButton.NETFLIX) }
    val currentMapping = config.remoteMappings[selectedButton.name] ?: RemoteButtonMapping(selectedButton)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xE6070A10))
            .padding(28.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "تخصيص أزرار ريموت Xiaomi TV Stick 4K",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "اختر الزر وحدد وظيفته أو التطبيق اللي يفتحه — وتقدر تطلب من المساعد يغيّره بصوتك",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 13.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                RemapActionChip(
                    text = "تفعيل خدمة الريموت (Accessibility)",
                    accent = secondary,
                    glassTint = glassTint,
                    selected = false
                ) {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }
                RemapActionChip(
                    text = "رجوع",
                    accent = primary,
                    glassTint = glassTint,
                    selected = false,
                    onClick = onClose
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Left: Xiaomi Remote buttons list
            LazyColumn(
                modifier = Modifier
                    .weight(0.42f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(22.dp))
                    .background(glassTint.copy(alpha = 0.72f))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(XiaomiRemoteButton.entries) { btn ->
                    val map = config.remoteMappings[btn.name]
                    val desc = when (map?.actionType) {
                        RemoteActionType.OPEN_APP -> "فتح: ${map.targetLabel.ifBlank { map.targetPackage }}"
                        null -> RemoteActionType.DEFAULT_SYSTEM.labelAr
                        else -> map.actionType.labelAr
                    }
                    RemapActionChip(
                        text = "${btn.labelAr}\n$desc",
                        accent = primary,
                        glassTint = glassTint,
                        selected = btn == selectedButton,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        selectedButton = btn
                    }
                }
            }

            // Right: Action & App selector for selected button
            LazyColumn(
                modifier = Modifier
                    .weight(0.58f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(22.dp))
                    .background(glassTint.copy(alpha = 0.72f))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        text = "وظيفة ${selectedButton.labelAr}:",
                        color = secondary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                items(RemoteActionType.entries.filter { it != RemoteActionType.OPEN_APP }) { action ->
                    RemapActionChip(
                        text = action.labelAr,
                        accent = primary,
                        glassTint = glassTint,
                        selected = currentMapping.actionType == action,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        onUpdateMapping(
                            RemoteButtonMapping(
                                button = selectedButton,
                                actionType = action
                            )
                        )
                    }
                }
                item {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "أو افتح تطبيقاً معيناً عند ضغط ${selectedButton.labelAr}:",
                        color = primary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                items(apps) { app ->
                    val isSelected = currentMapping.actionType == RemoteActionType.OPEN_APP &&
                        currentMapping.targetPackage == app.packageName
                    RemapActionChip(
                        text = "فتح تطبيق: ${app.label}",
                        accent = secondary,
                        glassTint = glassTint,
                        selected = isSelected,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        onUpdateMapping(
                            RemoteButtonMapping(
                                button = selectedButton,
                                actionType = RemoteActionType.OPEN_APP,
                                targetPackage = app.packageName,
                                targetLabel = app.label
                            )
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RemapActionChip(
    text: String,
    accent: Color,
    glassTint: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) accent.copy(alpha = 0.25f)
                else glassTint.copy(alpha = if (focused) 0.9f else 0.55f)
            )
            .border(
                width = if (focused || selected) 1.8.dp else 1.dp,
                color = if (focused) accent else if (selected) accent.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(14.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Normal
        )
    }
}
