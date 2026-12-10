package com.example.data.security

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class FinancialFreezeMode(val wireValue: String, val label: String) {
    NONE("none", "No Freeze"),
    FREEZE_RECHARGE_COINS("freeze_recharge_coins", "Freeze Recharge Coins"),
    FREEZE_WITHDRAW_DIAMONDS("freeze_withdraw_diamonds", "Freeze Withdraw Diamonds"),
    FREEZE_ALL_COINS("freeze_all_coins", "Freeze All Coins"),
    FREEZE_ALL_DIAMONDS("freeze_all_diamonds", "Freeze All Diamonds"),
    COMPLETE_FINANCIAL_FREEZE("complete_financial_freeze", "Complete Financial Freeze");

    companion object {
        fun fromWire(raw: String?): FinancialFreezeMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: NONE
    }
}

enum class FreezeAmountMode(val wireValue: String, val label: String) {
    ENTIRE_AVAILABLE("entire_available", "Entire Available Balance"),
    SPECIFIC_AMOUNT("specific_amount", "Specific Amount"),
    CATEGORY_ONLY("category_only", "Selected Balance Category");

    companion object {
        fun fromWire(raw: String?): FreezeAmountMode =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: ENTIRE_AVAILABLE
    }
}

enum class UnfreezeOption(val wireValue: String, val label: String) {
    UNFREEZE_ENTIRE_ACCOUNT("unfreeze_entire_account", "Unfreeze Entire Account Restrictions"),
    UNFREEZE_SELECTED_COINS("unfreeze_selected_coins", "Unfreeze Selected Coins"),
    UNFREEZE_SELECTED_DIAMONDS("unfreeze_selected_diamonds", "Unfreeze Selected Diamonds"),
    UNFREEZE_RECHARGE_COINS("unfreeze_recharge_coins", "Unfreeze Recharge Coins"),
    UNFREEZE_WITHDRAWAL_DIAMONDS("unfreeze_withdrawal_diamonds", "Unfreeze Withdrawal Diamonds");

    companion object {
        fun fromWire(raw: String?): UnfreezeOption =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: UNFREEZE_ENTIRE_ACCOUNT
    }
}

enum class FraudInvestigationCategory(val wireValue: String, val label: String) {
    SUSPECTED_FAKE_COIN_GENERATION("suspected_fake_coin_generation", "Suspected Fake Coin Generation"),
    UNAUTHORIZED_COIN_TRANSFER("unauthorized_coin_transfer", "Unauthorized Coin Transfer"),
    FINANCIAL_SCAM("financial_scam", "Financial Scam"),
    SUSPICIOUS_WITHDRAWAL("suspicious_withdrawal", "Suspicious Withdrawal"),
    UNAUTHORIZED_WALLET_MODIFICATION("unauthorized_wallet_modification", "Unauthorized Wallet Modification"),
    DUPLICATE_OR_MANIPULATED_TX("duplicate_or_manipulated_transactions", "Duplicate or Manipulated Transactions"),
    OTHER_FINANCIAL_VIOLATION("other_financial_violation", "Other Financial Violation");

    companion object {
        fun fromWire(raw: String?): FraudInvestigationCategory =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: OTHER_FINANCIAL_VIOLATION
    }
}

enum class RecoveryWalletDestination(
    val wireValue: String,
    val label: String,
    val compatibleAssetType: String
) {
    USER_WALLET("user_wallet", "User Wallet (Coins)", "COINS"),
    AGENT_WALLET("agent_wallet", "Agent Wallet (Coins)", "COINS"),
    COIN_SELLER_INVENTORY("coin_seller_inventory", "Coin Seller Inventory (Coins)", "COINS"),
    COIN_TRADING_WALLET("coin_trading_wallet", "Coin Trading Wallet (Coins)", "COINS"),
    ELIGIBLE_DIAMOND_WALLET("eligible_diamond_wallet", "Eligible Diamond Wallet (Diamonds)", "DIAMONDS");

    companion object {
        fun fromWire(raw: String?): RecoveryWalletDestination? =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) }

        fun forAsset(assetType: String): List<RecoveryWalletDestination> =
            entries.filter { it.compatibleAssetType.equals(assetType, ignoreCase = true) }
    }
}

enum class FinancialOperationType(val wireValue: String) {
    GIFT_SEND("gift_send"),
    COIN_TRANSFER("coin_transfer"),
    COIN_RECEIVE("coin_receive"),
    COIN_TRADE("coin_trade"),
    COIN_EXCHANGE("coin_exchange"),
    DIAMOND_WITHDRAW("diamond_withdraw"),
    DIAMOND_TRANSFER("diamond_transfer"),
    SELLER_TRANSFER("seller_transfer"),
    STORE_PURCHASE("store_purchase"),
    OWNER_WALLET_OP("owner_wallet_op")
}

@Keep
@IgnoreExtraProperties
data class FinancialFreezeRecord(
    @DocumentId val id: String = "",
    val freezeId: String = "",
    val targetUid: String = "",
    val targetAppId: String = "",
    val targetName: String = "",
    val targetAccountType: String = "user",
    val ownerUid: String = "",
    val freezeMode: String = "freeze_all_coins",
    val amountMode: String = "entire_available",
    val assetType: String = "COINS",
    val frozenCoinsAmount: Long = 0L,
    val frozenRechargeCoinsAmount: Long = 0L,
    val frozenDiamondsAmount: Long = 0L,
    val frozenWithdrawalDiamondsAmount: Long = 0L,
    val status: String = "active", // active, partially_unfrozen, unfrozen, recovered
    val reason: String = "",
    val investigationCategory: String = "other_financial_violation",
    val investigationCaseId: String = "",
    val relatedTransactionId: String = "",
    val unfreezeReason: String = "",
    val unfrozenAtMillis: Long = 0L,
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinancialInvestigationCase(
    @DocumentId val id: String = "",
    val caseId: String = "",
    val targetUid: String = "",
    val targetAppId: String = "",
    val targetName: String = "",
    val targetAccountType: String = "user",
    val ownerUid: String = "",
    val category: String = "other_financial_violation",
    val status: String = "pending", // pending, under_review, completed, dismissed
    val restrictionStatus: String = "none",
    val reason: String = "",
    val internalNotes: String = "",
    val relatedTransactionId: String = "",
    val privateEvidenceUrls: List<String> = emptyList(),
    val humanReviewRequired: Boolean = true,
    val createdAtMillis: Long = 0L,
    val updatedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinancialRecoveryRecord(
    @DocumentId val id: String = "",
    val recoveryId: String = "",
    val ownerUid: String = "",
    val sourceUid: String = "",
    val sourceAppId: String = "",
    val sourceName: String = "",
    val originalTransactionId: String = "",
    val assetType: String = "COINS", // COINS, DIAMONDS
    val originalAmount: Long = 0L,
    val recoveredAmount: Long = 0L,
    val unrecoverableAmount: Long = 0L,
    val transferredAmount: Long = 0L,
    val partialRecovery: Boolean = false,
    val status: String = "recovered", // recovered, partially_transferred, transferred
    val reason: String = "",
    val idempotencyKey: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun remainingTransferable(): Long = (recoveredAmount - transferredAmount).coerceAtLeast(0L)
}

@Keep
@IgnoreExtraProperties
data class FinancialRecoveryPoolDoc(
    @DocumentId val id: String = "",
    val assetType: String = "COINS",
    val availableBalance: Long = 0L,
    val totalRecovered: Long = 0L,
    val totalTransferred: Long = 0L,
    val updatedAtMillis: Long = 0L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SuspiciousTransactionAlert(
    @DocumentId val id: String = "",
    val alertId: String = "",
    val txId: String = "",
    val targetUid: String = "",
    val targetAppId: String = "",
    val targetName: String = "",
    val alertType: String = "suspicious_coin_transaction",
    val investigationCategory: String = "unauthorized_coin_transfer",
    val severity: String = "medium", // low, medium, high
    val assetType: String = "COINS",
    val amount: Long = 0L,
    val summary: String = "",
    val reviewStatus: String = "pending_review", // pending_review, under_review, cleared, escalated
    val humanReviewRequired: Boolean = true,
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OwnerFinancialAuditLog(
    @DocumentId val id: String = "",
    val actionId: String = "",
    val ownerUid: String = "",
    val targetUid: String = "",
    val targetAppId: String = "",
    val actionType: String = "",
    val assetType: String = "ALL",
    val amount: Long = 0L,
    val previousStatus: String = "",
    val newStatus: String = "",
    val reason: String = "",
    val relatedTransactionId: String = "",
    val idempotencyKey: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)
