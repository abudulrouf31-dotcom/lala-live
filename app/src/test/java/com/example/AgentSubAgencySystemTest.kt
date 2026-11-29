package com.example

import com.example.data.AgentProfile
import com.example.data.HostRecord
import com.example.data.agent.AgentCommissionLedgerEntry
import com.example.data.agent.AgentHierarchyAndCommissionEngine
import com.example.data.agent.AgentTimeframeFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive JVM Unit Test Suite for the LALA LIVE Agent & Sub-Agency Management System.
 * Verifies all commission difference math, CEO permission gates, circular hierarchy rejection,
 * 2-stage removal state machines, unique code generation, anti-duplicate ledger IDs,
 * Agent wallet withdrawal validation, and live analytics aggregation.
 */
class AgentSubAgencySystemTest {

    private fun makeAgent(
        uid: String,
        name: String,
        rate: Int,
        active: Boolean = true,
        privStatus: String = "active",
        canCreateSub: Boolean = false,
        parentUid: String? = null,
        enabled: Boolean = true,
        status: String = "approved"
    ) = AgentProfile(
        id = uid,
        agentUid = uid,
        agencyName = name,
        country = "Pakistan",
        agentLevel = "S",
        commissionRate = rate,
        inviteCode = "CODE$uid",
        agencyIdCode = "AG-$uid",
        status = status,
        enabled = enabled,
        parentAgentUid = parentUid,
        agentPrivilegeActive = active,
        agentPrivilegeStatus = privStatus,
        canCreateSubAgency = canCreateSub
    )

    // 1. Dynamic Commission Difference Formula (all prompt examples + negative clamp)
    @Test
    fun commissionDifferenceFormulaMatchesAllOfficialExamples() {
        // Parent 4%, Child 4% -> 0%
        assertEquals(0, AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(4, 4))
        // Parent 8%, Child 4% -> 4%
        assertEquals(4, AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(8, 4))
        // Parent 20%, Child 4% -> 16%
        assertEquals(16, AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(20, 4))
        // Parent 20%, Child 8% -> 12%
        assertEquals(12, AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(20, 8))
        // Parent 20%, Child 12% -> 8%
        assertEquals(8, AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(20, 12))
        // Parent 20%, Child 16% -> 4%
        assertEquals(4, AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(20, 16))
        // Parent 20%, Child 20% -> 0%
        assertEquals(0, AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(20, 20))
        // Negative difference clamped to 0% (never negative)
        assertEquals(0, AgentHierarchyAndCommissionEngine.calculateCommissionDifferenceRate(8, 16))
    }

    // 2. Override Payout Calculation & Inactive / Suspended Parent Protection
    @Test
    fun overrideCommissionCalculationCreditsExactDifferenceAndBlocksInactiveParent() {
        val parent = makeAgent("parent_1", "Alpha Agency", rate = 20, active = true, privStatus = "active", canCreateSub = true)
        val child = makeAgent("child_1", "Beta Sub", rate = 8, active = false, privStatus = "none", parentUid = "parent_1")

        // 100,000 coins * (20% - 8%) = 12,000 coins
        val breakdown = AgentHierarchyAndCommissionEngine.calculateOverrideCommission(
            sourceTxId = "gtx_1001",
            grossCoins = 100_000,
            parentAgent = parent,
            childAgency = child
        )
        assertTrue(breakdown.eligible)
        assertEquals(12, breakdown.diffRatePercent)
        assertEquals(12_000, breakdown.commissionCoins)
        assertEquals("gtx_1001_parent_1", breakdown.deterministicLedgerId)

        // When Parent is suspended by CEO -> override payout is NOT eligible
        val suspendedParent = parent.copy(agentPrivilegeStatus = "suspended")
        val suspendedBreakdown = AgentHierarchyAndCommissionEngine.calculateOverrideCommission(
            sourceTxId = "gtx_1002",
            grossCoins = 100_000,
            parentAgent = suspendedParent,
            childAgency = child
        )
        assertFalse(suspendedBreakdown.eligible)
        assertEquals(0, suspendedBreakdown.commissionCoins)

        // When Parent and Child have equal rate (20% vs 20%) -> 0% diff, not eligible
        val equalChild = child.copy(commissionRate = 20)
        val zeroDiff = AgentHierarchyAndCommissionEngine.calculateOverrideCommission(
            sourceTxId = "gtx_1003",
            grossCoins = 100_000,
            parentAgent = parent,
            childAgency = equalChild
        )
        assertFalse(zeroDiff.eligible)
        assertEquals(0, zeroDiff.commissionCoins)
    }

    // 3. Deterministic Anti-Duplicate Ledger ID
    @Test
    fun deterministicLedgerIdPreventsDuplicatePayoutsPerTransactionAndAgent() {
        val id1 = AgentHierarchyAndCommissionEngine.deterministicLedgerId("gtx_555", "agent_a")
        val id2 = AgentHierarchyAndCommissionEngine.deterministicLedgerId("gtx_555", "agent_a")
        val idOtherAgent = AgentHierarchyAndCommissionEngine.deterministicLedgerId("gtx_555", "agent_b")
        val idOtherTx = AgentHierarchyAndCommissionEngine.deterministicLedgerId("gtx_556", "agent_a")

        assertEquals(id1, id2)
        assertNotEquals(id1, idOtherAgent)
        assertNotEquals(id1, idOtherTx)
    }

    // 4. CEO Permission Gating for Sub-Agency Creation
    @Test
    fun subAgencyCreationRequiresCeoActivationAndCanCreateSubAgencyPermission() {
        val activeNoCreate = makeAgent("a1", "NoCreate", rate = 16, active = true, privStatus = "active", canCreateSub = false)
        assertTrue(AgentHierarchyAndCommissionEngine.validateAgentCanCreateSubAgency(activeNoCreate).isFailure)

        val suspendedWithCreate = makeAgent("a2", "Suspended", rate = 16, active = true, privStatus = "suspended", canCreateSub = true)
        assertTrue(AgentHierarchyAndCommissionEngine.validateAgentCanCreateSubAgency(suspendedWithCreate).isFailure)

        val removedWithCreate = makeAgent("a3", "Removed", rate = 16, active = false, privStatus = "removed", canCreateSub = true)
        assertTrue(AgentHierarchyAndCommissionEngine.validateAgentCanCreateSubAgency(removedWithCreate).isFailure)

        val authorized = makeAgent("a4", "Authorized", rate = 20, active = true, privStatus = "active", canCreateSub = true)
        assertTrue(AgentHierarchyAndCommissionEngine.validateAgentCanCreateSubAgency(authorized).isSuccess)
    }

    // 5. Sub-Agency Commission Rate Cannot Exceed Parent Rate
    @Test
    fun subAgencyCommissionRateCannotExceedParentRate() {
        assertTrue(AgentHierarchyAndCommissionEngine.validateSubAgencyCommissionRate(20, 8).isSuccess)
        assertTrue(AgentHierarchyAndCommissionEngine.validateSubAgencyCommissionRate(20, 20).isSuccess)
        assertTrue(AgentHierarchyAndCommissionEngine.validateSubAgencyCommissionRate(20, 21).isFailure)
        assertTrue(AgentHierarchyAndCommissionEngine.validateSubAgencyCommissionRate(20, -1).isFailure)
    }

    // 6. Circular Hierarchy Prevention (Self, Direct, and Multi-Hop Cycles)
    @Test
    fun circularHierarchyIsRejectedForSelfDirectAndDeepCycles() {
        val a = makeAgent("A", "Agency A", rate = 20, parentUid = null)
        val b = makeAgent("B", "Agency B", rate = 12, parentUid = "A")
        val c = makeAgent("C", "Agency C", rate = 8, parentUid = "B")
        val map = mapOf("A" to a, "B" to b, "C" to c)

        // Self-parent A -> A
        assertTrue(AgentHierarchyAndCommissionEngine.wouldCreateHierarchyCycle("A", "A", map))
        // Direct cycle A -> B (where B -> A)
        assertTrue(AgentHierarchyAndCommissionEngine.wouldCreateHierarchyCycle("A", "B", map))
        // Deep cycle A -> C (where C -> B -> A)
        assertTrue(AgentHierarchyAndCommissionEngine.wouldCreateHierarchyCycle("A", "C", map))
        // Valid assignment: new agency D -> C
        assertFalse(AgentHierarchyAndCommissionEngine.wouldCreateHierarchyCycle("D", "C", map))
        // Valid unlinking to CEO direct management (null)
        assertFalse(AgentHierarchyAndCommissionEngine.wouldCreateHierarchyCycle("C", null, map))

        // Depth verification
        assertEquals(0, AgentHierarchyAndCommissionEngine.computeHierarchyDepth(null, map))
        assertEquals(1, AgentHierarchyAndCommissionEngine.computeHierarchyDepth("A", map))
        assertEquals(2, AgentHierarchyAndCommissionEngine.computeHierarchyDepth("B", map))
        assertEquals(3, AgentHierarchyAndCommissionEngine.computeHierarchyDepth("C", map))
    }

    // 7. 2-Stage Agency & Host Removal Approval State Machine
    @Test
    fun twoStageRemovalWorkflowEnforcesAgentStage1AndCeoFinalApproval() {
        // Stage 1: Agent accepts -> 'pending_ceo' (NEVER directly 'approved')
        val stage1Accept = AgentHierarchyAndCommissionEngine.validateRemovalTransition("pending_agent", "agent", approve = true)
        assertEquals("pending_ceo", stage1Accept.getOrNull())

        // Stage 1: Agent rejects -> 'rejected_by_agent'
        val stage1Reject = AgentHierarchyAndCommissionEngine.validateRemovalTransition("pending_agent", "agent", approve = false)
        assertEquals("rejected_by_agent", stage1Reject.getOrNull())

        // Agent cannot touch a request already at 'pending_ceo'
        val agentRepeat = AgentHierarchyAndCommissionEngine.validateRemovalTransition("pending_ceo", "agent", approve = true)
        assertTrue(agentRepeat.isFailure)

        // Stage 2: CEO finalizes 'pending_ceo' -> 'approved' or 'rejected_by_ceo'
        val ceoApprove = AgentHierarchyAndCommissionEngine.validateRemovalTransition("pending_ceo", "ceo", approve = true)
        assertEquals("approved", ceoApprove.getOrNull())

        val ceoReject = AgentHierarchyAndCommissionEngine.validateRemovalTransition("pending_ceo", "ceo", approve = false)
        assertEquals("rejected_by_ceo", ceoReject.getOrNull())

        // Finalized requests cannot be re-transitioned
        assertTrue(AgentHierarchyAndCommissionEngine.validateRemovalTransition("approved", "ceo", approve = false).isFailure)
    }

    // 8. Unique Agency ID & Agency Code Generation
    @Test
    fun uniqueAgencyCodeAndIdGenerationAvoidsCollisions() {
        val existingCodes = mutableSetOf<String>()
        val existingIds = mutableSetOf<String>()
        for (i in 1..25) {
            val code = AgentHierarchyAndCommissionEngine.generateUniqueAgencyCode("Lala Star $i", existingCodes, i)
            val idCode = AgentHierarchyAndCommissionEngine.generateUniqueAgencyIdCode(existingIds, i)
            assertFalse("Duplicate invite code generated: $code", code in existingCodes)
            assertFalse("Duplicate agency ID code generated: $idCode", idCode in existingIds)
            assertTrue(code.length in 4..24)
            assertTrue(idCode.startsWith("AG-"))
            existingCodes.add(code)
            existingIds.add(idCode)
        }
    }

    // 9. Separate Agent Wallet Withdrawal Validation
    @Test
    fun agentWalletWithdrawalEnforcesMinimumAndSufficientBalance() {
        // Below minimum (1,000 coins) rejected
        assertTrue(AgentHierarchyAndCommissionEngine.validateAgentWithdrawal(availableCoins = 50_000, requestedCoins = 500).isFailure)
        // Exceeding available balance rejected
        assertTrue(AgentHierarchyAndCommissionEngine.validateAgentWithdrawal(availableCoins = 5_000, requestedCoins = 6_000).isFailure)
        // Valid withdrawal returns exact remaining balance
        val remaining = AgentHierarchyAndCommissionEngine.validateAgentWithdrawal(availableCoins = 12_000, requestedCoins = 5_000)
        assertEquals(7_000L, remaining.getOrNull())
    }

    // 10. Live Analytics Engine (Timeframe Filtering, Host S-F Grades, Income Composition)
    @Test
    fun liveAnalyticsComputesEarningsHostGradesAndIncomeSharesAccurately() {
        val now = 1_795_000_000_000L // fixed deterministic epoch ms
        val entries = listOf(
            AgentCommissionLedgerEntry(
                id = "l1",
                sourceTxId = "tx1",
                agentUid = "agent_a",
                grossCoins = 100_000,
                commissionCoins = 12_000,
                commissionCategory = "sub_agency_override",
                createdAtMillis = now - 60_000L
            ),
            AgentCommissionLedgerEntry(
                id = "l2",
                sourceTxId = "tx2",
                agentUid = "agent_a",
                grossCoins = 50_000,
                commissionCoins = 10_000,
                commissionCategory = "host_direct",
                createdAtMillis = now - 120_000L
            ),
            AgentCommissionLedgerEntry(
                id = "l3",
                sourceTxId = "tx3",
                agentUid = "agent_a",
                grossCoins = 500_000,
                commissionCoins = 40_000,
                commissionCategory = "sub_agency_override",
                createdAtMillis = now - (45L * 86_400_000L) // 45 days ago -> excluded from Last 30 days
            )
        )
        val hosts = listOf(
            HostRecord(id = "h1", hostUid = "h1", hostName = "Star S", totalPointsEarned = 6_000_000),
            HostRecord(id = "h2", hostUid = "h2", hostName = "Host B", totalPointsEarned = 500_000),
            HostRecord(id = "h3", hostUid = "h3", hostName = "New F", totalPointsEarned = 1_000)
        )

        val summary30 = AgentHierarchyAndCommissionEngine.computeAnalytics(
            timeframe = AgentTimeframeFilter.LAST_30_DAYS,
            nowMillis = now,
            ledger = entries,
            wallet = null,
            managedHosts = hosts
        )

        assertEquals(150_000L, summary30.totalEarningsCoins)
        assertEquals(50_000L, summary30.hostEarningsCoins)
        assertEquals(100_000L, summary30.subAgencyEarningsCoins)
        assertEquals(22_000L, summary30.totalCommissionCoins)
        assertEquals(10_000L, summary30.hostCommissionCoins)
        assertEquals(12_000L, summary30.subAgencyCommissionCoins)
        assertEquals("S", AgentHierarchyAndCommissionEngine.classifyHostGrade(hosts[0]))
        assertEquals("F", AgentHierarchyAndCommissionEngine.classifyHostGrade(hosts[2]))
        assertEquals(7, summary30.hostGradeDistribution.size) // S, A, B, C, D, E, F
        assertEquals(100, summary30.hostCommissionPercent + summary30.subAgencyCommissionPercent)
    }
}
