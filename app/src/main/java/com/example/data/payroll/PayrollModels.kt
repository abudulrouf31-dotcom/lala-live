package com.example.data.payroll

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

@Keep
@IgnoreExtraProperties
data class PayrollConfig(
    @DocumentId val id: String = "global",
    val withdrawalFeePercent: Double = 3.0,
    val gemsPerUsd: Long = 10_000L,
    val countryRates: Map<String, Double> = DEFAULT_COUNTRY_RATES,
    val countryCurrencies: Map<String, String> = DEFAULT_COUNTRY_CURRENCIES,
    val countryNames: Map<String, String> = DEFAULT_COUNTRY_NAMES,
    val countryFlags: Map<String, String> = DEFAULT_COUNTRY_FLAGS,
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun rateForCountry(isoCode: String): Double {
        val key = isoCode.trim().uppercase(Locale.US)
        return countryRates[key] ?: DEFAULT_COUNTRY_RATES[key] ?: 1.0
    }

    fun currencyForCountry(isoCode: String): String {
        val key = isoCode.trim().uppercase(Locale.US)
        return countryCurrencies[key] ?: DEFAULT_COUNTRY_CURRENCIES[key] ?: "USD"
    }

    fun nameForCountry(isoCode: String): String {
        val key = isoCode.trim().uppercase(Locale.US)
        return countryNames[key] ?: DEFAULT_COUNTRY_NAMES[key] ?: key.ifBlank { "Global" }
    }

    fun flagForCountry(isoCode: String): String {
        val key = isoCode.trim().uppercase(Locale.US)
        return countryFlags[key] ?: DEFAULT_COUNTRY_FLAGS[key] ?: "🌍"
    }

    companion object {
        val DEFAULT_COUNTRY_RATES: Map<String, Double> = mapOf(
            "PK" to 258.50,
            "IN" to 84.50,
            "BR" to 5.65,
            "AE" to 3.67,
            "SA" to 3.75,
            "BD" to 119.50,
            "GB" to 0.79,
            "EU" to 0.92,
            "US" to 1.00,
            "PH" to 57.50,
            "ID" to 15800.0,
            "EG" to 49.00,
            "TR" to 34.50,
            "NP" to 135.00,
            "MY" to 4.45
        )

        val DEFAULT_COUNTRY_CURRENCIES: Map<String, String> = mapOf(
            "PK" to "PKR",
            "IN" to "INR",
            "BR" to "BRL",
            "AE" to "AED",
            "SA" to "SAR",
            "BD" to "BDT",
            "GB" to "GBP",
            "EU" to "EUR",
            "US" to "USD",
            "PH" to "PHP",
            "ID" to "IDR",
            "EG" to "EGP",
            "TR" to "TRY",
            "NP" to "NPR",
            "MY" to "MYR"
        )

        val DEFAULT_COUNTRY_NAMES: Map<String, String> = mapOf(
            "PK" to "Pakistan",
            "IN" to "India",
            "BR" to "Brazil",
            "AE" to "United Arab Emirates",
            "SA" to "Saudi Arabia",
            "BD" to "Bangladesh",
            "GB" to "United Kingdom",
            "EU" to "Europe",
            "US" to "United States",
            "PH" to "Philippines",
            "ID" to "Indonesia",
            "EG" to "Egypt",
            "TR" to "Turkey",
            "NP" to "Nepal",
            "MY" to "Malaysia"
        )

        val DEFAULT_COUNTRY_FLAGS: Map<String, String> = mapOf(
            "PK" to "🇵🇰",
            "IN" to "🇮🇳",
            "BR" to "🇧🇷",
            "AE" to "🇦🇪",
            "SA" to "🇸🇦",
            "BD" to "🇧🇩",
            "GB" to "🇬🇧",
            "EU" to "🇪🇺",
            "US" to "🇺🇸",
            "PH" to "🇵🇭",
            "ID" to "🇮🇩",
            "EG" to "🇪🇬",
            "TR" to "🇹🇷",
            "NP" to "🇳🇵",
            "MY" to "🇲🇾"
        )
    }
}

@Keep
@IgnoreExtraProperties
data class PayrollAgentRecord(
    @DocumentId val id: String = "",
    val agentUid: String = "",
    val displayName: String = "",
    val lalaId: String = "",
    val email: String? = null,
    val active: Boolean = true,
    val onlineGrabbing: Boolean = true,
    val allowedCountries: List<String> = listOf("ALL"), // ISO codes e.g. ["PK"], ["PK","AE"] or ["ALL"]
    val allowedCountryFlags: List<String> = listOf("🌍"),
    val totalGemIncome: Long = 0L,
    val totalPlatformRewards: Long = 0L,
    val completedOrdersCount: Int = 0,
    val assignedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun canHandleCountry(countryIso: String): Boolean {
        if (!active) return false
        val normalized = countryIso.trim().uppercase(Locale.US)
        if (allowedCountries.isEmpty() || allowedCountries.any { it.equals("ALL", ignoreCase = true) }) {
            return true
        }
        return allowedCountries.any { it.equals(normalized, ignoreCase = true) }
    }
}

@Keep
@IgnoreExtraProperties
data class PayrollOrder(
    @DocumentId val id: String = "",
    val orderNumber: String = "",
    val withdrawalRequestId: String = "",
    val hostUid: String = "",
    val hostName: String = "",
    val hostLalaId: String = "",
    val countryCode: String = "PK",
    val countryName: String = "Pakistan",
    val countryFlag: String = "🇵🇰",
    val payoutMethod: String = "Easypaisa",
    val accountHolderName: String = "",
    val accountNumber: String = "",
    val grossGems: Long = 0L,
    val feePercent: Double = 3.0,
    val orderIncomeGems: Long = 0L,
    val platformRewardGems: Long = 0L,
    val grossUsd: Double = 0.0,
    val netUsd: Double = 0.0,
    val currencyCode: String = "PKR",
    val localRate: Double = 258.50,
    val grossLocalAmount: Double = 0.0,
    val netLocalAmount: Double = 0.0,
    val status: String = "available", // available | to_pay | host_confirming | completed | issue | rejected
    val payrollUid: String = "",
    val payrollName: String = "",
    val payrollLalaId: String = "",
    val paymentReceiptDataUrl: String? = null,
    val paymentTxRef: String = "",
    val paidAtMillis: Long = 0L,
    val confirmedAtMillis: Long = 0L,
    val issueReason: String = "",
    val issueReportedBy: String = "", // host | payroll
    val ceoResolutionNote: String = "",
    val createdAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

object PayrollPaymentMethodCatalog {
    val filterMethods: List<String> = listOf(
        "All",
        "Binance",
        "Epay",
        "USDT-TRC20",
        "Bank Transfer(≥80 EUR)",
        "USDT-BEP20",
        "All Pakistan Banks Available",
        "Easypaisa",
        "Jazzcash"
    )

    val sortOptions: List<String> = listOf(
        "Amount",
        "Platform reward priority",
        "Total payroll income priority"
    )

    fun canonicalMethodName(rawMethod: String): String {
        val m = rawMethod.trim().lowercase(Locale.US)
        return when {
            m.contains("easypaisa") || m.contains("easy paisa") -> "Easypaisa"
            m.contains("jazz") -> "Jazzcash"
            m.contains("binance") -> "Binance"
            m.contains("epay") -> "Epay"
            m.contains("trc20") || m.contains("trc-20") -> "USDT-TRC20"
            m.contains("bep20") || m.contains("bep-20") -> "USDT-BEP20"
            m.contains("eur") -> "Bank Transfer(≥80 EUR)"
            m.contains("pakistan") || m.contains("meezan") || m.contains("hbl") || m.contains("ubl") || m.contains("sadapay") || m.contains("nayapay") -> "All Pakistan Banks Available"
            m.contains("usdt") -> "USDT-TRC20"
            m.contains("bank") -> "All Pakistan Banks Available"
            else -> rawMethod.trim().ifBlank { "Binance" }
        }
    }

    fun matchesFilter(orderMethod: String, filter: String): Boolean {
        if (filter.equals("All", ignoreCase = true) || filter.isBlank()) return true
        val canonical = canonicalMethodName(orderMethod)
        return canonical.equals(filter, ignoreCase = true) ||
            orderMethod.contains(filter, ignoreCase = true)
    }
}

data class PayrollOrderComputation(
    val grossGems: Long,
    val feePercent: Double,
    val orderIncomeGems: Long,
    val platformRewardGems: Long,
    val grossUsd: Double,
    val netUsd: Double,
    val currencyCode: String,
    val localRate: Double,
    val grossLocalAmount: Double,
    val netLocalAmount: Double
)

object PayrollCalculator {

    fun generateOrderNumber(nowMillis: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyyMMddHHmmss", Locale.US)
        val ts = fmt.format(Date(nowMillis))
        val rand = (100000..999999).random()
        return "22${ts.drop(2)}$rand"
    }

    /**
     * Computes exact payout & Payroll Agent gem reward:
     * - User/Host pays the configured fee (default 3% deducted from cash payout).
     * - Payroll Agent pays netLocalAmount (or netUsd) to Host's account.
     * - Upon Host confirmation, Payroll Agent receives 100% of grossGems
     *   (= orderIncomeGems + platformRewardGems) credited directly to their Withdrawal Diamonds!
     */
    fun compute(
        grossGems: Long,
        countryCode: String,
        payoutMethod: String,
        config: PayrollConfig
    ): PayrollOrderComputation {
        val safeGems = grossGems.coerceAtLeast(0L)
        val gemsPerUsd = config.gemsPerUsd.coerceAtLeast(1L)
        val feePct = config.withdrawalFeePercent.coerceIn(0.0, 25.0)
        val grossUsd = safeGems.toDouble() / gemsPerUsd.toDouble()
        val netUsd = (grossUsd * (1.0 - feePct / 100.0)).coerceAtLeast(0.0)

        val canonicalMethod = PayrollPaymentMethodCatalog.canonicalMethodName(payoutMethod)
        val isUsdCrypto = canonicalMethod in setOf("Binance", "Epay", "USDT-TRC20", "USDT-BEP20")
        val resolvedIso = countryCode.trim().uppercase(Locale.US).ifBlank { "PK" }

        val currency = if (isUsdCrypto) "USD" else config.currencyForCountry(resolvedIso)
        val rate = if (isUsdCrypto) 1.0 else config.rateForCountry(resolvedIso)
        val grossLocal = grossUsd * rate
        val netLocal = netUsd * rate

        val platformRewardGems = (safeGems.toDouble() * (feePct / 100.0)).roundToLong().coerceIn(0L, safeGems)
        val orderIncomeGems = (safeGems - platformRewardGems).coerceAtLeast(0L)

        return PayrollOrderComputation(
            grossGems = safeGems,
            feePercent = feePct,
            orderIncomeGems = orderIncomeGems,
            platformRewardGems = platformRewardGems,
            grossUsd = grossUsd,
            netUsd = netUsd,
            currencyCode = currency,
            localRate = rate,
            grossLocalAmount = grossLocal,
            netLocalAmount = netLocal
        )
    }

    fun formatPayoutAmount(currencyCode: String, amount: Double): String {
        val code = currencyCode.uppercase(Locale.US)
        val formatted = String.format(Locale.US, "%,.2f", amount)
        return when (code) {
            "USD" -> "USD $$formatted"
            "PKR" -> "PKR Rs$formatted"
            "INR" -> "INR ₹$formatted"
            "EUR" -> "EUR €$formatted"
            "GBP" -> "GBP £$formatted"
            else -> "$code $formatted"
        }
    }
}
