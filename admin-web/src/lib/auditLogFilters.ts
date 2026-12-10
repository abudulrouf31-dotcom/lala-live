import type { UnifiedAuditLogRecord } from "../types/admin";

export type ActivityTypeKey = "all" | "recharge" | "withdrawal" | "commission" | "gift";
export type ResolvedActivityType = Exclude<ActivityTypeKey, "all"> | "other";

export interface DateRangeBounds {
  startMillis: number | null;
  endMillis: number | null;
  isInverted: boolean;
}

/**
 * Classifies a unified Firestore audit log record into one of the four primary
 * financial/operational event types (Recharge, Withdrawal, Commission, Gift) or "other".
 */
export function classifyActivityType(record: UnifiedAuditLogRecord): ResolvedActivityType {
  const haystack = `${record.actionType} ${record.summary} ${record.reason}`.toLowerCase();

  if (
    haystack.includes("withdraw") ||
    haystack.includes("payout") ||
    haystack.includes("cashout") ||
    haystack.includes("cash_out")
  ) {
    return "withdrawal";
  }

  if (
    record.source === "commissionAuditLogs" ||
    haystack.includes("commission") ||
    haystack.includes("settlement") ||
    haystack.includes("tier_override") ||
    haystack.includes("agency_bonus") ||
    haystack.includes("referral_bonus") ||
    haystack.includes("monthly_statement")
  ) {
    return "commission";
  }

  if (
    haystack.includes("gift") ||
    haystack.includes("moment_gift") ||
    haystack.includes("live_gift") ||
    haystack.includes("party_gift") ||
    haystack.includes("lucky_gift")
  ) {
    return "gift";
  }

  if (
    haystack.includes("recharge") ||
    haystack.includes("topup") ||
    haystack.includes("top_up") ||
    haystack.includes("top-up") ||
    haystack.includes("coin_add") ||
    haystack.includes("add_coin") ||
    haystack.includes("coin_credit") ||
    haystack.includes("coin_seller_transfer") ||
    haystack.includes("coin_transfer") ||
    haystack.includes("buy_coin") ||
    haystack.includes("deposit")
  ) {
    return "recharge";
  }

  return "other";
}

export function matchesActivityType(
  record: UnifiedAuditLogRecord,
  activityType: ActivityTypeKey
): boolean {
  if (activityType === "all") return true;
  return classifyActivityType(record) === activityType;
}

/**
 * Formats a Date into `YYYY-MM-DD` in local time for `<input type="date" />`.
 */
export function toLocalDateInputValue(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, "0");
  const d = String(date.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}

/**
 * Parses inclusive local-day start (`00:00:00.000`) and end (`23:59:59.999`) timestamps
 * from `YYYY-MM-DD` date input strings.
 */
export function parseDateRangeBounds(startDate: string, endDate: string): DateRangeBounds {
  const parseLocalDay = (value: string, endOfDay: boolean): number | null => {
    const trimmed = value.trim();
    if (!/^\d{4}-\d{2}-\d{2}$/.test(trimmed)) return null;
    const [y, m, d] = trimmed.split("-").map(Number);
    const dt = endOfDay
      ? new Date(y, m - 1, d, 23, 59, 59, 999)
      : new Date(y, m - 1, d, 0, 0, 0, 0);
    return Number.isNaN(dt.getTime()) ? null : dt.getTime();
  };

  const rawStart = parseLocalDay(startDate, false);
  const rawEnd = parseLocalDay(endDate, true);
  const isInverted = rawStart !== null && rawEnd !== null && rawStart > rawEnd;

  return {
    startMillis: rawStart,
    endMillis: rawEnd,
    isInverted,
  };
}

/**
 * Checks whether an audit event timestamp falls inside the given inclusive date bounds.
 */
export function matchesDateRange(createdAtMillis: number, bounds: DateRangeBounds): boolean {
  if (bounds.startMillis === null && bounds.endMillis === null) return true;
  if (bounds.isInverted) return false;
  if (!createdAtMillis || createdAtMillis <= 0) return false;
  if (bounds.startMillis !== null && createdAtMillis < bounds.startMillis) return false;
  if (bounds.endMillis !== null && createdAtMillis > bounds.endMillis) return false;
  return true;
}
