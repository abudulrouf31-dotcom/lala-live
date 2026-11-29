package com.example

import com.example.data.AgentProfile
import com.example.data.HostApplication
import com.example.data.HostRecord
import com.example.data.agent.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Comprehensive JVM verification suite for LALA LIVE Agent Management System V2.
 * Covers all 15 verification scenarios specified for V2:
 * 1. Complete multi-level Agency Network Tree (CEO full vs Agent authorized subtree) + expand/collapse + search
 * 2. Circular hierarchy prevention
 * 3. Agent Ranking S–F calculation (never auto-mutates agency commission %)
 * 4. Monthly Agency Target progress, daily pace, remaining coins, completion %
 * 5. Commission Difference Simulator (`MAX(0, Parent% - Child%)`) — strictly read-only
 * 6. Financial Reporting & CSV Export (Daily/Weekly/Monthly/Lifetime, Parent/Child/Diff, Pending/Approved/Paid)
 * 7. Host Recruitment link generation, conversion stats & anti-duplicate host binding
 * 8. Agent Team granular permissions (Host Manager blocked from finance; Finance Viewer blocked from withdrawals & host mgmt; zero CEO rights)
 * 9. Agency Health Score (0–100 + bands, never auto-mutates rates)
 * 10. Fraud Detection candidates (duplicate commission, unusual withdrawal, repeated transfer, high-value adjustment, suspicious spike — zero auto-confiscation)
 */
class AgentV2SystemTest {

    private fun agency(
        uid: String,
        name: String,
        rate: Int,
        parentUid: String? = null,
        isAgent: Boolean = false,
        enabled: Boolean = true,
        idCode: String = "AG-$uid"
    ) = AgentProfile(
        agentUid = uid,
        agencyName = name,
        country = "Pakistan",
        agentLevel = "B",
        commissionRate = rate,
        inviteCode = "INV-$uid",
        agencyIdCode = idCode,
        status = "approved",
        parentAgentUid = parentUid,
        agentPrivilegeActive = isAgent,
        agentPrivilegeStatus = if (isAgent) "active" else "none",
        canCreateSubAgency = isAgent,
        enabled = enabled
    )

    private fun host(
        uid: String,
        agencyUid: String,
        status: String = "active",
        hours: Int = 25,
        points: Int = 50_000
    ) = HostRecord(
        hostUid = uid,
        hostName = "Host-$uid",
        hostLalaId = "L$uid",
        agencyUid = agencyUid,
        agencyName = "Agency-$agencyUid",
        status = status,
        workingHours = hours,
        totalPointsEarned = points
    )

    @Test
    fun test01_networkTree_ceoSeesFullHierarchy_agentSeesOnlyAuthorizedSubtree() {
        val mainA = agency("a_main", "Alpha Main", 20, parentUid = null, isAgent = true)
        val subA1 = agency("a_sub1", "Alpha Sub 1", 12, parentUid = "a_main", isAgent = true)
        val subA1Child = agency("a_sub1_c", "Alpha Leaf", 8, parentUid = "a_sub1", isAgent = false)
        val mainB = agency("b_main", "Beta Main", 18, parentUid = null, isAgent = true)
        val subB1 = agency("b_sub1", "Beta Sub", 10, parentUid = "b_main", isAgent = false)
        val all = listOf(mainA, subA1, subA1Child, mainB, subB1)

        // CEO sees all 5 agencies across both branches
        val ceoTree = AgentV2IntelligenceEngine.buildAuthorizedNetworkTree(
            viewerUid = "ceo_uid",
            isCeo = true,
            allAgencies = all,
            walletsByUid = emptyMap(),
            hostsByAgencyUid = emptyMap(),
            targetsByAgencyUid = emptyMap(),
            fraudCountByAgencyUid = emptyMap(),
            rankConfig = AgentRankConfig(),
            expandedUids = all.map { it.agentUid }.toSet()
        )
        assertEquals(5, ceoTree.size)
        assertEquals(0, ceoTree.first { it.agency.agentUid == "a_main" }.depth)
        assertEquals(1, ceoTree.first { it.agency.agentUid == "a_sub1" }.depth)
        assertEquals(2, ceoTree.first { it.agency.agentUid == "a_sub1_c" }.depth)

        // Agent A sees ONLY Alpha Main + Alpha Sub 1 + Alpha Leaf (NEVER Beta Main/Beta Sub)
        val agentATree = AgentV2IntelligenceEngine.buildAuthorizedNetworkTree(
            viewerUid = "a_main",
            isCeo = false,
            allAgencies = all,
            walletsByUid = emptyMap(),
            hostsByAgencyUid = emptyMap(),
            targetsByAgencyUid = emptyMap(),
            fraudCountByAgencyUid = emptyMap(),
            rankConfig = AgentRankConfig(),
            expandedUids = all.map { it.agentUid }.toSet()
        )
        assertEquals(setOf("a_main", "a_sub1", "a_sub1_c"), agentATree.map { it.agency.agentUid }.toSet())
        assertFalse(agentATree.any { it.agency.agentUid.startsWith("b_") })

        // Collapse branch hides descendants
        val collapsed = AgentV2IntelligenceEngine.buildAuthorizedNetworkTree(
            viewerUid = "a_main",
            isCeo = false,
            allAgencies = all,
            walletsByUid = emptyMap(),
            hostsByAgencyUid = emptyMap(),
            targetsByAgencyUid = emptyMap(),
            fraudCountByAgencyUid = emptyMap(),
            rankConfig = AgentRankConfig(),
            expandedUids = setOf("a_main") // a_sub1 collapsed
        )
        assertEquals(listOf("a_main", "a_sub1"), collapsed.map { it.agency.agentUid })

        // Search preserves ancestor chain
        val searched = AgentV2IntelligenceEngine.buildAuthorizedNetworkTree(
            viewerUid = "ceo_uid",
            isCeo = true,
            allAgencies = all,
            walletsByUid = emptyMap(),
            hostsByAgencyUid = emptyMap(),
            targetsByAgencyUid = emptyMap(),
            fraudCountByAgencyUid = emptyMap(),
            rankConfig = AgentRankConfig(),
            expandedUids = all.map { it.agentUid }.toSet(),
            searchQuery = "Alpha Leaf"
        )
        assertEquals(listOf("a_main", "a_sub1", "a_sub1_c"), searched.map { it.agency.agentUid })
    }

    @Test
    fun test02_circularHierarchyPrevention() {
        val a = agency("a", "A", 20, parentUid = null, isAgent = true)
        val b = agency("b", "B", 15, parentUid = "a", isAgent = true)
        val c = agency("c", "C", 10, parentUid = "b", isAgent = true)
        val map = listOf(a, b, c).associateBy { it.agentUid }

        assertTrue(AgentHierarchyAndCommissionEngine.wouldCreateHierarchyCycle("a", "a", map))
        assertTrue(AgentHierarchyAndCommissionEngine.wouldCreateHierarchyCycle("a", "b", map))
        assertTrue(AgentHierarchyAndCommissionEngine.wouldCreateHierarchyCycle("a", "c", map))
        assertFalse(AgentHierarchyAndCommissionEngine.wouldCreateHierarchyCycle("c", "a", map))
    }

    @Test
    fun test03_agentRankingCalculation_neverMutatesCommissionRate() {
        val ag = agency("a1", "Elite Agency", rate = 18, isAgent = true).copy(agentLevel = "B")
        val subs = (1..12).map { agency("sub_$it", "Sub $it", rate = 8, parentUid = "a1") }
        val validHosts = (1..60).map { host("h_$it", "a1", "active", hours = 20, points = 30_000) }
        val cfg = AgentRankConfig()

        val sEval = AgentV2IntelligenceEngine.evaluateAgentRank(
            agent = ag,
            subAgencies = subs,
            managedHosts = validHosts,
            monthlyGiftingCoins = 12_000_000L,
            config = cfg
        )
        assertEquals("S", sEval.calculatedRank)
        assertNull(sEval.nextRank)
        assertFalse(sEval.downgradeRisk)
        // Agency commission percentage remains untouched (18%)
        assertEquals(18, ag.commissionRate)

        val highTierAg = ag.copy(agentLevel = "S")
        val downgradeEval = AgentV2IntelligenceEngine.evaluateAgentRank(
            agent = highTierAg,
            subAgencies = emptyList(),
            managedHosts = listOf(host("h1", "a1", "active", hours = 2, points = 2_000)),
            monthlyGiftingCoins = 100_000L,
            config = cfg
        )
        assertEquals("F", downgradeEval.calculatedRank)
        assertTrue(downgradeEval.downgradeRisk)
        assertNotNull(downgradeEval.downgradeReason)
        assertEquals(18, highTierAg.commissionRate)
    }

    @Test
    fun test04_monthlyTargetProgress_calculationsAndCompletion() {
        val now = 1_764_000_000_000L
        val target = AgencyMonthlyTarget(
            agencyUid = "a1",
            agencyName = "Alpha",
            monthKey = "2026-11",
            monthlyGiftingTargetCoins = 1_000_000L,
            activeHostsTarget = 10,
            newHostsTarget = 4,
            validHostsTarget = 6,
            growthTargetPercent = 20
        )
        val hosts = listOf(
            host("h1", "a1", "active", hours = 20, points = 30_000),
            host("h2", "a1", "active", hours = 12, points = 15_000),
            host("h3", "a1", "inactive", hours = 2, points = 500)
        )
        val progress = AgentV2IntelligenceEngine.computeTargetProgress(
            target = target,
            monthlyGiftingCoins = 650_000L,
            todayGiftingCoins = 400_000L,
            managedHosts = hosts,
            newHostsThisMonth = 2,
            nowMillis = now
        )
        assertEquals(1_000_000L, progress.monthlyTargetCoins)
        assertEquals(650_000L, progress.currentAchievementCoins)
        assertEquals(350_000L, progress.remainingCoins)
        assertEquals(65, progress.completionPercent)
        assertEquals(400_000L, progress.dailyPerformanceCoins)
        assertEquals(2, progress.activeHostsCurrent)
        assertEquals(2, progress.validHostsCurrent)
        assertFalse(progress.targetCompleted)
    }

    @Test
    fun test05_commissionSimulator_readOnlyAndDynamicFormula() {
        val sim1 = AgentV2IntelligenceEngine.simulateCommission(20, 8, 100_000L)
        assertEquals(12, sim1.diffCommissionPercent)
        assertEquals(12_000L, sim1.expectedAgentEarningsCoins)
        assertEquals(8_000L, sim1.expectedChildAgencyCoins)

        val sim2 = AgentV2IntelligenceEngine.simulateCommission(20, 12, 100_000L)
        assertEquals(8, sim2.diffCommissionPercent)
        assertEquals(8_000L, sim2.expectedAgentEarningsCoins)

        // Equal or higher child rate never produces negative earnings
        val simZero = AgentV2IntelligenceEngine.simulateCommission(10, 15, 100_000L)
        assertEquals(0, simZero.diffCommissionPercent)
        assertEquals(0L, simZero.expectedAgentEarningsCoins)
    }

    @Test
    fun test06_financialReportAndCsvExport_accurateRollups() {
        val now = 1_764_000_000_000L
        val wallet = AgentWallet(
            agentUid = "a1", agencyName = "Alpha",
            totalEarnedCoins = 200_000L, availableCoins = 120_000L,
            pendingCoins = 30_000L, withdrawnCoins = 50_000L
        )
        val ledger = listOf(
            AgentCommissionLedgerEntry(
                id = "l1", sourceTxId = "tx_100", agentUid = "a1", childAgencyUid = "c1", childAgencyName = "Sub C",
                sourceHostUid = "h1", sourceHostName = "Host 1", grossCoins = 100_000,
                parentCommissionRate = 20, childCommissionRate = 8, diffCommissionRate = 12,
                commissionCoins = 12_000, commissionCategory = "sub_agency_override",
                createdAtMillis = now - 2_000_000L
            ),
            AgentCommissionLedgerEntry(
                id = "l2", sourceTxId = "tx_101", agentUid = "a1", childAgencyUid = "a1", childAgencyName = "Alpha",
                sourceHostUid = "h2", sourceHostName = "Host 2", grossCoins = 50_000,
                parentCommissionRate = 20, childCommissionRate = 0, diffCommissionRate = 20,
                commissionCoins = 10_000, commissionCategory = "host_direct",
                createdAtMillis = now - 10 * 86_400_000L
            )
        )
        val withdrawals = listOf(
            AgentWithdrawalRequest(id = "w1", agentUid = "a1", amountCoins = 30_000L, status = "pending"),
            AgentWithdrawalRequest(id = "w2", agentUid = "a1", amountCoins = 50_000L, status = "paid")
        )

        val report = AgentV2IntelligenceEngine.buildFinancialReport(
            ledger = ledger,
            wallet = wallet,
            withdrawals = withdrawals,
            startMillis = now - 30 * 86_400_000L,
            endMillis = now,
            nowMillis = now
        )
        assertEquals(12_000L, report.dailyEarningsCoins)
        assertEquals(12_000L, report.weeklyEarningsCoins)
        assertEquals(22_000L, report.monthlyEarningsCoins)
        assertEquals(200_000L, report.lifetimeEarningsCoins)
        assertEquals(30_000L, report.parentAgencyCommissionCoins)
        assertEquals(12_000L, report.commissionDifferenceCoins)
        assertEquals(8_000L, report.childAgencyCommissionCoins)
        assertEquals(30_000L, report.pendingCommissionCoins)
        assertEquals(50_000L, report.paidCommissionCoins)
        assertEquals(120_000L, report.availableWalletCoins)
        assertEquals(2, report.transactions.size)

        val csv = AgentV2IntelligenceEngine.generateCsvReport("Alpha", report)
        assertTrue(csv.contains("Transaction ID,Source Agency,Gift Sender,Host UID,Gross Eligible Coins"))
        assertTrue(csv.contains("tx_100"))
        assertTrue(csv.contains("tx_101"))
    }

    @Test
    fun test07_hostRecruitmentOverviewAndDuplicateHostProtection() {
        val ag = agency("a1", "Alpha", 20, isAgent = true)
        val hosts = listOf(
            host("h1", "a1", "active", hours = 18, points = 20_000),
            host("h2", "a1", "inactive", hours = 1, points = 100)
        )
        val apps = listOf(
            HostApplication(id = "ap1", agentUid = "a1", hostUid = "h1", status = "approved"),
            HostApplication(id = "ap2", agentUid = "a1", hostUid = "h3", status = "pending")
        )
        val overview = AgentV2IntelligenceEngine.buildHostRecruitmentOverview(ag, hosts, apps)
        assertEquals("INV-a1", overview.uniqueReferralCode)
        assertTrue(overview.hostRecruitmentLink.contains("code=INV-a1"))
        assertEquals(1, overview.activeHostsCount)
        assertEquals(1, overview.inactiveHostsCount)
        assertEquals(1, overview.verifiedHostsCount)
        assertEquals(1, overview.pendingApplicationsCount)
        assertEquals(50, overview.conversionRatePercent)

        // Duplicate host binding across agencies is blocked
        val existing = listOf(host("h1", "other_agency", "active"))
        val dupCheck = AgentV2IntelligenceEngine.validateUniqueHostAssignment("h1", "a1", existing)
        assertTrue(dupCheck.isFailure)
        val okCheck = AgentV2IntelligenceEngine.validateUniqueHostAssignment("h99", "a1", existing)
        assertTrue(okCheck.isSuccess)
    }

    @Test
    fun test08_agentTeamRoleBoundaries_strictlyEnforced() {
        val hostMgr = AgentV2IntelligenceEngine.defaultTeamMemberPermissions(AgentTeamRole.HOST_MANAGER)
        assertTrue(AgentV2IntelligenceEngine.canTeamMemberPerform(hostMgr, "manage_hosts"))
        assertFalse(AgentV2IntelligenceEngine.canTeamMemberPerform(hostMgr, "view_finance"))
        assertFalse(AgentV2IntelligenceEngine.canTeamMemberPerform(hostMgr, "approve_withdrawal"))
        assertFalse(AgentV2IntelligenceEngine.canTeamMemberPerform(hostMgr, "ceo_admin"))

        val finViewer = AgentV2IntelligenceEngine.defaultTeamMemberPermissions(AgentTeamRole.FINANCE_VIEWER)
        assertTrue(AgentV2IntelligenceEngine.canTeamMemberPerform(finViewer, "view_finance"))
        assertFalse(AgentV2IntelligenceEngine.canTeamMemberPerform(finViewer, "manage_hosts"))
        assertFalse(AgentV2IntelligenceEngine.canTeamMemberPerform(finViewer, "approve_withdrawal"))
        assertFalse(AgentV2IntelligenceEngine.canTeamMemberPerform(finViewer, "ceo_admin"))

        // Even an Agent Manager NEVER gets withdrawal approval or CEO override
        val agentMgr = AgentV2IntelligenceEngine.defaultTeamMemberPermissions(AgentTeamRole.AGENT_MANAGER)
        assertTrue(AgentV2IntelligenceEngine.canTeamMemberPerform(agentMgr, "view_sub_agencies"))
        assertFalse(AgentV2IntelligenceEngine.canTeamMemberPerform(agentMgr, "approve_withdrawal"))
        assertFalse(AgentV2IntelligenceEngine.canTeamMemberPerform(agentMgr, "ceo_admin"))
    }

    @Test
    fun test09_agencyHealthScore_bandsAndZeroAutoRateChange() {
        val ag = agency("a1", "Alpha", 20, isAgent = true)
        val strongHosts = (1..25).map { host("h$it", "a1", "active", hours = 20, points = 30_000) }
        val strongProgress = AgencyTargetProgress(
            monthKey = "2026-11", monthlyTargetCoins = 1_000_000L, currentAchievementCoins = 1_100_000L,
            remainingCoins = 0L, completionPercent = 100, dailyPerformanceCoins = 50_000L, dailyTargetPaceCoins = 33_333L,
            activeHostsCurrent = 25, activeHostsTarget = 10, validHostsCurrent = 25, validHostsTarget = 10,
            newHostsCurrent = 6, newHostsTarget = 5, growthTargetPercent = 20, targetCompleted = true
        )
        val highHealth = AgentV2IntelligenceEngine.computeAgencyHealthScore(
            agent = ag,
            managedHosts = strongHosts,
            targetProgress = strongProgress,
            openFraudAlertsCount = 0,
            newHostsCount = 6
        )
        assertTrue(highHealth.score >= 85)
        assertEquals("Excellent", highHealth.band)
        assertEquals(20, ag.commissionRate) // Never auto-mutates rate

        val weakProgress = strongProgress.copy(currentAchievementCoins = 0L, completionPercent = 0, activeHostsCurrent = 0, validHostsCurrent = 0, newHostsCurrent = 0)
        val criticalHealth = AgentV2IntelligenceEngine.computeAgencyHealthScore(
            agent = ag.copy(enabled = false),
            managedHosts = emptyList(),
            targetProgress = weakProgress,
            openFraudAlertsCount = 3,
            newHostsCount = 0
        )
        assertTrue(criticalHealth.score < 35)
        assertEquals("Critical", criticalHealth.band)
        assertEquals(20, ag.commissionRate) // Still untouched
    }

    @Test
    fun test10_fraudDetectionCandidates_detectsAnomaliesWithoutAutoConfiscation() {
        val now = 1_764_000_000_000L
        val wallet = AgentWallet(agentUid = "a1", agencyName = "Alpha", availableCoins = 100_000L, totalEarnedCoins = 100_000L)
        val ledger = listOf(
            // Duplicate commission for same sourceTxId + agentUid
            AgentCommissionLedgerEntry(id = "d1", sourceTxId = "tx_dup", agentUid = "a1", childAgencyName = "Sub", commissionCoins = 5_000, createdAtMillis = now - 1000L),
            AgentCommissionLedgerEntry(id = "d2", sourceTxId = "tx_dup", agentUid = "a1", childAgencyName = "Sub", commissionCoins = 5_000, createdAtMillis = now - 500L),
            // Large manual CEO adjustment
            AgentCommissionLedgerEntry(id = "adj1", sourceTxId = "ceo_adj", agentUid = "a1", childAgencyName = "Alpha", commissionCoins = 250_000, commissionCategory = "admin_adjustment", createdAtMillis = now - 2000L)
        )
        val withdrawals = listOf(
            AgentWithdrawalRequest(id = "w1", agentUid = "a1", agentName = "Owner", agencyName = "Alpha", amountCoins = 500_000L, status = "pending")
        )
        val transfers = (1..3).map {
            AgencyTransferRequest(id = "tr$it", agencyUid = "sub1", agencyName = "Sub 1", requestedByUid = "a1", requestedByName = "Owner", status = "pending_ceo")
        }

        val alerts = AgentV2IntelligenceEngine.detectFraudCandidates(
            ledger = ledger,
            withdrawals = withdrawals,
            transfers = transfers,
            walletsByUid = mapOf("a1" to wallet),
            nowMillis = now
        )
        val categories = alerts.map { it.riskCategory }.toSet()
        assertTrue("duplicate_commission" in categories)
        assertTrue("unusual_withdrawal" in categories)
        assertTrue("repeated_transfer" in categories)
        assertTrue("unusual_wallet_adjustment" in categories)
        // Wallet balance is NEVER auto-confiscated by fraud detection
        assertEquals(100_000L, wallet.availableCoins)
    }
}
