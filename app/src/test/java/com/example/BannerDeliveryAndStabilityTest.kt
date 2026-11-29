package com.example

import com.example.core.ClientRateThrottle
import com.example.core.ScalableMemoryCache
import com.example.data.PromoBanner
import com.example.data.banner.BannerAudienceContext
import com.example.data.banner.BannerClickDestination
import com.example.data.banner.BannerDeliveryEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BannerDeliveryAndStabilityTest {

    private val nowNov2026 = 1795824000000L // 2026-11-28T00:00:00Z

    private fun sampleBanner(
        id: String,
        placement: String = "all",
        placements: List<String> = emptyList(),
        active: Boolean = true,
        published: Boolean = true,
        priority: Int = 50,
        startDate: String = "2026-11-01",
        endDate: String = "2026-12-31",
        targetAudience: String = "all",
        actionTarget: String = "ranking"
    ) = PromoBanner(
        id = id,
        title = "Banner $id",
        subtitle = "Subtitle $id",
        description = "Description $id",
        placement = placement,
        placements = placements,
        actionTarget = actionTarget,
        startDate = startDate,
        endDate = endDate,
        active = active,
        published = published,
        priority = priority,
        targetAudience = targetAudience
    )

    @Test
    fun globalAndMultiPlacementFilteringRespectsPriorityAndSchedule() {
        val banners = listOf(
            sampleBanner("b_low", placement = "explore_top", priority = 10),
            sampleBanner("b_global", placement = "all", priority = 90),
            sampleBanner("b_multi", placement = "party_banner", placements = listOf("explore_top", "party_banner"), priority = 60),
            sampleBanner("b_draft", placement = "all", published = false, priority = 100),
            sampleBanner("b_paused", placement = "all", active = false, priority = 100),
            sampleBanner("b_future", placement = "all", startDate = "2026-12-15", endDate = "2026-12-31", priority = 99),
            sampleBanner("b_expired", placement = "all", startDate = "2026-10-01", endDate = "2026-11-01", priority = 99),
            sampleBanner("b_square_only", placement = "square_top", priority = 80)
        )

        val exploreFeed = BannerDeliveryEngine.filterAndOrderBanners(
            banners = banners,
            placement = BannerDeliveryEngine.PLACEMENT_EXPLORE,
            nowMillis = nowNov2026
        )
        assertEquals(listOf("b_global", "b_multi", "b_low"), exploreFeed.map { it.id })

        val squareFeed = BannerDeliveryEngine.filterAndOrderBanners(
            banners = banners,
            placement = BannerDeliveryEngine.PLACEMENT_SQUARE,
            nowMillis = nowNov2026
        )
        assertEquals(listOf("b_global", "b_square_only"), squareFeed.map { it.id })
    }

    @Test
    fun lifecycleStatusReportsAllFiveStatesAccurately() {
        assertEquals("DRAFT", BannerDeliveryEngine.computeLifecycleStatus(sampleBanner("d", published = false), nowNov2026))
        assertEquals("PAUSED", BannerDeliveryEngine.computeLifecycleStatus(sampleBanner("p", active = false), nowNov2026))
        assertEquals("SCHEDULED", BannerDeliveryEngine.computeLifecycleStatus(sampleBanner("s", startDate = "2026-12-15"), nowNov2026))
        assertEquals("EXPIRED", BannerDeliveryEngine.computeLifecycleStatus(sampleBanner("e", startDate = "2026-09-01", endDate = "2026-10-01"), nowNov2026))
        assertEquals("LIVE", BannerDeliveryEngine.computeLifecycleStatus(sampleBanner("l"), nowNov2026))
    }

    @Test
    fun audienceTargetingMatchesHostsAgenciesVipAndNewUsers() {
        val hostBanner = sampleBanner("host_only", targetAudience = "hosts")
        val agencyBanner = sampleBanner("agency_only", targetAudience = "agencies")
        val vipBanner = sampleBanner("vip_only", targetAudience = "vip")
        val newBanner = sampleBanner("new_only", targetAudience = "new_users")

        val hostCtx = BannerAudienceContext(userId = "u1", isHost = true, vipTier = 0, userLevel = 15, accountCreatedAtMillis = nowNov2026 - 60L * 86_400_000L)
        assertTrue(BannerDeliveryEngine.matchesAudience(hostBanner, hostCtx, nowNov2026))
        assertFalse(BannerDeliveryEngine.matchesAudience(agencyBanner, hostCtx, nowNov2026))
        assertFalse(BannerDeliveryEngine.matchesAudience(vipBanner, hostCtx, nowNov2026))
        assertFalse(BannerDeliveryEngine.matchesAudience(newBanner, hostCtx, nowNov2026))

        val vipNewAgency = BannerAudienceContext(userId = "u2", isAgency = true, vipTier = 3, userLevel = 2, accountCreatedAtMillis = nowNov2026 - 2L * 86_400_000L)
        assertTrue(BannerDeliveryEngine.matchesAudience(agencyBanner, vipNewAgency, nowNov2026))
        assertTrue(BannerDeliveryEngine.matchesAudience(vipBanner, vipNewAgency, nowNov2026))
        assertTrue(BannerDeliveryEngine.matchesAudience(newBanner, vipNewAgency, nowNov2026))
    }

    @Test
    fun clickDestinationResolvesInternalRoutesAndRejectsUnsafeUrls() {
        assertEquals(BannerClickDestination.VirtualStore, BannerDeliveryEngine.resolveClickDestination("virtual_store"))
        assertEquals(BannerClickDestination.Rewards, BannerDeliveryEngine.resolveClickDestination("rewards"))
        assertEquals(BannerClickDestination.GiftCenter, BannerDeliveryEngine.resolveClickDestination("gift_center"))
        assertEquals(BannerClickDestination.VipCenter, BannerDeliveryEngine.resolveClickDestination("vip"))
        assertEquals(BannerClickDestination.AgencyCenter, BannerDeliveryEngine.resolveClickDestination("agency_center"))
        assertEquals(BannerClickDestination.Wallet, BannerDeliveryEngine.resolveClickDestination("wallet_recharge"))
        assertEquals(BannerClickDestination.PartyTab, BannerDeliveryEngine.resolveClickDestination("party"))
        assertEquals(BannerClickDestination.MomentsTab, BannerDeliveryEngine.resolveClickDestination("moments"))
        assertEquals(
            BannerClickDestination.ExternalUrl("https://lalalive.app/events/gala"),
            BannerDeliveryEngine.resolveClickDestination("https://lalalive.app/events/gala")
        )
        // Non-HTTPS schemes must NOT resolve to ExternalUrl
        assertEquals(BannerClickDestination.Ranking, BannerDeliveryEngine.resolveClickDestination("javascript:alert(1)"))
        assertEquals(BannerClickDestination.Ranking, BannerDeliveryEngine.resolveClickDestination("http://insecure.example.com"))
    }

    @Test
    fun analyticsShardSelectionDistributesEvenlyAcross20Shards() {
        val seen = mutableSetOf<String>()
        for (i in 0 until 200) {
            val shard = BannerDeliveryEngine.selectAnalyticsShardId("banner_global_1", "user_uid_$i", 20)
            assertTrue(shard.startsWith("shard_"))
            val idx = shard.removePrefix("shard_").toInt()
            assertTrue(idx in 0 until 20)
            seen.add(shard)
        }
        assertTrue("Expected broad shard distribution across 20 shards, saw ${seen.size}", seen.size >= 15)
    }

    @Test
    fun scalableMemoryCacheAndClientRateThrottleProtectQuotas() {
        val cache = ScalableMemoryCache<String, String>(defaultTtlMs = 5_000L, maxEntries = 2)
        cache.put("k1", "v1", nowMs = 1_000L)
        assertEquals("v1", cache.get("k1", nowMs = 5_999L))
        assertNull(cache.get("k1", nowMs = 6_000L))

        cache.put("a", "1", nowMs = 10_000L)
        cache.put("b", "2", nowMs = 10_000L)
        cache.put("c", "3", nowMs = 10_000L)
        assertNotNull(cache.get("c", nowMs = 10_500L))

        val throttle = ClientRateThrottle(minIntervalMs = 2_000L)
        assertTrue(throttle.tryAcquire("click:b1", nowMs = 10_000L))
        assertFalse(throttle.tryAcquire("click:b1", nowMs = 11_500L))
        assertTrue(throttle.tryAcquire("click:b1", nowMs = 12_000L))
    }
}
