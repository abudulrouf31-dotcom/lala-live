package com.example.data

import java.util.Locale

/**
 * Pure, deterministic Kotlin domain engine for LALA LIVE CEO Admin Panel, Global User ID Search,
 * Coin Seller Management & Inventory, Badge/Frame Sync, Atomic Gift-to-Diamond Settlement,
 * and Host Withdrawal Diamonds.
 *
 * Mirrors `backend/firebase-functions/settlement.logic.js` 1:1 so client previews, atomic Firestore
 * transactions, Cloud Functions V2, and JVM unit tests share identical financial invariants.
 */
object CeoAdminEconomyEngine {

    data class NormalizedQuery(
        val raw: String,
        val lower: String,
        val strippedId: String,
        val digitsOnly: String
    )

    data class SearchMatch(
        val matched: Boolean,
        val score: Int,
        val matchedBy: String
    )

    private val INVISIBLE_FORMAT_CHARS = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060-\\u206F\\uFEFF]")

    /** Converts Arabic-Indic (٠-٩) and Extended Arabic-Indic/Urdu/Persian (۰-۹) digits to ASCII 0-9. */
    fun toAsciiDigits(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - 0x0660)).toChar())
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - 0x06F0)).toChar())
                in '\uFF10'..'\uFF19' -> sb.append(('0'.code + (ch.code - 0xFF10)).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /** Strips invisible BiDi/zero-width chars and normalizes Unicode digits to ASCII. */
    fun cleanSearchText(raw: String): String =
        toAsciiDigits(raw)
            .replace(INVISIBLE_FORMAT_CHARS, "")
            .replace('\u00A0', ' ')
            .trim()

    fun normalizeLalaIdValue(rawId: String?): String =
        cleanSearchText(rawId.orEmpty())
            .replace(Regex("^id\\s*[:#-]?\\s*", RegexOption.IGNORE_CASE), "")
            .removePrefix("#")
            .replace(Regex("\\s+"), "")
            .trim()
            .lowercase(Locale.US)

    fun normalizeQuery(rawQuery: String): NormalizedQuery {
        val trimmed = cleanSearchText(rawQuery)
        if (trimmed.isEmpty()) return NormalizedQuery("", "", "", "")
        val lower = trimmed.lowercase(Locale.US)
        val stripped = trimmed
            .replace(Regex("^id\\s*[:#-]?\\s*", RegexOption.IGNORE_CASE), "")
            .removePrefix("#")
            .trim()
            .lowercase(Locale.US)
        val digits = stripped.filter { it in '0'..'9' }
        val compactStripped = if (digits.length >= 4 && stripped.all { it in '0'..'9' || it == ' ' || it == '-' || it == '_' }) {
            digits
        } else {
            stripped
        }
        return NormalizedQuery(trimmed, lower, compactStripped, digits)
    }

    fun matchUser(
        user: UserProfile,
        rawQuery: String,
        sellerCode: String? = null,
        agencyIdCode: String? = null,
        agencyInviteCode: String? = null,
        agencyNameOverride: String? = null
    ): SearchMatch {
        val q = normalizeQuery(rawQuery)
        if (q.lower.isEmpty() && q.digitsOnly.isEmpty()) return SearchMatch(false, 0, "")

        val uid = cleanSearchText(user.userId.ifBlank { user.id }).lowercase(Locale.US)
        val lalaId = normalizeLalaIdValue(user.lalaId)
        val lalaIdDigits = lalaId.filter { it in '0'..'9' }
        val username = cleanSearchText(user.username.orEmpty()).lowercase(Locale.US)
        val displayName = cleanSearchText(user.displayName).lowercase(Locale.US)
        val email = cleanSearchText(user.email.orEmpty()).lowercase(Locale.US)
        val phone = cleanSearchText(user.phoneNumber.orEmpty()).lowercase(Locale.US)
        val phoneDigits = phone.filter { it in '0'..'9' }
        val seller = cleanSearchText((sellerCode ?: user.coinSellerCode).orEmpty()).lowercase(Locale.US)
        val agCode = cleanSearchText((agencyIdCode ?: user.agencyIdCode ?: user.agencyCode).orEmpty()).lowercase(Locale.US)
        val agInvite = cleanSearchText(agencyInviteCode.orEmpty()).lowercase(Locale.US)
        val agName = cleanSearchText((agencyNameOverride ?: user.agencyName).orEmpty()).lowercase(Locale.US)
        val cleanHandle = q.lower.removePrefix("@")

        return when {
            uid.isNotEmpty() && (uid == q.lower || uid == q.strippedId) -> SearchMatch(true, 100, "User UID")
            lalaId.isNotEmpty() && (
                lalaId == q.strippedId ||
                    (q.digitsOnly.isNotEmpty() && (lalaId == q.digitsOnly || lalaIdDigits == q.digitsOnly))
                ) ->
                SearchMatch(true, 98, "Lala ID")
            seller.isNotEmpty() && (seller == q.lower || seller == q.strippedId) ->
                SearchMatch(true, 96, "Coin Seller ID")
            (agCode.isNotEmpty() && (agCode == q.lower || agCode == q.strippedId)) ||
                (agInvite.isNotEmpty() && (agInvite == q.lower || agInvite == q.strippedId)) ->
                SearchMatch(true, 95, "Agency ID")
            username.isNotEmpty() && username == cleanHandle ->
                SearchMatch(true, 92, "Username")
            phone.isNotEmpty() && (phone == q.lower || (q.digitsOnly.length >= 6 && phoneDigits == q.digitsOnly)) ->
                SearchMatch(true, 90, "Phone")
            email.isNotEmpty() && email == q.lower ->
                SearchMatch(true, 88, "Email")
            lalaId.isNotEmpty() && q.digitsOnly.length >= 2 && (lalaId.contains(q.digitsOnly) || lalaIdDigits.contains(q.digitsOnly)) ->
                SearchMatch(true, 80, "Lala ID (partial)")
            lalaId.isNotEmpty() && q.strippedId.length >= 2 && lalaId.contains(q.strippedId) ->
                SearchMatch(true, 79, "Lala ID (partial)")
            seller.isNotEmpty() && seller.contains(q.lower) ->
                SearchMatch(true, 78, "Coin Seller ID")
            agCode.isNotEmpty() && agCode.contains(q.lower) ->
                SearchMatch(true, 76, "Agency ID")
            username.isNotEmpty() && username.contains(cleanHandle) ->
                SearchMatch(true, 74, "Username")
            displayName.isNotEmpty() && displayName.contains(q.lower) ->
                SearchMatch(true, 72, "Display Name")
            agName.isNotEmpty() && agName.contains(q.lower) ->
                SearchMatch(true, 70, "Agency Name")
            uid.isNotEmpty() && uid.contains(q.lower) ->
                SearchMatch(true, 65, "UID (partial)")
            phoneDigits.isNotEmpty() && q.digitsOnly.length >= 4 && phoneDigits.contains(q.digitsOnly) ->
                SearchMatch(true, 62, "Phone")
            else -> SearchMatch(false, 0, "")
        }
    }

    fun matchUser(rawQuery: String, user: UserProfile): SearchMatch? =
        matchUser(user = user, rawQuery = rawQuery, sellerCode = null).takeIf { it.matched }

    fun searchGlobalUsers(
        query: String,
        users: List<UserProfile>,
        sellers: List<CoinSeller>,
        agencies: List<AgentProfile>,
        limit: Int = 50
    ): List<GlobalUserSearchHit> {
        val trimmed = query.trim()
        val sellerByUid = sellers.associateBy { it.sellerUid.ifBlank { it.id } }
        val agencyByUid = agencies.associateBy { it.agentUid.ifBlank { it.id } }

        if (trimmed.isEmpty()) {
            return users.take(limit).map { u ->
                val uid = u.userId.ifBlank { u.id }
                val seller = sellerByUid[uid]
                val ag = agencyByUid[uid] ?: u.hostAgencyUid?.let { agencyByUid[it] }
                GlobalUserSearchHit(
                    user = u,
                    score = 50,
                    matchedBy = "Directory",
                    seller = seller,
                    agencyName = ag?.agencyName ?: u.agencyName.orEmpty(),
                    agencyCode = ag?.agencyIdCode?.ifBlank { ag.inviteCode } ?: u.agencyIdCode.orEmpty(),
                    subAgencyName = if (!ag?.parentAgencyName.isNullOrBlank()) ag?.agencyName.orEmpty() else ""
                )
            }
        }

        return users.mapNotNull { u ->
            val uid = u.userId.ifBlank { u.id }
            val seller = sellerByUid[uid]
            val ag = agencyByUid[uid] ?: u.hostAgencyUid?.let { agencyByUid[it] }
            val m = matchUser(
                user = u,
                rawQuery = trimmed,
                sellerCode = seller?.sellerCode,
                agencyIdCode = ag?.agencyIdCode?.ifBlank { ag.agentUid },
                agencyInviteCode = ag?.inviteCode,
                agencyNameOverride = ag?.agencyName
            )
            if (!m.matched) null
            else GlobalUserSearchHit(
                user = u,
                score = m.score,
                matchedBy = m.matchedBy,
                seller = seller,
                agencyName = ag?.agencyName ?: u.agencyName.orEmpty(),
                agencyCode = ag?.agencyIdCode?.ifBlank { ag.inviteCode } ?: u.agencyIdCode.orEmpty(),
                subAgencyName = if (!ag?.parentAgencyName.isNullOrBlank()) ag?.agencyName.orEmpty() else ""
            )
        }.sortedByDescending { it.score }.take(limit)
    }

    data class CoinSellerRolePlan(
        val resolvedRole: String,
        val sellerCode: String,
        val coinSellerActive: Boolean,
        val coinSellerBadge: Boolean,
        val coinSellerBadgeOverride: Boolean,
        val assignedBadges: List<String>,
        val stockBalance: Long,
        val dailyLimit: Long,
        val maxPerTx: Long,
        val commissionRate: Int
    ) {
        val nextRole: String get() = resolvedRole
    }

    private val PRESERVED_HIGHER_ROLES = setOf("ceo", "main_admin", "general_manager", "bd_manager", "agency_manager", "finance_admin", "agency_owner", "host")

    fun planCoinSellerAssignment(
        currentRole: String,
        existingBadges: List<String>,
        active: Boolean,
        sellerCode: String,
        badgeOverride: Boolean = false,
        existingCoinSellerBadge: Boolean = false
    ): CoinSellerRolePlan {
        val resolvedRole = if (active) {
            if (currentRole in PRESERVED_HIGHER_ROLES) currentRole else "coin_seller"
        } else {
            if (currentRole == "coin_seller") "user" else currentRole
        }
        val badgeEnabled = if (badgeOverride) existingCoinSellerBadge else active
        val baseBadges = existingBadges.filterNot { it.equals("coin_seller", ignoreCase = true) }
        val nextBadges = if (badgeEnabled) baseBadges + "coin_seller" else baseBadges
        return CoinSellerRolePlan(
            resolvedRole = resolvedRole,
            sellerCode = sellerCode.trim().take(24),
            coinSellerActive = active,
            coinSellerBadge = badgeEnabled,
            coinSellerBadgeOverride = badgeOverride,
            assignedBadges = nextBadges,
            stockBalance = 0L,
            dailyLimit = 0L,
            maxPerTx = 0L,
            commissionRate = 0
        )
    }

    fun planCoinSellerAssignment(
        target: UserProfile,
        existingSeller: CoinSeller?,
        sellerCodeInput: String?,
        stockBalance: Long,
        dailyLimit: Long = 0L,
        maxPerTx: Long = 0L,
        commissionRate: Int,
        active: Boolean,
        badgeOverride: Boolean? = null
    ): CoinSellerRolePlan {
        val safeStock = stockBalance.coerceAtLeast(0L)
        val safeDaily = dailyLimit.coerceAtLeast(0L)
        val safeMax = maxPerTx.coerceAtLeast(0L)
        val safeRate = commissionRate.coerceIn(0, 40)
        val code = sellerCodeInput?.trim()?.takeIf { it.length >= 3 }
            ?: existingSeller?.sellerCode?.takeIf { it.length >= 3 }
            ?: "CS-${target.lalaId.takeLast(4).ifBlank { target.userId.takeLast(4).uppercase(Locale.US) }}"

        val resolvedRole = if (active) {
            if (target.role in PRESERVED_HIGHER_ROLES) target.role else "coin_seller"
        } else {
            if (target.role == "coin_seller") "user" else target.role
        }
        val override = badgeOverride ?: target.coinSellerBadgeOverride
        val badgeEnabled = if (override) target.coinSellerBadge else active
        val baseBadges = target.assignedBadges.filterNot { it.equals("coin_seller", ignoreCase = true) }
        val nextBadges = if (badgeEnabled) baseBadges + "coin_seller" else baseBadges

        return CoinSellerRolePlan(
            resolvedRole = resolvedRole,
            sellerCode = code.take(24),
            coinSellerActive = active,
            coinSellerBadge = badgeEnabled,
            coinSellerBadgeOverride = override,
            assignedBadges = nextBadges,
            stockBalance = safeStock,
            dailyLimit = safeDaily,
            maxPerTx = safeMax,
            commissionRate = safeRate
        )
    }

    fun planCoinSellerRemoval(
        currentRole: String,
        existingBadges: List<String>,
        badgeOverride: Boolean = false,
        existingCoinSellerBadge: Boolean = false
    ): CoinSellerRolePlan {
        val resolvedRole = if (currentRole == "coin_seller") "user" else currentRole
        val badgeEnabled = if (badgeOverride) existingCoinSellerBadge else false
        val baseBadges = existingBadges.filterNot { it.equals("coin_seller", ignoreCase = true) }
        val nextBadges = if (badgeEnabled) baseBadges + "coin_seller" else baseBadges
        return CoinSellerRolePlan(
            resolvedRole = resolvedRole,
            sellerCode = "",
            coinSellerActive = false,
            coinSellerBadge = badgeEnabled,
            coinSellerBadgeOverride = badgeOverride,
            assignedBadges = nextBadges,
            stockBalance = 0L,
            dailyLimit = 0L,
            maxPerTx = 0L,
            commissionRate = 0
        )
    }

    fun planCoinSellerRemoval(target: UserProfile): CoinSellerRolePlan {
        val resolvedRole = if (target.role == "coin_seller") "user" else target.role
        val nextBadges = target.assignedBadges.filterNot { it.equals("coin_seller", ignoreCase = true) }
        return CoinSellerRolePlan(
            resolvedRole = resolvedRole,
            sellerCode = target.coinSellerCode.orEmpty(),
            coinSellerActive = false,
            coinSellerBadge = false,
            coinSellerBadgeOverride = false,
            assignedBadges = nextBadges,
            stockBalance = 0L,
            dailyLimit = 0L,
            maxPerTx = 0L,
            commissionRate = 0
        )
    }

    data class InventoryAdjustResult(
        val previousStock: Long,
        val newStock: Long,
        val amount: Long,
        val direction: String,
        val reason: String,
        val ledgerId: String,
        val referenceId: String
    )

    fun computeInventoryAdjustment(
        currentStock: Long,
        amount: Long,
        direction: String,
        reason: String,
        idempotencyKey: String = System.currentTimeMillis().toString()
    ): Result<InventoryAdjustResult> {
        val safeCurrent = currentStock.coerceAtLeast(0L)
        val cleanDir = direction.trim().lowercase(Locale.US)
        val cleanReason = reason.trim().ifBlank {
            if (cleanDir == "deduct") "CEO stock deduction" else "CEO unlimited stock credit"
        }
        if (amount <= 0L) return Result.failure(IllegalArgumentException("Amount must be greater than 0."))
        if (cleanDir !in setOf("add", "deduct")) return Result.failure(IllegalArgumentException("Invalid adjustment direction."))
        if (cleanDir == "deduct" && amount > safeCurrent) {
            return Result.failure(IllegalStateException("Insufficient Coin Seller inventory (available: $safeCurrent, requested deduct: $amount)."))
        }
        if (cleanDir == "add" && safeCurrent > Long.MAX_VALUE / 2L - amount) {
            return Result.failure(IllegalArgumentException("Amount exceeds 64-bit ledger maximum."))
        }
        val newStock = if (cleanDir == "add") safeCurrent + amount else safeCurrent - amount
        val cleanKey = idempotencyKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(48).ifBlank { System.currentTimeMillis().toString() }
        return Result.success(
            InventoryAdjustResult(
                previousStock = safeCurrent,
                newStock = newStock,
                amount = amount,
                direction = cleanDir,
                reason = cleanReason.take(240),
                ledgerId = "csinv_$cleanKey",
                referenceId = "INV-${cleanKey.takeLast(8).uppercase(Locale.US)}"
            )
        )
    }

    data class SellerTransferPlan(
        val txId: String,
        val receiptNumber: String,
        val amount: Long,
        val sellerStockBefore: Long,
        val sellerStockAfter: Long,
        val recipientCoinsBefore: Long,
        val recipientCoinsAfter: Long,
        val commissionCoins: Long,
        val newTotalCoinsSold: Long,
        val newTotalOrders: Int
    ) {
        val sellerNewStock: Long get() = sellerStockAfter
    }

    fun computeSellerTransfer(
        sellerUid: String,
        sellerActive: Boolean,
        sellerStock: Long,
        sellerDailyLimit: Long = 0L,
        sellerMaxPerTx: Long = 0L,
        sellerCommissionRate: Int = 0,
        recipientUid: String,
        recipientCoins: Long,
        amountCoins: Long,
        alreadySoldToday: Long = 0L,
        idempotencyKey: String = System.currentTimeMillis().toString()
    ): Result<SellerTransferPlan> = computeSellerTransfer(
        seller = CoinSeller(
            sellerUid = sellerUid,
            active = sellerActive,
            coinBalance = sellerStock,
            dailyLimit = sellerDailyLimit,
            maxPerTx = sellerMaxPerTx,
            commissionRate = sellerCommissionRate
        ),
        recipient = UserProfile(userId = recipientUid, coinsBalance = recipientCoins),
        amount = amountCoins,
        alreadySoldToday = alreadySoldToday,
        idempotencyKey = idempotencyKey
    )

    fun computeSellerTransfer(
        seller: CoinSeller,
        recipient: UserProfile,
        amount: Long,
        alreadySoldToday: Long = 0L,
        idempotencyKey: String = System.currentTimeMillis().toString()
    ): Result<SellerTransferPlan> {
        val sellerUid = seller.sellerUid.ifBlank { seller.id }
        val recipientUid = recipient.userId.ifBlank { recipient.id }
        if (!seller.active) return Result.failure(IllegalStateException("Coin Seller account is currently disabled."))
        if (sellerUid.isBlank() || recipientUid.isBlank()) return Result.failure(IllegalArgumentException("Invalid transfer participants."))
        if (sellerUid == recipientUid) return Result.failure(IllegalArgumentException("Coin Sellers cannot transfer coins to themselves."))
        if (amount <= 0L) return Result.failure(IllegalArgumentException("Transfer amount must be greater than 0."))
        if (amount > seller.coinBalance) {
            return Result.failure(IllegalStateException("Insufficient seller inventory (${seller.coinBalance} coins available)."))
        }
        val recipientBefore = recipient.coinsBalance.coerceAtLeast(0L)
        if (recipientBefore > Long.MAX_VALUE / 2L - amount) {
            return Result.failure(IllegalArgumentException("Recipient coin balance exceeds 64-bit maximum."))
        }
        val cleanKey = idempotencyKey.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(48).ifBlank { System.currentTimeMillis().toString() }
        val commission = (amount / 100L) * seller.commissionRate.coerceIn(0, 40) +
            ((amount % 100L) * seller.commissionRate.coerceIn(0, 40)) / 100L
        return Result.success(
            SellerTransferPlan(
                txId = "cstx_$cleanKey",
                receiptNumber = "CS-${cleanKey.takeLast(8).uppercase(Locale.US)}",
                amount = amount,
                sellerStockBefore = seller.coinBalance,
                sellerStockAfter = seller.coinBalance - amount,
                recipientCoinsBefore = recipientBefore,
                recipientCoinsAfter = recipientBefore + amount,
                commissionCoins = commission,
                newTotalCoinsSold = seller.totalCoinsSold + amount,
                newTotalOrders = seller.totalOrders + 1
            )
        )
    }

    data class GiftDiamondSettlement(
        val txId: String,
        val coinsSpent: Int,
        val senderCoinsAfter: Int,
        val diamondsAwarded: Int,
        val platformShareCoins: Int,
        val agencyCommissionCoins: Int,
        val receiverWithdrawalDiamondsAfter: Int,
        val receiverRewardPointsAfter: Int
    )

    data class GiftDiamondSettlementLong(
        val txId: String,
        val coinsSpent: Long,
        val senderCoinsAfter: Long,
        val diamondsAwarded: Long,
        val platformShareCoins: Long,
        val agencyCommissionCoins: Long,
        val receiverWithdrawalDiamondsAfter: Long,
        val receiverRewardPointsAfter: Long
    )

    fun computeGiftDiamondSettlementLong(
        txId: String,
        senderUid: String,
        senderCoinsBalance: Long,
        receiverUid: String,
        receiverWithdrawalDiamonds: Long,
        receiverRewardPoints: Long,
        coinsSpent: Long,
        receiverRewardPercent: Int = 70,
        platformSharePercent: Int = 30,
        agencyActive: Boolean = false,
        agencyCommissionPercent: Int = 0,
        alreadyProcessed: Boolean = false
    ): Result<GiftDiamondSettlementLong> {
        if (alreadyProcessed) {
            return Result.failure(IllegalStateException("Duplicate gift transaction already processed ($txId)."))
        }
        if (senderUid.isBlank() || receiverUid.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid gift sender or receiver."))
        }
        if (coinsSpent <= 0L) {
            return Result.failure(IllegalArgumentException("Gift amount must be greater than 0."))
        }
        val safeSenderBal = senderCoinsBalance.coerceAtLeast(0L)
        if (safeSenderBal < coinsSpent) {
            return Result.failure(IllegalStateException("Insufficient coins balance ($safeSenderBal available, need $coinsSpent)."))
        }
        val safeReceiverPct = receiverRewardPercent.coerceIn(1, 99)
        val diamondsAwarded = WalletEconomyCalculator.multiplyPercentExact(coinsSpent, safeReceiverPct).coerceAtLeast(1L)
        val platformShare = (coinsSpent - diamondsAwarded).coerceAtLeast(0L)
        val agencyShare = if (agencyActive) {
            WalletEconomyCalculator.multiplyPercentExact(diamondsAwarded, agencyCommissionPercent.coerceIn(0, 20))
        } else 0L
        val prevWd = maxOf(receiverWithdrawalDiamonds, receiverRewardPoints).coerceAtLeast(0L)
        val prevRp = receiverRewardPoints.coerceAtLeast(0L)
        return Result.success(
            GiftDiamondSettlementLong(
                txId = txId,
                coinsSpent = coinsSpent,
                senderCoinsAfter = safeSenderBal - coinsSpent,
                diamondsAwarded = diamondsAwarded,
                platformShareCoins = platformShare,
                agencyCommissionCoins = agencyShare,
                receiverWithdrawalDiamondsAfter = prevWd + diamondsAwarded,
                receiverRewardPointsAfter = prevRp + diamondsAwarded
            )
        )
    }

    fun computeGiftDiamondSettlement(
        txId: String,
        senderUid: String,
        senderCoinsBalance: Int,
        receiverUid: String,
        receiverWithdrawalDiamonds: Int,
        receiverRewardPoints: Int,
        coinsSpent: Int,
        receiverRewardPercent: Int = 70,
        platformSharePercent: Int = 30,
        agencyActive: Boolean = false,
        agencyCommissionPercent: Int = 0,
        alreadyProcessed: Boolean = false
    ): Result<GiftDiamondSettlement> {
        val longRes = computeGiftDiamondSettlementLong(
            txId = txId,
            senderUid = senderUid,
            senderCoinsBalance = senderCoinsBalance.toLong(),
            receiverUid = receiverUid,
            receiverWithdrawalDiamonds = receiverWithdrawalDiamonds.toLong(),
            receiverRewardPoints = receiverRewardPoints.toLong(),
            coinsSpent = coinsSpent.toLong(),
            receiverRewardPercent = receiverRewardPercent,
            platformSharePercent = platformSharePercent,
            agencyActive = agencyActive,
            agencyCommissionPercent = agencyCommissionPercent,
            alreadyProcessed = alreadyProcessed
        ).getOrElse { return Result.failure(it) }
        return Result.success(
            GiftDiamondSettlement(
                txId = longRes.txId,
                coinsSpent = longRes.coinsSpent.toInt(),
                senderCoinsAfter = longRes.senderCoinsAfter.toInt(),
                diamondsAwarded = longRes.diamondsAwarded.toInt(),
                platformShareCoins = longRes.platformShareCoins.toInt(),
                agencyCommissionCoins = longRes.agencyCommissionCoins.toInt(),
                receiverWithdrawalDiamondsAfter = longRes.receiverWithdrawalDiamondsAfter.toInt(),
                receiverRewardPointsAfter = longRes.receiverRewardPointsAfter.toInt()
            )
        )
    }

    data class BadgeFrameMutationResult(
        val assignedBadges: List<String>,
        val assignedFrames: List<String>,
        val equippedFrameId: String?,
        val coinSellerBadge: Boolean,
        val bdBadge: Boolean,
        val agencyBadge: Boolean
    )

    fun mutateBadgesOrFrames(
        user: UserProfile,
        isBadge: Boolean,
        action: String, // assign, remove, replace
        itemId: String,
        replaceWithId: String = ""
    ): Result<BadgeFrameMutationResult> {
        val cleanId = itemId.trim().take(64)
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("Badge/Frame ID is required."))
        val cleanAction = action.trim().lowercase(Locale.US)
        if (cleanAction !in setOf("assign", "remove", "replace")) {
            return Result.failure(IllegalArgumentException("Unsupported action: $action"))
        }
        var badges = user.assignedBadges.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        var frames = user.assignedFrames.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        var equipped = user.equippedFrameId

        if (isBadge) {
            badges = when (cleanAction) {
                "assign" -> (badges + cleanId).distinct()
                "remove" -> badges.filterNot { it == cleanId }
                "replace" -> {
                    val rep = replaceWithId.trim().take(64)
                    if (rep.isEmpty()) return Result.failure(IllegalArgumentException("Replacement badge ID is required."))
                    (badges.filterNot { it == cleanId } + rep).distinct()
                }
                else -> badges
            }
        } else {
            frames = when (cleanAction) {
                "assign" -> (frames + cleanId).distinct()
                "remove" -> frames.filterNot { it == cleanId }
                "replace" -> {
                    val rep = replaceWithId.trim().take(64)
                    if (rep.isEmpty()) return Result.failure(IllegalArgumentException("Replacement frame ID is required."))
                    (frames.filterNot { it == cleanId } + rep).distinct()
                }
                else -> frames
            }
            equipped = frames.lastOrNull()
        }

        return Result.success(
            BadgeFrameMutationResult(
                assignedBadges = badges,
                assignedFrames = frames,
                equippedFrameId = equipped,
                coinSellerBadge = badges.contains("coin_seller"),
                bdBadge = badges.contains("bd"),
                agencyBadge = badges.contains("agency") || badges.contains("sub_agency")
            )
        )
    }

    fun mutateBadgesOrFrames(
        existing: List<String>,
        action: String,
        itemId: String,
        replaceWithId: String? = null
    ): Result<List<String>> {
        val cleanId = itemId.trim().take(64)
        if (cleanId.isEmpty()) return Result.failure(IllegalArgumentException("Badge/Frame ID is required."))
        val cleanAction = action.trim().lowercase(Locale.US)
        if (cleanAction !in setOf("assign", "remove", "replace")) {
            return Result.failure(IllegalArgumentException("Unsupported action: $action"))
        }
        val base = existing.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val updated = when (cleanAction) {
            "assign" -> (base + cleanId).distinct()
            "remove" -> base.filterNot { it == cleanId }
            "replace" -> {
                val rep = replaceWithId.orEmpty().trim().take(64)
                if (rep.isEmpty()) return Result.failure(IllegalArgumentException("Replacement ID is required."))
                (base.filterNot { it == cleanId } + rep).distinct()
            }
            else -> base
        }
        return Result.success(updated)
    }

    /** Resolves all verified display badges for a user (including legacy flags + assignedBadges). */
    fun resolveDisplayBadges(user: UserProfile): List<BadgeCatalogItem> {
        val ids = linkedSetOf<String>()
        ids.addAll(user.assignedBadges)
        if (user.coinSellerBadge) ids.add("coin_seller")
        if (user.bdBadge) ids.add("bd")
        if (user.agencyBadge || user.agentActive) ids.add("agency")
        if (user.hostVerified) ids.add("host")
        if (user.vipTier > 0 && user.vipExpiresAtMillis > System.currentTimeMillis()) ids.add("vip")
        val presetMap = EnterpriseCatalogs.builtInBadges.associateBy { it.id }
        return ids.map { id ->
            presetMap[id] ?: BadgeCatalogItem(
                id = id,
                name = id.replace('_', ' ').replaceFirstChar { it.uppercase(Locale.US) },
                category = "custom_admin",
                emoji = "🏅"
            )
        }
    }
}
