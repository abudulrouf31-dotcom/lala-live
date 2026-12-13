package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.live.zego.ZegoBeautyPreset
import com.example.live.zego.ZegoBeautySettings

private val BeautyBg = Color(0xFF120D22)
private val BeautyCardBg = Color(0xFF1C1433)
private val BeautyAccent = Color(0xFFEC4899)
private val BeautyAccentSoft = Color(0xFFA855F7)

/**
 * Real-time ZEGOCLOUD GPU Beauty Studio bottom sheet.
 * Every control maps directly to ZEGOCLOUD Express SDK (`enableEffectsBeauty`, `setEffectsBeautyParam`,
 * `setLowlightEnhancement`) and saves persistently to DataStore.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZegoBeautyStudioSheet(
    settings: ZegoBeautySettings,
    isZegoConfigured: Boolean,
    effectsEnvReady: Boolean,
    onUpdateSettings: (ZegoBeautySettings) -> Unit,
    onDismiss: () -> Unit
) {
    val effective = settings.toEffectiveParams()
    val selectablePresets = listOf(
        ZegoBeautyPreset.OFF,
        ZegoBeautyPreset.NATURAL,
        ZegoBeautyPreset.SOFT_GLOW,
        ZegoBeautyPreset.STUDIO_GLAM,
        ZegoBeautyPreset.CLEAR
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = BeautyBg,
        contentColor = Color.White,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.25f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .navigationBarsPadding()
                .padding(bottom = 22.dp)
                .testTag("zego_beauty_studio_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(BeautyAccent, BeautyAccentSoft))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.FaceRetouchingNatural,
                            contentDescription = "Beauty Studio",
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Zego Beauty Studio",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            val badgeColor = when {
                                isZegoConfigured && effectsEnvReady -> Color(0xFF10B981)
                                isZegoConfigured -> Color(0xFF38BDF8)
                                else -> Color(0xFFF59E0B)
                            }
                            val badgeText = when {
                                isZegoConfigured && effectsEnvReady -> "GPU Effects Active • Auto-Saved"
                                isZegoConfigured -> "GPU Beauty Ready • Auto-Saved"
                                else -> "Configure ZEGO_APP_ID to preview GPU effects"
                            }
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(badgeColor)
                            )
                            Text(
                                text = badgeText,
                                fontSize = 11.sp,
                                color = badgeColor,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TextButton(
                        onClick = { onUpdateSettings(ZegoBeautySettings()) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("beauty_reset_button")
                    ) {
                        Text("Reset", color = Color(0xFFC4B5FD), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Switch(
                        checked = settings.enabled,
                        onCheckedChange = { enabled ->
                            val nextPreset = if (!enabled) {
                                ZegoBeautyPreset.OFF.key
                            } else if (settings.presetKey == ZegoBeautyPreset.OFF.key) {
                                ZegoBeautyPreset.NATURAL.key
                            } else {
                                settings.presetKey
                            }
                            onUpdateSettings(
                                settings.copy(
                                    enabled = enabled,
                                    masterIntensity = if (enabled && settings.masterIntensity == 0) 80 else settings.masterIntensity,
                                    presetKey = nextPreset
                                )
                            )
                        },
                        modifier = Modifier.testTag("beauty_master_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = BeautyAccent,
                            uncheckedThumbColor = Color(0xFFCBD5E1),
                            uncheckedTrackColor = Color(0xFF33294D)
                        )
                    )
                }
            }

            if (!isZegoConfigured) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0x33F59E0B),
                    border = BorderStroke(1.dp, Color(0x88F59E0B))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Configuration required",
                            tint = Color(0xFFFCD34D),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Add ZEGO_APP_ID in AI Studio Secrets and deploy Firebase Cloud Function generateZegoToken to render real-time GPU beauty filters on camera. Your settings here are saved automatically.",
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = Color(0xFFFEF3C7)
                        )
                    }
                }
            }

            // Preset selector row
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(selectablePresets, key = { it.key }) { preset ->
                    val isSelected = if (preset == ZegoBeautyPreset.OFF) {
                        !settings.enabled || settings.presetKey == ZegoBeautyPreset.OFF.key
                    } else {
                        settings.enabled && settings.presetKey.equals(preset.key, ignoreCase = true)
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isSelected) BeautyAccent else BeautyCardBg,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) Color(0xFFF9A8D4) else Color.White.copy(alpha = 0.14f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { onUpdateSettings(settings.withPreset(preset)) }
                            .testTag("beauty_preset_${preset.key}")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = preset.label,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Master Intensity card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = BeautyCardBg,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BeautySliderRow(
                        icon = Icons.Default.AutoAwesome,
                        label = "Overall Beauty Intensity",
                        value = settings.masterIntensity,
                        effectiveHint = if (effective.active) "Live" else "Off",
                        enabled = settings.enabled,
                        accentColor = BeautyAccent,
                        testTag = "beauty_slider_master",
                        onValueChange = { v ->
                            onUpdateSettings(settings.copy(masterIntensity = v, enabled = v > 0))
                        }
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    BeautySliderRow(
                        icon = Icons.Default.BlurOn,
                        label = "Face Smoothing",
                        value = settings.smoothIntensity,
                        effectiveHint = "GPU ${effective.smoothIntensity}",
                        enabled = settings.enabled,
                        accentColor = Color(0xFFC084FC),
                        testTag = "beauty_slider_smooth",
                        onValueChange = { v ->
                            onUpdateSettings(settings.copy(smoothIntensity = v, presetKey = ZegoBeautyPreset.CUSTOM.key))
                        }
                    )
                    BeautySliderRow(
                        icon = Icons.Default.WbSunny,
                        label = "Skin Whitening",
                        value = settings.whitenIntensity,
                        effectiveHint = "GPU ${effective.whitenIntensity}",
                        enabled = settings.enabled,
                        accentColor = Color(0xFF38BDF8),
                        testTag = "beauty_slider_whiten",
                        onValueChange = { v ->
                            onUpdateSettings(settings.copy(whitenIntensity = v, presetKey = ZegoBeautyPreset.CUSTOM.key))
                        }
                    )
                    BeautySliderRow(
                        icon = Icons.Default.Palette,
                        label = "Skin Tone (Rosy Glow)",
                        value = settings.rosyIntensity,
                        effectiveHint = "GPU ${effective.rosyIntensity}",
                        enabled = settings.enabled,
                        accentColor = Color(0xFFFB7185),
                        testTag = "beauty_slider_rosy",
                        onValueChange = { v ->
                            onUpdateSettings(settings.copy(rosyIntensity = v, presetKey = ZegoBeautyPreset.CUSTOM.key))
                        }
                    )
                    BeautySliderRow(
                        icon = Icons.Default.CenterFocusStrong,
                        label = "HD Detail Sharpening",
                        value = settings.sharpenIntensity,
                        effectiveHint = "GPU ${effective.sharpenIntensity}",
                        enabled = settings.enabled,
                        accentColor = Color(0xFF34D399),
                        testTag = "beauty_slider_sharpen",
                        onValueChange = { v ->
                            onUpdateSettings(settings.copy(sharpenIntensity = v, presetKey = ZegoBeautyPreset.CUSTOM.key))
                        }
                    )
                }
            }

            // Auto Low-Light Enhancement switch
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = BeautyCardBg,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NightlightRound,
                            contentDescription = "Low-light enhancement",
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Auto Low-Light Studio Boost",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                            Text(
                                text = "Brightens dim rooms cleanly via Zego GPU pipeline",
                                fontSize = 11.sp,
                                color = Color(0xFFB7AED1)
                            )
                        }
                    }
                    Switch(
                        checked = settings.lowLightAuto,
                        onCheckedChange = { onUpdateSettings(settings.copy(lowLightAuto = it)) },
                        modifier = Modifier.testTag("beauty_lowlight_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFFF59E0B)
                        )
                    )
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("beauty_done_button"),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BeautyAccent,
                    contentColor = Color.White
                )
            ) {
                Text("Done — Settings Saved", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun BeautySliderRow(
    icon: ImageVector,
    label: String,
    value: Int,
    effectiveHint: String,
    enabled: Boolean,
    accentColor: Color,
    testTag: String,
    onValueChange: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (enabled) accentColor else Color(0xFF64748B),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (enabled) Color.White else Color(0xFF94A3B8)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = effectiveHint,
                    fontSize = 10.sp,
                    color = Color(0xFFA5B4FC)
                )
                Text(
                    text = "$value%",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) accentColor else Color(0xFF64748B)
                )
            }
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.toInt().coerceIn(0, 100)) },
            valueRange = 0f..100f,
            enabled = enabled,
            modifier = Modifier.testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
            )
        )
    }
}
