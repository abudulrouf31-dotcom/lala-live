package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class LalaBrandPalette(
    val gold: Color,
    val goldContainer: Color,
    val rose: Color,
    val roseContainer: Color,
    val emerald: Color,
    val cyan: Color,
    val amber: Color,
    val cardElevated: Color,
    val heroGradientStart: Color,
    val heroGradientEnd: Color,
    val isDark: Boolean
)

val LocalLalaBrand = staticCompositionLocalOf {
    LalaBrandPalette(
        gold = ChampagneGold,
        goldContainer = Color(0xFF33260F),
        rose = RoseSpark,
        roseContainer = Color(0xFF3A1228),
        emerald = EmeraldLive,
        cyan = SkyCyan,
        amber = AmberNotice,
        cardElevated = VelvetCardElevated,
        heroGradientStart = RoyalViolet,
        heroGradientEnd = NeonOrchid,
        isDark = true
    )
}

private val LalaDarkColorScheme = darkColorScheme(
    primary = RoyalViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF35206E),
    onPrimaryContainer = Color(0xFFEAE2FF),
    secondary = ChampagneGold,
    onSecondary = Color(0xFF281B00),
    secondaryContainer = Color(0xFF3D2D0A),
    onSecondaryContainer = Color(0xFFFFE4A3),
    tertiary = RoseSpark,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF47122D),
    onTertiaryContainer = Color(0xFFFFD8E6),
    background = MidnightObsidian,
    onBackground = OnDarkPrimary,
    surface = DeepVioletSurface,
    onSurface = OnDarkPrimary,
    surfaceVariant = VelvetCardDark,
    onSurfaceVariant = OnDarkSecondary,
    outline = VelvetOutlineDark,
    outlineVariant = Color(0xFF2B1F4D),
    error = Color(0xFFFF6B81),
    onError = Color.White
)

private val LalaLightColorScheme = lightColorScheme(
    primary = RoyalVioletDeep,
    onPrimary = Color.White,
    primaryContainer = SoftLavenderContainer,
    onPrimaryContainer = Color(0xFF260F6B),
    secondary = WarmGoldDark,
    onSecondary = Color.White,
    secondaryContainer = SoftGoldContainer,
    onSecondaryContainer = Color(0xFF4B3200),
    tertiary = RoseSpark,
    onTertiary = Color.White,
    tertiaryContainer = SoftRoseContainer,
    onTertiaryContainer = Color(0xFF6B0932),
    background = PearlBackground,
    onBackground = DeepInkPrimary,
    surface = PorcelainSurface,
    onSurface = DeepInkPrimary,
    surfaceVariant = Color(0xFFF1ECFD),
    onSurfaceVariant = DeepInkSecondary,
    outline = LightOutline,
    outlineVariant = Color(0xFFEBE4FA),
    error = Color(0xFFD92D53),
    onError = Color.White
)

val LalaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LalaLiveTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) LalaDarkColorScheme else LalaLightColorScheme
    val brandPalette = if (darkTheme) {
        LalaBrandPalette(
            gold = ChampagneGold,
            goldContainer = Color(0xFF33260F),
            rose = RoseSpark,
            roseContainer = Color(0xFF3E132B),
            emerald = EmeraldLive,
            cyan = SkyCyan,
            amber = AmberNotice,
            cardElevated = VelvetCardElevated,
            heroGradientStart = RoyalViolet,
            heroGradientEnd = NeonOrchid,
            isDark = true
        )
    } else {
        LalaBrandPalette(
            gold = WarmGoldDark,
            goldContainer = SoftGoldContainer,
            rose = RoseSpark,
            roseContainer = SoftRoseContainer,
            emerald = Color(0xFF0E9F6E),
            cyan = Color(0xFF0B8AC2),
            amber = Color(0xFFD97706),
            cardElevated = Color(0xFFF6F2FF),
            heroGradientStart = RoyalVioletDeep,
            heroGradientEnd = Color(0xFFAD3DF5),
            isDark = false
        )
    }

    CompositionLocalProvider(LocalLalaBrand provides brandPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LalaTypography,
            shapes = LalaShapes,
            content = content
        )
    }
}
