package com.example

import com.example.data.CountryCatalog
import com.example.data.GiftTransaction
import com.example.data.GlobalUserSearchStore
import com.example.data.LiveRoom
import com.example.data.PublicProfile
import com.example.data.ranking.RankingAlgorithmEngine
import com.example.data.ranking.RankingCategory
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RankingAndLocationTest {

    @Test
    fun hostRanking_onlyCountsHostGiftEarningsAndPreventsDuplicates() {
        val now = Timestamp.now()
        val profiles = listOf(
            PublicProfile(userId = "host_1", lalaId = "100001", displayName = "Amina", hostVerified = true, rewardPointsTotal = 500),
            PublicProfile(userId = "host_2", lalaId = "100002", displayName = "Zara", hostVerified = true, rewardPointsTotal = 200),
            PublicProfile(userId = "viewer_1", lalaId = "100003", displayName = "RegularViewer", hostVerified = false, streamingLevel = 1, rewardPointsTotal = 99999)
        )
        // Duplicate rooms for the same host (previously caused LazyColumn key crash)
        val rooms = listOf(
            LiveRoom(id = "r1", hostUid = "host_1", hostName = "Amina", hostLalaId = "100001", status = "live"),
            LiveRoom(id = "r2", hostUid = "host_1", hostName = "Amina", hostLalaId = "100001", status = "live")
        )
        val gifts = listOf(
            GiftTransaction(id = "g1", senderUid = "viewer_1", receiverUid = "host_2", coinsSpent = 10_000, receiverRewardPoints = 7_000, createdAt = now),
            GiftTransaction(id = "g2", senderUid = "viewer_1", receiverUid = "host_1", coinsSpent = 4_000, receiverRewardPoints = 2_800, createdAt = now),
            GiftTransaction(id = "g3", senderUid = "host_1", receiverUid = "viewer_1", coinsSpent = 100_000, receiverRewardPoints = 70_000, createdAt = now)
        )

        val ranked = RankingAlgorithmEngine.computeRanking(
            category = RankingCategory.HOST,
            periodTab = "Daily",
            selectedCountry = "All",
            giftTransactions = gifts,
            rooms = rooms,
            publicProfiles = profiles
        )

        // Zero duplicate UIDs
        assertEquals(ranked.size, ranked.map { it.uid }.distinct().size)
        // Non-host viewer must NOT appear in Host Ranking
        assertFalse(ranked.any { it.uid == "viewer_1" })
        // host_2 earned 7,000 host gift points vs host_1's 2,800 -> host_2 must rank #1
        assertEquals("host_2", ranked.first().uid)
        assertEquals(7_000L, ranked.first().score)
    }

    @Test
    fun forYouRanking_prioritizesGiftsPartyActivityAndSeatedBoard() {
        val now = Timestamp.now()
        val profiles = listOf(
            PublicProfile(userId = "u_party", lalaId = "200001", displayName = "PartyHost", hostVerified = true, receivedGiftsCount = 5),
            PublicProfile(userId = "u_idle", lalaId = "200002", displayName = "IdleUser", hostVerified = false, receivedGiftsCount = 1)
        )
        val partyRoom = LiveRoom(
            id = "party_1",
            hostUid = "u_party",
            hostName = "PartyHost",
            hostLalaId = "200001",
            roomType = "audio_party",
            status = "live",
            seatCount = 8,
            viewerCount = 25
        )
        val gifts = listOf(
            GiftTransaction(id = "g1", senderUid = "fan", receiverUid = "u_party", coinsSpent = 5000, receiverRewardPoints = 3500, createdAt = now)
        )

        val ranked = RankingAlgorithmEngine.computeRanking(
            category = RankingCategory.FOR_YOU,
            periodTab = "Daily",
            selectedCountry = "All",
            giftTransactions = gifts,
            rooms = listOf(partyRoom, partyRoom.copy(id = "party_1_dup")),
            publicProfiles = profiles
        )

        assertEquals(ranked.size, ranked.map { it.uid }.distinct().size)
        assertEquals("u_party", ranked.first().uid)
        assertTrue(ranked.first().score > (ranked.getOrNull(1)?.score ?: 0L))
    }

    @Test
    fun countryCatalog_returnsSpecificLocationsAndFiltersAccurately() {
        val usLocations = CountryCatalog.locationsFor("US")
        assertTrue(usLocations.contains("California"))
        assertTrue(usLocations.contains("Texas"))
        assertTrue(usLocations.contains("New York"))

        val pkLocations = CountryCatalog.locationsFor("Pakistan")
        assertTrue(pkLocations.contains("Lahore"))
        assertTrue(pkLocations.contains("Karachi"))
        assertTrue(pkLocations.contains("Punjab"))

        // Fallback works for any country in the full catalog
        val fallbackLocations = CountryCatalog.locationsFor("IS")
        assertTrue(fallbackLocations.isNotEmpty())

        assertTrue(
            CountryCatalog.matchesLocationFilter(
                roomCountry = "United States",
                roomTitle = "Late Night California Music Party",
                roomDescription = "Live singing from Los Angeles",
                selectedCountry = "US",
                selectedLocation = "California"
            )
        )
        assertFalse(
            CountryCatalog.matchesLocationFilter(
                roomCountry = "Pakistan",
                roomTitle = "Lahore Live Chat",
                roomDescription = "Punjab music room",
                selectedCountry = "US",
                selectedLocation = "Texas"
            )
        )
    }

    @Test
    fun globalSearchSuggestions_buildsUniqueMatchesFromHistoryAndProfiles() {
        val profiles = listOf(
            PublicProfile(userId = "u1", lalaId = "5751172", displayName = "Zara Queen"),
            PublicProfile(userId = "u2", lalaId = "5759988", displayName = "Zainab Live")
        )
        val suggestions = GlobalUserSearchStore.buildSuggestions(
            rawQuery = "za",
            recentSearches = listOf("Zara", "Pakistan"),
            localProfiles = profiles
        )
        assertTrue(suggestions.contains("Zara"))
        assertTrue(suggestions.contains("Zara Queen"))
        assertTrue(suggestions.contains("Zainab Live"))
        assertEquals(suggestions.size, suggestions.distinct().size)
    }
}
