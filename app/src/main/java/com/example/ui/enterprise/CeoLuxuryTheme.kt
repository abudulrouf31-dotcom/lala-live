package com.example.ui.enterprise

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LalaBrandPalette
import com.example.ui.theme.LalaShapes
import com.example.ui.theme.LalaTypography
import com.example.ui.theme.LocalLalaBrand

/**
 * Executive Black + Gold Luxury Design System for the LALA LIVE CEO Admin Panel.
 * Applied uniformly across all 19 CEO Admin Panel sections, forms, dialogs, search results, and tables.
 */
object CeoLuxuryColors {
    val ObsidianBg = Color(0xFF07060A)
    val ObsidianSurface = Color(0xFF0F0D14)
    val ObsidianCard = Color(0xFF16131D)
    val ObsidianElevated = Color(0xFF201B29)

    val LuxuryGold = Color(0xFFF5C451)
    val ChampagneGold = Color(0xFFFFE6A3)
    val AntiqueGold = Color(0xFFC59326)
    val GoldContainer = Color(0xFF2A200C)
    val GoldBorder = Color(0x66F5C451)
    val GoldHairline = Color(0x2EF5C451)

    val InkPrimary = Color(0xFFFCF9F2)
    val InkSecondary = Color(0xFFB5AA96)
    val InkOnGold = Color(0xFF171104)

    val Emerald = Color(0xFF10B981)
    val Amber = Color(0xFFF59E0B)
    val Crimson = Color(0xFFEF4444)
    val Cyan = Color(0xFF38BDF8)

    val GoldGradient = Brush.horizontalGradient(
        listOf(Color(0xFFDAA520), Color(0xFFF5C451), Color(0xFFFFE08A))
    )
    val ObsidianCardGradient = Brush.verticalGradient(
        listOf(Color(0xFF1C1724), Color(0xFF110E17))
    )
    val HeroGoldGradient = Brush.linearGradient(
        listOf(Color(0xFF1C160A), Color(0xFF121017), Color(0xFF2A1E09))
    )
}

private val CeoLuxuryDarkColorScheme = darkColorScheme(
    primary = CeoLuxuryColors.LuxuryGold,
    onPrimary = CeoLuxuryColors.InkOnGold,
    primaryContainer = CeoLuxuryColors.GoldContainer,
    onPrimaryContainer = CeoLuxuryColors.ChampagneGold,
    secondary = CeoLuxuryColors.ChampagneGold,
    onSecondary = CeoLuxuryColors.InkOnGold,
    secondaryContainer = Color(0xFF261E0F),
    onSecondaryContainer = CeoLuxuryColors.ChampagneGold,
    tertiary = CeoLuxuryColors.AntiqueGold,
    onTertiary = CeoLuxuryColors.InkOnGold,
    tertiaryContainer = Color(0xFF2D210B),
    onTertiaryContainer = CeoLuxuryColors.ChampagneGold,
    background = CeoLuxuryColors.ObsidianBg,
    onBackground = CeoLuxuryColors.InkPrimary,
    surface = CeoLuxuryColors.ObsidianSurface,
    onSurface = CeoLuxuryColors.InkPrimary,
    surfaceVariant = CeoLuxuryColors.ObsidianCard,
    onSurfaceVariant = CeoLuxuryColors.InkSecondary,
    outline = CeoLuxuryColors.GoldBorder,
    outlineVariant = CeoLuxuryColors.GoldHairline,
    error = CeoLuxuryColors.Crimson,
    onError = Color.White,
    errorContainer = Color(0xFF3A1016),
    onErrorContainer = Color(0xFFFFCCD2)
)

private val CeoLuxuryBrandPalette = LalaBrandPalette(
    gold = CeoLuxuryColors.LuxuryGold,
    goldContainer = CeoLuxuryColors.GoldContainer,
    rose = Color(0xFFE86A8D),
    roseContainer = Color(0xFF331420),
    emerald = CeoLuxuryColors.Emerald,
    cyan = CeoLuxuryColors.Cyan,
    amber = CeoLuxuryColors.Amber,
    cardElevated = CeoLuxuryColors.ObsidianElevated,
    heroGradientStart = Color(0xFF241A08),
    heroGradientEnd = Color(0xFF14111A),
    isDark = true
)

@Composable
fun CeoLuxuryTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLalaBrand provides CeoLuxuryBrandPalette) {
        MaterialTheme(
            colorScheme = CeoLuxuryDarkColorScheme,
            typography = LalaTypography,
            shapes = LalaShapes,
            content = content
        )
    }
}

@Composable
fun CeoGoldCard(
    modifier: Modifier = Modifier,
    highlightBorder: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val border = BorderStroke(
        width = if (highlightBorder) 1.2.dp else 1.dp,
        color = if (highlightBorder) CeoLuxuryColors.LuxuryGold.copy(alpha = 0.72f) else CeoLuxuryColors.GoldHairline
    )
    if (onClick != null) {
        Card(
            onClick = onClick,
            modifier = modifier,
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = CeoLuxuryColors.ObsidianCard),
            border = border
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CeoLuxuryColors.ObsidianCardGradient)
                    .padding(14.dp),
                content = content
            )
        }
    } else {
        Card(
            modifier = modifier,
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = CeoLuxuryColors.ObsidianCard),
            border = border
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CeoLuxuryColors.ObsidianCardGradient)
                    .padding(14.dp),
                content = content
            )
        }
    }
}

@Composable
fun CeoGoldPill(
    text: String,
    accent: Color = CeoLuxuryColors.LuxuryGold,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.52f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun CeoGoldSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = {
            Text(
                text = placeholder,
                color = CeoLuxuryColors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search",
                tint = CeoLuxuryColors.LuxuryGold
            )
        },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear search",
                        tint = CeoLuxuryColors.InkSecondary
                    )
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = CeoLuxuryColors.LuxuryGold,
            unfocusedBorderColor = CeoLuxuryColors.GoldBorder,
            focusedContainerColor = CeoLuxuryColors.ObsidianCard,
            unfocusedContainerColor = CeoLuxuryColors.ObsidianSurface,
            focusedTextColor = CeoLuxuryColors.InkPrimary,
            unfocusedTextColor = CeoLuxuryColors.InkPrimary,
            cursorColor = CeoLuxuryColors.LuxuryGold
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun CeoMiniStatTile(
    label: String,
    value: String,
    accent: Color = CeoLuxuryColors.LuxuryGold,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = CeoLuxuryColors.ObsidianSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.34f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = CeoLuxuryColors.InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CeoGoldBannerHeader(
    eyebrow: String,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(CeoLuxuryColors.HeroGoldGradient)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = eyebrow.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = CeoLuxuryColors.LuxuryGold,
                    letterSpacing = 1.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = CeoLuxuryColors.InkPrimary,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = CeoLuxuryColors.InkSecondary
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(10.dp))
                trailing()
            }
        }
    }
}
