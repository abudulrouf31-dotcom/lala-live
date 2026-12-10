package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Live CEO-controlled Recharge Channel Configuration for LALA LIVE.
 *
 * By default ONLY Official Merchant (Coin Sellers) is enabled (`merchantEnabled = true`).
 * Google Play (`googlePlayEnabled = false`) and Local Pay (`localPayEnabled = false`) are OFF
 * by default and can be toggled ON/OFF live from the CEO Admin Web Panel (`appSettings/paymentGateways`)
 * with zero hardcoded client price tables.
 */
@Keep
@IgnoreExtraProperties
data class PaymentGatewayConfig(
    val googlePlayEnabled: Boolean = false,
    val localPayEnabled: Boolean = false,
    val merchantEnabled: Boolean = true,
    val googlePlayMerchantId: String = "",
    val localPayApiBaseUrl: String = "",
    val localPayWebhookConfigured: Boolean = false,
    val stripeCardEnabled: Boolean = false,
    val autoCreditEnabled: Boolean = true
) {
    fun isLocalGatewayConnected(): Boolean =
        localPayApiBaseUrl.isNotBlank() && localPayWebhookConfigured
}

object RechargeCatalog {
    fun localMethodsForCountry(isoCode: String): List<String> = when (isoCode.uppercase()) {
        "PK" -> listOf("JazzCash", "Easypaisa", "Epay", "USDT")
        "IN" -> listOf("UPI", "PhonePe", "Paytm", "USDT")
        "PH" -> listOf("GCash", "PayMaya", "Epay", "USDT")
        "BD" -> listOf("bKash", "Nagad", "Epay", "USDT")
        "SA" -> listOf("STCPay", "Mada", "Epay", "USDT")
        "NG" -> listOf("Opay", "Bank Transfer", "Epay", "USDT")
        "BR" -> listOf("PIX", "Epay", "Binance", "USDT")
        "VN" -> listOf("MOMO", "ZaloPay", "Epay", "USDT")
        "EG" -> listOf("Vodafone Cash", "InstaPay", "Epay", "USDT")
        else -> listOf("Epay", "Binance", "Wise", "USDT")
    }

    val allMerchantPaymentMethods: List<String> = listOf(
        "All",
        "Epay",
        "PayNow (Easypaisa)",
        "Epay-USDT",
        "UPI",
        "PhonePe",
        "Paytm",
        "PayNow (JazzCash)",
        "Pakistan Banks",
        "Binance",
        "Wise",
        "Opay",
        "STCPay",
        "Easypaisa",
        "JazzCash",
        "GCash",
        "MOMO",
        "PIX",
        "Local Bank"
    )
}

class PaymentGatewayRepository(context: Context) {
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    )

    suspend fun loadConfig(): PaymentGatewayConfig = runCatching {
        val snap = db.collection("appSettings").document("paymentGateways").get().await()
        snap.toObject(PaymentGatewayConfig::class.java) ?: PaymentGatewayConfig()
    }.getOrDefault(PaymentGatewayConfig())

    /**
     * Real-time Firestore listener so CEO Admin Panel ON/OFF toggles for
     * Merchant, Google Play, and Local Pay apply immediately inside the app.
     */
    fun observeConfig(): Flow<PaymentGatewayConfig> = callbackFlow {
        val listener = db.collection("appSettings")
            .document("paymentGateways")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    trySend(PaymentGatewayConfig())
                    return@addSnapshotListener
                }
                val parsed = snap?.toObject(PaymentGatewayConfig::class.java) ?: PaymentGatewayConfig()
                trySend(parsed)
            }
        awaitClose { listener.remove() }
    }
}
