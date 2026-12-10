export type AdminNavKey =
  | "dashboard"
  | "owner_financial_security"
  | "policy_center"
  | "levels"
  | "users"
  | "coins"
  | "withdrawals"
  | "hosts_agencies"
  | "face_verification"
  | "virtual_store"
  | "fruit_roller"
  | "banners_broadcast"
  | "permissions_settings"
  | "reports_audit";

export const STAFF_PERMISSION_META = [
  { key: "permUserManagement", label: "User & Role Management", desc: "Search users, edit roles, ban/suspend/mute accounts" },
  { key: "permCoinManagement", label: "Coin & Recharge Control", desc: "Direct unlimited coin add/deduct and recharge approval" },
  { key: "permCoinSellerManagement", label: "Coin Seller Management", desc: "Assign coin sellers and manage seller inventory" },
  { key: "permGiftManagement", label: "Gift Economy Control", desc: "Manage gift catalog, prices, and gift analytics" },
  { key: "permHostAgencyManagement", label: "Host & Agency Control", desc: "Manage hosts, main agencies, sub-agencies, and transfers" },
  { key: "permAgentManagement", label: "Agent V1 & V2 Control", desc: "Manage Agent V1/V2 privileges, ranks, targets, and fraud alerts" },
  { key: "permCommissionManagement", label: "Monthly Commissions", desc: "Configure tiers, approve, pay, and reverse monthly statements" },
  { key: "permWithdrawalManagement", label: "Withdrawal Approvals", desc: "Approve, pay, or reject host diamond & agent withdrawals" },
  { key: "permFaceVerification", label: "Face Verification & Blue Tick", desc: "Review face scans, duplicate face alerts, and Blue Tick badges" },
  { key: "permBannerManagement", label: "Banner Management", desc: "Create, schedule, activate, and analyze global promo banners" },
  { key: "permVirtualStoreManagement", label: "Store, Frames & Entries", desc: "Manage frames, entry animations, bags, badges, unique IDs" },
  { key: "permBroadcastNotifications", label: "Broadcast Notifications", desc: "Publish official announcements and targeted system notices" },
  { key: "permReportsAnalytics", label: "Reports & Analytics", desc: "Access executive reports, KPIs, and CSV exports" },
  { key: "permAuditLogs", label: "Audit & Activity Logs", desc: "Inspect immutable admin activity logs and audit timelines" },
] as const;

export type StaffPermissionKey = (typeof STAFF_PERMISSION_META)[number]["key"];

export type StaffPermissionMap = Record<StaffPermissionKey, boolean>;

export interface AdminUserProfile {
  userId: string;
  lalaId: string;
  displayName: string;
  username: string;
  email: string;
  phoneNumber?: string;
  avatarUri: string;
  countryCode: string;
  role: string;
  accountStatus: string;
  status: string;
  coinsBalance: number;
  withdrawalDiamonds: number;
  pendingWithdrawalDiamonds: number;
  totalEarnedDiamonds: number;
  vipTier: number;
  wealthLevel: number;
  charmLevel: number;
  blueTickVerified: boolean;
  verifiedBadge: boolean;
  faceVerificationStatus: string;
  coinSellerActive: boolean;
  coinSellerCode: string;
  coinSellerBadge: boolean;
  bdBadge: boolean;
  agencyBadge: boolean;
  agencyId: string;
  agencyName: string;
  agentActive: boolean;
  assignedBadges: string[];
  assignedFrames: string[];
  equippedFrameId: string;
  equippedEntryEffectId?: string;
  createdAtMillis: number;
}

export interface CoinSellerRecord {
  uid: string;
  sellerCode: string;
  userName: string;
  lalaId: string;
  stockBalance: number;
  totalCoinsSold: number;
  dailyLimit: number;
  maxPerTx: number;
  commissionRate: number;
  active: boolean;
  updatedAtMillis: number;
}

export interface CoinRechargeRecord {
  id: string;
  userId: string;
  userName: string;
  lalaId?: string;
  coins: number;
  amountUsd: number;
  paymentMethod: string;
  referenceCode: string;
  status: string;
  createdAtMillis: number;
}

export interface EconomyLedgerRecord {
  id: string;
  txId: string;
  senderUid: string;
  senderName: string;
  receiverUid: string;
  receiverName: string;
  transactionType: string;
  coinAmount: number;
  diamondAmount: number;
  platformShareCoins: number;
  agencyCommissionCoins: number;
  giftName: string;
  previousBalance: number;
  newBalance: number;
  currency: string;
  status: string;
  note: string;
  createdAtMillis: number;
}

export interface WithdrawalRequestRecord {
  id: string;
  userId: string;
  userName: string;
  amountPoints: number;
  payoutMethod: string;
  accountHint: string;
  countryName?: string;
  currencyCode?: string;
  grossUsd?: number;
  feeUsd?: number;
  feePercent?: number;
  taxUsd?: number;
  taxPercent?: number;
  netUsd?: number;
  status: string;
  reviewedByName?: string;
  reviewNote?: string;
  createdAtMillis: number;
}

export interface AgentWithdrawalRecord {
  id: string;
  agentUid: string;
  agencyName: string;
  amountCoins: number;
  payoutMethod: string;
  accountDetails: string;
  status: string;
  reviewNote?: string;
  createdAtMillis: number;
}

export interface DiamondLedgerRecord {
  id: string;
  hostUid: string;
  hostName: string;
  senderUid: string;
  senderName: string;
  giftName: string;
  giftEmoji: string;
  quantity: number;
  coinsSpent: number;
  diamondsAwarded: number;
  platformShareCoins: number;
  diamondsBalanceAfter: number;
  status: string;
  createdAtMillis: number;
}

export interface HostRecord {
  id: string;
  userId: string;
  displayName: string;
  lalaId: string;
  agencyId: string;
  agencyName: string;
  status: string;
  totalDiamondsEarned: number;
  liveHoursThisMonth: number;
  validDaysThisMonth: number;
  verified: boolean;
}

export interface AgencyRecord {
  agentUid: string;
  agencyName: string;
  agencyIdCode: string;
  ownerName: string;
  agencyType: string;
  parentAgentUid: string;
  status: string;
  enabled: boolean;
  agentPrivilegeActive: boolean;
  agentPrivilegeStatus: string;
  canCreateSubAgency: boolean;
  canManageSubAgencies: boolean;
  canTransferAgencies: boolean;
  commissionRate: number;
  agentRank: string;
  hostsCount: number;
  subAgenciesCount: number;
  monthlyVolumeCoins: number;
  inviteCode: string;
}

export interface AgentWalletRecord {
  agentUid: string;
  agencyName: string;
  availableCoins: number;
  pendingCoins: number;
  totalEarnedCoins: number;
  withdrawnCoins: number;
  todayEarnedCoins: number;
  subAgencyCommissionTotal: number;
}

export interface MonthlyCommissionStatement {
  id: string;
  monthKey: string;
  agencyUid: string;
  agencyName: string;
  tierName: string;
  commissionPercent: number;
  eligibleCoinVolume: number;
  commissionCoins: number;
  status: string;
  reviewNote?: string;
  updatedAtMillis: number;
}

export interface FaceVerificationRequestRecord {
  id: string;
  userId: string;
  userName: string;
  userLalaId: string;
  userEmail: string;
  requestType: string;
  status: string;
  profilePhotoUrl: string;
  liveCaptureUrl: string;
  livenessScore: number;
  similarityScore: number;
  duplicateDetected: boolean;
  matchedDuplicateUid: string;
  matchedDuplicateLalaId: string;
  reason: string;
  reviewNote: string;
  reviewedByName: string;
  permanentlyBlocked: boolean;
  createdAtMillis: number;
}

export interface VirtualItemRecord {
  itemId: string;
  name: string;
  description: string;
  itemType: string;
  category: string;
  assetUrl: string;
  previewUrl: string;
  fileFormat: string;
  rarity: string;
  active: boolean;
  published?: boolean;
  archived?: boolean;
  status?: string;
  displayOrder: number;
  minVipTier: number;
  featured: boolean;
  storeVisible: boolean;
  priceCoins: number;
  durationDays: number;
  purchaseCount: number;
  options: Array<{ optionId: string; label: string; durationDays: number; priceCoins: number; permanent?: boolean }>;
}

export interface GiftCatalogRecord {
  id: string;
  name: string;
  emoji: string;
  category: string;
  priceCoins: number;
  receiverRewardPercent: number;
  platformSharePercent: number;
  animationUrl?: string;
  displayOrder: number;
  active: boolean;
  featured: boolean;
}

export interface PromoBannerRecord {
  id: string;
  title: string;
  subtitle: string;
  description: string;
  placement: string;
  placements: string[];
  mediaType: string;
  mediaUrl: string;
  thumbnailUrl: string;
  actionTarget: string;
  targetAudience: string;
  priority: number;
  active: boolean;
  startDate: string;
  endDate: string;
  impressions: number;
  clicks: number;
}

export interface OfficialAnnouncementRecord {
  id: string;
  title: string;
  body: string;
  audience: string;
  priority: string;
  pinned: boolean;
  active: boolean;
  createdByName: string;
  createdAtMillis: number;
}

export interface StaffRoleRecord {
  userId: string;
  userName: string;
  userEmail: string;
  lalaId: string;
  roleTitle: string;
  role: string;
  active: boolean;
  permissions: StaffPermissionMap;
  updatedAtMillis: number;
}

export type AuditLogSource =
  | "admin_audit_logs"
  | "auditLogs"
  | "ceoAdminAuditLogs"
  | "faceVerificationLogs"
  | "commissionAuditLogs";

export type AuditLogCategory = "manager" | "agency" | "financial" | "security" | "general";

export interface UnifiedAuditLogRecord {
  id: string;
  source: AuditLogSource;
  category: AuditLogCategory;
  actorUid: string;
  actorName: string;
  actorRole: string;
  actionType: string;
  affectedUserId: string;
  agencyId: string;
  targetResourceId: string;
  financialOperation: boolean;
  previousValue: string;
  newValue: string;
  previousNumericValue?: number;
  newNumericValue?: number;
  deltaAmount?: number;
  currency?: string;
  receiptRef?: string;
  reason?: string;
  summary: string;
  createdAtMillis: number;
}

export interface AuditStreamStatus {
  connectedSources: AuditLogSource[];
  restrictedSources: AuditLogSource[];
  lastSyncedAtMillis: number;
}

export interface SafetyReportRecord {
  id: string;
  reporterUid: string;
  targetType: string;
  targetId: string;
  reason: string;
  details: string;
  status: "open" | "reviewed" | "resolved";
  createdAtMillis: number;
}

export interface LiveRoomRecord {
  id: string;
  title: string;
  hostUid: string;
  hostName: string;
  viewerCount: number;
  status: string;
  roomType: string;
  totalGiftCoins: number;
}

export interface LevelConfigRecord {
  version: number;
  curveMultiplier: number;
  thresholds: number[];
  wealthThresholds: number[];
  charmThresholds: number[];
  vehicleLv31MinLevel: number;
  vehicleLv54MinLevel: number;
  levelRewardsEnabled: boolean;
  changeNote: string;
  updatedByUid: string;
  updatedByName: string;
  updatedAtMillis: number;
}

export interface AgencyBadgeAdminRecord {
  agencyUid: string;
  agencyName: string;
  agencyCode: string;
  badgeText: string;
  badgeLevel: number;
  badgeColorHex: string;
  status: "pending" | "approved" | "rejected";
  modificationsThisMonth: number;
  monthKey: string;
  minMonthlyIncomeRequired: number;
  current30dIncome: number;
  reviewNote: string;
  reviewedByUid: string;
  approvedAtMillis: number;
}

export interface HostInviteAdminRecord {
  id: string;
  agencyUid: string;
  agencyName: string;
  agencyCode: string;
  hostUid: string;
  hostName: string;
  hostLalaId: string;
  status: string;
  note: string;
  createdAtMillis: number;
}

export interface HostViolationAdminRecord {
  id: string;
  hostUid: string;
  hostName: string;
  agencyUid: string;
  violationType: string;
  severity: string;
  reason: string;
  evidenceUrl: string;
  penaltyDiamonds: number;
  banDurationHours: number;
  permanentBan: boolean;
  status: string;
  issuedByName: string;
  createdAtMillis: number;
}

export interface FinancialFreezeRecordDoc {
  id: string;
  freezeId: string;
  targetUid: string;
  targetAppId: string;
  targetName: string;
  targetAccountType: string;
  ownerUid: string;
  freezeMode: string;
  amountMode: string;
  assetType: string;
  frozenCoinsAmount: number;
  frozenRechargeCoinsAmount: number;
  frozenDiamondsAmount: number;
  frozenWithdrawalDiamondsAmount: number;
  status: string;
  reason: string;
  investigationCategory: string;
  investigationCaseId: string;
  relatedTransactionId: string;
  unfreezeReason: string;
  unfrozenAtMillis: number;
  createdAtMillis: number;
}

export interface FinancialInvestigationCaseDoc {
  id: string;
  caseId: string;
  targetUid: string;
  targetAppId: string;
  targetName: string;
  targetAccountType: string;
  ownerUid: string;
  category: string;
  status: string;
  restrictionStatus: string;
  reason: string;
  internalNotes: string;
  relatedTransactionId: string;
  privateEvidenceUrls: string[];
  humanReviewRequired: boolean;
  createdAtMillis: number;
  updatedAtMillis: number;
}

export interface FinancialRecoveryRecordDoc {
  id: string;
  recoveryId: string;
  ownerUid: string;
  sourceUid: string;
  sourceAppId: string;
  sourceName: string;
  originalTransactionId: string;
  assetType: "COINS" | "DIAMONDS";
  originalAmount: number;
  recoveredAmount: number;
  unrecoverableAmount: number;
  transferredAmount: number;
  partialRecovery: boolean;
  status: string;
  reason: string;
  idempotencyKey: string;
  createdAtMillis: number;
}

export interface FinancialRecoveryPoolDoc {
  id: string;
  assetType: "COINS" | "DIAMONDS";
  availableBalance: number;
  totalRecovered: number;
  totalTransferred: number;
  updatedAtMillis: number;
}

export interface SuspiciousTransactionAlertDoc {
  id: string;
  alertId: string;
  txId: string;
  targetUid: string;
  targetAppId: string;
  targetName: string;
  alertType: string;
  investigationCategory: string;
  severity: "low" | "medium" | "high";
  assetType: "COINS" | "DIAMONDS";
  amount: number;
  summary: string;
  reviewStatus: string;
  humanReviewRequired: boolean;
  createdAtMillis: number;
}

export interface OwnerFinancialAuditLogDoc {
  id: string;
  actionId: string;
  ownerUid: string;
  targetUid: string;
  targetAppId: string;
  actionType: string;
  assetType: string;
  amount: number;
  previousStatus: string;
  newStatus: string;
  reason: string;
  relatedTransactionId: string;
  idempotencyKey: string;
  createdAtMillis: number;
}

export interface OwnerResolvedAccountResult {
  uid: string;
  appId: string;
  displayName: string;
  avatarUri: string;
  accountType: string;
  accountStatus: string;
  matchedBy: string;
  wallet: {
    availableCoins: number;
    tradableCoins: number;
    sellerInventoryCoins: number;
    frozenCoins: number;
    frozenRechargeCoins: number;
    availableDiamonds: number;
    pendingWithdrawalDiamonds: number;
    frozenDiamonds: number;
    frozenWithdrawalDiamonds: number;
  };
  restriction: {
    financialFreezeActive: boolean;
    financialFreezeMode: string;
    coinFreezeActive: boolean;
    diamondFreezeActive: boolean;
    completeFinancialFreeze: boolean;
    financialFreezeReason: string;
  };
  recentTransactions: Array<Record<string, unknown>>;
}


