package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CoinSeller
import com.example.data.UserProfile
import com.example.ui.components.FramedUserAvatar
import com.example.ui.theme.LocalLalaBrand
import java.text.NumberFormat
import java.util.Locale

object CoinSellerCountryHelper {

    val featuredCountries: List<CountryRegionItem> = listOf(
        CountryRegionItem("PK", "Pakistan", "+92", "🇵🇰"),
        CountryRegionItem("IN", "India", "+91", "🇮🇳"),
        CountryRegionItem("AE", "United Arab Emirates", "+971", "🇦🇪"),
        CountryRegionItem("SA", "Saudi Arabia", "+966", "🇸🇦"),
        CountryRegionItem("BD", "Bangladesh", "+880", "🇧🇩"),
        CountryRegionItem("GB", "United Kingdom", "+44", "🇬🇧"),
        CountryRegionItem("US", "United States", "+1", "🇺🇸"),
        CountryRegionItem("PH", "Philippines", "+63", "🇵🇭"),
        CountryRegionItem("NP", "Nepal", "+977", "🇳🇵"),
        CountryRegionItem("ID", "Indonesia", "+62", "🇮🇩"),
        CountryRegionItem("TR", "Turkey", "+90", "🇹🇷"),
        CountryRegionItem("EG", "Egypt", "+20", "🇪🇬"),
        CountryRegionItem("QA", "Qatar", "+974", "🇶🇦"),
        CountryRegionItem("KW", "Kuwait", "+965", "🇰🇼"),
        CountryRegionItem("OM", "Oman", "+968", "🇴🇲"),
        CountryRegionItem("MY", "Malaysia", "+60", "🇲🇾")
    )

    fun resolveCountry(isoOrName: String?): CountryRegionItem {
        val raw = isoOrName?.trim().orEmpty()
        if (raw.isBlank()) return featuredCountries.first()
        val upper = raw.uppercase(Locale.US)
        featuredCountries.firstOrNull {
            it.isoCode.equals(upper, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
        }?.let { return it }
        CountryRegionCatalog.allCountries.firstOrNull {
            it.isoCode.equals(upper, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
        }?.let { return it }
        return CountryRegionCatalog.findByIso(upper)
    }

    fun normalizeIso(isoOrName: String?): String = resolveCountry(isoOrName).isoCode.uppercase(Locale.US)

    fun presetBanksForCountry(isoCode: String): List<String> = when (isoCode.trim().uppercase(Locale.US)) {
        "PK" -> listOf(
            "Easypaisa", "JazzCash", "Meezan Bank", "HBL", "UBL",
            "SadaPay", "NayaPay", "Bank Alfalah", "MCB Bank", "USDT TRC20", "Binance Pay"
        )
        "IN" -> listOf(
            "UPI", "Paytm", "Google Pay", "PhonePe", "IMPS",
            "HDFC Bank", "SBI Bank", "ICICI Bank", "USDT TRC20", "Binance Pay"
        )
        "BD" -> listOf("bKash", "Nagad", "Rocket", "Bank Transfer", "USDT TRC20", "Binance Pay")
        "SA" -> listOf("STC Pay", "Al Rajhi Bank", "Mada", "Bank Transfer", "USDT TRC20", "Binance Pay")
        "AE" -> listOf("Emirates NBD", "ADCB", "Apple Pay", "Bank Transfer", "USDT TRC20", "Binance Pay")
        "PH" -> listOf("GCash", "Maya", "BDO Bank", "BPI Bank", "USDT TRC20", "Binance Pay")
        "ID" -> listOf("DANA", "OVO", "GoPay", "BCA Bank", "USDT TRC20", "Binance Pay")
        "EG" -> listOf("Vodafone Cash", "InstaPay", "CIB Bank", "Bank Transfer", "USDT TRC20")
        "TR" -> listOf("Papara", "IBAN / FAST", "Ziraat Bank", "USDT TRC20", "Binance Pay")
        "GB" -> listOf("Faster Payments", "Monzo", "Revolut", "Barclays", "USDT TRC20", "Binance Pay")
        "US" -> listOf("Zelle", "Cash App", "Bank Transfer", "PayPal", "USDT TRC20", "Binance Pay")
        else -> listOf("Bank Transfer", "Local Wallet", "Epay", "USDT TRC20", "Binance Pay", "Wise")
    }

    fun formatWhatsappDigits(rawNumber: String): String =
        rawNumber.filter(Char::isDigit).trimStart('0')

    fun launchWhatsAppForSeller(
        context: Context,
        seller: CoinSeller,
        buyerLalaId: String
    ): Boolean {
        val rawDigits = seller.whatsappNumber.filter(Char::isDigit)
        if (rawDigits.length < 7) {
            Toast.makeText(context, "WhatsApp number is not configured for this seller.", Toast.LENGTH_SHORT).show()
            return false
        }
        val cleanId = buyerLalaId.ifBlank { "My Account" }
        val message = "Assalam-o-Alaikum ${seller.displayName}! I want to buy LALA LIVE Coins for my ID: $cleanId"
        val url = "https://wa.me/$rawDigits?text=${Uri.encode(message)}"
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Could not open WhatsApp. Please install WhatsApp.", Toast.LENGTH_SHORT).show()
            false
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to launch WhatsApp link.", Toast.LENGTH_SHORT).show()
            false
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OwnerCoinSellerHireFormCard(
    targetUser: UserProfile,
    existingSeller: CoinSeller?,
    sellerManageBusy: Boolean,
    lastSellerActionSummary: String?,
    onOpenCountryPicker: (currentIso: String, onPicked: (CountryRegionItem) -> Unit) -> Unit,
    onSaveSeller: (
        target: UserProfile,
        coinBalance: Long,
        countryCode: String,
        countryName: String,
        countryFlag: String,
        whatsappNumber: String,
        paymentMethods: List<String>,
        bankAccountDetails: String,
        active: Boolean
    ) -> Unit,
    onNotify: (String) -> Unit
) {
    val brand = LocalLalaBrand.current
    val initialCountry = remember(targetUser.userId, existingSeller?.countryCode) {
        CoinSellerCountryHelper.resolveCountry(
            existingSeller?.countryCode?.takeIf { it.isNotBlank() }
                ?: targetUser.countryCode.takeIf { it.isNotBlank() }
                ?: "PK"
        )
    }

    var selectedCountry by remember(targetUser.userId, existingSeller?.sellerUid) {
        mutableStateOf(initialCountry)
    }
    var whatsappInput by remember(targetUser.userId, existingSeller?.sellerUid) {
        mutableStateOf(existingSeller?.whatsappNumber?.ifBlank { initialCountry.dialCode } ?: initialCountry.dialCode)
    }
    var stockInput by remember(targetUser.userId, existingSeller?.sellerUid) {
        mutableStateOf((existingSeller?.coinBalance ?: 1_000_000L).toString())
    }
    var bankNoteInput by remember(targetUser.userId, existingSeller?.sellerUid) {
        mutableStateOf(existingSeller?.bankAccountDetails.orEmpty())
    }
    var customBankInput by remember { mutableStateOf("") }
    var sellerActive by remember(targetUser.userId, existingSeller?.sellerUid) {
        mutableStateOf(existingSeller?.active ?: true)
    }
    val selectedBanks = remember(targetUser.userId, existingSeller?.sellerUid) {
        mutableStateListOf<String>().apply {
            val initialMethods = existingSeller?.paymentMethods?.takeIf { it.isNotEmpty() }
                ?: CoinSellerCountryHelper.presetBanksForCountry(initialCountry.isoCode).take(4)
            addAll(initialMethods)
        }
    }

    val countryPresets = remember(selectedCountry.isoCode) {
        CoinSellerCountryHelper.presetBanksForCountry(selectedCountry.isoCode)
    }

    LaunchedEffect(selectedCountry.isoCode) {
        // If user hasn't typed digits beyond dial code yet, update dial code smoothly
        val digitsOnly = whatsappInput.filter(Char::isDigit)
        val oldDialDigits = initialCountry.dialCode.filter(Char::isDigit)
        if (whatsappInput.isBlank() || digitsOnly == oldDialDigits || digitsOnly.length <= 3) {
            whatsappInput = selectedCountry.dialCode
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = brand.cardSurface,
        border = BorderStroke(1.dp, brand.cardBorder),
        shadowElevation = if (brand.isDark) 0.dp else 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(brand.accentPrimary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storefront,
                            contentDescription = null,
                            tint = brand.accentPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column {
                        Text(
                            text = if (existingSeller != null) "Edit Official Coin Seller" else "Hire as Official Coin Seller",
                            color = brand.inkPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "${targetUser.displayName} • ID: ${targetUser.lalaId}",
                            color = brand.inkMuted,
                            fontSize = 12.sp
                        )
                    }
                }
                if (existingSeller != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = brand.gold.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = existingSeller.sellerCode,
                            color = if (brand.isDark) brand.gold else Color(0xFF9A5B00),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // CEO-Only Lock Banner
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = brand.accentPillBg,
                border = BorderStroke(1.dp, brand.accentPrimary.copy(alpha = 0.28f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "CEO Only",
                        tint = brand.accentPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "CEO-Only Control: Country/Flag, WhatsApp & Supported Bank Accounts can ONLY be edited by the CEO/Owner.",
                        color = brand.inkSecondary,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // 1. Country & Flag Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = brand.accentPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = "Seller Country & Flag",
                            color = brand.inkPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = brand.subtleSurface,
                        border = BorderStroke(1.dp, brand.cardBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable {
                                onOpenCountryPicker(selectedCountry.isoCode) { picked ->
                                    selectedCountry = picked
                                    selectedBanks.clear()
                                    selectedBanks.addAll(
                                        CoinSellerCountryHelper.presetBanksForCountry(picked.isoCode).take(4)
                                    )
                                }
                            }
                            .testTag("owner_seller_all_countries_btn")
                    ) {
                        Text(
                            text = "${selectedCountry.flag} ${selectedCountry.name} ▾",
                            color = brand.accentPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    CoinSellerCountryHelper.featuredCountries.forEach { country ->
                        val picked = selectedCountry.isoCode.equals(country.isoCode, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (picked) brand.accentPrimary.copy(alpha = 0.16f) else brand.subtleSurface,
                            border = BorderStroke(
                                width = if (picked) 1.4.dp else 1.dp,
                                color = if (picked) brand.accentPrimary else brand.cardBorder
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedCountry = country
                                    if (existingSeller == null || !existingSeller.countryCode.equals(country.isoCode, true)) {
                                        selectedBanks.clear()
                                        selectedBanks.addAll(
                                            CoinSellerCountryHelper.presetBanksForCountry(country.isoCode).take(4)
                                        )
                                    }
                                }
                                .testTag("owner_seller_country_${country.isoCode.lowercase(Locale.US)}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(text = country.flag, fontSize = 15.sp)
                                Text(
                                    text = country.name,
                                    color = if (picked) brand.accentPrimary else brand.inkPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = if (picked) FontWeight.ExtraBold else FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "Only ${selectedCountry.flag} ${selectedCountry.name} users will see this seller when they tap Recharge.",
                    color = brand.inkMuted,
                    fontSize = 11.sp
                )
            }

            // 2. WhatsApp Number
            OutlinedTextField(
                value = whatsappInput,
                onValueChange = { raw ->
                    whatsappInput = raw.filter { it.isDigit() || it == '+' || it == ' ' || it == '-' }.take(24)
                },
                singleLine = true,
                label = { Text("WhatsApp Number (${selectedCountry.dialCode}...)") },
                placeholder = { Text("${selectedCountry.dialCode}3001234567") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Phone,
                        contentDescription = null,
                        tint = Color(0xFF16A34A)
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF16A34A),
                    unfocusedBorderColor = brand.cardBorder,
                    focusedTextColor = brand.inkPrimary,
                    unfocusedTextColor = brand.inkPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("owner_seller_whatsapp_input")
            )

            // 3. Supported Bank Accounts & Payment Methods (CEO-Only)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountBalance,
                        contentDescription = null,
                        tint = brand.gold,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "Supported Bank Accounts & Payment Methods",
                        color = brand.inkPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                val allBankOptions = remember(countryPresets, selectedBanks.toList()) {
                    (countryPresets + selectedBanks).distinct()
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    allBankOptions.forEach { method ->
                        val active = selectedBanks.any { it.equals(method, ignoreCase = true) }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) brand.gold.copy(alpha = 0.18f) else brand.subtleSurface,
                            border = BorderStroke(
                                width = if (active) 1.3.dp else 1.dp,
                                color = if (active) brand.gold else brand.cardBorder
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val idx = selectedBanks.indexOfFirst { it.equals(method, ignoreCase = true) }
                                    if (idx >= 0) selectedBanks.removeAt(idx)
                                    else if (selectedBanks.size < 12) selectedBanks.add(method)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (active) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = if (brand.isDark) brand.gold else Color(0xFF9A5B00),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = method,
                                    color = if (active) {
                                        if (brand.isDark) brand.gold else Color(0xFF7A4B00)
                                    } else {
                                        brand.inkSecondary
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Add custom bank name
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customBankInput,
                        onValueChange = { customBankInput = it.take(40) },
                        singleLine = true,
                        placeholder = { Text("Add custom bank (e.g. Allied Bank, HDFC)", fontSize = 12.sp) },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = brand.accentPrimary,
                            unfocusedBorderColor = brand.cardBorder,
                            focusedTextColor = brand.inkPrimary,
                            unfocusedTextColor = brand.inkPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("owner_seller_custom_bank_input")
                    )
                    OutlinedButton(
                        onClick = {
                            val clean = customBankInput.trim()
                            if (clean.isNotBlank() && selectedBanks.none { it.equals(clean, true) }) {
                                selectedBanks.add(clean)
                                customBankInput = ""
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, brand.accentPrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("owner_seller_add_bank_btn")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add bank", tint = brand.accentPrimary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Add", color = brand.accentPrimary, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                    }
                }

                OutlinedTextField(
                    value = bankNoteInput,
                    onValueChange = { bankNoteInput = it.take(220) },
                    singleLine = false,
                    maxLines = 2,
                    label = { Text("Bank Account / Payment Info Note (Optional, CEO-Only)") },
                    placeholder = { Text("e.g. All Pakistan Banks, Easypaisa & JazzCash accepted 24/7") },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = brand.accentPrimary,
                        unfocusedBorderColor = brand.cardBorder,
                        focusedTextColor = brand.inkPrimary,
                        unfocusedTextColor = brand.inkPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("owner_seller_bank_note_input")
                )
            }

            // 4. Seller Coin Stock + Active Switch
            OutlinedTextField(
                value = stockInput,
                onValueChange = { raw -> stockInput = raw.filter(Char::isDigit).take(14) },
                singleLine = true,
                label = { Text("Coin Seller Stock Balance") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.MonetizationOn,
                        contentDescription = null,
                        tint = brand.gold
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = brand.accentPrimary,
                    unfocusedBorderColor = brand.cardBorder,
                    focusedTextColor = brand.inkPrimary,
                    unfocusedTextColor = brand.inkPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("owner_seller_stock_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Active in Recharge List",
                        color = brand.inkPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (sellerActive) "Visible to ${selectedCountry.flag} ${selectedCountry.name} users in Recharge"
                        else "Hidden from Recharge until activated",
                        color = brand.inkMuted,
                        fontSize = 11.5.sp
                    )
                }
                Switch(
                    checked = sellerActive,
                    onCheckedChange = { sellerActive = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF16A34A)
                    ),
                    modifier = Modifier.testTag("owner_seller_active_switch")
                )
            }

            // 5. Save / Hire Button
            Button(
                onClick = {
                    val waDigits = whatsappInput.filter(Char::isDigit)
                    if (waDigits.length < 7) {
                        onNotify("Please enter a valid WhatsApp number with country code (e.g. ${selectedCountry.dialCode}3001234567).")
                        return@Button
                    }
                    val stockVal = stockInput.filter(Char::isDigit).toLongOrNull() ?: 0L
                    val methodsToSave = selectedBanks.toList().ifEmpty {
                        CoinSellerCountryHelper.presetBanksForCountry(selectedCountry.isoCode).take(3)
                    }
                    onSaveSeller(
                        targetUser,
                        stockVal,
                        selectedCountry.isoCode,
                        selectedCountry.name,
                        selectedCountry.flag,
                        whatsappInput.trim(),
                        methodsToSave,
                        bankNoteInput.trim(),
                        sellerActive
                    )
                },
                enabled = !sellerManageBusy,
                shape = RoundedCornerShape(13.dp),
                colors = ButtonDefaults.buttonColors(containerColor = brand.accentPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("owner_hire_save_seller_btn")
            ) {
                if (sellerManageBusy) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("Saving Coin Seller...", fontWeight = FontWeight.Bold, color = Color.White)
                } else {
                    Text(
                        text = if (existingSeller != null) {
                            "Update ${selectedCountry.flag} ${targetUser.displayName} (Coin Seller)"
                        } else {
                            "Hire ${selectedCountry.flag} ${targetUser.displayName} as Coin Seller"
                        },
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!lastSellerActionSummary.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF16A34A).copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color(0xFF16A34A).copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Saved",
                            tint = Color(0xFF16A34A),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = lastSellerActionSummary,
                            color = if (brand.isDark) Color(0xFF86EFAC) else Color(0xFF0A663F),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OwnerHiredCoinSellerRow(
    seller: CoinSeller,
    onEdit: (CoinSeller) -> Unit,
    onRemove: (CoinSeller) -> Unit
) {
    val brand = LocalLalaBrand.current
    val nf = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val resolvedCountry = remember(seller.countryCode, seller.countryName) {
        CoinSellerCountryHelper.resolveCountry(seller.countryCode.ifBlank { seller.countryName })
    }
    val flag = seller.countryFlag.ifBlank { resolvedCountry.flag }
    val countryName = seller.countryName.ifBlank { resolvedCountry.name }

    Surface(
        shape = RoundedCornerShape(15.dp),
        color = brand.cardSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (seller.active) brand.cardBorder else Color(0xFFEF4444).copy(alpha = 0.35f)
        ),
        shadowElevation = if (brand.isDark) 0.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owner_hired_seller_${seller.lalaId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FramedUserAvatar(
                    avatarUri = seller.avatarUri,
                    displayName = seller.displayName.ifBlank { "Coin Seller" },
                    frameId = null,
                    size = 44.dp
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(text = flag, fontSize = 15.sp)
                        Text(
                            text = seller.displayName.ifBlank { "Coin Seller" },
                            color = brand.inkPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (seller.active) Color(0xFF16A34A).copy(alpha = 0.14f) else Color(0xFFEF4444).copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = if (seller.active) "ACTIVE" else "PAUSED",
                                color = if (seller.active) Color(0xFF16A34A) else Color(0xFFDC2626),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "ID: ${seller.lalaId}  •  $countryName (${resolvedCountry.isoCode})  •  Stock: ${nf.format(seller.coinBalance)}",
                        color = brand.inkMuted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (seller.whatsappNumber.isNotBlank()) {
                        Text(
                            text = "WhatsApp: ${seller.whatsappNumber}",
                            color = Color(0xFF16A34A),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (seller.paymentMethods.isNotEmpty() || seller.bankAccountDetails.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = brand.subtleSurface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (seller.paymentMethods.isNotEmpty()) {
                            Text(
                                text = "Banks: ${seller.paymentMethods.joinToString(" · ")}",
                                color = brand.inkSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (seller.bankAccountDetails.isNotBlank()) {
                            Text(
                                text = seller.bankAccountDetails,
                                color = brand.inkMuted,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onEdit(seller) },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, brand.accentPrimary.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .testTag("owner_edit_seller_${seller.lalaId}")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = brand.accentPrimary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Edit Seller", color = brand.accentPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                if (seller.active) {
                    OutlinedButton(
                        onClick = { onRemove(seller) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFDC2626).copy(alpha = 0.5f)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(0.75f)
                            .height(40.dp)
                            .testTag("owner_remove_seller_${seller.lalaId}")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Remove", color = Color(0xFFDC2626), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
