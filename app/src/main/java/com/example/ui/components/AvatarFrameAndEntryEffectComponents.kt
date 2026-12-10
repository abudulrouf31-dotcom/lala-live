package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import android.os.Build
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.platform.LocalContext
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.request.ImageRequest
import com.example.data.InventoryItem
import com.example.data.UserProfile
import com.example.data.cosmetics.CosmeticsCatalogAndEngine
import com.example.data.cosmetics.EntryEffectCategory
import com.example.data.cosmetics.EntryEffectDefinition
import com.example.data.cosmetics.FrameCategory
import com.example.data.cosmetics.ProfileFrameDefinition
import com.example.data.level.LevelProgressionEngine
import com.example.data.virtualstore.VirtualItem
import com.example.data.virtualstore.VirtualStoreEngine
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/**
 * Reactive map of Firestore `virtual_items` (keyed by itemId like FRAME-000001, IDFRAME-000001, ENTRY-000001)
 * provided at the root of MainActivity so every avatar, ID pill, search result, and live room renders
 * custom uploaded PNG/GIF/WebP frames and entry animations automatically without extra prop drilling.
 */
val LocalVirtualItemsCatalog = compositionLocalOf<Map<String, VirtualItem>> { emptyMap() }

/**
 * Returns the single Application-scoped Coil ImageLoader configured in [com.example.LalaApplication]
 * with animated GIF & WebP support and bounded memory/disk caches (zero per-composable allocations).
 */
@Composable
fun rememberVirtualItemImageLoader(): ImageLoader {
    val context = LocalContext.current.applicationContext
    return remember(context) {
        coil.Coil.imageLoader(context)
    }
}

/**
 * Renders any custom transparent PNG, animated GIF, or WebP virtual asset from HTTPS URL,
 * local picked URI, or compact Base64 data URI while preserving full alpha transparency and aspect ratio.
 */
@Composable
fun VirtualAssetImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit
) {
    val context = LocalContext.current
    val imageLoader = rememberVirtualItemImageLoader()
    val resolvedModel = remember(model) {
        if (model is String && model.startsWith("data:image/", ignoreCase = true) && model.contains(";base64,", ignoreCase = true)) {
            runCatching {
                val b64 = model.substringAfter(";base64,").replace("\\s".toRegex(), "")
                android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
            }.getOrElse { model }
        } else {
            model
        }
    }
    val request = remember(resolvedModel, context) {
        ImageRequest.Builder(context)
            .data(resolvedModel)
            .allowHardware(false)
            .build()
    }
    AsyncImage(
        model = request,
        imageLoader = imageLoader,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier
    )
}

/**
 * Unified Profile Avatar with real equipped Profile Frame rendering:
 * 1. If a custom uploaded PNG/GIF/WebP frame exists (via `frameAssetUrl` or Firestore `LocalVirtualItemsCatalog`),
 *    renders the real transparent frame cleanly around the avatar preserving transparency & aspect ratio.
 * 2. Otherwise falls back seamlessly to the built-in animated luxury frame ring or level-tier ring.
 */
@Composable
fun FramedUserAvatar(
    avatarUri: String?,
    displayName: String,
    frameId: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    userLevel: Int = 1,
    vipTier: Int = 0,
    frameAssetUrl: String? = null,
    frameScale: Float? = null
) {
    val catalog = LocalVirtualItemsCatalog.current
    val customItem = remember(frameId, catalog) { frameId?.takeIf { it.isNotBlank() }?.let { catalog[it] } }
    val resolvedCustomUrl = frameAssetUrl?.takeIf { it.isNotBlank() } ?: customItem?.assetUrl?.takeIf { it.isNotBlank() }
    val resolvedScale = (frameScale ?: customItem?.scale ?: 1.28f).coerceIn(1.05f, 1.85f)

    val frame = remember(frameId) { CosmeticsCatalogAndEngine.frameById(frameId) }
    val levelTier = remember(userLevel) { LevelProgressionEngine.badgeTierForLevel(userLevel) }

    val primaryColor = frame?.let { Color(it.primaryHex) }
        ?: if (vipTier > 0) Color(0xFFFFD700) else Color(levelTier.primaryHex)
    val secondaryColor = frame?.let { Color(it.secondaryHex) }
        ?: if (vipTier > 0) Color(0xFF9333EA) else Color(levelTier.secondaryHex)
    val glowColor = frame?.let { Color(it.glowHex) } ?: Color(levelTier.borderHex)
    val animated = resolvedCustomUrl == null && (frame?.animated == true || userLevel >= 81 || vipTier >= 6)

    val infiniteTransition = rememberInfiniteTransition(label = "frame_ring")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = if (animated) 360f else 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "frame_rotation"
    )

    val ringStroke = if (size >= 64.dp) 3.5.dp else if (size >= 40.dp) 2.5.dp else 1.8.dp
    val outerSize = if (resolvedCustomUrl != null) size * resolvedScale else size + ringStroke * 3

    Box(
        modifier = modifier.size(outerSize),
        contentAlignment = Alignment.Center
    ) {
        if (resolvedCustomUrl == null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = ringStroke.toPx()
                val radius = (this.size.minDimension - strokePx) / 2f
                val center = Offset(this.size.width / 2f, this.size.height / 2f)

                if (frame != null || userLevel >= 11 || vipTier > 0) {
                    drawCircle(
                        color = glowColor.copy(alpha = if (animated) 0.34f else 0.2f),
                        radius = radius + strokePx * 0.45f,
                        center = center
                    )
                    rotate(degrees = rotation, pivot = center) {
                        drawCircle(
                            brush = Brush.sweepGradient(
                                colors = listOf(primaryColor, secondaryColor, glowColor, primaryColor)
                            ),
                            radius = radius,
                            center = center,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                        if (animated && size >= 34.dp) {
                            val sparkX = center.x + radius * cos(0.0).toFloat()
                            val sparkY = center.y + radius * sin(0.0).toFloat()
                            drawCircle(
                                color = Color.White,
                                radius = strokePx * 0.65f,
                                center = Offset(sparkX, sparkY)
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(listOf(primaryColor.copy(alpha = 0.85f), secondaryColor.copy(alpha = 0.85f)))
                ),
            contentAlignment = Alignment.Center
        ) {
            val fallbackInitial: @Composable () -> Unit = {
                val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString()
                if (initial != null) {
                    Text(
                        text = initial,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = (size.value * 0.42f).sp
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = "$displayName avatar",
                        tint = Color.White,
                        modifier = Modifier.size(size * 0.55f)
                    )
                }
            }
            if (!avatarUri.isNullOrBlank()) {
                LalaAsyncImage(
                    model = avatarUri,
                    contentDescription = "$displayName avatar",
                    contentScale = ContentScale.Crop,
                    allowRetryOnError = false,
                    fallbackContent = fallbackInitial,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                fallbackInitial()
            }
        }

        // Custom transparent PNG / animated GIF / WebP frame overlay on top of the circular profile photo
        if (resolvedCustomUrl != null) {
            VirtualAssetImage(
                model = resolvedCustomUrl,
                contentDescription = customItem?.name ?: "Profile frame",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Renders a User ID pill with an optional custom uploaded PNG/GIF/WebP ID Frame
 * displayed cleanly around/beside the User ID across Profile, Search, and Live Rooms.
 */
@Composable
fun FramedUserIdPill(
    lalaId: String,
    idFrameId: String? = null,
    idFrameUrl: String? = null,
    blueTickVerified: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val catalog = LocalVirtualItemsCatalog.current
    val customIdItem = remember(idFrameId, catalog) { idFrameId?.takeIf { it.isNotBlank() }?.let { catalog[it] } }
    val resolvedUrl = idFrameUrl?.takeIf { it.isNotBlank() } ?: customIdItem?.assetUrl?.takeIf { it.isNotBlank() }

    val clickMod = if (onClick != null) modifier.clickable(onClick = onClick) else modifier

    if (resolvedUrl != null) {
        Box(
            modifier = clickMod
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.horizontalGradient(listOf(Color(0xE614121E), Color(0xE6251D10)))
                )
                .border(1.dp, Color(0xFFD4AF37).copy(alpha = 0.8f), RoundedCornerShape(14.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                VirtualAssetImage(
                    model = resolvedUrl,
                    contentDescription = customIdItem?.name ?: "ID Frame",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "ID $lalaId",
                    color = Color(0xFFFFE58F),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 11.sp,
                    maxLines = 1
                )
                if (blueTickVerified) {
                    BlueTickBadge(
                        blueTickVerified = true,
                        faceVerificationStatus = "verified",
                        size = 13.dp
                    )
                }
            }
        }
    } else {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0x26FFFFFF),
            modifier = clickMod
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "ID $lalaId",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                )
                if (blueTickVerified) {
                    BlueTickBadge(
                        blueTickVerified = true,
                        faceVerificationStatus = "verified",
                        size = 12.dp
                    )
                }
            }
        }
    }
}

data class LiveRoomEntryEffectEvent(
    val id: String,
    val userName: String,
    val userAvatarUri: String?,
    val userLevel: Int,
    val vipTier: Int,
    val frameId: String?,
    val entryEffectId: String?,
    val userId: String = "",
    val userLalaId: String = "",
    val frameAssetUrl: String? = null,
    val entryAssetUrl: String? = null
)

/**
 * Synchronized Live Room Entry Effect overlay displayed to all room participants
 * when a user with an equipped Custom PNG/GIF/WebP Entry Animation or built-in VIP/Entry Effect joins.
 * Supports configurable display position (top/center/bottom), duration, text effects, User ID & nickname display,
 * and automatic duplicate-playback prevention.
 */
@Composable
fun LiveRoomEntryEffectOverlay(
    event: LiveRoomEntryEffectEvent?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    vehicleLv31Min: Int = 31,
    vehicleLv54Min: Int = 54
) {
    val catalog = LocalVirtualItemsCatalog.current
    val customEntry = remember(event?.entryEffectId, catalog) {
        event?.entryEffectId?.takeIf { it.isNotBlank() }?.let { catalog[it] }
    }
    val customAssetUrl = event?.entryAssetUrl?.takeIf { it.isNotBlank() }
        ?: customEntry?.assetUrl?.takeIf { it.isNotBlank() }

    val exclusiveVehicle = remember(event?.userLevel, vehicleLv31Min, vehicleLv54Min) {
        event?.let {
            LevelProgressionEngine.exclusiveVehicleForLevel(
                wealthLevel = it.userLevel,
                lv31Min = vehicleLv31Min,
                lv54Min = vehicleLv54Min
            )
        }
    }

    val effect = remember(event?.entryEffectId, event?.vipTier) {
        CosmeticsCatalogAndEngine.entryEffectById(event?.entryEffectId)
            ?: if ((event?.vipTier ?: 0) >= 6) CosmeticsCatalogAndEngine.entryEffects.lastOrNull()
            else CosmeticsCatalogAndEngine.entryEffects.firstOrNull()
    }

    val playedEvents = remember { mutableSetOf<String>() }
    val lastUserPlayMs = remember { mutableMapOf<String, Long>() }
    var visibleEvent by remember { mutableStateOf<LiveRoomEntryEffectEvent?>(null) }

    LaunchedEffect(event?.id) {
        if (event != null) {
            val allowed = VirtualStoreEngine.shouldPlayEntryAnimation(
                eventId = event.id,
                userId = event.userId.ifBlank { event.userName },
                nowMs = System.currentTimeMillis(),
                playedEventIds = playedEvents,
                lastUserPlayMs = lastUserPlayMs,
                cooldownMs = 3_500L
            )
            if (allowed) {
                visibleEvent = event
                val defaultDur = if (exclusiveVehicle != null) 4600 else 3600
                val durationMs = (customEntry?.visibilityDurationMs ?: customEntry?.animationDurationMs ?: defaultDur)
                    .coerceIn(2200, 10000)
                    .toLong()
                delay(durationMs)
                visibleEvent = null
                onDismiss()
            } else {
                onDismiss()
            }
        } else {
            visibleEvent = null
        }
    }

    val activeEvent = visibleEvent
    val positionAlignment = when {
        exclusiveVehicle != null -> Alignment.Center
        customEntry?.entryPosition?.lowercase() == "center" -> Alignment.Center
        customEntry?.entryPosition?.lowercase() == "bottom" -> Alignment.BottomCenter
        else -> Alignment.TopCenter
    }

    Box(modifier = modifier.fillMaxWidth(), contentAlignment = positionAlignment) {
        AnimatedVisibility(
            visible = activeEvent != null && (customAssetUrl != null || exclusiveVehicle != null || effect != null),
            enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(tween(300)),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(tween(300))
        ) {
            if (activeEvent != null) {
                val tier = LevelProgressionEngine.wealthBadgeTierForLevel(activeEvent.userLevel)
                val infiniteTransition = rememberInfiniteTransition(label = "entry_shimmer")
                val shimmerOffset by infiniteTransition.animateFloat(
                    initialValue = -0.3f,
                    targetValue = 1.3f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1350, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "shimmer_x"
                )
                val vehiclePulse by infiniteTransition.animateFloat(
                    initialValue = 0.96f,
                    targetValue = 1.04f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(900, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "vehicle_pulse"
                )

                val accentColor = when {
                    exclusiveVehicle == com.example.data.level.LevelExclusiveVehicle.BLUE_SUPERCAR -> Color(0xFF38BDF8)
                    exclusiveVehicle == com.example.data.level.LevelExclusiveVehicle.GOLDEN_MOTORCYCLE -> Color(0xFFFFD54F)
                    customEntry?.textEffect == "neon_pulse" -> Color(0xFF38BDF8)
                    customEntry?.textEffect == "royal_glow" -> Color(0xFFE879F9)
                    customEntry?.textEffect == "gold_shimmer" -> Color(0xFFFFD700)
                    else -> Color(tier.borderHex)
                }
                val bgColors = when {
                    customAssetUrl != null -> listOf(Color(0xF012101A), Color(0xEB22180C), Color(0xF012101A))
                    exclusiveVehicle == com.example.data.level.LevelExclusiveVehicle.BLUE_SUPERCAR -> listOf(
                        Color(0xF206162E), Color(0xE81E3A8A), Color(0xEB0F172A)
                    )
                    exclusiveVehicle == com.example.data.level.LevelExclusiveVehicle.GOLDEN_MOTORCYCLE -> listOf(
                        Color(0xF2241404), Color(0xE878350F), Color(0xEB1A120A)
                    )
                    else -> listOf(
                        Color(tier.entryRibbonStartHex).copy(alpha = 0.95f),
                        Color(tier.entryRibbonEndHex).copy(alpha = 0.88f),
                        Color(0xDD14111E)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (customAssetUrl != null) {
                        VirtualAssetImage(
                            model = customAssetUrl,
                            contentDescription = customEntry?.name ?: "Entry animation",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(110.dp)
                                .padding(bottom = 4.dp)
                        )
                    } else if (exclusiveVehicle != null) {
                        val vehicleRes = if (exclusiveVehicle == com.example.data.level.LevelExclusiveVehicle.BLUE_SUPERCAR) {
                            com.example.R.drawable.img_vehicle_blue_supercar_1796229664167
                        } else {
                            com.example.R.drawable.img_vehicle_gold_moto_1796229663483
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .height(152.dp)
                                .padding(bottom = 6.dp)
                                .graphicsLayer {
                                    scaleX = vehiclePulse
                                    scaleY = vehiclePulse
                                }
                                .clip(RoundedCornerShape(22.dp))
                                .border(
                                    width = 1.6.dp,
                                    brush = Brush.horizontalGradient(listOf(accentColor, Color.White, accentColor)),
                                    shape = RoundedCornerShape(22.dp)
                                )
                                .testTag("live_entry_3d_vehicle_${exclusiveVehicle.id}"),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(id = vehicleRes),
                                contentDescription = exclusiveVehicle.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC09070D)))
                                    )
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "✨ ${exclusiveVehicle.title} Arrival",
                                    color = accentColor,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_entry_effect_banner")
                            .clip(RoundedCornerShape(22.dp))
                            .background(Brush.horizontalGradient(colors = bgColors))
                            .border(
                                width = 1.4.dp,
                                brush = Brush.horizontalGradient(listOf(accentColor, Color.White, accentColor)),
                                shape = RoundedCornerShape(22.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            val x = size.width * shimmerOffset
                            drawLine(
                                color = accentColor.copy(alpha = 0.35f),
                                start = Offset(x, 0f),
                                end = Offset(x - 36f, size.height),
                                strokeWidth = 18f
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FramedUserAvatar(
                                avatarUri = activeEvent.userAvatarUri,
                                displayName = activeEvent.userName,
                                frameId = activeEvent.frameId,
                                frameAssetUrl = activeEvent.frameAssetUrl,
                                size = 40.dp,
                                userLevel = activeEvent.userLevel,
                                vipTier = activeEvent.vipTier
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (customEntry?.showNickname != false) {
                                        Text(
                                            text = activeEvent.userName,
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (customEntry?.showUserId == true && activeEvent.userLalaId.isNotBlank()) {
                                        Text(
                                            text = "ID ${activeEvent.userLalaId}",
                                            color = accentColor,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp
                                        )
                                    }
                                    CompactLevelBadge(level = activeEvent.userLevel)
                                    if (activeEvent.vipTier > 0) {
                                        CompactVipTierBadge(vipTier = activeEvent.vipTier)
                                    }
                                }
                                Text(
                                    text = when {
                                        customEntry != null -> "Entered the room • ${customEntry.name}"
                                        exclusiveVehicle != null -> "Rode in on ${exclusiveVehicle.title}!"
                                        else -> "Entered the room • ${tier.label} Entry"
                                    },
                                    color = accentColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Entry Effect",
                                tint = accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Full "My Frames & Entry Effects" manager accessible from Me / Profile.
 * Uses real Firestore inventory ownership & expiration + real atomic coin acquisition + 1-tap equip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CosmeticsInventoryScreen(
    profile: UserProfile,
    inventory: List<InventoryItem>,
    onBack: () -> Unit,
    onEquipFrame: (String?) -> Unit,
    onEquipEntryEffect: (String?) -> Unit,
    onPurchaseFrame: (ProfileFrameDefinition) -> Unit,
    onPurchaseEntryEffect: (EntryEffectDefinition) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Profile Frames, 1 = Entry Effects
    var selectedFrameCategory by remember { mutableStateOf<FrameCategory?>(null) }
    var selectedEntryCategory by remember { mutableStateOf<EntryEffectCategory?>(null) }
    var ownedOnly by remember { mutableStateOf(false) }
    val nowMillis = remember { System.currentTimeMillis() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Frames & Entry Effects", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("cosmetics_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Preview Header
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    FramedUserAvatar(
                        avatarUri = profile.avatarUri,
                        displayName = profile.displayName.ifBlank { "Creator" },
                        frameId = profile.equippedFrameId,
                        size = 62.dp,
                        userLevel = profile.userLevel,
                        vipTier = profile.vipTier
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = profile.displayName.ifBlank { "LALA Creator" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Frame: ${CosmeticsCatalogAndEngine.frameById(profile.equippedFrameId)?.name ?: "Default Level Ring"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Entry: ${CosmeticsCatalogAndEngine.entryEffectById(profile.equippedEntryEffectId)?.name ?: "Standard Join"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Wallet: ${profile.coinsBalance} Coins",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Profile Frames (${CosmeticsCatalogAndEngine.profileFrames.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Entry Effects (${CosmeticsCatalogAndEngine.entryEffects.size})") }
                )
            }

            // Filter Chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = ownedOnly,
                        onClick = { ownedOnly = !ownedOnly },
                        label = { Text("Owned Only") }
                    )
                }
                if (selectedTab == 0) {
                    item {
                        FilterChip(
                            selected = selectedFrameCategory == null,
                            onClick = { selectedFrameCategory = null },
                            label = { Text("All Categories") }
                        )
                    }
                    items(FrameCategory.entries) { cat ->
                        FilterChip(
                            selected = selectedFrameCategory == cat,
                            onClick = { selectedFrameCategory = if (selectedFrameCategory == cat) null else cat },
                            label = { Text(cat.label) }
                        )
                    }
                } else {
                    item {
                        FilterChip(
                            selected = selectedEntryCategory == null,
                            onClick = { selectedEntryCategory = null },
                            label = { Text("All Categories") }
                        )
                    }
                    items(EntryEffectCategory.entries) { cat ->
                        FilterChip(
                            selected = selectedEntryCategory == cat,
                            onClick = { selectedEntryCategory = if (selectedEntryCategory == cat) null else cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
            }

            if (selectedTab == 0) {
                val frames = CosmeticsCatalogAndEngine.profileFrames.filter { def ->
                    val catMatch = selectedFrameCategory == null || def.category == selectedFrameCategory
                    val ownedMatch = !ownedOnly || CosmeticsCatalogAndEngine.canUserEquipFrame(
                        frameId = def.id,
                        inventory = inventory,
                        userVipTier = profile.vipTier,
                        userLevel = profile.userLevel,
                        nowMillis = nowMillis
                    ).isSuccess
                    catMatch && ownedMatch
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(frames, key = { it.id }) { frame ->
                        val isOwned = CosmeticsCatalogAndEngine.canUserEquipFrame(
                            frameId = frame.id,
                            inventory = inventory,
                            userVipTier = profile.vipTier,
                            userLevel = profile.userLevel,
                            nowMillis = nowMillis
                        ).isSuccess
                        val isEquipped = profile.equippedFrameId == frame.id
                        val invRecord = inventory.firstOrNull { it.storeItemId == frame.id }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            tonalElevation = if (isEquipped) 4.dp else 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (isEquipped) 2.dp else 1.dp,
                                    color = if (isEquipped) Color(frame.secondaryHex) else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(18.dp)
                                )
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = frame.category.label,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(frame.secondaryHex)
                                    )
                                    Text(
                                        text = frame.rarity,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                FramedUserAvatar(
                                    avatarUri = profile.avatarUri,
                                    displayName = profile.displayName.ifBlank { "L" },
                                    frameId = frame.id,
                                    size = 54.dp,
                                    userLevel = profile.userLevel,
                                    vipTier = profile.vipTier
                                )
                                Text(
                                    text = frame.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        invRecord != null && invRecord.permanent -> "Owned • Permanent"
                                        invRecord != null && !invRecord.expiresLabel.isNullOrBlank() -> "Owned • ${invRecord.expiresLabel}"
                                        isOwned -> "Unlocked"
                                        frame.priceCoins > 0 -> "${frame.priceCoins} Coins • ${frame.durationDays}d"
                                        else -> "VIP ${frame.minVipTier} / Lv.${frame.minUserLevel}"
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                if (isEquipped) {
                                    OutlinedButton(
                                        onClick = { onEquipFrame(null) },
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = PaddingValues(vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Equipped", fontSize = 12.sp)
                                    }
                                } else if (isOwned) {
                                    Button(
                                        onClick = { onEquipFrame(frame.id) },
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = PaddingValues(vertical = 4.dp)
                                    ) {
                                        Text("Equip", fontSize = 12.sp)
                                    }
                                } else {
                                    Button(
                                        onClick = { onPurchaseFrame(frame) },
                                        enabled = frame.priceCoins > 0,
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(frame.primaryHex)),
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = PaddingValues(vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = if (frame.priceCoins > 0) "Unlock (${frame.priceCoins})" else "VIP ${frame.minVipTier}+",
                                            fontSize = 11.sp,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val effects = CosmeticsCatalogAndEngine.entryEffects.filter { def ->
                    val catMatch = selectedEntryCategory == null || def.category == selectedEntryCategory
                    val ownedMatch = !ownedOnly || CosmeticsCatalogAndEngine.canUserEquipEntryEffect(
                        effectId = def.id,
                        inventory = inventory,
                        userVipTier = profile.vipTier,
                        nowMillis = nowMillis
                    ).isSuccess
                    catMatch && ownedMatch
                }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(effects, key = { it.id }) { effect ->
                        val isOwned = CosmeticsCatalogAndEngine.canUserEquipEntryEffect(
                            effectId = effect.id,
                            inventory = inventory,
                            userVipTier = profile.vipTier,
                            nowMillis = nowMillis
                        ).isSuccess
                        val isEquipped = profile.equippedEntryEffectId == effect.id
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (isEquipped) 2.dp else 1.dp,
                                    color = if (isEquipped) Color(effect.secondaryHex) else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(18.dp)
                                )
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(64.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            Brush.horizontalGradient(
                                                listOf(Color(effect.primaryHex), Color(effect.secondaryHex))
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = when (effect.category) {
                                                EntryEffectCategory.DIAMOND -> Icons.Rounded.Diamond
                                                EntryEffectCategory.ROYAL, EntryEffectCategory.LEGENDARY -> Icons.Rounded.WorkspacePremium
                                                EntryEffectCategory.VIP, EntryEffectCategory.SUPER_VIP -> Icons.Rounded.MilitaryTech
                                                else -> Icons.Rounded.AutoAwesome
                                            },
                                            contentDescription = null,
                                            tint = Color(effect.accentHex),
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Text(
                                            text = effect.category.label.uppercase(),
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Text(
                                    text = effect.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = effect.description,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isEquipped) {
                                    OutlinedButton(
                                        onClick = { onEquipEntryEffect(null) },
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = PaddingValues(vertical = 4.dp)
                                    ) {
                                        Text("Equipped", fontSize = 12.sp)
                                    }
                                } else if (isOwned) {
                                    Button(
                                        onClick = { onEquipEntryEffect(effect.id) },
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = PaddingValues(vertical = 4.dp)
                                    ) {
                                        Text("Equip Entry", fontSize = 12.sp)
                                    }
                                } else {
                                    Button(
                                        onClick = { onPurchaseEntryEffect(effect) },
                                        enabled = effect.priceCoins > 0,
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(effect.primaryHex)),
                                        modifier = Modifier.fillMaxWidth(),
                                        contentPadding = PaddingValues(vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = if (effect.priceCoins > 0) "Unlock (${effect.priceCoins})" else "VIP ${effect.minVipTier}+",
                                            fontSize = 11.sp,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
