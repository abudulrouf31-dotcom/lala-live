package com.example.data

import java.util.Locale

/**
 * Pure, deterministic economy & wallet calculation engine for LALA LIVE.
 *
 * Single source of truth rules:
 * 1. Authoritative Coins balance = users/{uid}.coinsBalance (never adds walletTransactions on top).
 * 2. Authoritative Points balance = users/{uid}.pointsBalance + users/{uid}.rewardPointsBalance.
 * 3. Gift split: Host receives receiverRewardPercent (default 70%), Platform receives
 *    platformSharePercent (default 30%), and bound active Agency earns a SEPARATE
 *    agencyRatePercent (default 4%) of total gift coins (never deducted from host's 70%).
 * 4. Every ledger mutation uses deterministic document IDs to prevent duplicate transactions.
 */
object WalletEconomyCalculator {

    const val MAX_MEDIA_URI_LENGTH = 248_000
    const val MAX_GIFT_QUANTITY = 999
    const val SAFE_MAX_LEDGER_BALANCE = Long.MAX_VALUE / 2L

    data class GiftSplitResult(
        val quantity: Int,
        val totalCoins: Int,
        val senderBalanceAfter: Long,
        val receiverRewardPoints: Int,
        val platformShareCoins: Int,
        val agencyCommissionRate: Int,
        val agencyCommissionPoints: Int
    )

    data class GiftSplitLongResult(
        val quantity: Int,
        val totalCoins: Long,
        val senderBalanceAfter: Long,
        val receiverRewardDiamonds: Long,
        val platformShareCoins: Long,
        val agencyCommissionRate: Int,
        val agencyCommissionPoints: Long
    )

    data class PointsDebitResult(
        val amountDebited: Int,
        val newPointsBalance: Int,
        val newRewardPointsBalance: Int,
        val totalRemainingPoints: Int
    )

    data class PointsDebitLongResult(
        val amountDebited: Long,
        val newPointsBalance: Long,
        val newRewardPointsBalance: Long,
        val newWithdrawalDiamonds: Long,
        val totalRemainingPoints: Long
    )

    data class PointsConversionResult(
        val pointsConverted: Int,
        val coinsGained: Int,
        val newCoinsBalance: Long,
        val newPointsBalance: Int,
        val newRewardPointsBalance: Int
    )

    data class PointsConversionLongResult(
        val pointsConverted: Long,
        val coinsGained: Long,
        val newCoinsBalance: Long,
        val newPointsBalance: Long,
        val newRewardPointsBalance: Long,
        val newWithdrawalDiamonds: Long
    )

    data class AdminCoinAdjustResult(
        val direction: String,
        val amountCoins: Long,
        val previousBalance: Long,
        val newBalance: Long
    )

    /** Overflow-safe exact floor percentage calculation: floor(amount * percent / 100). */
    fun multiplyPercentExact(amount: Long, percent: Int): Long {
        val safeAmt = amount.coerceAtLeast(0L)
        val safePct = percent.coerceIn(0, 100).toLong()
        if (safeAmt == 0L || safePct == 0L) return 0L
        return (safeAmt / 100L) * safePct + ((safeAmt % 100L) * safePct) / 100L
    }

    /** Authoritative spendable coins directly from user profile (prevents ledger double-counting). */
    fun authoritativeCoins(profile: UserProfile?): Long =
        (profile?.coinsBalance ?: 0L).coerceAtLeast(0L)

    /** Authoritative 64-bit withdrawable points/diamonds directly from user profile. */
    fun authoritativePointsLong(profile: UserProfile?): Long {
        if (profile == null) return 0L
        return profile.effectiveWithdrawalDiamonds().coerceAtLeast(0L)
    }

    /** Authoritative combined points (Int-clamped helper for legacy callers). */
    fun authoritativePoints(profile: UserProfile?): Int {
        if (profile == null) return 0
        val basePts = profile.pointsBalance.coerceAtLeast(0L)
        val rewardPts = maxOf(profile.rewardPointsBalance.coerceAtLeast(0L), profile.withdrawalDiamonds.coerceAtLeast(0L))
        return (basePts + rewardPts).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
    }

    /**
     * Unlimited CEO / authorized Admin coin adjustment calculator.
     * Removes any arbitrary hard coin cap (supports thousands, lakhs, crores, billions+)
     * while strictly enforcing positive amounts, insufficient-balance rejection on deduct,
     * and 64-bit overflow protection.
     */
    fun computeAdminCoinAdjustment(
        currentCoinsBalance: Long,
        amountCoins: Long,
        direction: String
    ): Result<AdminCoinAdjustResult> {
        val safeCurrent = currentCoinsBalance.coerceAtLeast(0L)
        val cleanDir = direction.trim().lowercase(Locale.US)
        if (amountCoins <= 0L) {
            return Result.failure(IllegalArgumentException("Coin amount must be greater than zero."))
        }
        if (cleanDir != "add" && cleanDir != "deduct") {
            return Result.failure(IllegalArgumentException("Direction must be 'add' or 'deduct'."))
        }
        return if (cleanDir == "add") {
            if (amountCoins > SAFE_MAX_LEDGER_BALANCE - safeCurrent) {
                Result.failure(IllegalArgumentException("Coin balance exceeds 64-bit safe ledger ceiling."))
            } else {
                Result.success(
                    AdminCoinAdjustResult(
                        direction = "add",
                        amountCoins = amountCoins,
                        previousBalance = safeCurrent,
                        newBalance = safeCurrent + amountCoins
                    )
                )
            }
        } else {
            if (amountCoins > safeCurrent) {
                Result.failure(
                    IllegalStateException("Insufficient coin balance to deduct (available: $safeCurrent, requested: $amountCoins).")
                )
            } else {
                Result.success(
                    AdminCoinAdjustResult(
                        direction = "deduct",
                        amountCoins = amountCoins,
                        previousBalance = safeCurrent,
                        newBalance = safeCurrent - amountCoins
                    )
                )
            }
        }
    }

    /** Computes exact 64-bit gift split preserving 70% Host Diamonds, 30% Platform Share, and separate Agency Commission. */
    fun computeGiftSplitLong(
        senderCoinsBalance: Long,
        unitCoinCost: Long,
        quantity: Int,
        receiverRewardPercent: Int = 70,
        platformSharePercent: Int = 30,
        agencyCommissionRatePercent: Int = 0,
        agencyActiveAndApproved: Boolean = false
    ): Result<GiftSplitLongResult> {
        if (unitCoinCost <= 0L) {
            return Result.failure(IllegalArgumentException("Gift cost must be greater than zero."))
        }
        if (quantity !in 1..MAX_GIFT_QUANTITY) {
            return Result.failure(IllegalArgumentException("Gift quantity must be between 1 and $MAX_GIFT_QUANTITY."))
        }
        if (unitCoinCost > SAFE_MAX_LEDGER_BALANCE / quantity.toLong()) {
            return Result.failure(IllegalArgumentException("Gift total exceeds 64-bit safe ledger ceiling."))
        }
        val totalLong = unitCoinCost * quantity.toLong()
        if (senderCoinsBalance < 0L) {
            return Result.failure(IllegalStateException("Invalid negative wallet balance detected."))
        }
        val available = senderCoinsBalance
        if (available < totalLong) {
            return Result.failure(
                IllegalStateException("Insufficient coins. Needed $totalLong, available $available.")
            )
        }

        val receiverPct = receiverRewardPercent.coerceIn(1, 99)
        val platformPct = if (receiverPct + platformSharePercent == 100) {
            platformSharePercent.coerceIn(1, 99)
        } else {
            (100 - receiverPct).coerceIn(1, 99)
        }
        // Always guarantee 100% conservation: receiverDiamonds + platformShare == totalLong,
        // and receiverDiamonds >= 1 for any valid positive gift (exact parity with firestore.rules).
        val receiverDiamonds = multiplyPercentExact(totalLong, receiverPct)
            .coerceAtLeast(1L)
            .coerceAtMost(totalLong)
        val platformShare = (totalLong - receiverDiamonds).coerceAtLeast(0L)
        val senderAfter = available - totalLong
        if (senderAfter < 0L) {
            return Result.failure(IllegalStateException("Transaction rejected: negative balance is not allowed."))
        }

        val effectiveAgencyRate = if (agencyActiveAndApproved) {
            agencyCommissionRatePercent.coerceIn(0, 20)
        } else {
            0
        }
        // Requirement #12: Agency Commission = Host Receiving Amount (70% of gift) × Agency Commission %
        val agencyCommission = if (effectiveAgencyRate > 0) {
            multiplyPercentExact(receiverDiamonds, effectiveAgencyRate)
        } else {
            0L
        }

        return Result.success(
            GiftSplitLongResult(
                quantity = quantity,
                totalCoins = totalLong,
                senderBalanceAfter = senderAfter,
                receiverRewardDiamonds = receiverDiamonds,
                platformShareCoins = platformShare,
                agencyCommissionRate = effectiveAgencyRate,
                agencyCommissionPoints = agencyCommission
            )
        )
    }

    /**
     * Resolves an authoritative gift item from server Firestore catalog (or built-in canonical catalog
     * if not yet seeded in Firestore). Never trusts frontend-supplied gift prices or disabled items.
     */
    fun resolveAuthoritativeGiftItem(
        requestedGiftId: String,
        serverCatalogItem: GiftCenterItem?,
        catalogAuthoritative: Boolean = false,
        canonicalFallbackCatalog: List<GiftCenterItem> = SocialEconomyCatalogs.defaultGiftCatalog,
        legacyFallbackCatalog: List<GiftCatalogItem> = LalaCatalogs.gifts
    ): Result<GiftCenterItem> {
        val cleanId = requestedGiftId.trim()
        if (cleanId.isBlank()) {
            return Result.failure(IllegalArgumentException("Gift ID is required."))
        }
        if (serverCatalogItem != null) {
            if (!serverCatalogItem.enabled || serverCatalogItem.deleted) {
                return Result.failure(IllegalStateException("This gift has been removed or disabled."))
            }
            val effectiveCost = serverCatalogItem.effectiveCoinCost()
            if (effectiveCost <= 0) {
                return Result.failure(IllegalStateException("Gift has an invalid server price."))
            }
            return Result.success(
                serverCatalogItem.copy(
                    id = cleanId,
                    coinCost = effectiveCost,
                    priceCoins = effectiveCost,
                    name = serverCatalogItem.name.ifBlank { "Gift" }.take(60),
                    category = serverCatalogItem.category.ifBlank { "Normal" }.take(40),
                    emoji = serverCatalogItem.emoji.ifBlank { "🎁" }.take(16)
                )
            )
        }
        if (catalogAuthoritative) {
            return Result.failure(IllegalStateException("This gift is no longer available in the active catalog."))
        }
        val builtIn = canonicalFallbackCatalog.firstOrNull { it.id == cleanId }
            ?: legacyFallbackCatalog.firstOrNull { it.id == cleanId }?.let { legacy ->
                GiftCenterItem(
                    id = legacy.id,
                    name = legacy.name,
                    category = legacy.category,
                    coinCost = legacy.coinCost,
                    emoji = legacy.emoji,
                    effectLabel = "Live Room Gift",
                    enabled = true
                )
            }
            ?: return Result.failure(IllegalArgumentException("Unknown or unauthorized gift: $cleanId."))
        if (!builtIn.enabled || builtIn.deleted || builtIn.effectiveCoinCost() <= 0) {
            return Result.failure(IllegalStateException("This gift is currently unavailable."))
        }
        return Result.success(builtIn)
    }

    /** Computes exact gift split and validates sender balance before any database write. */
    fun computeGiftSplit(
        senderCoinsBalance: Int,
        unitCoinCost: Int,
        quantity: Int,
        receiverRewardPercent: Int,
        platformSharePercent: Int,
        agencyCommissionRatePercent: Int,
        agencyActiveAndApproved: Boolean
    ): Result<GiftSplitResult> = computeGiftSplit(
        senderCoinsBalance = senderCoinsBalance.toLong(),
        unitCoinCost = unitCoinCost,
        quantity = quantity,
        receiverRewardPercent = receiverRewardPercent,
        platformSharePercent = platformSharePercent,
        agencyCommissionRatePercent = agencyCommissionRatePercent,
        agencyActiveAndApproved = agencyActiveAndApproved
    )

    fun computeGiftSplit(
        senderCoinsBalance: Long,
        unitCoinCost: Int,
        quantity: Int,
        receiverRewardPercent: Int,
        platformSharePercent: Int,
        agencyCommissionRatePercent: Int,
        agencyActiveAndApproved: Boolean
    ): Result<GiftSplitResult> {
        if (unitCoinCost <= 0) {
            return Result.failure(IllegalArgumentException("Gift cost must be greater than zero."))
        }
        if (quantity !in 1..MAX_GIFT_QUANTITY) {
            return Result.failure(IllegalArgumentException("Gift quantity must be between 1 and $MAX_GIFT_QUANTITY."))
        }
        val totalLong = unitCoinCost.toLong() * quantity.toLong()
        if (totalLong <= 0L || totalLong > Int.MAX_VALUE.toLong()) {
            return Result.failure(IllegalArgumentException("Gift total exceeds maximum allowed amount."))
        }
        val split = computeGiftSplitLong(
            senderCoinsBalance = senderCoinsBalance,
            unitCoinCost = unitCoinCost.toLong(),
            quantity = quantity,
            receiverRewardPercent = receiverRewardPercent,
            platformSharePercent = platformSharePercent,
            agencyCommissionRatePercent = agencyCommissionRatePercent,
            agencyActiveAndApproved = agencyActiveAndApproved
        ).getOrElse { return Result.failure(it) }

        return Result.success(
            GiftSplitResult(
                quantity = split.quantity,
                totalCoins = split.totalCoins.toInt(),
                senderBalanceAfter = split.senderBalanceAfter,
                receiverRewardPoints = split.receiverRewardDiamonds.toInt(),
                platformShareCoins = split.platformShareCoins.toInt(),
                agencyCommissionRate = split.agencyCommissionRate,
                agencyCommissionPoints = split.agencyCommissionPoints.toInt()
            )
        )
    }

    class DuplicateGiftTransactionException(val txId: String) :
        IllegalStateException("This gift transaction was already processed.")

    /**
     * 64-bit atomic debit across withdrawalDiamonds, rewardPointsBalance, and pointsBalance.
     * Debits withdrawalDiamonds and rewardPointsBalance in lockstep so converted/withdrawn
     * diamonds can NEVER be double-spent across both fields.
     */
    fun computePointsDebitLong(
        pointsBalance: Long,
        rewardPointsBalance: Long,
        withdrawalDiamonds: Long = rewardPointsBalance,
        debitAmount: Long,
        minimumAllowed: Long = 1L
    ): Result<PointsDebitLongResult> {
        val safeMin = minimumAllowed.coerceAtLeast(1L)
        if (debitAmount < safeMin) {
            return Result.failure(IllegalArgumentException("Minimum amount is $safeMin diamonds/points."))
        }
        val curPoints = pointsBalance.coerceAtLeast(0L)
        val curReward = rewardPointsBalance.coerceAtLeast(0L)
        val curWd = withdrawalDiamonds.coerceAtLeast(0L)
        val effectiveReward = maxOf(curReward, curWd)
        val totalAvailable = curPoints + effectiveReward
        if (totalAvailable < debitAmount) {
            return Result.failure(
                IllegalStateException("Insufficient diamonds/points. Needed $debitAmount, available $totalAvailable.")
            )
        }
        val fromRewardPool = minOf(effectiveReward, debitAmount)
        val remainder = debitAmount - fromRewardPool
        val newWd = (curWd - fromRewardPool).coerceAtLeast(0L)
        val newReward = (curReward - fromRewardPool).coerceAtLeast(0L)
        val newPoints = (curPoints - remainder).coerceAtLeast(0L)
        val remainingEffective = maxOf(newWd, newReward) + newPoints
        return Result.success(
            PointsDebitLongResult(
                amountDebited = debitAmount,
                newPointsBalance = newPoints,
                newRewardPointsBalance = newReward,
                newWithdrawalDiamonds = newWd,
                totalRemainingPoints = remainingEffective
            )
        )
    }

    /**
     * Debits points for withdrawals or conversions, drawing from rewardPointsBalance first,
     * then pointsBalance, ensuring balances never go negative.
     */
    fun computePointsDebit(
        pointsBalance: Int,
        rewardPointsBalance: Int,
        debitAmount: Int,
        minimumAllowed: Int = 1
    ): Result<PointsDebitResult> {
        val debit = computePointsDebitLong(
            pointsBalance = pointsBalance.toLong(),
            rewardPointsBalance = rewardPointsBalance.toLong(),
            withdrawalDiamonds = rewardPointsBalance.toLong(),
            debitAmount = debitAmount.toLong(),
            minimumAllowed = minimumAllowed.toLong()
        ).getOrElse { return Result.failure(it) }
        return Result.success(
            PointsDebitResult(
                amountDebited = debit.amountDebited.toInt(),
                newPointsBalance = debit.newPointsBalance.toInt(),
                newRewardPointsBalance = debit.newRewardPointsBalance.toInt(),
                totalRemainingPoints = debit.totalRemainingPoints.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            )
        )
    }

    /**
     * 64-bit conversion of Withdrawal Diamonds / Reward Points / Points into Coins.
     * Debits withdrawalDiamonds & rewardPointsBalance in lockstep (prevents double-spend!)
     * and enforces <= 1:1 coin conversion ceiling to satisfy zero-minting Firestore rules.
     */
    fun computePointsToCoinsConversionLong(
        coinsBalance: Long,
        pointsBalance: Long,
        rewardPointsBalance: Long,
        withdrawalDiamonds: Long = rewardPointsBalance,
        pointsToConvert: Long,
        conversionRatePercent: Int
    ): Result<PointsConversionLongResult> {
        val debit = computePointsDebitLong(
            pointsBalance = pointsBalance,
            rewardPointsBalance = rewardPointsBalance,
            withdrawalDiamonds = withdrawalDiamonds,
            debitAmount = pointsToConvert,
            minimumAllowed = 1L
        ).getOrElse { return Result.failure(it) }

        val safeRate = conversionRatePercent.coerceIn(1, 100)
        val coinsGainedLong = multiplyPercentExact(pointsToConvert, safeRate)
            .coerceAtLeast(1L)
            .coerceAtMost(pointsToConvert)
        val safeCoins = coinsBalance.coerceAtLeast(0L)
        if (coinsGainedLong > SAFE_MAX_LEDGER_BALANCE - safeCoins) {
            return Result.failure(IllegalStateException("Coin balance overflow."))
        }
        return Result.success(
            PointsConversionLongResult(
                pointsConverted = pointsToConvert,
                coinsGained = coinsGainedLong,
                newCoinsBalance = safeCoins + coinsGainedLong,
                newPointsBalance = debit.newPointsBalance,
                newRewardPointsBalance = debit.newRewardPointsBalance,
                newWithdrawalDiamonds = debit.newWithdrawalDiamonds
            )
        )
    }

    /**
     * Converts points into coins at the configured conversion rate (capped at <= 100% so conversion
     * can never mint more coins than points spent, matching Firestore security rules).
     */
    fun computePointsToCoinsConversion(
        coinsBalance: Int,
        pointsBalance: Int,
        rewardPointsBalance: Int,
        pointsToConvert: Int,
        conversionRatePercent: Int
    ): Result<PointsConversionResult> = computePointsToCoinsConversion(
        coinsBalance = coinsBalance.toLong(),
        pointsBalance = pointsBalance,
        rewardPointsBalance = rewardPointsBalance,
        pointsToConvert = pointsToConvert,
        conversionRatePercent = conversionRatePercent
    )

    fun computePointsToCoinsConversion(
        coinsBalance: Long,
        pointsBalance: Int,
        rewardPointsBalance: Int,
        pointsToConvert: Int,
        conversionRatePercent: Int
    ): Result<PointsConversionResult> {
        val conv = computePointsToCoinsConversionLong(
            coinsBalance = coinsBalance,
            pointsBalance = pointsBalance.toLong(),
            rewardPointsBalance = rewardPointsBalance.toLong(),
            withdrawalDiamonds = rewardPointsBalance.toLong(),
            pointsToConvert = pointsToConvert.toLong(),
            conversionRatePercent = conversionRatePercent
        ).getOrElse { return Result.failure(it) }
        return Result.success(
            PointsConversionResult(
                pointsConverted = conv.pointsConverted.toInt(),
                coinsGained = conv.coinsGained.toInt(),
                newCoinsBalance = conv.newCoinsBalance,
                newPointsBalance = conv.newPointsBalance.toInt(),
                newRewardPointsBalance = conv.newRewardPointsBalance.toInt()
            )
        )
    }

    /** Builds a Firestore-rules-compliant immutable `coinEconomyLedger/{txId}` document map. */
    fun buildEconomyLedgerPayload(
        txId: String,
        senderUid: String,
        senderName: String,
        receiverUid: String,
        receiverName: String,
        transactionType: String,
        coinAmount: Long = 0L,
        diamondAmount: Long = 0L,
        platformShareCoins: Long = 0L,
        agencyCommissionCoins: Long = 0L,
        giftId: String = "",
        giftName: String = "",
        giftQuantity: Int = 0,
        roomId: String = "",
        previousBalance: Long = 0L,
        newBalance: Long = 0L,
        currency: String = "COINS",
        status: String = "completed",
        note: String = "",
        createdAtMillis: Long = System.currentTimeMillis(),
        serverTimestampValue: Any
    ): Map<String, Any> = mapOf(
        "id" to txId.take(128),
        "txId" to txId.take(128),
        "senderUid" to senderUid.take(128),
        "senderName" to senderName.ifBlank { "System" }.take(60),
        "receiverUid" to receiverUid.take(128),
        "receiverName" to receiverName.ifBlank { "User" }.take(60),
        "transactionType" to transactionType.take(40),
        "coinAmount" to coinAmount.coerceAtLeast(0L),
        "diamondAmount" to diamondAmount.coerceAtLeast(0L),
        "platformShareCoins" to platformShareCoins.coerceAtLeast(0L),
        "agencyCommissionCoins" to agencyCommissionCoins.coerceAtLeast(0L),
        "giftId" to giftId.take(64),
        "giftName" to giftName.take(80),
        "giftQuantity" to giftQuantity.coerceAtLeast(0),
        "roomId" to roomId.take(128),
        "previousBalance" to previousBalance.coerceAtLeast(0L),
        "newBalance" to newBalance.coerceAtLeast(0L),
        "currency" to currency.take(16),
        "status" to status.take(24),
        "note" to note.take(240),
        "createdAtMillis" to createdAtMillis.coerceAtLeast(0L),
        "createdAt" to serverTimestampValue
    )

    /** Computes deterministic, Firestore-safe document IDs to prevent duplicate transactions. */
    fun deterministicLedgerId(prefix: String, key: String): String {
        val cleanPrefix = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "").take(16).ifBlank { "tx" }
        val cleanKey = key.trim().uppercase(Locale.US)
            .replace(Regex("[^A-Z0-9_-]"), "_")
            .take(80)
            .ifBlank { "DEFAULT" }
        return "${cleanPrefix}_${cleanKey}".take(120)
    }

    /**
     * Safely preserves full HTTPS URLs and Base64 image data URIs up to Firestore's safe ceiling
     * (248,000 chars) instead of truncating to 2,000 chars.
     */
    fun sanitizeMediaUri(uri: String?, maxLength: Int = MAX_MEDIA_URI_LENGTH): String? {
        val trimmed = uri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return trimmed.take(maxLength.coerceAtLeast(1))
    }
}
