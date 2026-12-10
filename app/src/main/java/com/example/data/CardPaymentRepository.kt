package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.functions.functions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class CoinCardPackage(
    val packageId: String,
    val title: String,
    val coins: Long,
    val bonusCoins: Long,
    val totalCoins: Long,
    val usdCents: Long,
    val displayPrice: String,
    val badge: String = ""
)

data class CardPaymentOrder(
    val orderId: String = "",
    val userId: String = "",
    val packageId: String = "",
    val packageTitle: String = "",
    val coins: Long = 0L,
    val bonusCoins: Long = 0L,
    val totalCoins: Long = 0L,
    val usdCents: Long = 0L,
    val displayPrice: String = "",
    val provider: String = "stripe_checkout",
    val checkoutUrl: String = "",
    val status: String = "pending",
    val createdAtMillis: Long = 0L,
    val creditedAtMillis: Long = 0L
)

data class StripeCheckoutSessionResult(
    val orderId: String,
    val sessionId: String,
    val checkoutUrl: String,
    val packageId: String,
    val totalCoins: Long,
    val displayPrice: String
)

data class StripeVerificationResult(
    val ok: Boolean,
    val credited: Boolean,
    val duplicate: Boolean,
    val orderId: String,
    val totalCoins: Long,
    val status: String,
    val reason: String? = null
)

object CardPaymentCatalog {
    /** Mirrors authoritative server-side COIN_CARD_PACKAGES in backend/firebase-functions/cardPayments.logic.js. */
    val packages: List<CoinCardPackage> = listOf(
        CoinCardPackage("coins_starter_8200", "Starter Pack", 8_200L, 0L, 8_200L, 100L, "$1.00", ""),
        CoinCardPackage("coins_popular_41000", "Popular Pack", 41_000L, 1_500L, 42_500L, 500L, "$5.00", "POPULAR"),
        CoinCardPackage("coins_value_82000", "Value Pack", 82_000L, 4_000L, 86_000L, 1000L, "$10.00", "+4K BONUS"),
        CoinCardPackage("coins_vip_205000", "VIP Pack", 205_000L, 15_000L, 220_000L, 2500L, "$25.00", "BEST VALUE"),
        CoinCardPackage("coins_royal_410000", "Royal Pack", 410_000L, 40_000L, 450_000L, 5000L, "$50.00", "+40K BONUS"),
        CoinCardPackage("coins_crown_820000", "Crown Pack", 820_000L, 100_000L, 920_000L, 10000L, "$100.00", "VIP CROWN")
    )
}

/**
 * Secure Card Payment repository backed strictly by Firebase Cloud Functions (Stripe Checkout).
 * Zero payment secrets are stored on the Android client; coins are credited ONLY by the server
 * after Stripe confirms payment_status == "paid".
 */
class CardPaymentRepository(context: Context) {
    private val appContext = context.applicationContext
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val functions = Firebase.functions("asia-southeast1")

    suspend fun createCheckoutSession(packageId: String): Result<StripeCheckoutSessionResult> = runCatching {
        if (auth.currentUser == null) error("Please sign in with Google to purchase coins.")
        val result = functions
            .getHttpsCallable("createStripeCoinCheckoutSession")
            .call(mapOf("packageId" to packageId))
            .await()
        @Suppress("UNCHECKED_CAST")
        val map = result.getData() as? Map<String, Any?>
            ?: error("Invalid response from payment server.")
        val checkoutUrl = map["checkoutUrl"]?.toString().orEmpty()
        val orderId = map["orderId"]?.toString().orEmpty()
        if (checkoutUrl.isBlank() || orderId.isBlank()) {
            error("Payment session could not be initialized.")
        }
        StripeCheckoutSessionResult(
            orderId = orderId,
            sessionId = map["sessionId"]?.toString().orEmpty(),
            checkoutUrl = checkoutUrl,
            packageId = map["packageId"]?.toString().orEmpty(),
            totalCoins = (map["totalCoins"] as? Number)?.toLong() ?: 0L,
            displayPrice = map["displayPrice"]?.toString().orEmpty()
        )
    }

    suspend fun verifyCheckoutSession(orderId: String): Result<StripeVerificationResult> = runCatching {
        if (auth.currentUser == null) error("Please sign in first.")
        val result = functions
            .getHttpsCallable("verifyStripeCoinCheckoutSession")
            .call(mapOf("orderId" to orderId))
            .await()
        @Suppress("UNCHECKED_CAST")
        val map = result.getData() as? Map<String, Any?>
            ?: error("Invalid verification response.")
        StripeVerificationResult(
            ok = map["ok"] as? Boolean ?: false,
            credited = map["credited"] as? Boolean ?: false,
            duplicate = map["duplicate"] as? Boolean ?: false,
            orderId = map["orderId"]?.toString().orEmpty().ifBlank { orderId },
            totalCoins = (map["totalCoins"] as? Number)?.toLong() ?: 0L,
            status = map["status"]?.toString().orEmpty().ifBlank { "pending" },
            reason = map["reason"]?.toString()
        )
    }

    fun observeMyOrders(uid: String, limit: Long = 25L): Flow<List<CardPaymentOrder>> = callbackFlow {
        if (uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("card_payment_orders")
            .whereEqualTo("userId", uid)
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val orders = snap?.documents?.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(CardPaymentOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.copy(orderId = doc.id)
                    }.getOrNull()
                } ?: emptyList()
                trySend(orders)
            }
        awaitClose { reg.remove() }
    }
}
