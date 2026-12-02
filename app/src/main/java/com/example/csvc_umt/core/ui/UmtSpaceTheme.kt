package com.example.csvc_umt.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.csvc_umt.R
import com.microsoft.fluentui.theme.FluentTheme
import com.microsoft.fluentui.theme.ThemeMode
import com.microsoft.fluentui.theme.token.AliasTokens
import com.microsoft.fluentui.theme.token.FluentAliasTokens.BrandColorTokens

// Source palette: SRC-CSVC frontend/src/app/fluent-theme.ts and frontend/src/index.css.
private val brand = Color(0xFF0F6CBD)
private val webTokens = AliasTokens().apply {
    brandColor[BrandColorTokens.Color50] = Color(0xFF005A9E)
    brandColor[BrandColorTokens.Color60] = Color(0xFF106EBE)
    brandColor[BrandColorTokens.Color80] = Color(0xFF0078D4)
    brandColor[BrandColorTokens.Color100] = Color(0xFF7AB5F2)
    brandColor[BrandColorTokens.Color140] = Color(0xFFE1EFFD)
}
private val light =
    lightColorScheme(
        primary = brand,
        surfaceTint = brand,
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE1EFFD),
        onPrimaryContainer = Color(0xFF00335D),
        secondary = Color(0xFF616161),
        secondaryContainer = Color(0xFFF0F0F0),
        onSecondaryContainer = Color(0xFF242424),
        tertiaryContainer = Color(0xFFFFF4CE),
        onTertiaryContainer = Color(0xFF654900),
        background = Color(0xFFFFFFFF),
        onBackground = Color(0xFF242424),
        surface = Color.White,
        onSurface = Color(0xFF242424),
        surfaceVariant = Color(0xFFF5F5F5),
        surfaceContainerLow = Color(0xFFFAFAFA),
        surfaceContainer = Color(0xFFF5F5F5),
        surfaceContainerHighest = Color(0xFFEDEDED),
        onSurfaceVariant = Color(0xFF616161),
        outline = Color(0xFF707070),
        outlineVariant = Color(0xFFE1E1E1),
        error = Color(0xFFB10E1C),
        errorContainer = Color(0xFFFDE7E9),
        onErrorContainer = Color(0xFF75151E),
        inverseSurface = Color(0xFF292929),
        inverseOnSurface = Color(0xFFF5F5F5),
        inversePrimary = Color(0xFF7AB5F2),
    )
private val dark =
    darkColorScheme(
        primary = Color(0xFF7AB5F2),
        surfaceTint = Color(0xFF7AB5F2),
        onPrimary = Color(0xFF001D3B),
        primaryContainer = Color(0xFF082338),
        onPrimaryContainer = Color(0xFFB3D4FA),
        secondary = Color(0xFFBDBDBD),
        secondaryContainer = Color(0xFF333333),
        onSecondaryContainer = Color(0xFFF5F5F5),
        tertiaryContainer = Color(0xFF3B2F00),
        onTertiaryContainer = Color(0xFFFFE36E),
        background = Color(0xFF202020),
        onBackground = Color(0xFFF5F5F5),
        surface = Color(0xFF292929),
        onSurface = Color(0xFFF5F5F5),
        surfaceVariant = Color(0xFF333333),
        surfaceContainerLow = Color(0xFF242424),
        surfaceContainer = Color(0xFF292929),
        surfaceContainerHighest = Color(0xFF383838),
        onSurfaceVariant = Color(0xFFBDBDBD),
        outline = Color(0xFF919191),
        outlineVariant = Color(0xFF3D3D3D),
        error = Color(0xFFF5A1AB),
        errorContainer = Color(0xFF442E31),
        onErrorContainer = Color(0xFFFFD9DE),
        inverseSurface = Color(0xFFF5F5F5),
        inverseOnSurface = Color(0xFF242424),
        inversePrimary = brand,
    )

// Arimo matches Arial, the web font stack's fallback, and is bundled for offline use.
private val bookingFont =
    FontFamily(
        Font(R.font.arimo_regular, FontWeight.Normal),
        Font(R.font.arimo_semibold, FontWeight.SemiBold),
    )

private val typography =
    Typography().run {
        copy(
            displayLarge = displayLarge.copy(fontFamily = bookingFont),
            displayMedium = displayMedium.copy(fontFamily = bookingFont),
            displaySmall = displaySmall.copy(fontFamily = bookingFont),
            headlineLarge =
                headlineLarge.copy(fontFamily = bookingFont, fontWeight = FontWeight.SemiBold),
            headlineMedium =
                headlineMedium.copy(fontFamily = bookingFont, fontWeight = FontWeight.SemiBold),
            headlineSmall =
                headlineSmall.copy(fontFamily = bookingFont, fontWeight = FontWeight.SemiBold),
            titleLarge =
                titleLarge.copy(fontFamily = bookingFont, fontWeight = FontWeight.SemiBold),
            titleMedium =
                titleMedium.copy(fontFamily = bookingFont, fontWeight = FontWeight.SemiBold),
            titleSmall =
                titleSmall.copy(fontFamily = bookingFont, fontWeight = FontWeight.SemiBold),
            bodyLarge = bodyLarge.copy(fontFamily = bookingFont),
            bodyMedium = bodyMedium.copy(fontFamily = bookingFont),
            bodySmall = bodySmall.copy(fontFamily = bookingFont),
            labelLarge =
                labelLarge.copy(fontFamily = bookingFont, fontWeight = FontWeight.SemiBold),
            labelMedium =
                labelMedium.copy(fontFamily = bookingFont, fontWeight = FontWeight.SemiBold),
            labelSmall = labelSmall.copy(fontFamily = bookingFont),
        )
    }

internal enum class Appearance {
    SYSTEM,
    LIGHT,
    DARK,
}

@Composable
fun UmtSpaceTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    FluentTheme(
        aliasTokens = webTokens,
        themeMode = if (darkTheme) ThemeMode.Dark else ThemeMode.Light,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) dark else light,
            typography = typography,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(4.dp),
                small = RoundedCornerShape(4.dp),
                medium = RoundedCornerShape(4.dp),
                large = RoundedCornerShape(8.dp),
                extraLarge = RoundedCornerShape(8.dp),
            ),
            content = content,
        )
    }
}
