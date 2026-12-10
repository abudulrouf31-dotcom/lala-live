package com.example.data.security

import com.example.data.AgentProfile
import com.example.data.CEO_ADMIN_EMAIL
import com.example.data.CoinEconomyLedgerEntry
import com.example.data.CoinSeller
import com.example.data.UserProfile
import java.util.Locale

/**
 * Pure, deterministic Kotlin engine mirroring `backend/firebase-functions/financialSecurity.logic.js` 1:1.
 * Enforces owner-only authorization invariants, freeze guards, non-destructive asset freezing,
 * partial recovery math, strict coin/diamond wallet compatibility, and non-accusatory risk alerts.
 */
object OwnerFinancialSecurityEngine {

    private const val MAX_SAFE_LEDGER = 4_500_000_000_000_000L

    data class RestrictionCheckResult(
        val allowed: Boolean,
        val code: String,
        val reason: String,
        val mode: FinancialFreezeMode
    )

    data class ResolvedFinancialAccount(
        val uid: String,
        val appId: String,
        val displayName: String,
        val avatarUri: String?,
        val accountType: String, // user, host, agent, agency_owner, coin_seller, admin, ceo
        val accountStatus: String,
        val matchedBy: String,
        val availableCoins: Long,
        val tradableCoins: Long,
        val sellerInventoryCoins: Long,
        val frozenCoins: Long,
        val frozenRechargeCoins: Long,
        val availableDiamonds: Long,
        val pendingWithdrawalDiamonds: Long,
        val frozenDiamonds: Long,
        val frozenWithdrawalDiamonds: Long,
        val financialFreezeMode: FinancialFreezeMode,
        val financialFreezeActive: Boolean,
        val coinFreezeActive: Boolean,
        val diamondFreezeActive: Boolean,
        val completeFinancialFreeze: Boolean,
        val financialFreezeReason: String,
        val user: UserProfile,
        val seller: CoinSeller? = null,
        val agency: AgentProfile? = null
    )

    data class FreezePlan(
        val freezeId: String,
        val idempotencyKey: String,
        val actionType: String,
        val assetType: String,
        val freezeMode: FinancialFreezeMode,
        val effectiveMode: FinancialFreezeMode,
        val amountMode: FreezeAmountMode,
        val coinsFrozenDelta: Long,
        val rechargeCoinsFrozenDelta: Long,
        val diamondsFrozenDelta: Long,
        val withdrawalDiamondsFrozenDelta: Long,
        val nextAvailableCoins: Long,
        val nextFrozenCoins: Long,
        val nextFrozenRechargeCoins: Long,
        val nextAvailableDiamonds: Long,
        val nextFrozenDiamonds: Long,
        val nextFrozenWithdrawalDiamonds: Long,
        val nextFinancialFreezeActive: Boolean,
        val nextCoinFreezeActive: Boolean,
        val nextDiamondFreezeActive: Boolean,
        val nextCompleteFinancialFreeze: Boolean,
        val reason: String,
        val investigationCategory: FraudInvestigationCategory,
        val relatedTransactionId: String
    )

    data class UnfreezePlan(
        val unfreezeId: String,
        val idempotencyKey: String,
        val unfreezeOption: UnfreezeOption,
        val assetType: String,
        val coinsUnfrozenDelta: Long,
        val rechargeCoinsUnfrozenDelta: Long,
        val diamondsUnfrozenDelta: Long,
        val withdrawalDiamondsUnfrozenDelta: Long,
        val previousMode: FinancialFreezeMode,
        val nextMode: FinancialFreezeMode,
        val nextAvailableCoins: Long,
        val nextFrozenCoins: Long,
        val nextFrozenRechargeCoins: Long,
        val nextAvailableDiamonds: Long,
        val nextFrozenDiamonds: Long,
        val nextFrozenWithdrawalDiamonds: Long,
        val nextFinancialFreezeActive: Boolean,
        val nextCoinFreezeActive: Boolean,
        val nextDiamondFreezeActive: Boolean,
        val nextCompleteFinancialFreeze: Boolean,
        val reason: String,
        val originalFreezeId: String
    )

    data class RecoveryPlan(
        val recoveryId: String,
        val idempotencyKey: String,
        val assetType: String,
        val actionType: String,
        val originalTransactionId: String,
        val originalAmount: Long,
        val requestedAmount: Long,
        val recoveredAmount: Long,
        val unrecoverableAmount: Long,
        val partialRecovery: Boolean,
        val deductedFromAvailable: Long,
        val deductedFromFrozen: Long,
        val nextAvailableBalance: Long,
        val nextFrozenBalance: Long,
        val nextCategoryFrozenBalance: Long,
        val reason: String
    )

    data class RecoveredTransferPlan(
        val transferId: String,
        val idempotencyKey: String,
        val assetType: String,
        val destination: RecoveryWalletDestination,
        val recipientUid: String,
        val amount: Long,
        val poolRemainingAfter: Long,
        val reason: String
    )

    data class OwnerGenerationPlan(
        val txId: String,
        val idempotencyKey: String,
        val assetType: String,
        val actionType: String,
        val destination: RecoveryWalletDestination,
        val amount: Long,
        val previousBalance: Long,
        val newBalance: Long,
        val isCustomerRevenue: Boolean,
        val reason: String
    )

    fun isVerifiedOwnerAuth(email: String?, emailVerified: Boolean, hasOwnerClaim: Boolean = false): Boolean {
        val clean = email?.trim()?.lowercase(Locale.US).orEmpty()
        return emailVerified && (clean == CEO_ADMIN_EMAIL.lowercase(Locale.US) || hasOwnerClaim)
    }

    fun sanitizeKey(raw: String?, prefix: String): String {
        val cleaned = raw.orEmpty().replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(64)
        return cleaned.ifBlank { "${prefix}_${System.currentTimeMillis()}" }
    }

    /**
     * Resolves an authoritative account using immutable application IDs (User UID, Lala ID,
     * Agent/Agency ID/Code, Coin Seller Code) — never relying on editable displayName/bio alone.
     */
    fun resolveFinancialAccount(
        rawQuery: String,
        users: List<UserProfile>,
        sellers: List<CoinSeller>,
        agencies: List<AgentProfile>
    ): ResolvedFinancialAccount? {
        val q = rawQuery.trim()
        if (q.isEmpty()) return null
        val qLower = q.lowercase(Locale.US)
        val stripped = q.replace(Regex("^id\\s*[:#-]?\\s*", RegexOption.IGNORE_CASE), "")
            .removePrefix("#")
            .trim()
            .lowercase(Locale.US)

        val sellerByUid = sellers.associateBy { it.sellerUid.ifBlank { it.id } }
        val agencyByUid = agencies.associateBy { it.agentUid.ifBlank { it.id } }
        val userByUid = users.associateBy { it.userId.ifBlank { it.id } }

        // 1. Exact Firebase UID
        userByUid[q]?.let { u ->
            return buildResolved(u, "User UID", sellerByUid[u.userId.ifBlank { u.id }], agencyByUid[u.userId.ifBlank { u.id }])
        }
        // 2. Exact Lala Application ID
        users.firstOrNull { it.lalaId.trim().equals(stripped, ignoreCase = true) }?.let { u ->
            val uid = u.userId.ifBlank { u.id }
            return buildResolved(u, "User ID (Lala ID)", sellerByUid[uid], agencyByUid[uid])
        }
        // 3. Exact Coin Seller ID / Code
        sellers.firstOrNull {
            it.sellerCode.trim().equals(qLower, ignoreCase = true) ||
                it.sellerCode.trim().equals(stripped, ignoreCase = true) ||
                it.sellerUid.equals(q, ignoreCase = true)
        }?.let { s ->
            val uid = s.sellerUid.ifBlank { s.id }
            userByUid[uid]?.let { u ->
                return buildResolved(u, "Coin Seller ID", s, agencyByUid[uid])
            }
        }
        // 4. Exact Agency ID / Agent ID / Invite Code
        agencies.firstOrNull {
            it.agentUid.equals(q, ignoreCase = true) ||
                it.agencyIdCode?.trim()?.equals(qLower, ignoreCase = true) == true ||
                it.agencyIdCode?.trim()?.equals(stripped, ignoreCase = true) == true ||
                it.inviteCode.trim().equals(qLower, ignoreCase = true) ||
                it.inviteCode.trim().equals(stripped, ignoreCase = true)
        }?.let { ag ->
            val uid = ag.agentUid.ifBlank { ag.id }
            userByUid[uid]?.let { u ->
                return buildResolved(u, "Agency / Agent ID", sellerByUid[uid], ag)
            }
        }
        return null
    }

    fun buildResolved(
        user: UserProfile,
        matchedBy: String,
        seller: CoinSeller?,
        agency: AgentProfile?
    ): ResolvedFinancialAccount {
        val uid = user.userId.ifBlank { user.id }
        val accountType = when {
            user.role.equals("ceo", ignoreCase = true) -> "ceo"
            seller?.active == true || user.coinSellerActive -> "coin_seller"
            agency != null && agency.status == "approved" -> if (agency.agentPrivilegeActive) "agent" else "agency_owner"
            user.hostVerified -> "host"
            user.role.isNotBlank() -> user.role
            else -> "user"
        }
        val mode = FinancialFreezeMode.fromWire(user.financialFreezeMode)
        val availDiamonds = maxOf(user.withdrawalDiamonds.coerceAtLeast(0L), user.rewardPointsBalance.coerceAtLeast(0L))
        return ResolvedFinancialAccount(
            uid = uid,
            appId = user.lalaId.ifBlank { uid },
            displayName = user.displayName.ifBlank { "User" },
            avatarUri = user.avatarUri,
            accountType = accountType,
            accountStatus = user.accountStatus.ifBlank { "active" },
            matchedBy = matchedBy,
            availableCoins = user.coinsBalance.coerceAtLeast(0L),
            tradableCoins = user.tradableCoinsBalance.coerceAtLeast(0L),
            sellerInventoryCoins = seller?.coinBalance?.coerceAtLeast(0L) ?: 0L,
            frozenCoins = maxOf(user.frozenCoins.coerceAtLeast(0L), user.frozenRechargeCoins.coerceAtLeast(0L)),
            frozenRechargeCoins = user.frozenRechargeCoins.coerceAtLeast(0L),
            availableDiamonds = availDiamonds,
            pendingWithdrawalDiamonds = user.pendingWithdrawalDiamonds.coerceAtLeast(0L),
            frozenDiamonds = maxOf(user.frozenDiamonds.coerceAtLeast(0L), user.frozenWithdrawalDiamonds.coerceAtLeast(0L)),
            frozenWithdrawalDiamonds = user.frozenWithdrawalDiamonds.coerceAtLeast(0L),
            financialFreezeMode = mode,
            financialFreezeActive = user.financialFreezeActive || mode != FinancialFreezeMode.NONE,
            coinFreezeActive = user.coinFreezeActive || mode in setOf(
                FinancialFreezeMode.FREEZE_RECHARGE_COINS,
                FinancialFreezeMode.FREEZE_ALL_COINS,
                FinancialFreezeMode.COMPLETE_FINANCIAL_FREEZE
            ),
            diamondFreezeActive = user.diamondFreezeActive || mode in setOf(
                FinancialFreezeMode.FREEZE_WITHDRAW_DIAMONDS,
                FinancialFreezeMode.FREEZE_ALL_DIAMONDS,
                FinancialFreezeMode.COMPLETE_FINANCIAL_FREEZE
            ),
            completeFinancialFreeze = user.completeFinancialFreeze || mode == FinancialFreezeMode.COMPLETE_FINANCIAL_FREEZE,
            financialFreezeReason = user.financialFreezeReason.orEmpty(),
            user = user,
            seller = seller,
            agency = agency
        )
    }

    fun evaluateFinancialRestriction(
        user: UserProfile?,
        operation: FinancialOperationType,
        isVerifiedOwner: Boolean = false
    ): RestrictionCheckResult {
        if (user == null) {
            return RestrictionCheckResult(true, "ok", "", FinancialFreezeMode.NONE)
        }
        return evaluateFinancialRestrictionRaw(
            financialFreezeMode = user.financialFreezeMode,
            completeFinancialFreeze = user.completeFinancialFreeze,
            coinFreezeActive = user.coinFreezeActive,
            diamondFreezeActive = user.diamondFreezeActive,
            financialFreezeReason = user.financialFreezeReason,
            operation = operation,
            isVerifiedOwner = isVerifiedOwner
        )
    }

    fun evaluateFinancialRestrictionRaw(
        financialFreezeMode: String?,
        completeFinancialFreeze: Boolean,
        coinFreezeActive: Boolean,
        diamondFreezeActive: Boolean,
        financialFreezeReason: String?,
        operation: FinancialOperationType,
        isVerifiedOwner: Boolean = false
    ): RestrictionCheckResult {
        val mode = FinancialFreezeMode.fromWire(financialFreezeMode)
        val complete = completeFinancialFreeze || mode == FinancialFreezeMode.COMPLETE_FINANCIAL_FREEZE
        val coinFrozen = complete || coinFreezeActive ||
            mode == FinancialFreezeMode.FREEZE_RECHARGE_COINS ||
            mode == FinancialFreezeMode.FREEZE_ALL_COINS
        val diamondFrozen = complete || diamondFreezeActive ||
            mode == FinancialFreezeMode.FREEZE_WITHDRAW_DIAMONDS ||
            mode == FinancialFreezeMode.FREEZE_ALL_DIAMONDS
        val reason = financialFreezeReason?.takeIf { it.isNotBlank() }
            ?: "Owner financial security restriction is active on this account."

        if (operation == FinancialOperationType.OWNER_WALLET_OP) {
            if (isVerifiedOwner) return RestrictionCheckResult(true, "ok", "", mode)
            if (complete || coinFrozen || diamondFrozen) {
                return RestrictionCheckResult(false, "owner_freeze_override_required", "Account is frozen ($mode). Only verified Owner may override.", mode)
            }
            return RestrictionCheckResult(true, "ok", "", mode)
        }

        if (complete) {
            return RestrictionCheckResult(false, "complete_financial_freeze", "Complete Financial Freeze active: $reason", mode)
        }

        return when (operation) {
            FinancialOperationType.GIFT_SEND,
            FinancialOperationType.COIN_TRANSFER,
            FinancialOperationType.COIN_TRADE,
            FinancialOperationType.SELLER_TRANSFER,
            FinancialOperationType.STORE_PURCHASE -> {
                if (coinFrozen) RestrictionCheckResult(false, "coins_frozen", "Coins are frozen (${mode.label}): $reason", mode)
                else RestrictionCheckResult(true, "ok", "", mode)
            }
            FinancialOperationType.DIAMOND_WITHDRAW,
            FinancialOperationType.DIAMOND_TRANSFER -> {
                if (diamondFrozen) RestrictionCheckResult(false, "diamonds_frozen", "Diamonds are frozen (${mode.label}): $reason", mode)
                else RestrictionCheckResult(true, "ok", "", mode)
            }
            FinancialOperationType.COIN_EXCHANGE -> {
                if (diamondFrozen || coinFrozen) {
                    RestrictionCheckResult(
                        false,
                        if (diamondFrozen) "diamonds_frozen" else "coins_frozen",
                        "Exchange restricted (${mode.label}): $reason",
                        mode
                    )
                } else RestrictionCheckResult(true, "ok", "", mode)
            }
            FinancialOperationType.COIN_RECEIVE -> RestrictionCheckResult(true, "ok", "", mode)
        }
    }

    fun computeFreezePlan(
        user: UserProfile,
        freezeMode: FinancialFreezeMode,
        amountMode: FreezeAmountMode,
        specificAmount: Long = 0L,
        reason: String,
        investigationCategory: FraudInvestigationCategory,
        relatedTransactionId: String = "",
        idempotencyKey: String = ""
    ): Result<FreezePlan> {
        if (freezeMode == FinancialFreezeMode.NONE) {
            return Result.failure(IllegalArgumentException("Select a valid freeze option."))
        }
        val cleanReason = reason.trim()
        if (cleanReason.length < 3 || cleanReason.length > 300) {
            return Result.failure(IllegalArgumentException("Freeze reason must be between 3 and 300 characters."))
        }

        val availCoins = user.coinsBalance.coerceAtLeast(0L)
        val curFrozenCoins = maxOf(user.frozenCoins.coerceAtLeast(0L), user.frozenRechargeCoins.coerceAtLeast(0L))
        val curFrozenRecharge = user.frozenRechargeCoins.coerceAtLeast(0L)

        val availDiamonds = maxOf(user.withdrawalDiamonds.coerceAtLeast(0L), user.rewardPointsBalance.coerceAtLeast(0L))
        val curFrozenDiamonds = maxOf(user.frozenDiamonds.coerceAtLeast(0L), user.frozenWithdrawalDiamonds.coerceAtLeast(0L))
        val curFrozenWdDiamonds = user.frozenWithdrawalDiamonds.coerceAtLeast(0L)

        var coinsDelta = 0L
        var rechargeDelta = 0L
        var diamondsDelta = 0L
        var wdDiamondsDelta = 0L
        val assetType: String
        val actionType: String

        val isCoinMode = freezeMode == FinancialFreezeMode.FREEZE_RECHARGE_COINS || freezeMode == FinancialFreezeMode.FREEZE_ALL_COINS
        val isDiamondMode = freezeMode == FinancialFreezeMode.FREEZE_WITHDRAW_DIAMONDS || freezeMode == FinancialFreezeMode.FREEZE_ALL_DIAMONDS
        val isComplete = freezeMode == FinancialFreezeMode.COMPLETE_FINANCIAL_FREEZE

        when {
            isCoinMode -> {
                assetType = if (freezeMode == FinancialFreezeMode.FREEZE_RECHARGE_COINS) "RECHARGE_COINS" else "COINS"
                if (amountMode == FreezeAmountMode.SPECIFIC_AMOUNT) {
                    if (specificAmount <= 0L) return Result.failure(IllegalArgumentException("Freeze amount must be greater than 0."))
                    if (specificAmount > availCoins) {
                        return Result.failure(IllegalStateException("Cannot freeze more than available coins ($availCoins)."))
                    }
                    coinsDelta = specificAmount
                    actionType = "partial_freeze"
                } else {
                    coinsDelta = availCoins
                    actionType = "account_freeze"
                }
                if (freezeMode == FinancialFreezeMode.FREEZE_RECHARGE_COINS) {
                    rechargeDelta = coinsDelta
                }
            }
            isDiamondMode -> {
                assetType = if (freezeMode == FinancialFreezeMode.FREEZE_WITHDRAW_DIAMONDS) "WITHDRAWAL_DIAMONDS" else "DIAMONDS"
                if (amountMode == FreezeAmountMode.SPECIFIC_AMOUNT) {
                    if (specificAmount <= 0L) return Result.failure(IllegalArgumentException("Freeze amount must be greater than 0."))
                    if (specificAmount > availDiamonds) {
                        return Result.failure(IllegalStateException("Cannot freeze more than available diamonds ($availDiamonds)."))
                    }
                    diamondsDelta = specificAmount
                    actionType = "partial_freeze"
                } else {
                    diamondsDelta = availDiamonds
                    actionType = if (freezeMode == FinancialFreezeMode.FREEZE_WITHDRAW_DIAMONDS) "withdrawal_restriction" else "account_freeze"
                }
                if (freezeMode == FinancialFreezeMode.FREEZE_WITHDRAW_DIAMONDS) {
                    wdDiamondsDelta = diamondsDelta
                }
            }
            else -> {
                assetType = "ALL"
                actionType = "complete_financial_freeze"
                coinsDelta = availCoins
                rechargeDelta = availCoins
                diamondsDelta = availDiamonds
                wdDiamondsDelta = availDiamonds
            }
        }

        val nextAvailCoins = availCoins - coinsDelta
        val nextFrozenCoins = curFrozenCoins + coinsDelta
        val nextFrozenRecharge = curFrozenRecharge + rechargeDelta
        val nextAvailDiamonds = availDiamonds - diamondsDelta
        val nextFrozenDiamonds = curFrozenDiamonds + diamondsDelta
        val nextFrozenWd = curFrozenWdDiamonds + wdDiamondsDelta

        if (nextAvailCoins < 0L || nextAvailDiamonds < 0L) {
            return Result.failure(IllegalStateException("Negative balance prevented."))
        }

        val lockAllCoinSpend = isComplete || (isCoinMode && amountMode != FreezeAmountMode.SPECIFIC_AMOUNT)
        val lockAllDiamondWithdraw = isComplete || (isDiamondMode && amountMode != FreezeAmountMode.SPECIFIC_AMOUNT)

        val nextComplete = user.completeFinancialFreeze || isComplete
        val nextCoinFreeze = nextComplete || user.coinFreezeActive || lockAllCoinSpend
        val nextDiamondFreeze = nextComplete || user.diamondFreezeActive || lockAllDiamondWithdraw
        val nextActive = nextComplete || nextCoinFreeze || nextDiamondFreeze || nextFrozenCoins > 0L || nextFrozenDiamonds > 0L
        val effectiveMode = if (nextComplete) FinancialFreezeMode.COMPLETE_FINANCIAL_FREEZE else freezeMode
        val key = sanitizeKey(idempotencyKey, "frz")

        return Result.success(
            FreezePlan(
                freezeId = "frz_$key",
                idempotencyKey = key,
                actionType = actionType,
                assetType = assetType,
                freezeMode = freezeMode,
                effectiveMode = effectiveMode,
                amountMode = amountMode,
                coinsFrozenDelta = coinsDelta,
                rechargeCoinsFrozenDelta = rechargeDelta,
                diamondsFrozenDelta = diamondsDelta,
                withdrawalDiamondsFrozenDelta = wdDiamondsDelta,
                nextAvailableCoins = nextAvailCoins,
                nextFrozenCoins = nextFrozenCoins,
                nextFrozenRechargeCoins = nextFrozenRecharge,
                nextAvailableDiamonds = nextAvailDiamonds,
                nextFrozenDiamonds = nextFrozenDiamonds,
                nextFrozenWithdrawalDiamonds = nextFrozenWd,
                nextFinancialFreezeActive = nextActive,
                nextCoinFreezeActive = nextCoinFreeze,
                nextDiamondFreezeActive = nextDiamondFreeze,
                nextCompleteFinancialFreeze = nextComplete,
                reason = cleanReason,
                investigationCategory = investigationCategory,
                relatedTransactionId = relatedTransactionId.trim().take(128)
            )
        )
    }

    fun computeUnfreezePlan(
        user: UserProfile,
        option: UnfreezeOption,
        specificAmount: Long = 0L,
        reason: String,
        originalFreezeId: String = "",
        idempotencyKey: String = ""
    ): Result<UnfreezePlan> {
        val cleanReason = reason.trim()
        if (cleanReason.length < 3 || cleanReason.length > 300) {
            return Result.failure(IllegalArgumentException("Unfreeze reason must be between 3 and 300 characters."))
        }
        val availCoins = user.coinsBalance.coerceAtLeast(0L)
        val frozenCoins = maxOf(user.frozenCoins.coerceAtLeast(0L), user.frozenRechargeCoins.coerceAtLeast(0L))
        val frozenRecharge = user.frozenRechargeCoins.coerceAtLeast(0L)
        val availDiamonds = maxOf(user.withdrawalDiamonds.coerceAtLeast(0L), user.rewardPointsBalance.coerceAtLeast(0L))
        val frozenDiamonds = maxOf(user.frozenDiamonds.coerceAtLeast(0L), user.frozenWithdrawalDiamonds.coerceAtLeast(0L))
        val frozenWd = user.frozenWithdrawalDiamonds.coerceAtLeast(0L)

        var coinsDelta = 0L
        var rechargeDelta = 0L
        var diamondsDelta = 0L
        var wdDelta = 0L
        var nextCoinFreeze = user.coinFreezeActive
        var nextDiamondFreeze = user.diamondFreezeActive
        var nextComplete = user.completeFinancialFreeze
        val assetType: String

        when (option) {
            UnfreezeOption.UNFREEZE_ENTIRE_ACCOUNT -> {
                assetType = "ALL"
                coinsDelta = frozenCoins
                rechargeDelta = frozenRecharge
                diamondsDelta = frozenDiamonds
                wdDelta = frozenWd
                nextCoinFreeze = false
                nextDiamondFreeze = false
                nextComplete = false
            }
            UnfreezeOption.UNFREEZE_SELECTED_COINS -> {
                assetType = "COINS"
                if (specificAmount > 0L) {
                    if (specificAmount > frozenCoins) {
                        return Result.failure(IllegalStateException("Cannot unfreeze more than frozen coins ($frozenCoins)."))
                    }
                    coinsDelta = specificAmount
                    rechargeDelta = minOf(specificAmount, frozenRecharge)
                } else {
                    coinsDelta = frozenCoins
                    rechargeDelta = frozenRecharge
                }
                if (frozenCoins - coinsDelta == 0L) {
                    nextCoinFreeze = false
                    nextComplete = false
                }
            }
            UnfreezeOption.UNFREEZE_RECHARGE_COINS -> {
                assetType = "RECHARGE_COINS"
                if (specificAmount > 0L) {
                    if (specificAmount > frozenRecharge) {
                        return Result.failure(IllegalStateException("Cannot unfreeze more than frozen recharge coins ($frozenRecharge)."))
                    }
                    rechargeDelta = specificAmount
                    coinsDelta = minOf(specificAmount, frozenCoins)
                } else {
                    rechargeDelta = frozenRecharge
                    coinsDelta = minOf(frozenRecharge, frozenCoins)
                }
                if (frozenRecharge - rechargeDelta == 0L) {
                    nextCoinFreeze = false
                    nextComplete = false
                }
            }
            UnfreezeOption.UNFREEZE_SELECTED_DIAMONDS -> {
                assetType = "DIAMONDS"
                if (specificAmount > 0L) {
                    if (specificAmount > frozenDiamonds) {
                        return Result.failure(IllegalStateException("Cannot unfreeze more than frozen diamonds ($frozenDiamonds)."))
                    }
                    diamondsDelta = specificAmount
                    wdDelta = minOf(specificAmount, frozenWd)
                } else {
                    diamondsDelta = frozenDiamonds
                    wdDelta = frozenWd
                }
                if (frozenDiamonds - diamondsDelta == 0L) {
                    nextDiamondFreeze = false
                    nextComplete = false
                }
            }
            UnfreezeOption.UNFREEZE_WITHDRAWAL_DIAMONDS -> {
                assetType = "WITHDRAWAL_DIAMONDS"
                if (specificAmount > 0L) {
                    if (specificAmount > frozenWd) {
                        return Result.failure(IllegalStateException("Cannot unfreeze more than frozen withdrawal diamonds ($frozenWd)."))
                    }
                    wdDelta = specificAmount
                    diamondsDelta = minOf(specificAmount, frozenDiamonds)
                } else {
                    wdDelta = frozenWd
                    diamondsDelta = minOf(frozenWd, frozenDiamonds)
                }
                if (frozenWd - wdDelta == 0L) {
                    nextDiamondFreeze = false
                    nextComplete = false
                }
            }
        }

        val nextFrozenCoins = (frozenCoins - coinsDelta).coerceAtLeast(0L)
        val nextFrozenRecharge = (frozenRecharge - rechargeDelta).coerceAtLeast(0L)
        val nextFrozenDiamonds = (frozenDiamonds - diamondsDelta).coerceAtLeast(0L)
        val nextFrozenWd = (frozenWd - wdDelta).coerceAtLeast(0L)

        val nextMode = when {
            nextComplete || (nextCoinFreeze && nextDiamondFreeze) -> FinancialFreezeMode.COMPLETE_FINANCIAL_FREEZE
            nextCoinFreeze -> if (nextFrozenRecharge > 0L) FinancialFreezeMode.FREEZE_RECHARGE_COINS else FinancialFreezeMode.FREEZE_ALL_COINS
            nextDiamondFreeze -> if (nextFrozenWd > 0L) FinancialFreezeMode.FREEZE_WITHDRAW_DIAMONDS else FinancialFreezeMode.FREEZE_ALL_DIAMONDS
            else -> FinancialFreezeMode.NONE
        }
        val nextActive = nextComplete || nextCoinFreeze || nextDiamondFreeze || nextFrozenCoins > 0L || nextFrozenDiamonds > 0L
        val key = sanitizeKey(idempotencyKey, "unfrz")

        return Result.success(
            UnfreezePlan(
                unfreezeId = "unfrz_$key",
                idempotencyKey = key,
                unfreezeOption = option,
                assetType = assetType,
                coinsUnfrozenDelta = coinsDelta,
                rechargeCoinsUnfrozenDelta = rechargeDelta,
                diamondsUnfrozenDelta = diamondsDelta,
                withdrawalDiamondsUnfrozenDelta = wdDelta,
                previousMode = FinancialFreezeMode.fromWire(user.financialFreezeMode),
                nextMode = nextMode,
                nextAvailableCoins = availCoins + coinsDelta,
                nextFrozenCoins = nextFrozenCoins,
                nextFrozenRechargeCoins = nextFrozenRecharge,
                nextAvailableDiamonds = availDiamonds + diamondsDelta,
                nextFrozenDiamonds = nextFrozenDiamonds,
                nextFrozenWithdrawalDiamonds = nextFrozenWd,
                nextFinancialFreezeActive = nextActive,
                nextCoinFreezeActive = nextCoinFreeze,
                nextDiamondFreezeActive = nextDiamondFreeze,
                nextCompleteFinancialFreeze = nextComplete,
                reason = cleanReason,
                originalFreezeId = originalFreezeId.trim().take(128)
            )
        )
    }

    fun computeRecoveryPlan(
        user: UserProfile,
        assetType: String,
        originalTransactionId: String,
        originalCreditedAmount: Long,
        alreadyRecoveredForTx: Long = 0L,
        requestedAmount: Long = 0L,
        includeFrozen: Boolean = true,
        allowPartialRecovery: Boolean = true,
        reason: String,
        idempotencyKey: String = ""
    ): Result<RecoveryPlan> {
        val cleanAsset = assetType.trim().uppercase(Locale.US)
        if (cleanAsset !in setOf("COINS", "DIAMONDS")) {
            return Result.failure(IllegalArgumentException("Asset type must be COINS or DIAMONDS."))
        }
        val cleanTx = originalTransactionId.trim()
        if (cleanTx.length < 3 || cleanTx.length > 128) {
            return Result.failure(IllegalArgumentException("Valid original transaction ID is required."))
        }
        val cleanReason = reason.trim()
        if (cleanReason.length < 3 || cleanReason.length > 300) {
            return Result.failure(IllegalArgumentException("Recovery reason must be between 3 and 300 characters."))
        }
        if (originalCreditedAmount <= 0L) {
            return Result.failure(IllegalArgumentException("Original transaction amount must be positive."))
        }
        val remainingCap = (originalCreditedAmount - alreadyRecoveredForTx.coerceAtLeast(0L)).coerceAtLeast(0L)
        if (remainingCap <= 0L) {
            return Result.failure(IllegalStateException("This transaction has already been fully recovered."))
        }

        val avail = if (cleanAsset == "COINS") user.coinsBalance.coerceAtLeast(0L)
        else maxOf(user.withdrawalDiamonds.coerceAtLeast(0L), user.rewardPointsBalance.coerceAtLeast(0L))
        val frozen = if (!includeFrozen) 0L
        else if (cleanAsset == "COINS") maxOf(user.frozenCoins.coerceAtLeast(0L), user.frozenRechargeCoins.coerceAtLeast(0L))
        else maxOf(user.frozenDiamonds.coerceAtLeast(0L), user.frozenWithdrawalDiamonds.coerceAtLeast(0L))
        val catFrozen = if (cleanAsset == "COINS") user.frozenRechargeCoins.coerceAtLeast(0L) else user.frozenWithdrawalDiamonds.coerceAtLeast(0L)

        val targetReq = if (requestedAmount > 0L) minOf(requestedAmount, remainingCap) else remainingCap
        val totalEligible = avail + frozen

        if (totalEligible <= 0L) {
            return Result.failure(
                IllegalStateException("Assets are unavailable (already spent, transferred, or withdrawn). Recoverable: 0 of $targetReq.")
            )
        }
        if (totalEligible < targetReq && !allowPartialRecovery) {
            return Result.failure(
                IllegalStateException("Only $totalEligible of $targetReq remains eligible. Enable partial recovery to proceed.")
            )
        }

        val recovered = minOf(targetReq, totalEligible)
        val unrecoverable = (targetReq - recovered).coerceAtLeast(0L)
        val fromFrozen = minOf(frozen, recovered)
        val fromAvail = recovered - fromFrozen
        val key = sanitizeKey(idempotencyKey, "rec")

        return Result.success(
            RecoveryPlan(
                recoveryId = "rec_$key",
                idempotencyKey = key,
                assetType = cleanAsset,
                actionType = if (cleanAsset == "COINS") "coin_recovery" else "diamond_recovery",
                originalTransactionId = cleanTx,
                originalAmount = originalCreditedAmount,
                requestedAmount = targetReq,
                recoveredAmount = recovered,
                unrecoverableAmount = unrecoverable,
                partialRecovery = recovered < targetReq,
                deductedFromAvailable = fromAvail,
                deductedFromFrozen = fromFrozen,
                nextAvailableBalance = avail - fromAvail,
                nextFrozenBalance = (frozen - fromFrozen).coerceAtLeast(0L),
                nextCategoryFrozenBalance = (catFrozen - fromFrozen).coerceAtLeast(0L),
                reason = cleanReason
            )
        )
    }

    fun computeRecoveredTransferPlan(
        assetType: String,
        destination: RecoveryWalletDestination,
        poolAvailableAmount: Long,
        transferAmount: Long,
        recipient: UserProfile,
        reason: String,
        idempotencyKey: String = ""
    ): Result<RecoveredTransferPlan> {
        val cleanAsset = assetType.trim().uppercase(Locale.US)
        if (!destination.compatibleAssetType.equals(cleanAsset, ignoreCase = true)) {
            return Result.failure(
                IllegalArgumentException("Incompatible wallet: $cleanAsset cannot be transferred into ${destination.label}.")
            )
        }
        if (transferAmount <= 0L) {
            return Result.failure(IllegalArgumentException("Transfer amount must be greater than 0."))
        }
        if (transferAmount > poolAvailableAmount.coerceAtLeast(0L)) {
            return Result.failure(IllegalStateException("Insufficient recovered pool balance ($poolAvailableAmount available)."))
        }
        val cleanReason = reason.trim()
        if (cleanReason.length < 3 || cleanReason.length > 300) {
            return Result.failure(IllegalArgumentException("Transfer reason must be between 3 and 300 characters."))
        }
        val recvCheck = evaluateFinancialRestriction(recipient, FinancialOperationType.COIN_RECEIVE)
        if (!recvCheck.allowed) {
            return Result.failure(IllegalStateException("Recipient account is under Complete Financial Freeze."))
        }
        val key = sanitizeKey(idempotencyKey, "rectx")
        return Result.success(
            RecoveredTransferPlan(
                transferId = "rectx_$key",
                idempotencyKey = key,
                assetType = cleanAsset,
                destination = destination,
                recipientUid = recipient.userId.ifBlank { recipient.id },
                amount = transferAmount,
                poolRemainingAfter = poolAvailableAmount - transferAmount,
                reason = cleanReason
            )
        )
    }

    fun computeOwnerGenerationPlan(
        assetType: String,
        destination: RecoveryWalletDestination,
        amount: Long,
        currentBalance: Long,
        reason: String,
        idempotencyKey: String = ""
    ): Result<OwnerGenerationPlan> {
        val cleanAsset = assetType.trim().uppercase(Locale.US)
        if (!destination.compatibleAssetType.equals(cleanAsset, ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Cannot generate $cleanAsset into ${destination.label}."))
        }
        if (amount <= 0L) {
            return Result.failure(IllegalArgumentException("Amount must be greater than 0."))
        }
        val safeCur = currentBalance.coerceAtLeast(0L)
        if (safeCur > MAX_SAFE_LEDGER - amount) {
            return Result.failure(IllegalArgumentException("Balance overflow prevented."))
        }
        val cleanReason = reason.trim()
        if (cleanReason.length < 3 || cleanReason.length > 300) {
            return Result.failure(IllegalArgumentException("Generation reason must be between 3 and 300 characters."))
        }
        val key = sanitizeKey(idempotencyKey, "ogen")
        return Result.success(
            OwnerGenerationPlan(
                txId = "ogen_$key",
                idempotencyKey = key,
                assetType = cleanAsset,
                actionType = if (cleanAsset == "COINS") "coin_generation" else "diamond_generation",
                destination = destination,
                amount = amount,
                previousBalance = safeCur,
                newBalance = safeCur + amount,
                isCustomerRevenue = false,
                reason = cleanReason
            )
        )
    }

    /**
     * Generates non-accusatory risk alerts for Owner human review from recent ledger records.
     */
    fun detectSuspiciousLedgerActivity(
        entries: List<CoinEconomyLedgerEntry>,
        largeCoinThreshold: Long = 500_000L,
        largeDiamondWithdrawalThreshold: Long = 200_000L
    ): List<SuspiciousTransactionAlert> {
        val alerts = mutableListOf<SuspiciousTransactionAlert>()
        for (e in entries) {
            val txId = e.txId.ifBlank { e.id }
            val type = e.transactionType.lowercase(Locale.US)
            if (e.coinAmount >= largeCoinThreshold &&
                (type.contains("transfer") || type.contains("admin") || type.contains("seller"))
            ) {
                alerts.add(
                    SuspiciousTransactionAlert(
                        id = "alert_coin_$txId",
                        alertId = "alert_coin_$txId",
                        txId = txId,
                        targetUid = e.receiverUid.ifBlank { e.senderUid },
                        targetName = e.receiverName.ifBlank { e.senderName },
                        alertType = if (type.contains("admin")) "unusual_coin_issuance" else "suspicious_coin_transaction",
                        investigationCategory = if (type.contains("admin")) "suspected_fake_coin_generation" else "unauthorized_coin_transfer",
                        severity = if (e.coinAmount >= largeCoinThreshold * 4) "high" else "medium",
                        assetType = "COINS",
                        amount = e.coinAmount,
                        summary = "High-value coin activity (${e.coinAmount} coins) flagged for human review.",
                        reviewStatus = "pending_review",
                        humanReviewRequired = true,
                        createdAtMillis = e.createdAtMillis
                    )
                )
            }
            if (e.diamondAmount >= largeDiamondWithdrawalThreshold && type.contains("withdrawal")) {
                alerts.add(
                    SuspiciousTransactionAlert(
                        id = "alert_wd_$txId",
                        alertId = "alert_wd_$txId",
                        txId = txId,
                        targetUid = e.senderUid.ifBlank { e.receiverUid },
                        targetName = e.senderName.ifBlank { e.receiverName },
                        alertType = "suspicious_diamond_withdrawal",
                        investigationCategory = "suspicious_withdrawal",
                        severity = if (e.diamondAmount >= largeDiamondWithdrawalThreshold * 3) "high" else "medium",
                        assetType = "DIAMONDS",
                        amount = e.diamondAmount,
                        summary = "Large diamond withdrawal (${e.diamondAmount} diamonds) flagged for human review.",
                        reviewStatus = "pending_review",
                        humanReviewRequired = true,
                        createdAtMillis = e.createdAtMillis
                    )
                )
            }
        }
        return alerts.sortedByDescending { it.createdAtMillis }
    }
}
