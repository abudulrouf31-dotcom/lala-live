package com.example.data.cosmetics

import com.example.data.InventoryItem

/**
 * LALA LIVE — Complete Profile Frames & Live Room Entry Effects Catalog + Ownership Verification Engine.
 *
 * Profile Frame Categories:
 * - Basic, VIP, Royal, Gold, Diamond, Animated, Limited Edition, Exclusive Event
 *
 * Entry Effect Categories:
 * - Basic, VIP, Royal, Super VIP, Diamond, Legendary
 */

enum class FrameCategory(val label: String) {
    BASIC("Basic"),
    VIP("VIP"),
    ROYAL("Royal"),
    GOLD("Gold"),
    DIAMOND("Diamond"),
    ANIMATED("Animated"),
    LIMITED_EDITION("Limited Edition"),
    EXCLUSIVE_EVENT("Exclusive Event")
}

enum class EntryEffectCategory(val label: String) {
    BASIC("Basic"),
    VIP("VIP"),
    ROYAL("Royal"),
    SUPER_VIP("Super VIP"),
    DIAMOND("Diamond"),
    LEGENDARY("Legendary")
}

data class ProfileFrameDefinition(
    val id: String,
    val name: String,
    val category: FrameCategory,
    val rarity: String, // COMMON, SR, SSR, LEGENDARY
    val priceCoins: Int,
    val durationDays: Int, // 0 = Permanent
    val primaryHex: Long,
    val secondaryHex: Long,
    val glowHex: Long,
    val animated: Boolean,
    val minVipTier: Int = 0,
    val minUserLevel: Int = 1,
    val description: String
) {
    val isPermanent: Boolean get() = durationDays == 0
    val durationLabel: String get() = if (durationDays == 0) "Permanent" else "$durationDays Days"
}

data class EntryEffectDefinition(
    val id: String,
    val name: String,
    val category: EntryEffectCategory,
    val rarity: String,
    val priceCoins: Int,
    val durationDays: Int, // 0 = Permanent
    val primaryHex: Long,
    val secondaryHex: Long,
    val accentHex: Long,
    val particleStyle: String, // sparkle, rings, trails, phoenix, crystal, crown
    val minVipTier: Int = 0,
    val description: String
) {
    val isPermanent: Boolean get() = durationDays == 0
    val durationLabel: String get() = if (durationDays == 0) "Permanent" else "$durationDays Days"
}

object CosmeticsCatalogAndEngine {

    val profileFrames: List<ProfileFrameDefinition> = listOf(
        // Basic
        ProfileFrameDefinition(
            id = "frame_basic_silver",
            name = "Silver Mist Halo",
            category = FrameCategory.BASIC,
            rarity = "COMMON",
            priceCoins = 0,
            durationDays = 0,
            primaryHex = 0xFF94A3B8,
            secondaryHex = 0xFFE2E8F0,
            glowHex = 0xFFCBD5E1,
            animated = false,
            description = "Clean silver ring unlocked for all verified LALA LIVE creators."
        ),
        ProfileFrameDefinition(
            id = "frame_basic_ocean",
            name = "Azure Pulse Ring",
            category = FrameCategory.BASIC,
            rarity = "COMMON",
            priceCoins = 300,
            durationDays = 30,
            primaryHex = 0xFF0284C7,
            secondaryHex = 0xFF38BDF8,
            glowHex = 0xFF7DD3FC,
            animated = false,
            description = "Crisp sky-blue halo visible in profiles, live rooms, and search."
        ),
        // VIP
        ProfileFrameDefinition(
            id = "frame_vip_amber",
            name = "VIP Crest Ring",
            category = FrameCategory.VIP,
            rarity = "SR",
            priceCoins = 1_200,
            durationDays = 30,
            primaryHex = 0xFFB45309,
            secondaryHex = 0xFFFBBF24,
            glowHex = 0xFFFDE047,
            animated = true,
            minVipTier = 1,
            description = "Shimmering amber-gold VIP signature frame."
        ),
        // Royal
        ProfileFrameDefinition(
            id = "frame_royal_violet",
            name = "Royal Sovereign Halo",
            category = FrameCategory.ROYAL,
            rarity = "SSR",
            priceCoins = 2_800,
            durationDays = 30,
            primaryHex = 0xFF5B21B6,
            secondaryHex = 0xFFC084FC,
            glowHex = 0xFFFFD700,
            animated = true,
            description = "Imperial violet & gold crown halo for top creators and supporters."
        ),
        // Gold
        ProfileFrameDefinition(
            id = "frame_gold_champagne",
            name = "Champagne Bullion Ring",
            category = FrameCategory.GOLD,
            rarity = "SSR",
            priceCoins = 3_500,
            durationDays = 60,
            primaryHex = 0xFFB8860B,
            secondaryHex = 0xFFFFD700,
            glowHex = 0xFFFFF3B0,
            animated = true,
            description = "Radiant liquid-gold metallic border with orbiting highlights."
        ),
        // Diamond
        ProfileFrameDefinition(
            id = "frame_diamond_prism",
            name = "Celestial Diamond Prism",
            category = FrameCategory.DIAMOND,
            rarity = "LEGENDARY",
            priceCoins = 6_000,
            durationDays = 60,
            primaryHex = 0xFF0891B2,
            secondaryHex = 0xFF67E8F9,
            glowHex = 0xFFE0F2FE,
            animated = true,
            description = "Prismatic icy diamond ring with crisp crystal facet reflections."
        ),
        // Animated (backward-compatible with existing store IDs!)
        ProfileFrameDefinition(
            id = "frame_aurora",
            name = "Aurora Crown Frame",
            category = FrameCategory.ANIMATED,
            rarity = "SSR",
            priceCoins = 1_800,
            durationDays = 30,
            primaryHex = 0xFF7C3AED,
            secondaryHex = 0xFFEC4899,
            glowHex = 0xFFFDE047,
            animated = true,
            description = "Animated midnight violet and champagne gold avatar halo."
        ),
        ProfileFrameDefinition(
            id = "frame_nebula",
            name = "Nebula Pulse Frame",
            category = FrameCategory.ANIMATED,
            rarity = "SR",
            priceCoins = 900,
            durationDays = 15,
            primaryHex = 0xFF4F46E5,
            secondaryHex = 0xFF22D3EE,
            glowHex = 0xFFA5B4FC,
            animated = true,
            description = "Rotating electric nebula border shown across live rooms and chat."
        ),
        // Limited Edition
        ProfileFrameDefinition(
            id = "frame_limited_obsidian",
            name = "Obsidian Sovereign (Permanent)",
            category = FrameCategory.LIMITED_EDITION,
            rarity = "LEGENDARY",
            priceCoins = 12_000,
            durationDays = 0,
            primaryHex = 0xFF0F172A,
            secondaryHex = 0xFFFFD700,
            glowHex = 0xFFF43F5E,
            animated = true,
            description = "Permanent collector obsidian-gold frame with crimson aura."
        ),
        // Exclusive Event
        ProfileFrameDefinition(
            id = "frame_event_gala",
            name = "LALA Global Gala Crest",
            category = FrameCategory.EXCLUSIVE_EVENT,
            rarity = "LEGENDARY",
            priceCoins = 5_000,
            durationDays = 90,
            primaryHex = 0xFFBE123C,
            secondaryHex = 0xFFF59E0B,
            glowHex = 0xFFFDE047,
            animated = true,
            description = "Exclusive international festival gala avatar frame."
        )
    )

    val entryEffects: List<EntryEffectDefinition> = listOf(
        EntryEffectDefinition(
            id = "entry_basic_spark",
            name = "Starlight Welcome",
            category = EntryEffectCategory.BASIC,
            rarity = "COMMON",
            priceCoins = 0,
            durationDays = 0,
            primaryHex = 0xFF334155,
            secondaryHex = 0xFF6366F1,
            accentHex = 0xFFBAE6FD,
            particleStyle = "sparkle",
            description = "Clean glowing entrance banner available to all creators."
        ),
        EntryEffectDefinition(
            id = "entry_vip_gold_trail",
            name = "VIP Golden Ribbon",
            category = EntryEffectCategory.VIP,
            rarity = "SR",
            priceCoins = 1_500,
            durationDays = 30,
            primaryHex = 0xFF451A03,
            secondaryHex = 0xFFD97706,
            accentHex = 0xFFFDE047,
            particleStyle = "trails",
            minVipTier = 1,
            description = "Luminous gold light-trail banner when joining any live room."
        ),
        EntryEffectDefinition(
            id = "entry_royal_violet",
            name = "Violet Seraph Arrival",
            category = EntryEffectCategory.ROYAL,
            rarity = "SSR",
            priceCoins = 2_100,
            durationDays = 30,
            primaryHex = 0xFF3B0764,
            secondaryHex = 0xFF9333EA,
            accentHex = 0xFFE9D5FF,
            particleStyle = "rings",
            description = "Expanding royal violet energy rings across the live stage."
        ),
        EntryEffectDefinition(
            id = "entry_super_vip_comet",
            name = "Obsidian Star Coupe",
            category = EntryEffectCategory.SUPER_VIP,
            rarity = "SSR",
            priceCoins = 4_500,
            durationDays = 30,
            primaryHex = 0xFF1E1B4B,
            secondaryHex = 0xFFEC4899,
            accentHex = 0xFFFFD700,
            particleStyle = "phoenix",
            minVipTier = 3,
            description = "Grand Super VIP comet sweep announced to all room participants."
        ),
        EntryEffectDefinition(
            id = "entry_diamond_aurora",
            name = "Diamond Prism Arrival",
            category = EntryEffectCategory.DIAMOND,
            rarity = "LEGENDARY",
            priceCoins = 7_500,
            durationDays = 60,
            primaryHex = 0xFF083344,
            secondaryHex = 0xFF06B6D4,
            accentHex = 0xFFE0F2FE,
            particleStyle = "crystal",
            description = "Crystalline diamond prism aura with icy radial light bursts."
        ),
        EntryEffectDefinition(
            id = "entry_legendary_sovereign",
            name = "Sovereign Imperial Crown",
            category = EntryEffectCategory.LEGENDARY,
            rarity = "LEGENDARY",
            priceCoins = 15_000,
            durationDays = 0,
            primaryHex = 0xFF09090B,
            secondaryHex = 0xFFB45309,
            accentHex = 0xFFFFD700,
            particleStyle = "crown",
            description = "Permanent legendary black-and-gold imperial entrance synchronized for everyone."
        )
    )

    fun frameById(id: String?): ProfileFrameDefinition? {
        if (id.isNullOrBlank()) return null
        return profileFrames.firstOrNull { it.id == id }
    }

    fun entryEffectById(id: String?): EntryEffectDefinition? {
        if (id.isNullOrBlank()) return null
        // Backward-compatibility alias for legacy StoreCatalogItem ride IDs
        val mapped = when (id) {
            "ride_comet" -> "entry_super_vip_comet"
            "ride_wings" -> "entry_royal_violet"
            else -> id
        }
        return entryEffects.firstOrNull { it.id == mapped }
    }

    /** Checks whether a user's inventory record is currently active (permanent or unexpired). */
    fun isInventoryItemActive(item: InventoryItem, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (item.permanent || item.expiresAtMillis <= 0L) return true
        return item.expiresAtMillis > nowMillis
    }

    /** Verifies whether an authenticated user is eligible to equip a Profile Frame. */
    fun canUserEquipFrame(
        frameId: String,
        inventory: List<InventoryItem>,
        userVipTier: Int,
        userLevel: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<ProfileFrameDefinition> {
        val def = frameById(frameId)
            ?: return Result.failure(IllegalArgumentException("Unknown frame ID: $frameId"))
        if (def.minVipTier > 0 && userVipTier < def.minVipTier) {
            return Result.failure(IllegalStateException("Requires VIP ${def.minVipTier}+ to equip ${def.name}."))
        }
        if (userLevel < def.minUserLevel) {
            return Result.failure(IllegalStateException("Requires User Level ${def.minUserLevel}+ to equip ${def.name}."))
        }
        if (def.priceCoins == 0) return Result.success(def)
        val owned = inventory.firstOrNull { it.storeItemId == frameId }
            ?: return Result.failure(IllegalStateException("You do not own ${def.name}. Purchase it first."))
        if (!isInventoryItemActive(owned, nowMillis)) {
            return Result.failure(IllegalStateException("${def.name} has expired. Renew it in the Store."))
        }
        return Result.success(def)
    }

    /** Verifies whether an authenticated user is eligible to equip a Live Room Entry Effect. */
    fun canUserEquipEntryEffect(
        effectId: String,
        inventory: List<InventoryItem>,
        userVipTier: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<EntryEffectDefinition> {
        val def = entryEffectById(effectId)
            ?: return Result.failure(IllegalArgumentException("Unknown entry effect ID: $effectId"))
        if (def.minVipTier > 0 && userVipTier < def.minVipTier) {
            return Result.failure(IllegalStateException("Requires VIP ${def.minVipTier}+ to equip ${def.name}."))
        }
        if (def.priceCoins == 0) return Result.success(def)
        val owned = inventory.firstOrNull {
            it.storeItemId == def.id ||
                (def.id == "entry_super_vip_comet" && it.storeItemId == "ride_comet") ||
                (def.id == "entry_royal_violet" && it.storeItemId == "ride_wings")
        } ?: return Result.failure(IllegalStateException("You do not own ${def.name}. Purchase it first."))
        if (!isInventoryItemActive(owned, nowMillis)) {
            return Result.failure(IllegalStateException("${def.name} has expired. Renew it in the Store."))
        }
        return Result.success(def)
    }
}
