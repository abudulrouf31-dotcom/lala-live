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
import androidx.compose.ui.graphics.Brush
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
    val isDark: Boolean,
    val canvasTop: Color = if (isDark) Color(0xFF0E1322) else Color(0xFFECEFF8),
    val canvasBottom: Color = if (isDark) Color(0xFF090C14) else Color(0xFFF6F8FC),
    val cardSurface: Color = if (isDark) Color(0xFF161D2E) else Color(0xFFFFFFFF),
    val cardBorder: Color = if (isDark) Color(0xFF27324C) else Color(0xFFE2E7F2),
    val subtleSurface: Color = if (isDark) Color(0xFF1D263C) else Color(0xFFEEF1F8),
    val navBarBg: Color = if (isDark) Color(0xFF0F1422) else Color(0xFFFFFFFF),
    val navBarBorder: Color = if (isDark) Color(0xFF222C44) else Color(0xFFE4E9F4),
    val headerStart: Color = heroGradientStart,
    val headerMid: Color = if (isDark) Color(0xFF232C4E) else Color(0xFF3E35B8),
    val headerEnd: Color = heroGradientEnd,
    val inkPrimary: Color = if (isDark) OnDarkPrimary else DeepInkPrimary,
    val inkSecondary: Color = if (isDark) OnDarkSecondary else DeepInkSecondary,
    val inkMuted: Color = if (isDark) OnDarkMuted else Color(0xFF7D87A1),
    val accentPillBg: Color = if (isDark) Color(0xFF252F4B) else Color(0xFFEBEFFF),
    val accentPillText: Color = if (isDark) Color(0xFFD7D2FF) else RoyalVioletDeep,
    val accentPrimary: Color = if (isDark) RoyalViolet else RoyalVioletDeep,
    val accentSecondary: Color = if (isDark) Color(0xFF4F46CE) else Color(0xFF6D5CE8)
)

@Composable
fun lalaScreenCanvasBrush(): Brush {
    val brand = LocalLalaBrand.current
    return Brush.verticalGradient(
        colors = listOf(brand.canvasTop, brand.canvasBottom)
    )
}

val LocalLalaBrand = staticCompositionLocalOf {
    LalaBrandPalette(
        gold = ChampagneGold,
        goldContainer = Color(0xFF2E2411),
        rose = RoseSpark,
        roseContainer = Color(0xFF361626),
        emerald = EmeraldLive,
        cyan = SkyCyan,
        amber = AmberNotice,
        cardElevated = VelvetCardElevated,
        heroGradientStart = Color(0xFF1B2342),
        heroGradientEnd = Color(0xFF4D42C7),
        isDark = true,
        canvasTop = Color(0xFF0E1322),
        canvasBottom = Color(0xFF090C14),
        cardSurface = Color(0xFF151C2D),
        cardBorder = Color(0xFF26314A),
        subtleSurface = Color(0xFF1D263B),
        navBarBg = Color(0xFF0E1320),
        navBarBorder = Color(0xFF222C44),
        headerStart = Color(0xFF141A30),
        headerMid = Color(0xFF282D5E),
        headerEnd = Color(0xFF4F46CE),
        inkPrimary = OnDarkPrimary,
        inkSecondary = OnDarkSecondary,
        inkMuted = OnDarkMuted,
        accentPillBg = Color(0xFF232A48),
        accentPillText = Color(0xFFD8D2FF),
        accentPrimary = RoyalViolet,
        accentSecondary = Color(0xFF4F46CE)
    )
}

private val LalaDarkColorScheme = darkColorScheme(
    primary = RoyalViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF252454),
    onPrimaryContainer = Color(0xFFE4E1FF),
    secondary = ChampagneGold,
    onSecondary = Color(0xFF231802),
    secondaryContainer = Color(0xFF342811),
    onSecondaryContainer = Color(0xFFFDE6A8),
    tertiary = RoseSpark,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF41182C),
    onTertiaryContainer = Color(0xFFFFD8E4),
    background = MidnightObsidian,
    onBackground = OnDarkPrimary,
    surface = DeepVioletSurface,
    onSurface = OnDarkPrimary,
    surfaceVariant = VelvetCardDark,
    onSurfaceVariant = OnDarkSecondary,
    outline = VelvetOutlineDark,
    outlineVariant = Color(0xFF232D45),
    error = Color(0xFFFF6B81),
    onError = Color.White
)

private val LalaLightColorScheme = lightColorScheme(
    primary = RoyalVioletDeep,
    onPrimary = Color.White,
    primaryContainer = SoftLavenderContainer,
    onPrimaryContainer = Color(0xFF1E1A66),
    secondary = WarmGoldDark,
    onSecondary = Color.White,
    secondaryContainer = SoftGoldContainer,
    onSecondaryContainer = Color(0xFF4A3104),
    tertiary = RoseSpark,
    onTertiary = Color.White,
    tertiaryContainer = SoftRoseContainer,
    onTertiaryContainer = Color(0xFF6B1033),
    background = PearlBackground,
    onBackground = DeepInkPrimary,
    surface = PorcelainSurface,
    onSurface = DeepInkPrimary,
    surfaceVariant = Color(0xFFF8F9FD),
    onSurfaceVariant = DeepInkSecondary,
    outline = LightOutline,
    outlineVariant = Color(0xFFE4E9F4),
    error = Color(0xFFD92D53),
    onError = Color.White
)

val LalaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Immutable
enum class LalaThemePreset(
    val key: String,
    val label: String,
    val subtitle: String,
    val primaryDark: Color,
    val primaryLight: Color,
    val primaryContainerDark: Color,
    val primaryContainerLight: Color,
    val goldAccent: Color,
    val heroStartDark: Color,
    val heroMidDark: Color,
    val heroEndDark: Color,
    val heroStartLight: Color,
    val heroMidLight: Color,
    val heroEndLight: Color,
    val surfaceDark: Color,
    val backgroundDark: Color,
    val cardElevatedDark: Color,
    val outlineDark: Color,
    val lightCanvasTop: Color,
    val lightCanvasBottom: Color
) {
    ROYAL_AMETHYST(
        key = "royal_amethyst",
        label = "Obsidian Gold",
        subtitle = "Midnight Slate & Champagne",
        primaryDark = Color(0xFF7B6CF6),
        primaryLight = Color(0xFF4C3FD6),
        primaryContainerDark = Color(0xFF242454),
        primaryContainerLight = Color(0xFFECEEFF),
        goldAccent = ChampagneGold,
        heroStartDark = Color(0xFF141A30),
        heroMidDark = Color(0xFF282D5E),
        heroEndDark = Color(0xFF5348D6),
        heroStartLight = Color(0xFF252468),
        heroMidLight = Color(0xFF4338CA),
        heroEndLight = Color(0xFF6D5CE8),
        surfaceDark = Color(0xFF111624),
        backgroundDark = Color(0xFF0A0D16),
        cardElevatedDark = Color(0xFF192135),
        outlineDark = Color(0xFF293552),
        lightCanvasTop = Color(0xFFEDF0FA),
        lightCanvasBottom = Color(0xFFF7F8FC)
    ),
    MIDNIGHT_SAPPHIRE(
        key = "midnight_sapphire",
        label = "Sapphire Pro",
        subtitle = "Deep Navy & Azure Glow",
        primaryDark = Color(0xFF4F92FF),
        primaryLight = Color(0xFF1D56D8),
        primaryContainerDark = Color(0xFF142A52),
        primaryContainerLight = Color(0xFFE4EEFF),
        goldAccent = Color(0xFFF5C96B),
        heroStartDark = Color(0xFF0D1B36),
        heroMidDark = Color(0xFF16356B),
        heroEndDark = Color(0xFF0284C7),
        heroStartLight = Color(0xFF16326E),
        heroMidLight = Color(0xFF1E54C8),
        heroEndLight = Color(0xFF0EA5E9),
        surfaceDark = Color(0xFF0D1526),
        backgroundDark = Color(0xFF070C17),
        cardElevatedDark = Color(0xFF142038),
        outlineDark = Color(0xFF24385E),
        lightCanvasTop = Color(0xFFEAF1FC),
        lightCanvasBottom = Color(0xFFF6F9FD)
    ),
    ROSE_VELVET(
        key = "rose_velvet",
        label = "Velvet Rose",
        subtitle = "Warm Espresso & Rose Gold",
        primaryDark = Color(0xFFF25C8A),
        primaryLight = Color(0xFFBE295A),
        primaryContainerDark = Color(0xFF46192C),
        primaryContainerLight = Color(0xFFFCE8EF),
        goldAccent = Color(0xFFF3C677),
        heroStartDark = Color(0xFF26121E),
        heroMidDark = Color(0xFF5D1F3E),
        heroEndDark = Color(0xFFBE3469),
        heroStartLight = Color(0xFF5E1736),
        heroMidLight = Color(0xFFA82357),
        heroEndLight = Color(0xFFE04877),
        surfaceDark = Color(0xFF1B1018),
        backgroundDark = Color(0xFF11090F),
        cardElevatedDark = Color(0xFF271723),
        outlineDark = Color(0xFF45273B),
        lightCanvasTop = Color(0xFFFAF0F4),
        lightCanvasBottom = Color(0xFFFDF8FA)
    ),
    EMERALD_CROWN(
        key = "emerald_crown",
        label = "Emerald Luxe",
        subtitle = "Obsidian Jade & Gold",
        primaryDark = Color(0xFF1CC88A),
        primaryLight = Color(0xFF0B7C59),
        primaryContainerDark = Color(0xFF10382C),
        primaryContainerLight = Color(0xFFE1F7EE),
        goldAccent = Color(0xFFEDC25D),
        heroStartDark = Color(0xFF0B211C),
        heroMidDark = Color(0xFF10493B),
        heroEndDark = Color(0xFF0F9D8A),
        heroStartLight = Color(0xFF0B4637),
        heroMidLight = Color(0xFF0D7A5F),
        heroEndLight = Color(0xFF14A38B),
        surfaceDark = Color(0xFF0D1B18),
        backgroundDark = Color(0xFF07110E),
        cardElevatedDark = Color(0xFF142823),
        outlineDark = Color(0xFF23433B),
        lightCanvasTop = Color(0xFFEAF6F2),
        lightCanvasBottom = Color(0xFFF6FBF9)
    ),
    IMPERIAL_SUNSET(
        key = "imperial_sunset",
        label = "Imperial Gold",
        subtitle = "Amber Dusk & Royal Bronze",
        primaryDark = Color(0xFFF59E0B),
        primaryLight = Color(0xFFB45309),
        primaryContainerDark = Color(0xFF3A2609),
        primaryContainerLight = Color(0xFFFEF3C7),
        goldAccent = Color(0xFFFDE047),
        heroStartDark = Color(0xFF24160A),
        heroMidDark = Color(0xFF5A330F),
        heroEndDark = Color(0xFFD97706),
        heroStartLight = Color(0xFF78350F),
        heroMidLight = Color(0xFFB45309),
        heroEndLight = Color(0xFFF59E0B),
        surfaceDark = Color(0xFF19120B),
        backgroundDark = Color(0xFF0E0A06),
        cardElevatedDark = Color(0xFF241B11),
        outlineDark = Color(0xFF42311E),
        lightCanvasTop = Color(0xFFFCF5E8),
        lightCanvasBottom = Color(0xFFFDFBF6)
    ),
    CRIMSON_ROYALE(
        key = "crimson_royale",
        label = "Crimson VIP",
        subtitle = "Ruby Velvet & Champagne",
        primaryDark = Color(0xFFFB4B6B),
        primaryLight = Color(0xFFC81E45),
        primaryContainerDark = Color(0xFF431321),
        primaryContainerLight = Color(0xFFFFE4EC),
        goldAccent = ChampagneGold,
        heroStartDark = Color(0xFF240B14),
        heroMidDark = Color(0xFF6B152F),
        heroEndDark = Color(0xFFDC2658),
        heroStartLight = Color(0xFF7A122E),
        heroMidLight = Color(0xFFB81B43),
        heroEndLight = Color(0xFFEC4067),
        surfaceDark = Color(0xFF190C11),
        backgroundDark = Color(0xFF0E0609),
        cardElevatedDark = Color(0xFF26121A),
        outlineDark = Color(0xFF47202E),
        lightCanvasTop = Color(0xFFFDF0F3),
        lightCanvasBottom = Color(0xFFFFF8FA)
    );

    companion object {
        fun fromKey(key: String?): LalaThemePreset =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: ROYAL_AMETHYST
    }
}

@Composable
fun LalaLiveTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themePreset: String = LalaThemePreset.ROYAL_AMETHYST.key,
    content: @Composable () -> Unit
) {
    val preset = LalaThemePreset.fromKey(themePreset)
    val colorScheme = if (darkTheme) {
        LalaDarkColorScheme.copy(
            primary = preset.primaryDark,
            primaryContainer = preset.primaryContainerDark,
            secondary = preset.goldAccent,
            background = preset.backgroundDark,
            surface = preset.surfaceDark,
            surfaceVariant = preset.cardElevatedDark,
            outline = preset.outlineDark,
            outlineVariant = preset.outlineDark.copy(alpha = 0.72f)
        )
    } else {
        LalaLightColorScheme.copy(
            primary = preset.primaryLight,
            primaryContainer = preset.primaryContainerLight,
            background = preset.lightCanvasBottom,
            surface = PorcelainSurface,
            surfaceVariant = Color(0xFFFFFFFF),
            outline = LightOutline,
            outlineVariant = Color(0xFFE3E8F3)
        )
    }
    val brandPalette = if (darkTheme) {
        LalaBrandPalette(
            gold = preset.goldAccent,
            goldContainer = Color(0xFF2E2411),
            rose = RoseSpark,
            roseContainer = Color(0xFF3A1628),
            emerald = EmeraldLive,
            cyan = SkyCyan,
            amber = AmberNotice,
            cardElevated = preset.cardElevatedDark,
            heroGradientStart = preset.heroStartDark,
            heroGradientEnd = preset.heroEndDark,
            isDark = true,
            canvasTop = preset.surfaceDark,
            canvasBottom = preset.backgroundDark,
            cardSurface = preset.cardElevatedDark,
            cardBorder = preset.outlineDark,
            subtleSurface = preset.surfaceDark.copy(alpha = 0.92f),
            navBarBg = preset.surfaceDark,
            navBarBorder = preset.outlineDark.copy(alpha = 0.75f),
            headerStart = preset.heroStartDark,
            headerMid = preset.heroMidDark,
            headerEnd = preset.heroEndDark,
            inkPrimary = OnDarkPrimary,
            inkSecondary = OnDarkSecondary,
            inkMuted = OnDarkMuted,
            accentPillBg = preset.primaryContainerDark,
            accentPillText = Color(0xFFE6E4FF),
            accentPrimary = preset.primaryDark,
            accentSecondary = preset.heroEndDark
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
            cardElevated = Color(0xFFFFFFFF),
            heroGradientStart = preset.heroStartLight,
            heroGradientEnd = preset.heroEndLight,
            isDark = false,
            canvasTop = preset.lightCanvasTop,
            canvasBottom = preset.lightCanvasBottom,
            cardSurface = Color(0xFFFFFFFF),
            cardBorder = Color(0xFFE1E6F2),
            subtleSurface = Color(0xFFEEF1F8),
            navBarBg = Color(0xFFFFFFFF),
            navBarBorder = Color(0xFFE4E9F4),
            headerStart = preset.heroStartLight,
            headerMid = preset.heroMidLight,
            headerEnd = preset.heroEndLight,
            inkPrimary = DeepInkPrimary,
            inkSecondary = DeepInkSecondary,
            inkMuted = Color(0xFF7B859E),
            accentPillBg = preset.primaryContainerLight,
            accentPillText = preset.primaryLight,
            accentPrimary = preset.primaryLight,
            accentSecondary = preset.heroEndLight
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
