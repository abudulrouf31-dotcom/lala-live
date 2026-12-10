package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

data class CountryRegionItem(
    val isoCode: String,
    val name: String,
    val dialCode: String,
    val flag: String
)

object CountryRegionCatalog {
    val commonCountries: List<CountryRegionItem> = listOf(
        CountryRegionItem("BR", "Brazil", "+55", "🇧🇷"),
        CountryRegionItem("SA", "Saudi Arabia", "+966", "🇸🇦"),
        CountryRegionItem("US", "United States", "+1", "🇺🇸"),
        CountryRegionItem("PH", "Philippines", "+63", "🇵🇭"),
        CountryRegionItem("NG", "Nigeria", "+234", "🇳🇬"),
        CountryRegionItem("EG", "Egypt", "+20", "🇪🇬"),
        CountryRegionItem("PK", "Pakistan", "+92", "🇵🇰"),
        CountryRegionItem("IN", "India", "+91", "🇮🇳")
    )

    val allCountries: List<CountryRegionItem> = listOf(
        CountryRegionItem("AF", "Afghanistan", "+93", "🇦🇫"),
        CountryRegionItem("AL", "Albania", "+355", "🇦🇱"),
        CountryRegionItem("DZ", "Algeria", "+213", "🇩🇿"),
        CountryRegionItem("AS", "American Samoa", "+1", "🇦🇸"),
        CountryRegionItem("AD", "Andorra", "+376", "🇦🇩"),
        CountryRegionItem("AO", "Angola", "+244", "🇦🇴"),
        CountryRegionItem("AI", "Anguilla", "+1", "🇦🇮"),
        CountryRegionItem("AG", "Antigua and Barbuda", "+1", "🇦🇬"),
        CountryRegionItem("AR", "Argentina", "+54", "🇦🇷"),
        CountryRegionItem("AM", "Armenia", "+374", "🇦🇲"),
        CountryRegionItem("AW", "Aruba", "+297", "🇦🇼"),
        CountryRegionItem("AU", "Australia", "+61", "🇦🇺"),
        CountryRegionItem("AT", "Austria", "+43", "🇦🇹"),
        CountryRegionItem("AZ", "Azerbaijan", "+994", "🇦🇿"),
        CountryRegionItem("BS", "Bahamas", "+1", "🇧🇸"),
        CountryRegionItem("BH", "Bahrain", "+973", "🇧🇭"),
        CountryRegionItem("BD", "Bangladesh", "+880", "🇧🇩"),
        CountryRegionItem("BB", "Barbados", "+1", "🇧🇧"),
        CountryRegionItem("BY", "Belarus", "+375", "🇧🇾"),
        CountryRegionItem("BE", "Belgium", "+32", "🇧🇪"),
        CountryRegionItem("BZ", "Belize", "+501", "🇧🇿"),
        CountryRegionItem("BJ", "Benin", "+229", "🇧🇯"),
        CountryRegionItem("BT", "Bhutan", "+975", "🇧🇹"),
        CountryRegionItem("BO", "Bolivia", "+591", "🇧🇴"),
        CountryRegionItem("BA", "Bosnia and Herzegovina", "+387", "🇧🇦"),
        CountryRegionItem("BW", "Botswana", "+267", "🇧🇼"),
        CountryRegionItem("BR", "Brazil", "+55", "🇧🇷"),
        CountryRegionItem("BN", "Brunei", "+673", "🇧🇳"),
        CountryRegionItem("BG", "Bulgaria", "+359", "🇧🇬"),
        CountryRegionItem("BF", "Burkina Faso", "+226", "🇧🇫"),
        CountryRegionItem("BI", "Burundi", "+257", "🇧🇮"),
        CountryRegionItem("KH", "Cambodia", "+855", "🇰🇭"),
        CountryRegionItem("CM", "Cameroon", "+237", "🇨🇲"),
        CountryRegionItem("CA", "Canada", "+1", "🇨🇦"),
        CountryRegionItem("CV", "Cape Verde", "+238", "🇨🇻"),
        CountryRegionItem("CF", "Central African Republic", "+236", "🇨🇫"),
        CountryRegionItem("TD", "Chad", "+235", "🇹🇩"),
        CountryRegionItem("CL", "Chile", "+56", "🇨🇱"),
        CountryRegionItem("CN", "China", "+86", "🇨🇳"),
        CountryRegionItem("CO", "Colombia", "+57", "🇨🇴"),
        CountryRegionItem("KM", "Comoros", "+269", "🇰🇲"),
        CountryRegionItem("CG", "Congo", "+242", "🇨🇬"),
        CountryRegionItem("CR", "Costa Rica", "+506", "🇨🇷"),
        CountryRegionItem("HR", "Croatia", "+385", "🇭🇷"),
        CountryRegionItem("CU", "Cuba", "+53", "🇨🇺"),
        CountryRegionItem("CY", "Cyprus", "+357", "🇨🇾"),
        CountryRegionItem("CZ", "Czech Republic", "+420", "🇨🇿"),
        CountryRegionItem("DK", "Denmark", "+45", "🇩🇰"),
        CountryRegionItem("DJ", "Djibouti", "+253", "🇩🇯"),
        CountryRegionItem("DM", "Dominica", "+1", "🇩🇲"),
        CountryRegionItem("DO", "Dominican Republic", "+1", "🇩🇴"),
        CountryRegionItem("EC", "Ecuador", "+593", "🇪🇨"),
        CountryRegionItem("EG", "Egypt", "+20", "🇪🇬"),
        CountryRegionItem("SV", "El Salvador", "+503", "🇸🇻"),
        CountryRegionItem("EE", "Estonia", "+372", "🇪🇪"),
        CountryRegionItem("ET", "Ethiopia", "+251", "🇪🇹"),
        CountryRegionItem("FJ", "Fiji", "+679", "🇫🇯"),
        CountryRegionItem("FI", "Finland", "+358", "🇫🇮"),
        CountryRegionItem("FR", "France", "+33", "🇫🇷"),
        CountryRegionItem("GA", "Gabon", "+241", "🇬🇦"),
        CountryRegionItem("GM", "Gambia", "+220", "🇬🇲"),
        CountryRegionItem("GE", "Georgia", "+995", "🇬🇪"),
        CountryRegionItem("DE", "Germany", "+49", "🇩🇪"),
        CountryRegionItem("GH", "Ghana", "+233", "🇬🇭"),
        CountryRegionItem("GR", "Greece", "+30", "🇬🇷"),
        CountryRegionItem("GT", "Guatemala", "+502", "🇬🇹"),
        CountryRegionItem("GN", "Guinea", "+224", "🇬🇳"),
        CountryRegionItem("GY", "Guyana", "+592", "🇬🇾"),
        CountryRegionItem("HT", "Haiti", "+509", "🇭🇹"),
        CountryRegionItem("HN", "Honduras", "+504", "🇭🇳"),
        CountryRegionItem("HK", "Hong Kong", "+852", "🇭🇰"),
        CountryRegionItem("HU", "Hungary", "+36", "🇭🇺"),
        CountryRegionItem("IS", "Iceland", "+354", "🇮🇸"),
        CountryRegionItem("IN", "India", "+91", "🇮🇳"),
        CountryRegionItem("ID", "Indonesia", "+62", "🇮🇩"),
        CountryRegionItem("IR", "Iran", "+98", "🇮🇷"),
        CountryRegionItem("IQ", "Iraq", "+964", "🇮🇶"),
        CountryRegionItem("IE", "Ireland", "+353", "🇮🇪"),
        CountryRegionItem("IL", "Israel", "+972", "🇮🇱"),
        CountryRegionItem("IT", "Italy", "+39", "🇮🇹"),
        CountryRegionItem("JM", "Jamaica", "+1", "🇯🇲"),
        CountryRegionItem("JP", "Japan", "+81", "🇯🇵"),
        CountryRegionItem("JO", "Jordan", "+962", "🇯🇴"),
        CountryRegionItem("KZ", "Kazakhstan", "+7", "🇰🇿"),
        CountryRegionItem("KE", "Kenya", "+254", "🇰🇪"),
        CountryRegionItem("KW", "Kuwait", "+965", "🇰🇼"),
        CountryRegionItem("KG", "Kyrgyzstan", "+996", "🇰🇬"),
        CountryRegionItem("LA", "Laos", "+856", "🇱🇦"),
        CountryRegionItem("LV", "Latvia", "+371", "🇱🇻"),
        CountryRegionItem("LB", "Lebanon", "+961", "🇱🇧"),
        CountryRegionItem("LY", "Libya", "+218", "🇱🇾"),
        CountryRegionItem("LT", "Lithuania", "+370", "🇱🇹"),
        CountryRegionItem("LU", "Luxembourg", "+352", "🇱🇺"),
        CountryRegionItem("MO", "Macau", "+853", "🇲🇴"),
        CountryRegionItem("MG", "Madagascar", "+261", "🇲🇬"),
        CountryRegionItem("MW", "Malawi", "+265", "🇲🇼"),
        CountryRegionItem("MY", "Malaysia", "+60", "🇲🇾"),
        CountryRegionItem("MV", "Maldives", "+960", "🇲🇻"),
        CountryRegionItem("ML", "Mali", "+223", "🇲🇱"),
        CountryRegionItem("MT", "Malta", "+356", "🇲🇹"),
        CountryRegionItem("MR", "Mauritania", "+222", "🇲🇷"),
        CountryRegionItem("MU", "Mauritius", "+230", "🇲🇺"),
        CountryRegionItem("MX", "Mexico", "+52", "🇲🇽"),
        CountryRegionItem("MD", "Moldova", "+373", "🇲🇩"),
        CountryRegionItem("MC", "Monaco", "+377", "🇲🇨"),
        CountryRegionItem("MN", "Mongolia", "+976", "🇲🇳"),
        CountryRegionItem("ME", "Montenegro", "+382", "🇲🇪"),
        CountryRegionItem("MA", "Morocco", "+212", "🇲🇦"),
        CountryRegionItem("MZ", "Mozambique", "+258", "🇲🇿"),
        CountryRegionItem("MM", "Myanmar", "+95", "🇲🇲"),
        CountryRegionItem("NA", "Namibia", "+264", "🇳🇦"),
        CountryRegionItem("NP", "Nepal", "+977", "🇳🇵"),
        CountryRegionItem("NL", "Netherlands", "+31", "🇳🇱"),
        CountryRegionItem("NZ", "New Zealand", "+64", "🇳🇿"),
        CountryRegionItem("NI", "Nicaragua", "+505", "🇳🇮"),
        CountryRegionItem("NE", "Niger", "+227", "🇳🇪"),
        CountryRegionItem("NG", "Nigeria", "+234", "🇳🇬"),
        CountryRegionItem("NO", "Norway", "+47", "🇳🇴"),
        CountryRegionItem("OM", "Oman", "+968", "🇴🇲"),
        CountryRegionItem("PK", "Pakistan", "+92", "🇵🇰"),
        CountryRegionItem("PS", "Palestine", "+970", "🇵🇸"),
        CountryRegionItem("PA", "Panama", "+507", "🇵🇦"),
        CountryRegionItem("PG", "Papua New Guinea", "+675", "🇵🇬"),
        CountryRegionItem("PY", "Paraguay", "+595", "🇵🇾"),
        CountryRegionItem("PE", "Peru", "+51", "🇵🇪"),
        CountryRegionItem("PH", "Philippines", "+63", "🇵🇭"),
        CountryRegionItem("PL", "Poland", "+48", "🇵🇱"),
        CountryRegionItem("PT", "Portugal", "+351", "🇵🇹"),
        CountryRegionItem("PR", "Puerto Rico", "+1", "🇵🇷"),
        CountryRegionItem("QA", "Qatar", "+974", "🇶🇦"),
        CountryRegionItem("RO", "Romania", "+40", "🇷🇴"),
        CountryRegionItem("RU", "Russia", "+7", "🇷🇺"),
        CountryRegionItem("RW", "Rwanda", "+250", "🇷🇼"),
        CountryRegionItem("SA", "Saudi Arabia", "+966", "🇸🇦"),
        CountryRegionItem("SN", "Senegal", "+221", "🇸🇳"),
        CountryRegionItem("RS", "Serbia", "+381", "🇷🇸"),
        CountryRegionItem("SL", "Sierra Leone", "+232", "🇸🇱"),
        CountryRegionItem("SG", "Singapore", "+65", "🇸🇬"),
        CountryRegionItem("SK", "Slovakia", "+421", "🇸🇰"),
        CountryRegionItem("SI", "Slovenia", "+386", "🇸🇮"),
        CountryRegionItem("SO", "Somalia", "+252", "🇸🇴"),
        CountryRegionItem("ZA", "South Africa", "+27", "🇿🇦"),
        CountryRegionItem("KR", "South Korea", "+82", "🇰🇷"),
        CountryRegionItem("ES", "Spain", "+34", "🇪🇸"),
        CountryRegionItem("LK", "Sri Lanka", "+94", "🇱🇰"),
        CountryRegionItem("SD", "Sudan", "+249", "🇸🇩"),
        CountryRegionItem("SE", "Sweden", "+46", "🇸🇪"),
        CountryRegionItem("CH", "Switzerland", "+41", "🇨🇭"),
        CountryRegionItem("SY", "Syria", "+963", "🇸🇾"),
        CountryRegionItem("TW", "Taiwan", "+886", "🇹🇼"),
        CountryRegionItem("TJ", "Tajikistan", "+992", "🇹🇯"),
        CountryRegionItem("TZ", "Tanzania", "+255", "🇹🇿"),
        CountryRegionItem("TH", "Thailand", "+66", "🇹🇭"),
        CountryRegionItem("TG", "Togo", "+228", "🇹🇬"),
        CountryRegionItem("TT", "Trinidad and Tobago", "+1", "🇹🇹"),
        CountryRegionItem("TN", "Tunisia", "+216", "🇹🇳"),
        CountryRegionItem("TR", "Turkey", "+90", "🇹🇷"),
        CountryRegionItem("TM", "Turkmenistan", "+993", "🇹🇲"),
        CountryRegionItem("UG", "Uganda", "+256", "🇺🇬"),
        CountryRegionItem("UA", "Ukraine", "+380", "🇺🇦"),
        CountryRegionItem("AE", "United Arab Emirates", "+971", "🇦🇪"),
        CountryRegionItem("GB", "United Kingdom", "+44", "🇬🇧"),
        CountryRegionItem("US", "United States", "+1", "🇺🇸"),
        CountryRegionItem("UY", "Uruguay", "+598", "🇺🇾"),
        CountryRegionItem("UZ", "Uzbekistan", "+998", "🇺🇿"),
        CountryRegionItem("VE", "Venezuela", "+58", "🇻🇪"),
        CountryRegionItem("VN", "Vietnam", "+84", "🇻🇳"),
        CountryRegionItem("YE", "Yemen", "+967", "🇾🇪"),
        CountryRegionItem("ZM", "Zambia", "+260", "🇿🇲"),
        CountryRegionItem("ZW", "Zimbabwe", "+263", "🇿🇼")
    ).sortedBy { it.name }

    fun findByIso(iso: String): CountryRegionItem =
        allCountries.firstOrNull { it.isoCode.equals(iso, ignoreCase = true) }
            ?: commonCountries.first { it.isoCode == "PK" }
}

private sealed interface CountryListEntry {
    data class Header(val key: String, val title: String) : CountryListEntry
    data class Row(val item: CountryRegionItem, val sectionKey: String) : CountryListEntry
}

@Composable
fun CountryRegionPickerScreen(
    selectedIsoCode: String = "PK",
    onSelectCountry: (CountryRegionItem) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var searchQuery by remember { mutableStateOf("") }
    var activeIndexKey by remember { mutableStateOf("#") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val entries = remember(searchQuery) {
        val q = searchQuery.trim()
        val list = mutableListOf<CountryListEntry>()
        if (q.isEmpty()) {
            list += CountryListEntry.Header("#", "Common")
            CountryRegionCatalog.commonCountries.forEach {
                list += CountryListEntry.Row(it, "#")
            }
            val grouped = CountryRegionCatalog.allCountries.groupBy { it.name.first().uppercaseChar().toString() }
            grouped.keys.sorted().forEach { letter ->
                list += CountryListEntry.Header(letter, letter)
                grouped[letter].orEmpty().forEach { item ->
                    list += CountryListEntry.Row(item, letter)
                }
            }
        } else {
            val filtered = CountryRegionCatalog.allCountries.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.dialCode.contains(q, ignoreCase = true) ||
                    it.isoCode.contains(q, ignoreCase = true)
            }
            filtered.forEach { list += CountryListEntry.Row(it, "SEARCH") }
        }
        list
    }

    val headerIndexMap = remember(entries) {
        buildMap<String, Int> {
            entries.forEachIndexed { idx, entry ->
                if (entry is CountryListEntry.Header) put(entry.key, idx)
            }
        }
    }

    val indexRail = remember { listOf("#") + ('A'..'Z').map { it.toString() } }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("country_region_picker_screen"),
        color = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top bar: < + centered "Select country or region"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 6.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .testTag("country_picker_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = Color(0xFF1A1C26),
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    text = "Select country or region",
                    color = Color(0xFF14161F),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Pill Search Bar ("Enter country name")
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFFF3F4F7),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .height(42.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = Color(0xFF9EA2B0),
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Enter country name",
                                color = Color(0xFFA7ABB8),
                                fontSize = 14.5.sp
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Color(0xFF161822),
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(Color(0xFF8C3BF7)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("country_picker_search_input")
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear",
                                tint = Color(0xFF8E93A3),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Country List + Right A–Z Fast Index Rail
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(end = if (searchQuery.isEmpty()) 26.dp else 0.dp),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    items(
                        items = entries,
                        key = { entry ->
                            when (entry) {
                                is CountryListEntry.Header -> "hdr_${entry.key}"
                                is CountryListEntry.Row -> "row_${entry.sectionKey}_${entry.item.isoCode}"
                            }
                        }
                    ) { entry ->
                        when (entry) {
                            is CountryListEntry.Header -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFFF6F7FA))
                                        .padding(horizontal = 16.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = entry.title,
                                        color = Color(0xFF7B8090),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            is CountryListEntry.Row -> {
                                val isSelected = entry.item.isoCode.equals(selectedIsoCode, ignoreCase = true)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (isSelected) Color(0xFFF6F0FF) else Color.White)
                                        .clickable { onSelectCountry(entry.item) }
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = entry.item.flag,
                                        fontSize = 18.sp
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = entry.item.name,
                                        color = if (isSelected) Color(0xFF7E2CF8) else Color(0xFF191B24),
                                        fontSize = 15.5.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = entry.item.dialCode,
                                        color = if (isSelected) Color(0xFF7E2CF8) else Color(0xFF8C909E),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                HorizontalDivider(
                                    color = Color(0xFFF1F2F6),
                                    thickness = 0.8.dp,
                                    modifier = Modifier.padding(start = 16.dp)
                                )
                            }
                        }
                    }

                    if (entries.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No matching country found",
                                    color = Color(0xFF8C909E),
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }

                // Right-edge # A–Z Index Rail (matching Ref 18)
                if (searchQuery.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = 4.dp, top = 8.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.SpaceEvenly,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        indexRail.forEach { key ->
                            val isActive = activeIndexKey == key
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(if (isActive) Color(0xFF8B3CF8) else Color.Transparent)
                                    .clickable {
                                        activeIndexKey = key
                                        val targetIdx = headerIndexMap[key]
                                        if (targetIdx != null) {
                                            scope.launch { listState.scrollToItem(targetIdx) }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = key,
                                    color = if (isActive) Color.White else Color(0xFF7B8090),
                                    fontSize = 10.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
