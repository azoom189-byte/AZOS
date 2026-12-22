package com.azzam.azos.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.azzam.azos.shared.model.AzosConfig
import com.azzam.azos.shared.model.MediaNowPlaying
import com.azzam.azos.tv.data.InstalledAppInfo
import com.azzam.azos.tv.ui.components.CurvedAppArc
import com.azzam.azos.tv.ui.components.KineticLightRibbon
import com.azzam.azos.tv.ui.components.NowBriefCard
import com.azzam.azos.tv.ui.components.WallpaperLayer

@Composable
fun AzosHomeScreen(
    config: AzosConfig,
    apps: List<InstalledAppInfo>,
    currentQuote: String,
    nowPlaying: MediaNowPlaying,
    reactionText: String?,
    isListening: Boolean,
    isScreenActive: Boolean,
    appRamMb: Int,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRemoteMapper: () -> Unit,
    onOpenAssistant: () -> Unit,
    onToggleTurbo: () -> Unit,
    onRefreshQuote: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val glassTint = Color(config.glassTintHex)

    val visibleApps = remember(apps, config.pinnedPackages, config.hiddenPackages) {
        val filtered = apps.filterNot { config.hiddenPackages.contains(it.packageName) }
        val pinned = config.pinnedPackages.mapNotNull { pkg -> filtered.firstOrNull { it.packageName == pkg } }
        val rest = filtered.filterNot { config.pinnedPackages.contains(it.packageName) }
        pinned + rest
    }

    Box(modifier = Modifier.fillMaxSize()) {
        WallpaperLayer(
            config = config,
            isScreenActive = isScreenActive,
            modifier = Modifier.fillMaxSize()
        )

        // Top breathing kinetic light ribbon (AI living presence)
        KineticLightRibbon(
            primaryColor = primary,
            secondaryColor = secondary,
            glassTint = glassTint,
            glassOpacity = config.glassOpacity,
            turboMode = config.turboMode,
            reactionText = reactionText,
            isListening = isListening,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Top-right quick bar: Settings + Remote Remapper + Turbo Mode + AI Assistant
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 22.dp, end = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TopGlassPill(
                label = "المساعد",
                icon = Icons.Rounded.AutoAwesome,
                accent = primary,
                glassTint = glassTint,
                glassOpacity = config.glassOpacity,
                onClick = onOpenAssistant
            )
            TopGlassPill(
                label = if (config.turboMode) "السرعة: ${appRamMb}MB" else "وضع السرعة",
                icon = Icons.Rounded.Speed,
                accent = if (config.turboMode) Color(0xFF10B981) else secondary,
                glassTint = glassTint,
                glassOpacity = config.glassOpacity,
                onClick = onToggleTurbo
            )
            TopGlassPill(
                label = "تخصيص الريموت",
                icon = Icons.Rounded.Gamepad,
                accent = secondary,
                glassTint = glassTint,
                glassOpacity = config.glassOpacity,
                onClick = onOpenRemoteMapper
            )
            TopGlassPill(
                label = "الإعدادات",
                icon = Icons.Rounded.Settings,
                accent = primary,
                glassTint = glassTint,
                glassOpacity = config.glassOpacity,
                onClick = onOpenSettings
            )
        }

        // Left-edge curved app arc
        CurvedAppArc(
            apps = visibleApps,
            primaryColor = primary,
            secondaryColor = secondary,
            glassTint = glassTint,
            glassOpacity = config.glassOpacity,
            turboMode = config.turboMode,
            onLaunchApp = onLaunchApp,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 10.dp)
        )

        // Right-side Now Brief card
        NowBriefCard(
            userName = config.userName,
            quote = currentQuote,
            nowPlaying = nowPlaying,
            primaryColor = primary,
            secondaryColor = secondary,
            glassTint = glassTint,
            glassOpacity = config.glassOpacity,
            turboMode = config.turboMode,
            onRefreshQuote = onRefreshQuote,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 36.dp)
        )

        // Bottom dual signature requested by Azzam: English on one side, Arabic on the other
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "AZOS  •  MADE BY AZZAM AL-MUTAIRI",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp
            )
            Text(
                text = "صُنع بواسطة عزام المطيري  •  AZOS",
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun TopGlassPill(
    label: String,
    icon: ImageVector,
    accent: Color,
    glassTint: Color,
    glassOpacity: Float,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                glassTint.copy(
                    alpha = if (focused) (glassOpacity + 0.24f).coerceIn(0.45f, 0.92f)
                    else glassOpacity.coerceIn(0.25f, 0.80f)
                )
            )
            .border(
                width = if (focused) 1.8.dp else 1.dp,
                color = if (focused) accent else Color.White.copy(alpha = 0.22f),
                shape = RoundedCornerShape(50)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (focused) accent else Color.White,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium
        )
    }
}
