package com.azzam.azos.tv.ui.theme

import android.graphics.Typeface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.azzam.azos.shared.model.AccentMode
import com.azzam.azos.shared.model.AzosConfig
import java.io.File

@Composable
fun AzosTheme(
    config: AzosConfig,
    dynamicColors: Pair<Long, Long>,
    content: @Composable () -> Unit
) {
    val primaryColor = remember(config.accentMode, config.primaryAccentHex, dynamicColors) {
        when (config.accentMode) {
            AccentMode.CUSTOM_MANUAL -> Color(config.primaryAccentHex)
            AccentMode.DYNAMIC_WALLPAPER, AccentMode.REACTIVE_MEDIA -> Color(dynamicColors.first)
        }
    }
    val secondaryColor = remember(config.accentMode, config.secondaryAccentHex, dynamicColors) {
        when (config.accentMode) {
            AccentMode.CUSTOM_MANUAL -> Color(config.secondaryAccentHex)
            AccentMode.DYNAMIC_WALLPAPER, AccentMode.REACTIVE_MEDIA -> Color(dynamicColors.second)
        }
    }

    val fontFamily = remember(config.customFontPath) {
        if (config.customFontPath.isNotBlank()) {
            val file = File(config.customFontPath)
            if (file.exists() && file.canRead()) {
                runCatching { FontFamily(Typeface.createFromFile(file)) }.getOrDefault(FontFamily.SansSerif)
            } else {
                FontFamily.SansSerif
            }
        } else {
            FontFamily.SansSerif
        }
    }

    val base = Typography()
    val customTypography = remember(fontFamily) {
        Typography(
            displayLarge = base.displayLarge.copy(fontFamily = fontFamily),
            displayMedium = base.displayMedium.copy(fontFamily = fontFamily),
            displaySmall = base.displaySmall.copy(fontFamily = fontFamily),
            headlineLarge = base.headlineLarge.copy(fontFamily = fontFamily),
            headlineMedium = base.headlineMedium.copy(fontFamily = fontFamily),
            headlineSmall = base.headlineSmall.copy(fontFamily = fontFamily),
            titleLarge = base.titleLarge.copy(fontFamily = fontFamily),
            titleMedium = base.titleMedium.copy(fontFamily = fontFamily),
            titleSmall = base.titleSmall.copy(fontFamily = fontFamily),
            bodyLarge = base.bodyLarge.copy(fontFamily = fontFamily),
            bodyMedium = base.bodyMedium.copy(fontFamily = fontFamily),
            bodySmall = base.bodySmall.copy(fontFamily = fontFamily),
            labelLarge = base.labelLarge.copy(fontFamily = fontFamily),
            labelMedium = base.labelMedium.copy(fontFamily = fontFamily),
            labelSmall = base.labelSmall.copy(fontFamily = fontFamily)
        )
    }

    val scheme = darkColorScheme(
        primary = primaryColor,
        secondary = secondaryColor,
        background = Color(0xFF070A10),
        surface = Color(config.glassTintHex),
        onPrimary = Color.Black,
        onBackground = Color.White,
        onSurface = Color.White
    )

    MaterialTheme(
        colorScheme = scheme,
        typography = customTypography,
        content = content
    )
}
