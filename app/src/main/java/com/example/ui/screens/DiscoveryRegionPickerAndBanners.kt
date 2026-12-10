package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CountryCatalog
import com.example.data.LiveRoom
import com.example.data.PromoBanner
import com.example.ui.components.LalaAsyncImage
import com.example.ui.theme.LocalLalaBrand
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Regional flag clusters matching LALA LIVE discovery design.
 * Selecting a cluster shows all live hosts & party rooms from any country in that cluster.
 */
data class RegionFlagCluster(
    val id: String,
    val label: String,
    val isoCodes: List<String>,
    val flags: List<String>
)

sealed interface DiscoveryRegionFilter {
    data object All : DiscoveryRegionFilter
    data class Cluster(val cluster: RegionFlagCluster) : DiscoveryRegionFilter
    data class SingleCountry(val country: CountryRegionItem) : DiscoveryRegionFilter

    fun matchesRoom(room: LiveRoom): Boolean = when (this) {
        All -> true
        is Cluster -> cluster.isoCodes.any { iso ->
            CountryCatalog.matchesFilter(room.hostCountry, iso)
        }
        is SingleCountry -> CountryCatalog.matchesFilter(room.hostCountry, country.isoCode) ||
            CountryCatalog.matchesFilter(room.hostCountry, country.name)
    }

    fun storageKey(): String = when (this) {
        All -> "ALL"
        is Cluster -> "CLUSTER:${cluster.id}"
        is SingleCountry -> country.name
    }
}

object DiscoveryRegionCatalog {
    val clusters: List<RegionFlagCluster> = listOf(
        RegionFlagCluster(
            id = "south_asia",
            label = "South Asia",
            isoCodes = listOf("IN", "BD", "NP", "PK"),
            flags = listOf("🇮🇳", "🇧🇩", "🇳🇵", "🇵🇰")
        ),
        RegionFlagCluster(
            id = "global_en",
            label = "US • PH • UK",
            isoCodes = listOf("US", "PH", "GB"),
            flags = listOf("🇺🇸", "🇵🇭", "🇬🇧")
        ),
        RegionFlagCluster(
            id = "africa_europe",
            label = "Africa & Europe",
            isoCodes = listOf("NG", "GH", "DE", "FR"),
            flags = listOf("🇳🇬", "🇬🇭", "🇩🇪", "🇫🇷")
        ),
        RegionFlagCluster(
            id = "latam",
            label = "Latin America",
            isoCodes = listOf("CO", "AR", "VE", "BR"),
            flags = listOf("🇨🇴", "🇦🇷", "🇻🇪", "🇧🇷")
        ),
        RegionFlagCluster(
            id = "mena",
            label = "Middle East & North Africa",
            isoCodes = listOf("EG", "TN", "JO", "AE", "SY"),
            flags = listOf("🇪🇬", "🇹🇳", "🇯🇴", "🇦🇪", "🇸🇾")
        ),
        RegionFlagCluster(
            id = "east_se_asia",
            label = "East & SE Asia",
            isoCodes = listOf("TW", "MY", "VN"),
            flags = listOf("🇹🇼", "🇲🇾", "🇻🇳")
        ),
        RegionFlagCluster(
            id = "mekong",
            label = "Laos & Thailand",
            isoCodes = listOf("LA", "TH"),
            flags = listOf("🇱🇦", "🇹🇭")
        ),
        RegionFlagCluster(
            id = "eurasia",
            label = "Eurasia",
            isoCodes = listOf("BY", "AM", "KZ"),
            flags = listOf("🇧🇾", "🇦🇲", "🇰🇿")
        )
    )

    val hotCountries: List<CountryRegionItem> = listOf(
        CountryRegionItem("BR", "Brazil", "+55", "🇧🇷"),
        CountryRegionItem("SA", "Saudi Arabia", "+966", "🇸🇦"),
        CountryRegionItem("US", "United States", "+1", "🇺🇸"),
        CountryRegionItem("PH", "Philippines", "+63", "🇵🇭"),
        CountryRegionItem("NG", "Nigeria", "+234", "🇳🇬"),
        CountryRegionItem("EG", "Egypt", "+20", "🇪🇬"),
        CountryRegionItem("PK", "Pakistan", "+92", "🇵🇰"),
        CountryRegionItem("IN", "India", "+91", "🇮🇳")
    )

    fun fromStoredKey(key: String?): DiscoveryRegionFilter {
        val raw = key?.trim().orEmpty()
        if (raw.isBlank() || raw.equals("ALL", true) || raw.equals("Popular", true)) {
            return DiscoveryRegionFilter.All
        }
        if (raw.startsWith("CLUSTER:")) {
            val id = raw.removePrefix("CLUSTER:")
            clusters.firstOrNull { it.id == id }?.let { return DiscoveryRegionFilter.Cluster(it) }
        }
        val match = CountryRegionCatalog.allCountries.firstOrNull {
            it.isoCode.equals(raw, true) || it.name.equals(raw, true)
        }
        return if (match != null) DiscoveryRegionFilter.SingleCountry(match) else DiscoveryRegionFilter.All
    }
}

private sealed interface RegionDropdownRow {
    data object HotSection : RegionDropdownRow
    data class LetterSection(val letter: String, val countries: List<CountryRegionItem>) : RegionDropdownRow
}

/**
 * Clean, smooth full-world Country & Regional Flag Cluster picker sheet matching LALA LIVE design:
 * - Pill search box ("Enter country name")
 * - HOT section: 8 multi-flag regional cluster pills + 8 hot individual country pills
 * - A–Z alphabetical country pills grid + right-edge # A–Z quick-jump rail
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DiscoveryCountryPickerSheet(
    currentFilter: DiscoveryRegionFilter,
    onSelectFilter: (DiscoveryRegionFilter) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var activeLetter by remember { mutableStateOf("#") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val groupedAlpha = remember(searchQuery) {
        val q = searchQuery.trim()
        val filtered = if (q.isEmpty()) {
            CountryRegionCatalog.allCountries
        } else {
            CountryRegionCatalog.allCountries.filter {
                it.name.contains(q, ignoreCase = true) ||
                    it.isoCode.contains(q, ignoreCase = true)
            }
        }
        filtered
            .groupBy { it.name.first().uppercaseChar().toString() }
            .toSortedMap()
            .map { (letter, list) -> RegionDropdownRow.LetterSection(letter, list) }
    }

    val rows = remember(searchQuery, groupedAlpha) {
        buildList<RegionDropdownRow> {
            if (searchQuery.isBlank()) {
                add(RegionDropdownRow.HotSection)
            }
            addAll(groupedAlpha)
        }
    }

    val letterIndexMap = remember(rows) {
        buildMap<String, Int> {
            put("#", 0)
            rows.forEachIndexed { idx, row ->
                if (row is RegionDropdownRow.LetterSection) {
                    put(row.letter, idx)
                }
            }
        }
    }

    val indexLetters = remember { listOf("#") + ('A'..'Z').map { it.toString() } }
    val brand = LocalLalaBrand.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = brand.cardSurface,
        contentColor = brand.inkPrimary,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp, max = 640.dp)
                .navigationBarsPadding()
                .padding(top = 12.dp)
                .testTag("discovery_country_picker_sheet")
        ) {
            // Subtle drag pill + header row
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(brand.cardBorder)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Search bar ("Enter country name") + All / Popular reset pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = brand.subtleSurface,
                    border = BorderStroke(0.8.dp, brand.cardBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search country",
                            tint = brand.inkMuted,
                            modifier = Modifier.size(19.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Enter country name",
                                    color = brand.inkMuted,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = brand.inkPrimary,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                cursorBrush = SolidColor(brand.accentPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("country_dropdown_search_input")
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
                                    tint = brand.inkMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                if (currentFilter !is DiscoveryRegionFilter.All) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = brand.accentPillBg,
                        border = BorderStroke(1.dp, brand.accentPrimary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .clickable {
                                onSelectFilter(DiscoveryRegionFilter.All)
                                onDismiss()
                            }
                            .testTag("country_picker_reset_all")
                    ) {
                        Text(
                            text = "All",
                            color = brand.accentPillText,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 16.dp, end = if (searchQuery.isBlank()) 28.dp else 16.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(
                        items = rows,
                        key = { row ->
                            when (row) {
                                RegionDropdownRow.HotSection -> "hot_section"
                                is RegionDropdownRow.LetterSection -> "letter_${row.letter}"
                            }
                        }
                    ) { row ->
                        when (row) {
                            RegionDropdownRow.HotSection -> {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = Color(0xFFFF6B2B),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "HOT",
                                            color = brand.inkPrimary,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold)
                                        )
                                    }

                                    // 8 Regional Flag Cluster Pills
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        DiscoveryRegionCatalog.clusters.forEach { cluster ->
                                            val isSelected = currentFilter is DiscoveryRegionFilter.Cluster &&
                                                currentFilter.cluster.id == cluster.id
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (isSelected) brand.accentPillBg else brand.subtleSurface,
                                                border = if (isSelected) BorderStroke(1.2.dp, brand.accentPrimary) else BorderStroke(0.7.dp, brand.cardBorder),
                                                modifier = Modifier
                                                    .clickable {
                                                        onSelectFilter(DiscoveryRegionFilter.Cluster(cluster))
                                                        onDismiss()
                                                    }
                                                    .testTag("hot_cluster_${cluster.id}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    cluster.flags.forEach { flag ->
                                                        Text(text = flag, fontSize = 16.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // 8 Hot Individual Country Pills
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        DiscoveryRegionCatalog.hotCountries.forEach { country ->
                                            val isSelected = currentFilter is DiscoveryRegionFilter.SingleCountry &&
                                                currentFilter.country.isoCode.equals(country.isoCode, true)
                                            CountryPillItem(
                                                country = country,
                                                selected = isSelected,
                                                onClick = {
                                                    onSelectFilter(DiscoveryRegionFilter.SingleCountry(country))
                                                    onDismiss()
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            is RegionDropdownRow.LetterSection -> {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = row.letter,
                                        color = brand.inkPrimary,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold)
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        row.countries.forEach { country ->
                                            val isSelected = currentFilter is DiscoveryRegionFilter.SingleCountry &&
                                                currentFilter.country.isoCode.equals(country.isoCode, true)
                                            CountryPillItem(
                                                country = country,
                                                selected = isSelected,
                                                onClick = {
                                                    onSelectFilter(DiscoveryRegionFilter.SingleCountry(country))
                                                    onDismiss()
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (rows.isEmpty()) {
                        item {
                            Text(
                                text = "No matching country found",
                                color = brand.inkMuted,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Right-edge # A–Z Index Rail
                if (searchQuery.isBlank()) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .padding(end = 4.dp, top = 4.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.SpaceEvenly,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        indexLetters.forEach { letter ->
                            val isActive = activeLetter == letter
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(if (isActive) brand.accentPrimary else Color.Transparent)
                                    .clickable {
                                        activeLetter = letter
                                        letterIndexMap[letter]?.let { idx ->
                                            scope.launch { listState.scrollToItem(idx) }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = letter,
                                    color = if (isActive) Color.White else brand.inkMuted,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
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

@Composable
private fun CountryPillItem(
    country: CountryRegionItem,
    selected: Boolean,
    onClick: () -> Unit
) {
    val brand = LocalLalaBrand.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) brand.accentPillBg else brand.subtleSurface,
        border = if (selected) BorderStroke(1.2.dp, brand.accentPrimary) else BorderStroke(0.7.dp, brand.cardBorder),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("country_pill_${country.isoCode.lowercase()}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = country.flag, fontSize = 15.5.sp)
            Text(
                text = country.name,
                color = if (selected) brand.accentPillText else brand.inkPrimary,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Reusable Regional Flag Cluster chip for horizontal filter bars in Live & Party screens.
 */
@Composable
fun RegionFlagClusterChip(
    cluster: RegionFlagCluster,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val brand = LocalLalaBrand.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) brand.accentPillBg else brand.subtleSurface,
        border = if (selected) {
            BorderStroke(1.1.dp, brand.accentPrimary.copy(alpha = 0.7f))
        } else {
            BorderStroke(0.8.dp, brand.cardBorder)
        },
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag("region_cluster_chip_${cluster.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            cluster.flags.forEach { flag ->
                Text(text = flag, fontSize = 15.5.sp)
            }
        }
    }
}

/**
 * CEO-managed Multi-Poster Carousel Banner:
 * Displays EVERY active poster uploaded from the CEO/Admin panel for this placement
 * (auto-advancing swipeable HorizontalPager with smooth dots), or falls back to the HD default banner.
 */
@Composable
fun CeoMultiPosterBannerCarousel(
    banners: List<PromoBanner>,
    fallbackDrawableRes: Int,
    fallbackTitle: String,
    fallbackBadge: String,
    fallbackBgColor: Color,
    onBannerClick: (PromoBanner) -> Unit,
    onFallbackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (banners.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = fallbackBgColor,
            shadowElevation = 2.dp,
            modifier = modifier
                .fillMaxWidth()
                .height(70.dp)
                .clickable(onClick = onFallbackClick)
                .testTag("ceo_poster_fallback_banner")
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    painter = painterResource(id = fallbackDrawableRes),
                    contentDescription = fallbackTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0.0f to Color.Transparent,
                                0.22f to Color(0x6614082E),
                                0.78f to Color(0x6614082E),
                                1.0f to Color.Transparent
                            )
                        )
                )
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = fallbackTitle,
                        style = TextStyle(
                            color = Color(0xFFFFF2A6),
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Black,
                            fontStyle = FontStyle.Italic,
                            shadow = Shadow(
                                color = Color(0xE6180036),
                                offset = Offset(0f, 2f),
                                blurRadius = 6f
                            )
                        )
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0xFFFFD147)
                    ) {
                        Text(
                            text = fallbackBadge,
                            color = Color(0xFF421C00),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
        return
    }

    val pagerState = rememberPagerState(pageCount = { banners.size })
    LaunchedEffect(banners.size) {
        if (banners.size > 1) {
            while (true) {
                delay(4200L)
                val next = (pagerState.currentPage + 1) % banners.size
                pagerState.animateScrollToPage(next)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(74.dp)
            .clip(RoundedCornerShape(14.dp))
            .testTag("ceo_poster_carousel")
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val banner = banners[page]
            val remoteUrl = banner.mediaUrl?.takeIf { it.isNotBlank() } ?: banner.thumbnailUrl
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF5B1AE8), Color(0xFFDB2777), Color(0xFFF59E0B))
                        )
                    )
                    .clickable { onBannerClick(banner) }
            ) {
                if (!remoteUrl.isNullOrBlank()) {
                    LalaAsyncImage(
                        model = remoteUrl,
                        contentDescription = banner.title.ifBlank { "LALA LIVE Event" },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = banner.title.ifBlank { "LALA LIVE Official Event" },
                            color = Color(0xFFFFF4B8),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (banner.subtitle.isNotBlank()) {
                            Text(
                                text = banner.subtitle,
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (banners.size > 1) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(banners.size) { idx ->
                    val active = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .width(if (active) 12.dp else 5.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(if (active) Color.White else Color.White.copy(alpha = 0.5f))
                    )
                }
            }
        }
    }
}
