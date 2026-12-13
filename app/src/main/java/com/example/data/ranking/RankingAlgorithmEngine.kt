package com.example.data.ranking

import com.example.data.CountryCatalog
import com.example.data.GiftTransaction
import com.example.data.LiveRoom
import com.example.data.PublicProfile
import com.example.data.live.LiveRoomLifecycleEngine

data class RankedEntry(
    val uid: String,
    val name: String,
    val lalaId: String,
    val avatarUri: String? = null,
    val countryCodeOrName: String = "",
    val score: Long = 0L,
    val subtitle: String = "",
    val scoreUnit: String = "Pts",
    val seatedCount: Int = 0,
    val activeParty: Boolean = false
)

enum class RankingCategory(val label: String) {
    FOR_YOU("For You"),
    HOST("Host"),
    GIFT("Gift"),
    WEALTH("Wealth"),
    AGENCY("Agency"),
    COUNTRY("Country")
}

/**
 * Pure, crash-safe, deduplicated ranking engine for LALA LIVE.
 * - Host Ranking: strictly reflects eligible host gift earnings / withdrawal points received by hosts.
 * - For You Ranking: prioritizes higher received gifts + active party room activity + users seated on board.
 * - All lists are strictly deduplicated by unique [RankedEntry.uid] to guarantee zero duplicate items
 *   and zero Compose LazyColumn duplicate-key crashes.
 */
object RankingAlgorithmEngine {

    private fun safeCreatedAtMillis(tx: GiftTransaction): Long? {
        return runCatching { tx.createdAt?.toDate()?.time }.getOrNull()
    }

    fun filterTransactionsByPeriod(
        giftTransactions: List<GiftTransaction>,
        periodTab: String,
        nowMs: Long
    ): List<GiftTransaction> {
        val windowMs = when (periodTab) {
            "Daily" -> 24L * 60L * 60L * 1000L
            "Weekly" -> 7L * 24L * 60L * 60L * 1000L
            else -> 30L * 24L * 60L * 60L * 1000L
        }
        val cutoff = nowMs - windowMs
        return giftTransactions.filter { tx ->
            tx.coinsSpent > 0 && (safeCreatedAtMillis(tx)?.let { it >= cutoff } ?: true)
        }
    }

    /**
     * Host Ranking: strictly calculated from eligible host gift earnings / withdrawal points received
     * by hosts (no unrelated viewer or non-gift activity mixed in), deduplicated by host UID.
     */
    fun computeHostRanking(
        validGiftTxs: List<GiftTransaction>,
        rooms: List<LiveRoom>,
        publicProfiles: List<PublicProfile>,
        selectedCountry: String
    ): List<RankedEntry> {
        val profileMap = publicProfiles.filter { it.userId.isNotBlank() }.associateBy { it.userId }
        val activeHostUids = rooms.mapNotNull { it.hostUid.takeIf(String::isNotBlank) }.toSet()
        val roomByHost = rooms
            .filter { it.hostUid.isNotBlank() }
            .groupBy { it.hostUid }
            .mapValues { (_, list) -> list.maxByOrNull { it.pointsEarned }!! }

        // Strict eligible gift earnings per receiver host UID
        val earningsByHost = linkedMapOf<String, Long>()
        val giftCountByHost = linkedMapOf<String, Int>()
        val nameFallbackByHost = linkedMapOf<String, String>()

        validGiftTxs.forEach { tx ->
            val hostUid = tx.receiverUid.trim()
            if (hostUid.isBlank()) return@forEach
            val prof = profileMap[hostUid]
            val isEligibleHost = (prof?.hostVerified == true) ||
                (hostUid in activeHostUids) ||
                ((prof?.streamingLevel ?: 0) > 1) ||
                (!prof?.agencyUid.isNullOrBlank())
            if (!isEligibleHost) return@forEach

            val hostGiftPoints = if (tx.receiverRewardPoints > 0) {
                tx.receiverRewardPoints.toLong()
            } else {
                ((tx.coinsSpent.toLong() * 70L) / 100L).coerceAtLeast(1L)
            }
            earningsByHost[hostUid] = (earningsByHost[hostUid] ?: 0L) + hostGiftPoints
            giftCountByHost[hostUid] = (giftCountByHost[hostUid] ?: 0) + 1
            if (tx.receiverName.isNotBlank()) {
                nameFallbackByHost[hostUid] = tx.receiverName
            }
        }

        // Include active verified hosts with recorded room gift points (if no tx doc yet in window)
        roomByHost.forEach { (hostUid, room) ->
            if (room.pointsEarned > 0 && hostUid !in earningsByHost) {
                earningsByHost[hostUid] = room.pointsEarned.toLong()
            }
        }

        return earningsByHost.entries
            .mapNotNull { (hostUid, totalHostPoints) ->
                if (totalHostPoints <= 0L) return@mapNotNull null
                val prof = profileMap[hostUid]
                val room = roomByHost[hostUid]
                val country = prof?.countryCode?.ifBlank { prof.countryName.orEmpty() }
                    ?.ifBlank { room?.hostCountry.orEmpty() }
                    ?: room?.hostCountry.orEmpty()
                if (!CountryCatalog.matchesFilter(country, selectedCountry)) return@mapNotNull null

                val txCount = giftCountByHost[hostUid] ?: 0
                val displayName = prof?.displayName?.ifBlank { null }
                    ?: room?.hostName?.ifBlank { null }
                    ?: nameFallbackByHost[hostUid]
                    ?: "Verified Host"
                RankedEntry(
                    uid = hostUid,
                    name = displayName,
                    lalaId = prof?.lalaId?.ifBlank { room?.hostLalaId.orEmpty() } ?: hostUid.take(7),
                    avatarUri = prof?.avatarUri ?: room?.coverUri,
                    countryCodeOrName = country,
                    score = totalHostPoints,
                    subtitle = if (txCount > 0) "$txCount verified gifts received" else "Eligible host gift earnings",
                    scoreUnit = "Gems"
                )
            }
            .distinctBy { it.uid }
            .sortedWith(compareByDescending<RankedEntry> { it.score }.thenBy { it.uid })
    }

    /**
     * For You Ranking: consistent algorithm prioritizing:
     * 1) Higher received gift activity
     * 2) Active party room / live room activity
     * 3) Number of people currently seated on the host's party board / viewers
     * Strictly deduplicated by user UID so no duplicate records ever appear.
     */
    fun computeForYouRanking(
        validGiftTxs: List<GiftTransaction>,
        rooms: List<LiveRoom>,
        publicProfiles: List<PublicProfile>,
        selectedCountry: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<RankedEntry> {
        val profileMap = publicProfiles.filter { it.userId.isNotBlank() }.associateBy { it.userId }
        val activeFreshRooms = rooms
            .filter { it.hostUid.isNotBlank() && LiveRoomLifecycleEngine.isRoomActiveAndFresh(it, nowMs) }
            .groupBy { it.hostUid }
            .mapValues { (_, list) ->
                list.maxByOrNull { it.viewerCount + it.pointsEarned }!!
            }

        val receivedGiftCoinsByUid = validGiftTxs
            .filter { it.receiverUid.isNotBlank() }
            .groupBy { it.receiverUid }
            .mapValues { (_, txs) -> txs.sumOf { it.coinsSpent.toLong() } }

        val candidateUids = linkedSetOf<String>()
        candidateUids.addAll(activeFreshRooms.keys)
        candidateUids.addAll(receivedGiftCoinsByUid.keys)
        publicProfiles
            .filter { it.userId.isNotBlank() && (it.receivedGiftsCount > 0 || it.rewardPointsTotal > 0L) }
            .forEach { candidateUids.add(it.userId) }

        return candidateUids.mapNotNull { uid ->
            val prof = profileMap[uid]
            val room = activeFreshRooms[uid]
            val country = room?.hostCountry?.ifBlank { null }
                ?: prof?.countryCode?.ifBlank { prof.countryName.orEmpty() }
                ?: ""
            if (!CountryCatalog.matchesFilter(country, selectedCountry)) return@mapNotNull null

            val receivedGiftCoins = receivedGiftCoinsByUid[uid] ?: 0L
            val isPartyRoom = room != null && room.roomType.equals("audio_party", ignoreCase = true)
            // Estimate occupied seats on board: bounded by seatCount & viewerCount (host + seated guests)
            val occupiedSeats = if (room != null) {
                val maxSeats = room.seatCount.coerceIn(1, 16)
                val derivedSeats = if (isPartyRoom) {
                    room.viewerCount.coerceIn(1, maxSeats)
                } else {
                    (room.micRequests.size + 1).coerceIn(1, maxSeats)
                }
                derivedSeats
            } else 0

            val giftActivityScore = receivedGiftCoins * 2L + ((prof?.receivedGiftsCount ?: 0).toLong() * 50L)
            val partyActivityScore = when {
                isPartyRoom -> 1_800L + (room?.pointsEarned?.toLong() ?: 0L)
                room != null -> 950L + (room.pointsEarned.toLong())
                else -> 0L
            }
            val boardSeatsScore = (occupiedSeats.toLong() * 650L) + ((room?.viewerCount ?: 0).toLong() * 30L)
            val totalScore = giftActivityScore + partyActivityScore + boardSeatsScore

            if (totalScore <= 0L) return@mapNotNull null

            val statusParts = buildList {
                if (isPartyRoom) add("Party Live • $occupiedSeats seated")
                else if (room != null) add("Live • ${room.viewerCount} watching")
                if (receivedGiftCoins > 0L) add("${formatCompact(receivedGiftCoins)} gifts")
                if (isEmpty()) add("Trending Creator")
            }

            RankedEntry(
                uid = uid,
                name = prof?.displayName?.ifBlank { null } ?: room?.hostName?.ifBlank { null } ?: "Creator",
                lalaId = prof?.lalaId?.ifBlank { room?.hostLalaId.orEmpty() } ?: uid.take(7),
                avatarUri = prof?.avatarUri ?: room?.coverUri,
                countryCodeOrName = country,
                score = totalScore,
                subtitle = statusParts.joinToString(" · "),
                scoreUnit = "Score",
                seatedCount = occupiedSeats,
                activeParty = isPartyRoom
            )
        }
            .distinctBy { it.uid }
            .sortedWith(compareByDescending<RankedEntry> { it.score }.thenBy { it.uid })
    }

    fun computeRanking(
        category: RankingCategory,
        periodTab: String,
        selectedCountry: String,
        giftTransactions: List<GiftTransaction>,
        rooms: List<LiveRoom>,
        publicProfiles: List<PublicProfile>,
        nowMs: Long = System.currentTimeMillis()
    ): List<RankedEntry> {
        val validGiftTxs = filterTransactionsByPeriod(giftTransactions, periodTab, nowMs)
        val profileMap = publicProfiles.filter { it.userId.isNotBlank() }.associateBy { it.userId }

        return when (category) {
            RankingCategory.FOR_YOU -> computeForYouRanking(
                validGiftTxs = validGiftTxs,
                rooms = rooms,
                publicProfiles = publicProfiles,
                selectedCountry = selectedCountry,
                nowMs = nowMs
            )

            RankingCategory.HOST -> computeHostRanking(
                validGiftTxs = validGiftTxs,
                rooms = rooms,
                publicProfiles = publicProfiles,
                selectedCountry = selectedCountry
            )

            RankingCategory.GIFT, RankingCategory.WEALTH -> {
                val fromLedger = validGiftTxs
                    .filter { it.senderUid.isNotBlank() }
                    .groupBy { it.senderUid }
                    .mapNotNull { (uid, txs) ->
                        val totalCoins = txs.sumOf { it.coinsSpent.toLong() }
                        if (totalCoins <= 0L) return@mapNotNull null
                        val prof = profileMap[uid]
                        val country = prof?.countryCode?.ifBlank { prof.countryName.orEmpty() } ?: ""
                        if (!CountryCatalog.matchesFilter(country, selectedCountry)) return@mapNotNull null
                        RankedEntry(
                            uid = uid,
                            name = prof?.displayName?.ifBlank { null }
                                ?: txs.first().senderName.ifBlank { "Supporter" },
                            lalaId = prof?.lalaId?.ifBlank { uid.take(7) } ?: uid.take(7),
                            avatarUri = prof?.avatarUri,
                            countryCodeOrName = country,
                            score = totalCoins,
                            subtitle = "${txs.size} verified gifts • Wealth Supporter",
                            scoreUnit = "Coins"
                        )
                    }

                val combined = if (fromLedger.isNotEmpty()) fromLedger else {
                    publicProfiles
                        .filter {
                            it.userId.isNotBlank() &&
                                it.totalGiftedCoins > 0L &&
                                CountryCatalog.matchesFilter(it.countryCode.ifBlank { it.countryName.orEmpty() }, selectedCountry)
                        }
                        .map { p ->
                            RankedEntry(
                                uid = p.userId,
                                name = p.displayName.ifBlank { "Supporter" },
                                lalaId = p.lalaId.ifBlank { p.userId.take(7) },
                                avatarUri = p.avatarUri,
                                countryCodeOrName = p.countryCode.ifBlank { p.countryName.orEmpty() },
                                score = p.totalGiftedCoins,
                                subtitle = "Lv.${p.userLevel} Wealth Supporter",
                                scoreUnit = "Coins"
                            )
                        }
                }
                combined.distinctBy { it.uid }.sortedByDescending { it.score }
            }

            RankingCategory.AGENCY -> {
                val byAgency = linkedMapOf<String, MutableList<PublicProfile>>()
                publicProfiles.filter { !it.agencyUid.isNullOrBlank() || !it.agencyName.isNullOrBlank() }
                    .forEach { p ->
                        val key = p.agencyUid?.takeIf { it.isNotBlank() } ?: p.agencyName.orEmpty()
                        byAgency.getOrPut(key) { mutableListOf() }.add(p)
                    }

                val fromProfiles = byAgency.mapNotNull { (agKey, members) ->
                    val lead = members.first()
                    val country = lead.countryCode.ifBlank { lead.countryName.orEmpty() }
                    if (!CountryCatalog.matchesFilter(country, selectedCountry)) return@mapNotNull null
                    val score = members.sumOf { it.rewardPointsTotal.toLong().coerceAtLeast(0L) }
                    RankedEntry(
                        uid = "ag_$agKey",
                        name = lead.agencyName?.ifBlank { "Official Agency" } ?: "Official Agency",
                        lalaId = lead.agencyCode?.ifBlank { agKey.take(6).uppercase() } ?: agKey.take(6).uppercase(),
                        countryCodeOrName = country,
                        score = score,
                        subtitle = "${members.size} agency hosts",
                        scoreUnit = "Gems"
                    )
                }

                val fallback = if (fromProfiles.isNotEmpty()) fromProfiles else {
                    rooms
                        .filter { CountryCatalog.matchesFilter(it.hostCountry, selectedCountry) }
                        .groupBy { it.hostCountry.ifBlank { "Global" } }
                        .map { (region, rList) ->
                            RankedEntry(
                                uid = "ag_region_${region.lowercase()}",
                                name = "$region Official Agency Hub",
                                lalaId = region.take(4).uppercase(),
                                countryCodeOrName = region,
                                score = rList.sumOf { it.pointsEarned.toLong() },
                                subtitle = "${rList.distinctBy { it.hostUid }.size} active hosts",
                                scoreUnit = "Pts"
                            )
                        }
                }
                fallback.distinctBy { it.uid }.sortedByDescending { it.score }
            }

            RankingCategory.COUNTRY -> {
                val byCountry = validGiftTxs.groupBy { tx ->
                    val hostProf = profileMap[tx.receiverUid]
                    val senderProf = profileMap[tx.senderUid]
                    val rawCountry = hostProf?.countryCode?.ifBlank { hostProf.countryName.orEmpty() }
                        ?.ifBlank { senderProf?.countryCode?.ifBlank { senderProf.countryName.orEmpty() }.orEmpty() }
                    CountryCatalog.findByCodeOrName(rawCountry)?.isoCode ?: "GLOBAL"
                }

                val fromTxs = byCountry.mapNotNull { (iso, txs) ->
                    if (!CountryCatalog.matchesFilter(iso, selectedCountry)) return@mapNotNull null
                    val info = CountryCatalog.findByCodeOrName(iso)
                    val totalCoins = txs.sumOf { it.coinsSpent.toLong() }
                    val totalDiamonds = txs.sumOf {
                        if (it.receiverRewardPoints > 0) it.receiverRewardPoints.toLong()
                        else (it.coinsSpent.toLong() * 70L) / 100L
                    }
                    val activeHosts = txs.mapNotNull { it.receiverUid.takeIf(String::isNotBlank) }.distinct().size
                    val topReceiver = txs.groupBy { it.receiverName.ifBlank { profileMap[it.receiverUid]?.displayName.orEmpty() } }
                        .filterKeys { it.isNotBlank() }
                        .maxByOrNull { (_, list) -> list.sumOf { it.coinsSpent.toLong() } }
                        ?.key
                    val detailParts = buildList {
                        add("${txs.size} gifts")
                        add("${formatCompact(totalDiamonds)} Gems")
                        if (activeHosts > 0) add("$activeHosts hosts")
                        if (!topReceiver.isNullOrBlank()) add("Top: $topReceiver")
                    }
                    RankedEntry(
                        uid = "country_$iso",
                        name = "${info?.flag ?: "🌍"} ${info?.name ?: "Global"}",
                        lalaId = iso,
                        countryCodeOrName = iso,
                        score = totalCoins,
                        subtitle = detailParts.joinToString(" • "),
                        scoreUnit = "Coins"
                    )
                }

                val resolved = if (fromTxs.isNotEmpty()) fromTxs else {
                    publicProfiles
                        .filter { it.totalGiftedCoins > 0L || it.rewardPointsTotal > 0L }
                        .groupBy { p ->
                            CountryCatalog.findByCodeOrName(p.countryCode.ifBlank { p.countryName.orEmpty() })?.isoCode ?: "GLOBAL"
                        }
                        .mapNotNull { (iso, members) ->
                            if (!CountryCatalog.matchesFilter(iso, selectedCountry)) return@mapNotNull null
                            val info = CountryCatalog.findByCodeOrName(iso)
                            val totalCoins = members.sumOf { it.totalGiftedCoins.coerceAtLeast(0L) }
                            val totalDiamonds = members.sumOf { it.rewardPointsTotal.toLong().coerceAtLeast(0L) }
                            val score = maxOf(totalCoins, totalDiamonds)
                            if (score <= 0L) return@mapNotNull null
                            val topCreator = members.maxByOrNull { it.totalGiftedCoins + it.rewardPointsTotal }?.displayName.orEmpty()
                            RankedEntry(
                                uid = "country_$iso",
                                name = "${info?.flag ?: "🌍"} ${info?.name ?: "Global"}",
                                lalaId = iso,
                                countryCodeOrName = iso,
                                score = score,
                                subtitle = "${members.size} contributors • ${formatCompact(totalDiamonds)} Gems" +
                                    if (topCreator.isNotBlank()) " • Top: $topCreator" else "",
                                scoreUnit = if (totalCoins > 0L) "Coins" else "Gems"
                            )
                        }
                }
                resolved.distinctBy { it.uid }.sortedByDescending { it.score }
            }
        }
    }

    private fun formatCompact(n: Long): String = when {
        n >= 1_000_000L -> String.format(java.util.Locale.US, "%.1fM", n / 1_000_000.0)
        n >= 1_000L -> String.format(java.util.Locale.US, "%.1fK", n / 1_000.0)
        else -> n.toString()
    }
}
