package com.example.data.commission

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

/**
 * Pure, deterministic calculation engine for LALA LIVE's Monthly Agency Commission,
 * Host Eligible Coin Tracking, Direct 70/30 Sending Formula, Team Commission Separation,
 * and Monthly Agency Reporting.
 *
 * Zero Android/Firebase runtime side-effects so every business rule is 100% unit-testable
 * and mirrors the server-side Cloud Functions (`backend/firebase-functions/settlement.logic.js`).
 */
object MonthlyCommissionEngine {

    const val DEFAULT_BASE_RATE_PERCENT = 4
    const val DEFAULT_DIRECT_SEND_RECEIVER_PERCENT = 70
    const val DEFAULT_DIRECT_SEND_PLATFORM_PERCENT = 30

    private val INVALID_TX_STATUSES = setOf("reversed", "refunded", "cancelled", "canceled", "invalid", "failed")

    /**
     * Resolves the achieved commission tier and next target for [eligibleCoins] using [config].
     * - New agencies with 0 coins or < 2,000,000 coins stay at the default rate (4%).
     * - Reaching a tier threshold upgrades the agency to that tier's rate for the full eligible monthly base.
     * - Disabled tiers are ignored; enabled tiers are evaluated from highest `minCoins` downward.
     */
    fun resolveAgencyTier(
        eligibleCoins: Long,
        config: AgencyCommissionConfig = AgencyCommissionConfig()
    ): ResolvedAgencyTier {
        val safeCoins = eligibleCoins.coerceAtLeast(0L)
        val fallbackTier = AgencyCommissionTier(
            tierId = "default_tier",
            label = "Initial (${config.defaultRatePercent.coerceIn(0, 100)}%)",
            minCoins = 0L,
            ratePercent = config.defaultRatePercent.coerceIn(0, 100),
            enabled = true
        )

        val enabledTiers = config.tiers
            .filter { it.enabled && it.minCoins >= 0L && it.ratePercent in 0..100 }
            .sortedBy { it.minCoins }

        if (enabledTiers.isEmpty()) {
            return ResolvedAgencyTier(
                currentTier = fallbackTier,
                nextTier = null,
                remainingCoinsToNextTier = 0L,
                progressFraction = 1f
            )
        }

        val currentTier = enabledTiers.lastOrNull { safeCoins >= it.minCoins } ?: fallbackTier
        val nextTier = enabledTiers.firstOrNull { it.minCoins > safeCoins && it.minCoins > currentTier.minCoins }

        val remaining = if (nextTier != null) {
            (nextTier.minCoins - safeCoins).coerceAtLeast(0L)
        } else {
            0L
        }

        val progress = if (nextTier == null) {
            1f
        } else {
            val span = (nextTier.minCoins - currentTier.minCoins).coerceAtLeast(1L)
            val achievedInSpan = (safeCoins - currentTier.minCoins).coerceAtLeast(0L)
            (achievedInSpan.toFloat() / span.toFloat()).coerceIn(0f, 1f)
        }

        return ResolvedAgencyTier(
            currentTier = currentTier,
            nextTier = nextTier,
            remainingCoinsToNextTier = remaining,
            progressFraction = progress
        )
    }

    /**
     * Computes full monthly agency commission financials.
     * Once an agency reaches a higher tier during the month, the full eligible monthly
     * commissionable amount receives that achieved tier's percentage (never double-counted).
     */
    fun calculateAgencyMonthlyCommission(
        eligibleCoins: Long,
        config: AgencyCommissionConfig = AgencyCommissionConfig(),
        adjustmentsTotal: Long = 0L,
        paidCommission: Long = 0L
    ): AgencyMonthlyCalculationResult {
        val safeCoins = eligibleCoins.coerceAtLeast(0L)
        val resolved = resolveAgencyTier(safeCoins, config)
        val rate = resolved.currentTier.ratePercent.coerceIn(0, 100)
        // Use BigInteger-safe / Double-free exact integer arithmetic for large coin volumes
        val gross = multiplyPercentExact(safeCoins, rate)
        val net = (gross + adjustmentsTotal).coerceAtLeast(0L)
        val safePaid = paidCommission.coerceAtLeast(0L)
        val pending = (net - safePaid).coerceAtLeast(0L)

        return AgencyMonthlyCalculationResult(
            eligibleCoins = safeCoins,
            resolvedTier = resolved,
            commissionableBase = safeCoins,
            grossCommission = gross,
            adjustmentsTotal = adjustmentsTotal,
            netCommission = net,
            paidCommission = safePaid,
            pendingCommission = pending
        )
    }

    /**
     * Exact 70% / 30% Direct Sending & Receiving Formula.
     * Example:
     * - 10 coins sent -> 7 withdrawal points (70%), 3 platform share (30%)
     * - 100 coins -> 70 withdrawal points
     * - 1,000 coins -> 700 withdrawal points
     * - 10,000 coins -> 7,000 withdrawal points
     * - 100,000 coins -> 70,000 withdrawal points
     */
    fun computeDirectSendSplit(
        coinsSent: Long,
        receiverPercent: Int = DEFAULT_DIRECT_SEND_RECEIVER_PERCENT,
        platformPercent: Int = DEFAULT_DIRECT_SEND_PLATFORM_PERCENT
    ): DirectSendSplit {
        require(coinsSent > 0L) { "Direct coin transfer amount must be greater than zero." }
        val safeReceiverPct = receiverPercent.coerceIn(1, 100)
        val safePlatformPct = if (receiverPercent + platformPercent == 100) {
            platformPercent
        } else {
            (100 - safeReceiverPct).coerceAtLeast(0)
        }
        val receiverPoints = multiplyPercentExact(coinsSent, safeReceiverPct)
        val platformShare = (coinsSent - receiverPoints).coerceAtLeast(0L)
        return DirectSendSplit(
            coinsSent = coinsSent,
            receiverWithdrawalPoints = receiverPoints,
            platformShareCoins = platformShare,
            receiverPercent = safeReceiverPct,
            platformPercent = safePlatformPct
        )
    }

    private val AVAILABLE_TZ_IDS: Set<String> = TimeZone.getAvailableIDs().toHashSet()
    private val CUSTOM_OFFSET_TZ_REGEX = Regex("^(GMT|UTC)[+-]([01]?\\d|2[0-3])(:?[0-5]\\d)?$")

    private fun resolveTimeZoneOrNull(timezoneId: String): TimeZone? {
        val trimmed = timezoneId.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.equals("UTC", ignoreCase = true) || trimmed.equals("GMT", ignoreCase = true) || trimmed == "Z") {
            return TimeZone.getTimeZone("UTC")
        }
        if (trimmed in AVAILABLE_TZ_IDS) {
            return TimeZone.getTimeZone(trimmed)
        }
        if (CUSTOM_OFFSET_TZ_REGEX.matches(trimmed)) {
            val normalized = if (trimmed.startsWith("UTC")) "GMT" + trimmed.removePrefix("UTC") else trimmed
            return TimeZone.getTimeZone(normalized)
        }
        return null
    }

    /**
     * Returns current UTC (year, month 1..12) using API 24-safe Calendar.
     */
    fun currentUtcYearMonth(): Pair<Int, Int> {
        val cal = GregorianCalendar(TimeZone.getTimeZone("UTC"))
        return cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1)
    }

    /**
     * Shifts (year, month 1..12) by [deltaMonths] using API 24-safe Calendar.
     */
    fun shiftYearMonth(year: Int, month: Int, deltaMonths: Int): Pair<Int, Int> {
        val safeMonth = month.coerceIn(1, 12)
        val cal = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, safeMonth - 1, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, deltaMonths)
        }
        return cal.get(Calendar.YEAR) to (cal.get(Calendar.MONTH) + 1)
    }

    /**
     * Returns calendar-month period bounds for [year] and [month] (1..12) in [timezoneId].
     */
    fun getMonthPeriodBounds(
        year: Int,
        month: Int,
        timezoneId: String = "UTC"
    ): MonthPeriodBounds {
        val safeMonth = month.coerceIn(1, 12)
        val tz = resolveTimeZoneOrNull(timezoneId) ?: TimeZone.getTimeZone("UTC")
        val startCal = GregorianCalendar(tz).apply {
            clear()
            set(year, safeMonth - 1, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMillis = startCal.timeInMillis
        val endCal = (startCal.clone() as GregorianCalendar).apply {
            add(Calendar.MONTH, 1)
        }
        val endMillisExclusive = endCal.timeInMillis
        val monthKey = String.format(Locale.US, "%04d-%02d", year, safeMonth)
        return MonthPeriodBounds(
            year = year,
            month = safeMonth,
            monthKey = monthKey,
            timezoneId = tz.id,
            startMillis = startMillis,
            endMillisExclusive = endMillisExclusive
        )
    }

    /**
     * Resolves the calendar-month period for an epoch timestamp in [timezoneId].
     */
    fun getMonthPeriodForTimestamp(
        timestampMillis: Long,
        timezoneId: String = "UTC"
    ): MonthPeriodBounds {
        val tz = resolveTimeZoneOrNull(timezoneId) ?: TimeZone.getTimeZone("UTC")
        val cal = GregorianCalendar(tz).apply {
            timeInMillis = timestampMillis
        }
        return getMonthPeriodBounds(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, tz.id)
    }

    /**
     * Determines which single verified agency binding (if any) owns a host transaction at [txTimestampMillis].
     * Enforces:
     * 1. Verified host-agency relationship (`verified == true`).
     * 2. Effective-date transfer window `[effectiveFromMillis, effectiveUntilMillis)` so a host
     *    transferred from Agency A to Agency B never has the same transaction credited to both.
     * 3. If the transaction carries an explicit `agencyUid`, it must match the active binding
     *    effective at `txTimestampMillis` (preventing cross-agency attribution).
     */
    fun resolveOwningAgencyBinding(
        tx: EligibleEarningTransaction,
        bindings: List<HostAgencyBindingWindow>
    ): HostAgencyBindingWindow? {
        if (tx.txId.isBlank() || tx.coinsAmount <= 0L) return null
        if (tx.status.lowercase(Locale.US) in INVALID_TX_STATUSES) return null
        if (tx.hostUid.isBlank()) return null

        val matchingWindows = bindings.filter { binding ->
            binding.verified &&
                binding.hostUid == tx.hostUid &&
                binding.agencyUid.isNotBlank() &&
                tx.timestampMillis >= binding.effectiveFromMillis &&
                (binding.effectiveUntilMillis <= 0L || tx.timestampMillis < binding.effectiveUntilMillis)
        }
        if (matchingWindows.isEmpty()) return null

        // If tx already stamped with an agencyUid, ensure it matches the verified binding window
        if (tx.agencyUid.isNotBlank()) {
            return matchingWindows.firstOrNull { it.agencyUid == tx.agencyUid }
        }
        // Otherwise pick the most recently effective binding covering tx.timestampMillis
        return matchingWindows.maxByOrNull { it.effectiveFromMillis }
    }

    /**
     * Aggregates eligible monthly host earnings and agency performance for a specific [period]
     * with strict anti-duplication, reversed/refunded exclusion, verified relationship enforcement,
     * and agency-transfer effective-date isolation.
     */
    fun aggregateMonthlyAgencyPerformance(
        period: MonthPeriodBounds,
        transactions: List<EligibleEarningTransaction>,
        bindings: List<HostAgencyBindingWindow>,
        agencies: Map<String, Pair<String, String>>, // agencyUid -> Pair(agencyIdCode, agencyName)
        config: AgencyCommissionConfig = AgencyCommissionConfig(),
        existingAdjustmentsByAgency: Map<String, Long> = emptyMap(),
        existingPaidByAgency: Map<String, Long> = emptyMap(),
        existingStatusByAgency: Map<String, String> = emptyMap()
    ): Pair<List<AgencyMonthlyPerformance>, List<HostMonthlyPerformance>> {
        val seenTxIds = HashSet<String>()

        data class MutableHostAcc(
            val binding: HostAgencyBindingWindow,
            var eligibleCoins: Long = 0L,
            var giftCoins: Long = 0L,
            var directSendCoins: Long = 0L,
            var txCount: Int = 0
        )

        val hostAccByKey = LinkedHashMap<String, MutableHostAcc>()

        // Pre-seed all verified host bindings so active/inactive host counts are accurate even at 0 coins
        for (binding in bindings) {
            if (!binding.verified || binding.agencyUid.isBlank() || binding.hostUid.isBlank()) continue
            // Include binding if it overlapped this period at all
            val bindingStartsBeforePeriodEnd = binding.effectiveFromMillis < period.endMillisExclusive
            val bindingEndsAfterPeriodStart =
                binding.effectiveUntilMillis <= 0L || binding.effectiveUntilMillis > period.startMillis
            if (!bindingStartsBeforePeriodEnd || !bindingEndsAfterPeriodStart) continue

            val key = "${binding.agencyUid}::${binding.hostUid}"
            hostAccByKey.putIfAbsent(key, MutableHostAcc(binding = binding))
        }

        // Process transactions within the calendar month strictly once per txId
        for (tx in transactions) {
            if (tx.txId.isBlank()) continue
            if (!seenTxIds.add(tx.txId)) continue // Anti-duplicate tx protection
            if (tx.timestampMillis < period.startMillis || tx.timestampMillis >= period.endMillisExclusive) continue
            if (tx.coinsAmount <= 0L) continue
            if (tx.status.lowercase(Locale.US) in INVALID_TX_STATUSES) continue

            val owningBinding = resolveOwningAgencyBinding(tx, bindings) ?: continue
            val key = "${owningBinding.agencyUid}::${owningBinding.hostUid}"
            val acc = hostAccByKey.getOrPut(key) { MutableHostAcc(binding = owningBinding) }
            acc.eligibleCoins += tx.coinsAmount
            if (tx.sourceType.equals("direct_send", ignoreCase = true)) {
                acc.directSendCoins += tx.coinsAmount
            } else {
                acc.giftCoins += tx.coinsAmount
            }
            acc.txCount += 1
        }

        val hostPerformances = hostAccByKey.values.map { acc ->
            val agencyMeta = agencies[acc.binding.agencyUid]
            val agencyCode = acc.binding.agencyIdCode.ifBlank { agencyMeta?.first.orEmpty() }
            val agencyName = acc.binding.agencyName.ifBlank { agencyMeta?.second.orEmpty() }
            HostMonthlyPerformance(
                id = "${period.monthKey}_${acc.binding.agencyUid}_${acc.binding.hostUid}",
                monthKey = period.monthKey,
                year = period.year,
                month = period.month,
                agencyUid = acc.binding.agencyUid,
                agencyIdCode = agencyCode,
                agencyName = agencyName,
                hostUid = acc.binding.hostUid,
                hostName = acc.binding.hostName,
                hostLalaId = acc.binding.hostLalaId,
                active = acc.binding.active,
                verifiedRelationship = acc.binding.verified,
                effectiveFromMillis = acc.binding.effectiveFromMillis,
                effectiveUntilMillis = acc.binding.effectiveUntilMillis,
                eligibleCoins = acc.eligibleCoins,
                giftCoins = acc.giftCoins,
                directSendCoins = acc.directSendCoins,
                txCount = acc.txCount
            )
        }.sortedByDescending { it.eligibleCoins }

        val hostsByAgency = hostPerformances.groupBy { it.agencyUid }
        val allAgencyUids = (agencies.keys + hostsByAgency.keys).distinct()

        val agencyPerformances = allAgencyUids.map { agencyUid ->
            val agencyHosts = hostsByAgency[agencyUid].orEmpty()
            val agencyMeta = agencies[agencyUid]
            val agencyCode = agencyMeta?.first.orEmpty()
                .ifBlank { agencyHosts.firstOrNull()?.agencyIdCode.orEmpty() }
            val agencyName = agencyMeta?.second.orEmpty()
                .ifBlank { agencyHosts.firstOrNull()?.agencyName.orEmpty().ifBlank { "Agency $agencyUid" } }

            // Only active or verified-period host earnings already validated by binding windows count
            val eligibleCoins = agencyHosts.sumOf { it.eligibleCoins }
            val eligibleGiftCoins = agencyHosts.sumOf { it.giftCoins }
            val eligibleDirectSendCoins = agencyHosts.sumOf { it.directSendCoins }
            val txCount = agencyHosts.sumOf { it.txCount }
            val activeHosts = agencyHosts.count { it.active }
            val inactiveHosts = agencyHosts.count { !it.active }

            val calc = calculateAgencyMonthlyCommission(
                eligibleCoins = eligibleCoins,
                config = config,
                adjustmentsTotal = existingAdjustmentsByAgency[agencyUid] ?: 0L,
                paidCommission = existingPaidByAgency[agencyUid] ?: 0L
            )

            AgencyMonthlyPerformance(
                id = "${period.monthKey}_$agencyUid",
                monthKey = period.monthKey,
                year = period.year,
                month = period.month,
                agencyUid = agencyUid,
                agencyIdCode = agencyCode,
                agencyName = agencyName,
                eligibleHostCoins = eligibleCoins,
                eligibleGiftCoins = eligibleGiftCoins,
                eligibleDirectSendCoins = eligibleDirectSendCoins,
                eligibleTxCount = txCount,
                activeHostCount = activeHosts,
                inactiveHostCount = inactiveHosts,
                totalHostCount = agencyHosts.size,
                achievedTierId = calc.resolvedTier.currentTier.tierId,
                achievedTierLabel = calc.resolvedTier.currentTier.label,
                commissionRatePercent = calc.resolvedTier.currentTier.ratePercent,
                nextTierLabel = calc.resolvedTier.nextTier?.label ?: "Max Tier Reached",
                nextTierMinCoins = calc.resolvedTier.nextTier?.minCoins ?: calc.resolvedTier.currentTier.minCoins,
                remainingToNextTier = calc.resolvedTier.remainingCoinsToNextTier,
                commissionableBase = calc.commissionableBase,
                estimatedCommission = calc.grossCommission,
                adjustedAmount = calc.adjustmentsTotal,
                netCommission = calc.netCommission,
                pendingCommission = calc.pendingCommission,
                paidCommission = calc.paidCommission,
                status = existingStatusByAgency[agencyUid] ?: "open",
                periodStartMillis = period.startMillis,
                periodEndMillis = period.endMillisExclusive,
                configVersion = config.version
            )
        }.sortedByDescending { it.eligibleHostCoins }

        return agencyPerformances to hostPerformances
    }

    /**
     * Builds an AgencyCommissionStatement snapshot from monthly performance & config.
     * Existing closed/paid statements must be preserved when config changes for future months.
     */
    fun buildAgencyStatement(
        perf: AgencyMonthlyPerformance,
        config: AgencyCommissionConfig,
        existingStatement: AgencyCommissionStatement? = null
    ): AgencyCommissionStatement {
        val stmtId = "stmt_${perf.monthKey}_${perf.agencyUid}"
        // Never overwrite an already closed/paid historical statement with a newer config
        if (existingStatement != null && existingStatement.status in setOf("closed", "paid", "reversed")) {
            return existingStatement
        }
        val adjustments = existingStatement?.adjustmentsTotal ?: perf.adjustedAmount
        val paid = existingStatement?.paidAmount ?: perf.paidCommission
        val calc = calculateAgencyMonthlyCommission(
            eligibleCoins = perf.eligibleHostCoins,
            config = config,
            adjustmentsTotal = adjustments,
            paidCommission = paid
        )
        return AgencyCommissionStatement(
            id = stmtId,
            statementRef = existingStatement?.statementRef?.ifBlank { "STMT-${perf.monthKey}-${perf.agencyIdCode.ifBlank { perf.agencyUid.take(6).uppercase(Locale.US) }}" }
                ?: "STMT-${perf.monthKey}-${perf.agencyIdCode.ifBlank { perf.agencyUid.take(6).uppercase(Locale.US) }}",
            monthKey = perf.monthKey,
            year = perf.year,
            month = perf.month,
            agencyUid = perf.agencyUid,
            agencyIdCode = perf.agencyIdCode,
            agencyName = perf.agencyName,
            eligibleHostCount = perf.totalHostCount,
            activeHostCount = perf.activeHostCount,
            totalEligibleCoins = perf.eligibleHostCoins,
            achievedTierLabel = calc.resolvedTier.currentTier.label,
            commissionRatePercent = calc.resolvedTier.currentTier.ratePercent,
            commissionableBase = calc.commissionableBase,
            grossCommission = calc.grossCommission,
            adjustmentsTotal = calc.adjustmentsTotal,
            netCommission = calc.netCommission,
            pendingAmount = calc.pendingCommission,
            paidAmount = calc.paidCommission,
            status = existingStatement?.status ?: perf.status,
            paymentRefId = existingStatement?.paymentRefId.orEmpty(),
            paidAtMillis = existingStatement?.paidAtMillis ?: 0L,
            approvedByUid = existingStatement?.approvedByUid.orEmpty(),
            approvedByName = existingStatement?.approvedByName.orEmpty(),
            closedAtMillis = existingStatement?.closedAtMillis ?: 0L,
            configVersionSnapshot = config.version,
            tiersSnapshot = config.tiers
        )
    }

    /**
     * Computes separate Team Commission for a parent role/upline without mixing it into
     * the agency's monthly tier commission ledger.
     * Uses explicitly configured rate (returns 0 if no rate configured in Admin Panel).
     */
    fun calculateSeparateTeamCommission(
        eligibleVolumeCoins: Long,
        configuredRoleRatePercent: Int,
        adjustmentsTotal: Long = 0L,
        paidCommission: Long = 0L
    ): Triple<Long, Long, Long> {
        val safeVol = eligibleVolumeCoins.coerceAtLeast(0L)
        val safeRate = configuredRoleRatePercent.coerceIn(0, 100)
        val earned = multiplyPercentExact(safeVol, safeRate)
        val net = (earned + adjustmentsTotal).coerceAtLeast(0L)
        val pending = (net - paidCommission.coerceAtLeast(0L)).coerceAtLeast(0L)
        return Triple(earned, net, pending)
    }

    /**
     * Validates an AgencyCommissionConfig before CEO saves it.
     */
    fun validateConfig(config: AgencyCommissionConfig): Result<AgencyCommissionConfig> {
        if (config.defaultRatePercent !in 0..100) {
            return Result.failure(IllegalArgumentException("Default rate must be between 0% and 100%."))
        }
        if (config.tiers.isEmpty()) {
            return Result.failure(IllegalArgumentException("At least one commission tier is required."))
        }
        val seenThresholds = HashSet<Long>()
        for (tier in config.tiers) {
            if (tier.label.isBlank()) {
                return Result.failure(IllegalArgumentException("Each tier must have a label."))
            }
            if (tier.minCoins < 0L) {
                return Result.failure(IllegalArgumentException("Tier threshold cannot be negative."))
            }
            if (tier.ratePercent !in 0..100) {
                return Result.failure(IllegalArgumentException("Tier rate must be between 0% and 100%."))
            }
            if (tier.enabled && !seenThresholds.add(tier.minCoins)) {
                return Result.failure(IllegalArgumentException("Duplicate threshold ${tier.minCoins} in enabled tiers."))
            }
        }
        val tzValid = resolveTimeZoneOrNull(config.timezoneId) != null
        if (!tzValid) {
            return Result.failure(IllegalArgumentException("Invalid timezone ID: ${config.timezoneId}"))
        }
        for ((role, rate) in config.teamRoleRates) {
            if (role.isBlank() || rate !in 0..100) {
                return Result.failure(IllegalArgumentException("Invalid team role rate for '$role': $rate%"))
            }
        }
        return Result.success(config.copy(tiers = config.tiers.sortedBy { it.minCoins }))
    }

    /**
     * Deterministic payment idempotency document ID preventing duplicate payout execution.
     */
    fun buildPaymentIdempotencyDocId(statementId: String, idempotencyKey: String): String {
        val cleanStmt = statementId.replace(Regex("[^a-zA-Z0-9_-]"), "")
        val cleanKey = idempotencyKey.replace(Regex("[^a-zA-Z0-9_-]"), "")
        return "cpay_${cleanStmt}_${cleanKey}"
    }

    /**
     * Generates RFC-4180 compliant CSV for Agency Monthly Reports.
     */
    fun generateAgencyMonthlyReportCsv(statements: List<AgencyCommissionStatement>): String {
        val sb = StringBuilder()
        sb.appendLine(
            "Statement Ref,Month,Agency Name,Agency ID,Eligible Hosts,Active Hosts," +
                "Total Eligible Coins,Achieved Tier,Rate %,Commissionable Base," +
                "Gross Commission,Adjustments,Net Commission,Pending,Paid,Status,Payment Ref"
        )
        for (s in statements) {
            sb.appendLine(
                listOf(
                    csvCell(s.statementRef),
                    csvCell(s.monthKey),
                    csvCell(s.agencyName),
                    csvCell(s.agencyIdCode.ifBlank { s.agencyUid }),
                    s.eligibleHostCount.toString(),
                    s.activeHostCount.toString(),
                    s.totalEligibleCoins.toString(),
                    csvCell(s.achievedTierLabel),
                    s.commissionRatePercent.toString(),
                    s.commissionableBase.toString(),
                    s.grossCommission.toString(),
                    s.adjustmentsTotal.toString(),
                    s.netCommission.toString(),
                    s.pendingAmount.toString(),
                    s.paidAmount.toString(),
                    csvCell(s.status),
                    csvCell(s.paymentRefId)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private fun csvCell(raw: String): String {
        val escaped = raw.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    /**
     * Overflow-safe integer percentage calculation: floor(amount * percent / 100).
     */
    fun multiplyPercentExact(amount: Long, percent: Int): Long {
        if (amount <= 0L || percent <= 0) return 0L
        val q = amount / 100L
        val r = amount % 100L
        return (q * percent.toLong()) + ((r * percent.toLong()) / 100L)
    }
}
