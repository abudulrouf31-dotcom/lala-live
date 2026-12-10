import {
  collection,
  doc,
  getDoc,
  getDocs,
  limit,
  onSnapshot,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  deleteDoc,
  where,
  type Unsubscribe,
} from "firebase/firestore";
import { httpsCallable } from "firebase/functions";
import { ref, uploadBytes, getDownloadURL } from "firebase/storage";
import { getFirebaseServices } from "./firebase";
import type {
  AdminUserProfile,
  AgencyBadgeAdminRecord,
  AgencyRecord,
  AgentWalletRecord,
  AgentWithdrawalRecord,
  AuditLogCategory,
  AuditLogSource,
  AuditStreamStatus,
  CoinRechargeRecord,
  CoinSellerRecord,
  DiamondLedgerRecord,
  EconomyLedgerRecord,
  FaceVerificationRequestRecord,
  FinancialFreezeRecordDoc,
  FinancialInvestigationCaseDoc,
  FinancialRecoveryPoolDoc,
  FinancialRecoveryRecordDoc,
  GiftCatalogRecord,
  HostInviteAdminRecord,
  HostRecord,
  HostViolationAdminRecord,
  LevelConfigRecord,
  LiveRoomRecord,
  MonthlyCommissionStatement,
  OfficialAnnouncementRecord,
  OwnerFinancialAuditLogDoc,
  OwnerResolvedAccountResult,
  PromoBannerRecord,
  SafetyReportRecord,
  StaffPermissionMap,
  StaffRoleRecord,
  SuspiciousTransactionAlertDoc,
  UnifiedAuditLogRecord,
  VirtualItemRecord,
  WithdrawalRequestRecord,
} from "../types/admin";

function toMillis(val: unknown): number {
  if (typeof val === "number" && Number.isFinite(val)) return val;
  if (val && typeof val === "object" && "toMillis" in val && typeof (val as { toMillis: () => number }).toMillis === "function") {
    return (val as { toMillis: () => number }).toMillis();
  }
  return 0;
}

export function mapUserDoc(id: string, d: Record<string, unknown>): AdminUserProfile {
  return {
    userId: id,
    lalaId: String(d.lalaId || ""),
    displayName: String(d.displayName || "User"),
    username: String(d.username || ""),
    email: String(d.email || ""),
    phoneNumber: String(d.phoneNumber || ""),
    avatarUri: String(d.avatarUri || ""),
    countryCode: String(d.countryCode || "PK"),
    role: String(d.role || "user"),
    accountStatus: String(d.accountStatus || d.status || "active"),
    status: String(d.status || d.accountStatus || "active"),
    coinsBalance: Number(d.coinsBalance || 0),
    withdrawalDiamonds: Number(d.withdrawalDiamonds ?? d.rewardPointsBalance ?? 0),
    pendingWithdrawalDiamonds: Number(d.pendingWithdrawalDiamonds || 0),
    totalEarnedDiamonds: Number(d.totalEarnedDiamonds || 0),
    vipTier: Number(d.vipTier || 0),
    wealthLevel: Number(d.wealthLevel || 1),
    charmLevel: Number(d.charmLevel || 1),
    blueTickVerified: Boolean(d.blueTickVerified || d.verifiedBadge),
    verifiedBadge: Boolean(d.verifiedBadge || d.blueTickVerified),
    faceVerificationStatus: String(d.faceVerificationStatus || "unverified"),
    coinSellerActive: Boolean(d.coinSellerActive),
    coinSellerCode: String(d.coinSellerCode || ""),
    coinSellerBadge: Boolean(d.coinSellerBadge),
    bdBadge: Boolean(d.bdBadge),
    agencyBadge: Boolean(d.agencyBadge),
    agencyId: String(d.agencyId || ""),
    agencyName: String(d.agencyName || ""),
    agentActive: Boolean(d.agentActive),
    assignedBadges: Array.isArray(d.assignedBadges) ? d.assignedBadges.map(String) : [],
    assignedFrames: Array.isArray(d.assignedFrames) ? d.assignedFrames.map(String) : [],
    equippedFrameId: String(d.equippedFrameId || ""),
    equippedEntryEffectId: String(d.equippedEntryEffectId || ""),
    createdAtMillis: toMillis(d.createdAtMillis ?? d.createdAt),
  };
}

export async function callCloudFn<TReq, TRes = Record<string, unknown>>(name: string, payload: TReq): Promise<TRes> {
  const { functions } = getFirebaseServices();
  const fn = httpsCallable<TReq, TRes>(functions, name);
  const res = await fn(payload);
  return res.data;
}

export async function callOptionalAdminApi<TRes = Record<string, unknown>>(
  path: string,
  options: { method?: string; body?: unknown } = {}
): Promise<TRes | null> {
  const baseUrl = String(import.meta.env.VITE_ADMIN_API_BASE_URL || "").trim().replace(/\/$/, "");
  if (!baseUrl) return null;
  const { auth } = getFirebaseServices();
  const idToken = await auth.currentUser?.getIdToken();
  if (!idToken) throw new Error("Not authenticated.");
  const res = await fetch(`${baseUrl}${path}`, {
    method: options.method || "GET",
    headers: {
      "Content-Type": "application/json",
      Authorization: `Bearer ${idToken}`,
    },
    body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
  });
  const json = await res.json();
  if (!res.ok) {
    throw new Error(json?.error || `Admin API error (${res.status})`);
  }
  return json as TRes;
}

function resolveOfficialStorageFolder(folder: string): string {
  const clean = String(folder || "").trim().toLowerCase();
  if (clean === "banners") return "official/banners";
  if (clean === "announcements") return "official/announcements";
  if (clean === "frames") return "official/frames";
  if (clean === "entries") return "official/entries";
  if (clean === "effects") return "official/effects";
  if (clean === "badges") return "official/badges";
  return "official/virtual_items";
}

function resolveUploadContentType(file: File): string {
  if (file.type && file.type.trim().length > 0) return file.type;
  const ext = file.name.split(".").pop()?.toLowerCase() || "";
  if (ext === "png") return "image/png";
  if (ext === "jpg" || ext === "jpeg") return "image/jpeg";
  if (ext === "webp") return "image/webp";
  if (ext === "gif") return "image/gif";
  if (ext === "mp4") return "video/mp4";
  if (ext === "webm") return "video/webm";
  if (ext === "json" || ext === "lottie") return "application/json";
  return "application/octet-stream";
}

export async function uploadAdminMediaFile(folder: string, file: File): Promise<string> {
  const { storage } = getFirebaseServices();
  const cleanName = file.name.replace(/[^a-zA-Z0-9._-]/g, "_").slice(0, 64);
  const targetFolder = resolveOfficialStorageFolder(folder);
  const path = `${targetFolder}/${Date.now()}_${cleanName}`;
  const storageRef = ref(storage, path);
  await uploadBytes(storageRef, file, { contentType: resolveUploadContentType(file) });
  return getDownloadURL(storageRef);
}

// ---------- REAL-TIME SUBSCRIPTIONS (PAGE-SCOPED — NEVER LOADED ALL AT ONCE) ----------

export function subscribeUsers(
  maxRows: number,
  onData: (rows: AdminUserProfile[]) => void,
  onErr?: (err: Error) => void
): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(
    query(collection(db, "users"), limit(maxRows)),
    (snap) => {
      const list = snap.docs
        .map((d) => mapUserDoc(d.id, d.data()))
        .sort((a, b) => b.coinsBalance - a.coinsBalance);
      onData(list);
    },
    (e) => onErr?.(e)
  );
}

export function subscribeCoinSellers(onData: (rows: CoinSellerRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "coinSellers"), limit(300)), (snap) => {
    onData(
      snap.docs.map((docSnap) => {
        const d = docSnap.data();
        return {
          uid: docSnap.id,
          sellerCode: String(d.sellerCode || ""),
          userName: String(d.userName || d.displayName || "Coin Seller"),
          lalaId: String(d.lalaId || ""),
          stockBalance: Number(d.stockBalance || 0),
          totalCoinsSold: Number(d.totalCoinsSold || 0),
          dailyLimit: Number(d.dailyLimit || 0),
          maxPerTx: Number(d.maxPerTx || 0),
          commissionRate: Number(d.commissionRate || 0),
          active: d.active !== false,
          updatedAtMillis: toMillis(d.updatedAtMillis ?? d.updatedAt),
        };
      })
    );
  });
}

export function subscribeCoinRecharges(onData: (rows: CoinRechargeRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "coinRecharges"), limit(250)), (snap) => {
    const rows = snap.docs.map((docSnap) => {
      const d = docSnap.data();
      return {
        id: docSnap.id,
        userId: String(d.userId || ""),
        userName: String(d.userName || "User"),
        lalaId: String(d.lalaId || ""),
        coins: Number(d.coins || d.amountCoins || 0),
        amountUsd: Number(d.amountUsd || d.priceUsd || 0),
        paymentMethod: String(d.paymentMethod || d.provider || "Manual"),
        referenceCode: String(d.referenceCode || d.receiptId || docSnap.id),
        status: String(d.status || "pending"),
        createdAtMillis: toMillis(d.createdAtMillis ?? d.createdAt),
      };
    });
    rows.sort((a, b) => b.createdAtMillis - a.createdAtMillis);
    onData(rows);
  });
}

export function subscribeEconomyLedger(onData: (rows: EconomyLedgerRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "coinEconomyLedger"), limit(300)), (snap) => {
    const rows = snap.docs.map((docSnap) => {
      const d = docSnap.data();
      return {
        id: docSnap.id,
        txId: String(d.txId || docSnap.id),
        senderUid: String(d.senderUid || ""),
        senderName: String(d.senderName || ""),
        receiverUid: String(d.receiverUid || ""),
        receiverName: String(d.receiverName || ""),
        transactionType: String(d.transactionType || ""),
        coinAmount: Number(d.coinAmount || 0),
        diamondAmount: Number(d.diamondAmount || 0),
        platformShareCoins: Number(d.platformShareCoins || 0),
        agencyCommissionCoins: Number(d.agencyCommissionCoins || 0),
        giftName: String(d.giftName || ""),
        previousBalance: Number(d.previousBalance || 0),
        newBalance: Number(d.newBalance || 0),
        currency: String(d.currency || "COINS"),
        status: String(d.status || "completed"),
        note: String(d.note || ""),
        createdAtMillis: toMillis(d.createdAtMillis ?? d.createdAt),
      };
    });
    rows.sort((a, b) => b.createdAtMillis - a.createdAtMillis);
    onData(rows);
  });
}

export function subscribeHostWithdrawals(onData: (rows: WithdrawalRequestRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "withdrawalRequests"), limit(300)), (snap) => {
    const rows = snap.docs.map((docSnap) => {
      const d = docSnap.data();
      return {
        id: docSnap.id,
        userId: String(d.userId || ""),
        userName: String(d.userName || "Host"),
        amountPoints: Number(d.amountPoints || 0),
        payoutMethod: String(d.payoutMethod || "Bank Transfer"),
        accountHint: String(d.accountHint || ""),
        countryName: String(d.countryName || ""),
        currencyCode: String(d.currencyCode || "USD"),
        grossUsd: Number(d.grossUsd || 0),
        feeUsd: Number(d.feeUsd || 0),
        feePercent: Number(d.feePercent || 0),
        taxUsd: Number(d.taxUsd || 0),
        taxPercent: Number(d.taxPercent || 0),
        netUsd: Number(d.netUsd ?? d.netUsdPayout ?? 0),
        status: String(d.status || "pending"),
        reviewedByName: String(d.reviewedByName || ""),
        reviewNote: String(d.reviewNote || ""),
        createdAtMillis: toMillis(d.createdAtMillis ?? d.createdAt),
      };
    });
    rows.sort((a, b) => b.createdAtMillis - a.createdAtMillis);
    onData(rows);
  });
}

export function subscribeAgentWithdrawals(onData: (rows: AgentWithdrawalRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "agentWithdrawals"), limit(250)), (snap) => {
    const rows = snap.docs.map((docSnap) => {
      const d = docSnap.data();
      return {
        id: docSnap.id,
        agentUid: String(d.agentUid || ""),
        agencyName: String(d.agencyName || "Agency"),
        amountCoins: Number(d.amountCoins || 0),
        payoutMethod: String(d.payoutMethod || "Bank"),
        accountDetails: String(d.accountDetails || d.accountHint || ""),
        status: String(d.status || "pending"),
        reviewNote: String(d.reviewNote || ""),
        createdAtMillis: toMillis(d.createdAtMillis ?? d.createdAt),
      };
    });
    rows.sort((a, b) => b.createdAtMillis - a.createdAtMillis);
    onData(rows);
  });
}

export function subscribeDiamondLedger(onData: (rows: DiamondLedgerRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "diamondLedger"), limit(250)), (snap) => {
    const rows = snap.docs.map((docSnap) => {
      const d = docSnap.data();
      return {
        id: docSnap.id,
        hostUid: String(d.hostUid || ""),
        hostName: String(d.hostName || "Host"),
        senderUid: String(d.senderUid || ""),
        senderName: String(d.senderName || "User"),
        giftName: String(d.giftName || "Gift"),
        giftEmoji: String(d.giftEmoji || "🎁"),
        quantity: Number(d.quantity || 1),
        coinsSpent: Number(d.coinsSpent || 0),
        diamondsAwarded: Number(d.diamondsAwarded || 0),
        platformShareCoins: Number(d.platformShareCoins || 0),
        diamondsBalanceAfter: Number(d.diamondsBalanceAfter || 0),
        status: String(d.status || "credited"),
        createdAtMillis: toMillis(d.createdAtMillis ?? d.createdAt),
      };
    });
    rows.sort((a, b) => b.createdAtMillis - a.createdAtMillis);
    onData(rows);
  });
}

export function subscribeHosts(onData: (rows: HostRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "hosts"), limit(300)), (snap) => {
    onData(
      snap.docs.map((docSnap) => {
        const d = docSnap.data();
        return {
          id: docSnap.id,
          userId: String(d.userId || docSnap.id),
          displayName: String(d.displayName || d.hostName || "Host"),
          lalaId: String(d.lalaId || ""),
          agencyId: String(d.agencyId || d.agencyUid || ""),
          agencyName: String(d.agencyName || ""),
          status: String(d.status || "approved"),
          totalDiamondsEarned: Number(d.totalDiamondsEarned || d.totalEarnedDiamonds || 0),
          liveHoursThisMonth: Number(d.liveHoursThisMonth || 0),
          validDaysThisMonth: Number(d.validDaysThisMonth || 0),
          verified: Boolean(d.verified),
        };
      })
    );
  });
}

export function subscribeAgencies(onData: (rows: AgencyRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "agents"), limit(400)), (snap) => {
    onData(
      snap.docs.map((docSnap) => {
        const d = docSnap.data();
        return {
          agentUid: docSnap.id,
          agencyName: String(d.agencyName || "Agency"),
          agencyIdCode: String(d.agencyIdCode || d.inviteCode || docSnap.id.slice(0, 8)),
          ownerName: String(d.ownerName || d.displayName || ""),
          agencyType: String(d.agencyType || (d.parentAgentUid ? "sub_agency" : "main_agency")),
          parentAgentUid: String(d.parentAgentUid || ""),
          status: String(d.status || "pending"),
          enabled: d.enabled !== false,
          agentPrivilegeActive: Boolean(d.agentPrivilegeActive),
          agentPrivilegeStatus: String(d.agentPrivilegeStatus || (d.agentPrivilegeActive ? "active" : "revoked")),
          canCreateSubAgency: Boolean(d.canCreateSubAgency),
          canManageSubAgencies: Boolean(d.canManageSubAgencies),
          canTransferAgencies: Boolean(d.canTransferAgencies),
          commissionRate: Number(d.commissionRate || 0),
          agentRank: String(d.agentRank || d.rank || "C"),
          hostsCount: Number(d.hostsCount || 0),
          subAgenciesCount: Number(d.subAgenciesCount || 0),
          monthlyVolumeCoins: Number(d.monthlyVolumeCoins || 0),
          inviteCode: String(d.inviteCode || ""),
        };
      })
    );
  });
}

export function subscribeAgentWallets(onData: (rows: AgentWalletRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "agentWallets"), limit(300)), (snap) => {
    onData(
      snap.docs.map((docSnap) => {
        const d = docSnap.data();
        return {
          agentUid: docSnap.id,
          agencyName: String(d.agencyName || "Agency"),
          availableCoins: Number(d.availableCoins || 0),
          pendingCoins: Number(d.pendingCoins || 0),
          totalEarnedCoins: Number(d.totalEarnedCoins || 0),
          withdrawnCoins: Number(d.withdrawnCoins || 0),
          todayEarnedCoins: Number(d.todayEarnedCoins || 0),
          subAgencyCommissionTotal: Number(d.subAgencyCommissionTotal || 0),
        };
      })
    );
  });
}

export function subscribeMonthlyCommissions(onData: (rows: MonthlyCommissionStatement[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "monthlyCommissionStatements"), limit(300)), (snap) => {
    const rows = snap.docs.map((docSnap) => {
      const d = docSnap.data();
      return {
        id: docSnap.id,
        monthKey: String(d.monthKey || ""),
        agencyUid: String(d.agencyUid || d.agentUid || ""),
        agencyName: String(d.agencyName || "Agency"),
        tierName: String(d.tierName || "Tier 1"),
        commissionPercent: Number(d.commissionPercent || 0),
        eligibleCoinVolume: Number(d.eligibleCoinVolume || 0),
        commissionCoins: Number(d.commissionCoins || 0),
        status: String(d.status || "open"),
        reviewNote: String(d.reviewNote || ""),
        updatedAtMillis: toMillis(d.updatedAtMillis ?? d.updatedAt),
      };
    });
    rows.sort((a, b) => b.monthKey.localeCompare(a.monthKey) || b.commissionCoins - a.commissionCoins);
    onData(rows);
  });
}

export function subscribeFaceVerificationRequests(
  onData: (rows: FaceVerificationRequestRecord[]) => void
): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "faceVerificationRequests"), limit(300)), (snap) => {
    const rows = snap.docs.map((docSnap) => {
      const d = docSnap.data();
      return {
        id: docSnap.id,
        userId: String(d.userId || ""),
        userName: String(d.userName || "User"),
        userLalaId: String(d.userLalaId || ""),
        userEmail: String(d.userEmail || ""),
        requestType: String(d.requestType || "initial_registration"),
        status: String(d.status || "pending"),
        profilePhotoUrl: String(d.profilePhotoUrl || ""),
        liveCaptureUrl: String(d.liveCaptureUrl || d.liveScanPhotoUrl || ""),
        livenessScore: Number(d.livenessScore || 0),
        similarityScore: Number(d.similarityScore || d.matchConfidence || 0),
        duplicateDetected: Boolean(d.duplicateDetected),
        matchedDuplicateUid: String(d.matchedDuplicateUid || d.duplicateOwnerUid || ""),
        matchedDuplicateLalaId: String(d.matchedDuplicateLalaId || ""),
        reason: String(d.reason || d.userNote || ""),
        reviewNote: String(d.reviewNote || ""),
        reviewedByName: String(d.reviewedByName || ""),
        permanentlyBlocked: Boolean(d.permanentlyBlocked),
        createdAtMillis: toMillis(d.createdAtMillis ?? d.createdAt),
      };
    });
    rows.sort((a, b) => b.createdAtMillis - a.createdAtMillis);
    onData(rows);
  });
}

export function subscribeVirtualItems(onData: (rows: VirtualItemRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "virtual_items"), limit(300)), (snap) => {
    const rows: VirtualItemRecord[] = snap.docs.map((docSnap) => {
      const d = docSnap.data();
      const opts = Array.isArray(d.durationOptions)
        ? d.durationOptions
        : Array.isArray(d.options)
          ? d.options
          : [];
      const archived = Boolean(d.archived) || d.status === "removed";
      const published = d.published !== false && d.active !== false && !archived;
      const status = archived ? "removed" : published ? "active" : "inactive";
      return {
        itemId: String(d.itemId || docSnap.id),
        name: String(d.name || "Item"),
        description: String(d.description || ""),
        itemType: String(d.itemType || "profile_frame"),
        category: String(d.category || "profile_frames"),
        assetUrl: String(d.assetUrl || ""),
        previewUrl: String(d.previewUrl || d.assetUrl || ""),
        fileFormat: String(d.fileFormat || "png"),
        rarity: String(d.rarity || "epic"),
        active: published,
        published,
        archived,
        status,
        displayOrder: Number(d.displayOrder ?? 100),
        minVipTier: Number(d.minVipTier ?? 0),
        featured: Boolean(d.featured),
        storeVisible: published,
        priceCoins: Number(d.priceCoins || opts[0]?.priceCoins || 0),
        durationDays: Number(d.durationDays ?? opts[0]?.durationDays ?? 7),
        purchaseCount: Number(d.purchaseCount || 0),
        options: opts,
      };
    });
    rows.sort((a, b) => Number(a.archived) - Number(b.archived) || a.displayOrder - b.displayOrder);
    onData(rows);
  });
}

export function subscribeGiftCatalog(onData: (rows: GiftCatalogRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "giftCatalog"), limit(200)), (snap) => {
    const rows = snap.docs.map((docSnap) => {
      const d = docSnap.data();
      return {
        id: docSnap.id,
        name: String(d.name || "Gift"),
        emoji: String(d.emoji || "🎁"),
        category: String(d.category || "Hot"),
        priceCoins: Number(d.coinCost || d.priceCoins || d.costCoins || 0),
        receiverRewardPercent: Number(d.receiverRewardPercent || 70),
        platformSharePercent: Number(d.platformSharePercent || 30),
        animationUrl: String(d.animationUrl || ""),
        displayOrder: Number(d.displayOrder ?? 100),
        active: d.enabled !== false && d.active !== false && d.deleted !== true,
        featured: Boolean(d.featured),
      };
    });
    rows.sort((a, b) => Number(!a.active) - Number(!b.active) || a.displayOrder - b.displayOrder || a.priceCoins - b.priceCoins);
    onData(rows);
  });
}

export function subscribePromoBanners(onData: (rows: PromoBannerRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "promoBanners"), limit(150)), (snap) => {
    const rows = snap.docs.map((docSnap) => {
      const d = docSnap.data();
      return {
        id: docSnap.id,
        title: String(d.title || "Banner"),
        subtitle: String(d.subtitle || ""),
        description: String(d.description || ""),
        placement: String(d.placement || "all"),
        placements: Array.isArray(d.placements) ? d.placements.map(String) : [String(d.placement || "all")],
        mediaType: String(d.mediaType || "image"),
        mediaUrl: String(d.mediaUrl || ""),
        thumbnailUrl: String(d.thumbnailUrl || ""),
        actionTarget: String(d.actionTarget || ""),
        targetAudience: String(d.targetAudience || "all"),
        priority: Number(d.priority || 10),
        active: d.active !== false,
        startDate: String(d.startDate || ""),
        endDate: String(d.endDate || ""),
        impressions: Number(d.impressions || 0),
        clicks: Number(d.clicks || 0),
      };
    });
    rows.sort((a, b) => b.priority - a.priority);
    onData(rows);
  });
}

export function subscribeAnnouncements(onData: (rows: OfficialAnnouncementRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "officialAnnouncements"), limit(100)), (snap) => {
    const rows = snap.docs.map((docSnap) => {
      const d = docSnap.data();
      return {
        id: docSnap.id,
        title: String(d.title || ""),
        body: String(d.body || d.message || ""),
        audience: String(d.audience || "all"),
        priority: String(d.priority || "normal"),
        pinned: Boolean(d.pinned),
        active: d.active !== false,
        createdByName: String(d.createdByName || "CEO"),
        createdAtMillis: toMillis(d.createdAtMillis ?? d.createdAt),
      };
    });
    rows.sort((a, b) => b.createdAtMillis - a.createdAtMillis);
    onData(rows);
  });
}

export function subscribeLiveRooms(onData: (rows: LiveRoomRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "liveRooms"), where("status", "==", "live"), limit(120)), (snap) => {
    onData(
      snap.docs.map((docSnap) => {
        const d = docSnap.data();
        return {
          id: docSnap.id,
          title: String(d.title || "Live Room"),
          hostUid: String(d.hostUid || d.ownerUid || ""),
          hostName: String(d.hostName || "Host"),
          viewerCount: Number(d.viewerCount || 0),
          status: String(d.status || "live"),
          roomType: String(d.roomType || "video"),
          totalGiftCoins: Number(d.totalGiftCoins || 0),
        };
      })
    );
  });
}

export function subscribeStaffRoles(onData: (rows: StaffRoleRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "staffRoles"), limit(150)), (snap) => {
    onData(
      snap.docs.map((docSnap) => {
        const d = docSnap.data();
        const permissions: StaffPermissionMap = {
          permUserManagement: Boolean(d.permUserManagement),
          permCoinManagement: Boolean(d.permCoinManagement),
          permCoinSellerManagement: Boolean(d.permCoinSellerManagement),
          permGiftManagement: Boolean(d.permGiftManagement),
          permHostAgencyManagement: Boolean(d.permHostAgencyManagement),
          permAgentManagement: Boolean(d.permAgentManagement),
          permCommissionManagement: Boolean(d.permCommissionManagement),
          permWithdrawalManagement: Boolean(d.permWithdrawalManagement),
          permFaceVerification: Boolean(d.permFaceVerification),
          permBannerManagement: Boolean(d.permBannerManagement),
          permVirtualStoreManagement: Boolean(d.permVirtualStoreManagement),
          permBroadcastNotifications: Boolean(d.permBroadcastNotifications),
          permReportsAnalytics: Boolean(d.permReportsAnalytics),
          permAuditLogs: Boolean(d.permAuditLogs),
        };
        return {
          userId: docSnap.id,
          userName: String(d.userName || "Staff"),
          userEmail: String(d.userEmail || ""),
          lalaId: String(d.lalaId || ""),
          roleTitle: String(d.roleTitle || "Admin"),
          role: String(d.role || "admin"),
          active: d.active !== false,
          permissions,
          updatedAtMillis: toMillis(d.updatedAtMillis ?? d.updatedAt),
        };
      })
    );
  });
}

const AUDIT_SOURCES: Array<{ source: AuditLogSource; orderField: "createdAtMillis" | "createdAt" }> = [
  { source: "admin_audit_logs", orderField: "createdAtMillis" },
  { source: "auditLogs", orderField: "createdAt" },
  { source: "ceoAdminAuditLogs", orderField: "createdAtMillis" },
  { source: "faceVerificationLogs", orderField: "createdAt" },
  { source: "commissionAuditLogs", orderField: "createdAt" },
];

function classifyAuditCategory(
  source: AuditLogSource,
  actorRole: string,
  actionType: string,
  agencyId: string,
  financialOperation: boolean
): AuditLogCategory {
  const role = actorRole.toLowerCase();
  const action = actionType.toLowerCase();
  if (source === "faceVerificationLogs" || action.includes("face") || action.includes("ban") || action.includes("suspend")) {
    return "security";
  }
  if (
    source === "commissionAuditLogs" ||
    Boolean(agencyId) ||
    role.includes("agency") ||
    role.includes("agent") ||
    action.includes("agency") ||
    action.includes("agent") ||
    action.includes("host") ||
    action.includes("commission")
  ) {
    return "agency";
  }
  if (financialOperation || action.includes("coin") || action.includes("withdraw") || action.includes("diamond") || action.includes("payout")) {
    return "financial";
  }
  if (
    role.includes("manager") ||
    role.includes("admin") ||
    role.includes("ceo") ||
    role.includes("staff") ||
    source === "admin_audit_logs" ||
    source === "ceoAdminAuditLogs"
  ) {
    return "manager";
  }
  return "general";
}

function mapAuditDoc(source: AuditLogSource, id: string, d: Record<string, unknown>): UnifiedAuditLogRecord {
  const actorRole = String(d.adminRole || d.actorRole || (source === "ceoAdminAuditLogs" ? "ceo" : "admin"));
  const actionType = String(d.actionType || d.action || source);
  const agencyId = String(d.agencyId || d.agentUid || "");
  const financialOperation = Boolean(d.financialOperation || source === "commissionAuditLogs");
  const previousValue = String(d.previousValue ?? d.previousStatus ?? d.statusBefore ?? "");
  const newValue = String(d.newValue ?? d.newStatus ?? d.statusAfter ?? "");
  const reason = String(d.reason || "");

  return {
    id,
    source,
    category: classifyAuditCategory(source, actorRole, actionType, agencyId, financialOperation),
    actorUid: String(d.adminUid || d.actorUid || ""),
    actorName: String(d.adminName || d.actorName || (source === "ceoAdminAuditLogs" ? "CEO" : "Admin")),
    actorRole,
    actionType,
    affectedUserId: String(d.affectedUserId || d.userId || d.targetUid || ""),
    agencyId,
    targetResourceId: String(d.targetResourceId || d.targetId || d.agencyId || d.requestId || id),
    financialOperation,
    previousValue,
    newValue,
    previousNumericValue: typeof d.previousNumericValue === "number" ? d.previousNumericValue : undefined,
    newNumericValue: typeof d.newNumericValue === "number" ? d.newNumericValue : undefined,
    deltaAmount: typeof d.deltaAmount === "number" ? d.deltaAmount : undefined,
    currency: String(d.currency || ""),
    receiptRef: String(d.receiptRef || ""),
    reason,
    summary: String(d.summary || d.details || d.reason || d.note || actionType || "Admin modification"),
    createdAtMillis: toMillis(d.createdAtMillis ?? d.timestamp ?? d.createdAt),
  };
}

/**
 * Subscribes in real time (`onSnapshot`) to all 5 immutable Firestore admin/agency/commission
 * audit log collections, merging and sorting newest-first on every snapshot update.
 * Gracefully degrades per collection if a sub-admin lacks access to CEO-only ledgers.
 */
export function subscribeUnifiedAuditLogs(
  limitPerSource: number,
  onData: (rows: UnifiedAuditLogRecord[]) => void,
  onStatus?: (status: AuditStreamStatus) => void
): Unsubscribe {
  const { db } = getFirebaseServices();
  const buckets = new Map<AuditLogSource, UnifiedAuditLogRecord[]>();
  const connected = new Set<AuditLogSource>();
  const restricted = new Set<AuditLogSource>();
  const unsubs: Unsubscribe[] = [];

  const emitMerged = () => {
    const merged: UnifiedAuditLogRecord[] = [];
    buckets.forEach((list) => merged.push(...list));
    merged.sort((a, b) => b.createdAtMillis - a.createdAtMillis);
    onData(merged);
    onStatus?.({
      connectedSources: Array.from(connected),
      restrictedSources: Array.from(restricted),
      lastSyncedAtMillis: Date.now(),
    });
  };

  AUDIT_SOURCES.forEach(({ source, orderField }) => {
    const q = query(collection(db, source), orderBy(orderField, "desc"), limit(limitPerSource));
    const unsub = onSnapshot(
      q,
      (snap) => {
        connected.add(source);
        restricted.delete(source);
        buckets.set(
          source,
          snap.docs.map((docSnap) => mapAuditDoc(source, docSnap.id, docSnap.data() as Record<string, unknown>))
        );
        emitMerged();
      },
      () => {
        // Gracefully fall back if a ledger is restricted for this role (e.g. CEO-only faceVerificationLogs)
        connected.delete(source);
        restricted.add(source);
        buckets.set(source, []);
        emitMerged();
      }
    );
    unsubs.push(unsub);
  });

  return () => {
    unsubs.forEach((fn) => {
      try {
        fn();
      } catch {
        // Ignore teardown errors
      }
    });
  };
}

export async function fetchUnifiedAuditHistory(limitPerSource = 80): Promise<UnifiedAuditLogRecord[]> {
  const { db } = getFirebaseServices();
  const snaps = await Promise.all(
    AUDIT_SOURCES.map(({ source, orderField }) =>
      getDocs(query(collection(db, source), orderBy(orderField, "desc"), limit(limitPerSource))).catch(() => null)
    )
  );
  const merged: UnifiedAuditLogRecord[] = [];
  snaps.forEach((snap, idx) => {
    if (!snap) return;
    const { source } = AUDIT_SOURCES[idx];
    snap.docs.forEach((docSnap) => {
      merged.push(mapAuditDoc(source, docSnap.id, docSnap.data() as Record<string, unknown>));
    });
  });
  merged.sort((a, b) => b.createdAtMillis - a.createdAtMillis);
  return merged;
}

export function subscribeSafetyReports(
  limitCount: number,
  onData: (rows: SafetyReportRecord[]) => void,
  onError?: (err: Error) => void
): Unsubscribe {
  const { db } = getFirebaseServices();
  const q = query(collection(db, "reports"), orderBy("createdAt", "desc"), limit(limitCount));
  return onSnapshot(
    q,
    (snap) => {
      const rows: SafetyReportRecord[] = snap.docs.map((docSnap) => {
        const d = docSnap.data();
        const rawStatus = String(d.status || "open").toLowerCase();
        const status: SafetyReportRecord["status"] =
          rawStatus === "resolved" ? "resolved" : rawStatus === "reviewed" ? "reviewed" : "open";
        return {
          id: docSnap.id,
          reporterUid: String(d.reporterUid || ""),
          targetType: String(d.targetType || "user"),
          targetId: String(d.targetId || ""),
          reason: String(d.reason || "Safety report"),
          details: String(d.details || ""),
          status,
          createdAtMillis: toMillis(d.createdAtMillis ?? d.createdAt),
        };
      });
      onData(rows);
    },
    (err) => onError?.(err)
  );
}

export async function updateSafetyReportStatus(
  reportId: string,
  status: "open" | "reviewed" | "resolved"
): Promise<void> {
  const { db } = getFirebaseServices();
  await updateDoc(doc(db, "reports", reportId), { status });
}

// ---------- DIRECT ADMIN WRITES FOR CATALOGS, BANNERS, RECHARGES, SETTINGS ----------

async function bumpCentralConfigVersion(
  domain: string,
  actionType: string,
  targetResourceId: string,
  summary: string
): Promise<number> {
  const { db, auth } = getFirebaseServices();
  const uid = auth.currentUser?.uid || "";
  const actorName = auth.currentUser?.displayName || auth.currentUser?.email || "CEO Admin";
  const settingsRef = doc(db, "appSettings", "global");
  const snap = await getDoc(settingsRef).catch(() => null);
  const current = snap?.exists() ? snap.data() : {};
  const nextVersion = Math.max(0, Number(current.configVersion || 0)) + 1;
  const now = Date.now();
  await setDoc(
    settingsRef,
    {
      ...DEFAULT_GLOBAL_APP_SETTINGS,
      ...current,
      configVersion: nextVersion,
      lastChangedDomain: domain,
      updatedByUid: uid,
      updatedByName: actorName.slice(0, 60),
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
  await setDoc(doc(db, "configVersions", `v_${nextVersion}_${now}`), {
    version: nextVersion,
    domain,
    summary: summary.slice(0, 280),
    actorUid: uid,
    actorName: actorName.slice(0, 60),
    actorRole: "ceo",
    previousJson: "",
    newJson: summary.slice(0, 2000),
    createdAtMillis: now,
    createdAt: serverTimestamp(),
  }).catch(() => {});
  await setDoc(doc(db, "admin_audit_logs", `cfg_${nextVersion}_${now}`), {
    adminUid: uid,
    adminName: actorName.slice(0, 60),
    adminRole: "ceo",
    actionType: actionType.slice(0, 48),
    affectedUserId: "platform_config",
    targetResourceId: targetResourceId.slice(0, 120),
    financialOperation: domain === "economy_settings" || domain === "gift_catalog" || domain === "coin_packages",
    previousValue: "previous",
    newValue: summary.slice(0, 240),
    summary: `[v${nextVersion}] ${summary}`.slice(0, 280),
    createdAtMillis: now,
    timestamp: serverTimestamp(),
  }).catch(() => {});
  return nextVersion;
}

export async function saveGiftCatalogItem(item: Partial<GiftCatalogRecord> & { id?: string }): Promise<void> {
  const { db } = getFirebaseServices();
  const id = item.id || `gc_${Date.now().toString(36)}`;
  const coins = Math.max(1, Math.floor(Number(item.priceCoins || 100)));
  const recvPct = Math.max(1, Math.min(99, Math.floor(Number(item.receiverRewardPercent || 70))));
  const platPct = 100 - recvPct;
  const isEnabled = item.active !== false;
  await setDoc(
    doc(db, "giftCatalog", id),
    {
      name: String(item.name || "Luxury Gift").trim().slice(0, 60),
      emoji: String(item.emoji || "👑").trim().slice(0, 16),
      category: String(item.category || "Hot").trim().slice(0, 32),
      coinCost: coins,
      priceCoins: coins,
      effectLabel: String(item.animationUrl ? "Animated Gift" : "Live Room Gift").slice(0, 80),
      receiverRewardPercent: recvPct,
      platformSharePercent: platPct,
      animationUrl: String(item.animationUrl || "").trim(),
      displayOrder: Math.max(0, Math.min(100000, Math.floor(Number(item.displayOrder ?? 100)))),
      enabled: isEnabled,
      active: isEnabled,
      deleted: !isEnabled,
      featured: Boolean(item.featured),
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
  await bumpCentralConfigVersion("gift_catalog", "config_gift_update", `giftCatalog/${id}`, `Updated gift ${item.name || id} (${coins}c, enabled=${isEnabled})`);
}

export async function removeGiftCatalogItem(id: string, name: string): Promise<void> {
  const { db } = getFirebaseServices();
  await setDoc(
    doc(db, "giftCatalog", id),
    {
      enabled: false,
      active: false,
      deleted: true,
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
  await bumpCentralConfigVersion("gift_catalog", "config_gift_remove", `giftCatalog/${id}`, `Removed gift ${name || id} from catalog`);
}

export async function saveVirtualStoreItem(item: Partial<VirtualItemRecord> & { itemId?: string }): Promise<string> {
  const { db, auth } = getFirebaseServices();
  const rawType = String(item.itemType || "profile_frame").trim().toLowerCase();
  const normalizedType = rawType === "bag_item" ? "bag" : rawType;
  const allowedTypes = new Set([
    "gift",
    "profile_frame",
    "entry_animation",
    "name_decoration",
    "badge",
    "chat_bubble",
    "room_decoration",
    "effect",
    "vip_decoration",
    "id_frame",
    "live_frame",
    "bag",
    "unique_id",
    "custom",
  ]);
  const safeType = allowedTypes.has(normalizedType) ? normalizedType : "profile_frame";
  const prefixMap: Record<string, string> = {
    gift: "GIFT",
    profile_frame: "FRAME",
    entry_animation: "ENTRY",
    name_decoration: "NAME",
    badge: "BADGE",
    chat_bubble: "BUBBLE",
    room_decoration: "ROOM",
    effect: "EFFECT",
    vip_decoration: "VIPDEC",
    id_frame: "IDFRAME",
    live_frame: "LIVEFRAME",
    bag: "BAG",
    unique_id: "UID",
    custom: "ITEM",
  };
  const prefix = prefixMap[safeType] || "ITEM";
  const itemId = (item.itemId || `${prefix}-${Date.now().toString(36).toUpperCase()}`).replace(/[^a-zA-Z0-9_-]/g, "");
  const priceCoins = Math.max(0, Math.floor(Number(item.priceCoins || 0)));
  const durationDays = Math.max(0, Math.floor(Number(item.durationDays ?? 7)));
  const displayOrder = Math.max(0, Math.min(100000, Math.floor(Number(item.displayOrder ?? 100))));
  const minVipTier = Math.max(0, Math.min(10, Math.floor(Number(item.minVipTier ?? 0))));
  const rawFormat = String(item.fileFormat || "png").trim().toLowerCase();
  const safeFormat = ["png", "gif", "webp", "mp4", "json", "svga"].includes(rawFormat) ? rawFormat : "png";
  const assetUrl = String(item.assetUrl || "").trim();
  if (assetUrl.length < 8) {
    throw new Error("Please upload an asset image/animation or provide a valid HTTPS asset URL.");
  }

  const normalizedOptions =
    Array.isArray(item.options) && item.options.length > 0
      ? item.options.map((opt, idx) => ({
          optionId: String(opt.optionId || `opt_${idx + 1}`),
          label: String(opt.label || (Number(opt.durationDays) === 0 ? "Permanent" : `${opt.durationDays} Days`)),
          durationDays: Math.max(0, Math.floor(Number(opt.durationDays || 0))),
          priceCoins: Math.max(0, Math.floor(Number(opt.priceCoins || 0))),
          permanent: Number(opt.durationDays || 0) === 0,
          active: true,
        }))
      : [
          {
            optionId: `opt_${durationDays}d`,
            label: durationDays === 0 ? "Permanent" : `${durationDays} Days`,
            durationDays,
            priceCoins,
            permanent: durationDays === 0,
            active: true,
          },
        ];

  const refDoc = doc(db, "virtual_items", itemId);
  const existingSnap = await getDoc(refDoc).catch(() => null);
  const existingData = existingSnap?.exists() ? existingSnap.data() : null;
  const nowMs = Date.now();
  const isArchived = Boolean(item.archived) || item.status === "removed";
  const isPublished = !isArchived && item.active !== false && item.storeVisible !== false;
  const status = isArchived ? "removed" : isPublished ? "active" : "inactive";

  const payload: Record<string, unknown> = {
    itemId,
    name: String(item.name || "VIP Item").trim().slice(0, 80),
    description: String(item.description || "").trim().slice(0, 240),
    itemType: safeType,
    category: String(item.category || "profile_frames"),
    assetUrl,
    previewUrl: String(item.previewUrl || assetUrl).trim(),
    fileFormat: safeFormat,
    rarity: String(item.rarity || "epic"),
    active: isPublished,
    published: isPublished,
    archived: isArchived,
    status,
    displayOrder,
    minVipTier,
    featured: Boolean(item.featured),
    storeVisible: isPublished,
    priceCoins,
    durationDays,
    durationOptions: normalizedOptions,
    options: normalizedOptions,
    createdByUid: existingData?.createdByUid || auth.currentUser?.uid || "",
    createdByName: existingData?.createdByName || auth.currentUser?.displayName || "CEO",
    createdAtMillis: Number(existingData?.createdAtMillis || nowMs),
    updatedAtMillis: nowMs,
    createdAt: existingData?.createdAt || serverTimestamp(),
    updatedAt: serverTimestamp(),
  };

  await setDoc(refDoc, payload, { merge: true });
  await bumpCentralConfigVersion("virtual_store", "config_store_item_update", `virtual_items/${itemId}`, `Updated virtual store item ${payload.name} (${safeType}, status=${status}, order=${displayOrder})`);
  return itemId;
}

export async function setVirtualStoreItemStatus(
  itemId: string,
  name: string,
  status: "active" | "inactive" | "removed"
): Promise<void> {
  const { db } = getFirebaseServices();
  const published = status === "active";
  const archived = status === "removed";
  await setDoc(
    doc(db, "virtual_items", itemId),
    {
      status,
      active: published,
      published,
      archived,
      storeVisible: published,
      updatedAtMillis: Date.now(),
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
  await bumpCentralConfigVersion(
    "virtual_store",
    `config_store_item_${status}`,
    `virtual_items/${itemId}`,
    `Set store item ${name || itemId} status to ${status}`
  );
}

export async function savePromoBanner(banner: Partial<PromoBannerRecord> & { id?: string }): Promise<string> {
  const { db, auth } = getFirebaseServices();
  const id = (banner.id || `bnr_${Date.now().toString(36)}`).replace(/[^a-zA-Z0-9_-]/g, "");
  const placements =
    Array.isArray(banner.placements) && banner.placements.length > 0
      ? banner.placements
      : [String(banner.placement || "all")];
  const validPlacements = new Set(["all", "explore_top", "square_top", "party_banner", "live_room_banner"]);
  const primaryPlacement = validPlacements.has(placements[0]) ? placements[0] : "all";
  const refDoc = doc(db, "promoBanners", id);
  const existingSnap = await getDoc(refDoc).catch(() => null);
  const existingData = existingSnap?.exists() ? existingSnap.data() : null;
  const isActive = banner.active !== false;

  await setDoc(
    refDoc,
    {
      title: String(banner.title || "LALA LIVE Campaign").trim().slice(0, 80),
      subtitle: String(banner.subtitle || "").trim().slice(0, 160),
      description: String(banner.description || "").trim().slice(0, 320),
      placement: primaryPlacement,
      placements: placements.slice(0, 6),
      mediaType: String(banner.mediaType || "image") === "video" ? "video" : "image",
      mediaUrl: String(banner.mediaUrl || "").trim(),
      thumbnailUrl: String(banner.thumbnailUrl || banner.mediaUrl || "").trim(),
      actionTarget: String(banner.actionTarget || "ranking").trim().slice(0, 240),
      targetAudience: String(banner.targetAudience || "all"),
      priority: Math.max(0, Math.min(1000, Math.floor(Number(banner.priority || 50)))),
      active: isActive,
      published: isActive,
      promoCategory: "banner",
      impressions: Math.max(0, Math.floor(Number(existingData?.impressions ?? banner.impressions ?? 0))),
      clicks: Math.max(0, Math.floor(Number(existingData?.clicks ?? banner.clicks ?? 0))),
      startDate: String(banner.startDate || "").slice(0, 24),
      endDate: String(banner.endDate || "").slice(0, 24),
      autoPlay: true,
      createdByUid: existingData?.createdByUid || auth.currentUser?.uid || "",
      createdAt: existingData?.createdAt || serverTimestamp(),
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
  await bumpCentralConfigVersion("promo_banners", "config_banner_update", `promoBanners/${id}`, `Published banner ${banner.title || id} (${primaryPlacement})`);
  return id;
}

export async function publishOfficialAnnouncement(params: {
  title: string;
  body: string;
  actionLabel?: string;
  actionTarget?: string;
  imageUrl?: string;
  themeKey?: string;
}): Promise<string> {
  const { db, auth } = getFirebaseServices();
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("CEO authentication required.");
  const id = `ann_${Date.now().toString(36)}`;
  const now = new Date();
  const dateLabel = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}-${String(now.getDate()).padStart(2, "0")} ${String(now.getHours()).padStart(2, "0")}:${String(now.getMinutes()).padStart(2, "0")}`;
  const payload: Record<string, unknown> = {
    title: params.title.trim().slice(0, 120),
    body: params.body.trim().slice(0, 1500),
    dateLabel,
    actionLabel: (params.actionLabel || "Check for Details").trim().slice(0, 60),
    actionTarget: (params.actionTarget || "gift_center").trim().slice(0, 60),
    themeKey: (params.themeKey || "magic_feast").trim().slice(0, 40),
    active: true,
    createdByUid: uid,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  };
  if (params.imageUrl && params.imageUrl.trim().length > 0) {
    payload.imageUrl = params.imageUrl.trim().slice(0, 248000);
  }
  await setDoc(doc(db, "officialAnnouncements", id), payload);
  await bumpCentralConfigVersion("announcements", "config_announcement_create", `officialAnnouncements/${id}`, `Published announcement ${params.title}`);
  return id;
}

export async function deletePromoBanner(id: string): Promise<void> {
  const { db } = getFirebaseServices();
  await deleteDoc(doc(db, "promoBanners", id));
  await bumpCentralConfigVersion("promo_banners", "config_banner_delete", `promoBanners/${id}`, `Deleted banner ${id}`);
}

export async function terminateLiveRoom(roomId: string, reason: string): Promise<void> {
  const { db } = getFirebaseServices();
  await updateDoc(doc(db, "liveRooms", roomId), {
    status: "ended",
    endedAtMillis: Date.now(),
    bannerText: String(reason || "Terminated by CEO Admin").slice(0, 160),
    moderationLocked: true,
    updatedAt: serverTimestamp(),
  });
}

export async function reviewCoinRecharge(
  recharge: CoinRechargeRecord,
  action: "approved" | "rejected",
  reason: string
): Promise<void> {
  const { db } = getFirebaseServices();
  if (action === "approved") {
    await callCloudFn("adminAdjustUserCoins", {
      targetUid: recharge.userId,
      amountCoins: recharge.coins,
      direction: "add",
      reason: `Recharge approved (${recharge.referenceCode}) ${reason}`.trim(),
      idempotencyKey: `rech_${recharge.id}`,
    });
  }
  await updateDoc(doc(db, "coinRecharges", recharge.id), {
    status: action,
    reviewNote: String(reason || "").slice(0, 200),
    updatedAt: serverTimestamp(),
  });
}

export const DEFAULT_GLOBAL_APP_SETTINGS: Record<string, unknown> = {
  appName: "Lala Live",
  announcementText: "Welcome to Lala Live — Official Global Live Streaming Platform",
  maintenanceMode: false,
  registrationOpen: true,
  twoFactorEnforced: false,
  minWithdrawalPoints: 10000,
  defaultAgencyCommission: 4,
  defaultHostCommission: 50,
  receiverRewardPercent: 70,
  platformSharePercent: 30,
  pointToCoinRate: 100,
  separateRewardWallet: true,
  allowMultiAgency: false,
  callsEnabled: true,
  partyRoomsEnabled: true,
  requireFaceVerificationForLive: false,
  requireProfileAndCoverForLive: false,
  coinPackagesSummary: "1,000 | 5,000 | 10,000 | 50,000 | 100,000 Coins",
  vipConfigSummary: "VIP 1 (1.2k) • VIP 2 (3.5k) • VIP 3 (8.8k) • VIP 4 (18k)",
  supportHours: "24/7 Official Support",
  termsVersion: "2026.1",
};

export async function fetchGlobalSettings(): Promise<Record<string, unknown>> {
  const { db } = getFirebaseServices();
  const snap = await getDoc(doc(db, "appSettings", "global"));
  return snap.exists() ? { ...DEFAULT_GLOBAL_APP_SETTINGS, ...snap.data() } : { ...DEFAULT_GLOBAL_APP_SETTINGS };
}

export async function saveGlobalSettings(patch: Record<string, unknown>): Promise<void> {
  const { db, auth } = getFirebaseServices();
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("CEO authentication required.");
  const refDoc = doc(db, "appSettings", "global");
  const existingSnap = await getDoc(refDoc).catch(() => null);
  const base = existingSnap?.exists()
    ? { ...DEFAULT_GLOBAL_APP_SETTINGS, ...existingSnap.data() }
    : { ...DEFAULT_GLOBAL_APP_SETTINGS };

  const merged: Record<string, unknown> = {
    ...base,
    ...patch,
  };
  const receiverPct = Math.max(
    1,
    Math.min(
      99,
      Math.floor(
        Number(
          patch.receiverRewardPercent ??
            patch.hostRewardPercent ??
            merged.receiverRewardPercent ??
            70
        )
      )
    )
  );
  merged.receiverRewardPercent = receiverPct;
  merged.platformSharePercent = Math.max(1, Math.min(99, 100 - receiverPct));
  merged.minWithdrawalPoints = Math.max(1000, Math.floor(Number(merged.minWithdrawalPoints || 10000)));
  merged.defaultAgencyCommission = Math.max(0, Math.min(50, Math.floor(Number(merged.defaultAgencyCommission ?? 4))));
  merged.defaultHostCommission = Math.max(0, Math.min(80, Math.floor(Number(merged.defaultHostCommission ?? 50))));
  merged.pointToCoinRate = Math.max(1, Math.min(1000, Math.floor(Number(merged.pointToCoinRate || 100))));
  merged.appName = String(merged.appName || "Lala Live").trim().slice(0, 40) || "Lala Live";
  merged.announcementText = String(merged.announcementText || "").trim().slice(0, 240);
  merged.coinPackagesSummary = String(merged.coinPackagesSummary || "").slice(0, 240);
  merged.vipConfigSummary = String(merged.vipConfigSummary || "").slice(0, 240);
  merged.supportHours = String(merged.supportHours || "24/7 Official Support").slice(0, 60);
  merged.termsVersion = String(merged.termsVersion || "2026.1").slice(0, 32);
  merged.maintenanceMode = Boolean(merged.maintenanceMode);
  merged.registrationOpen = merged.registrationOpen !== false;
  merged.twoFactorEnforced = Boolean(merged.twoFactorEnforced);
  merged.separateRewardWallet = merged.separateRewardWallet !== false;
  merged.allowMultiAgency = Boolean(merged.allowMultiAgency);
  merged.callsEnabled = merged.callsEnabled !== false;
  merged.partyRoomsEnabled = merged.partyRoomsEnabled !== false;
  merged.requireFaceVerificationForLive = Boolean(merged.requireFaceVerificationForLive);
  merged.requireProfileAndCoverForLive = Boolean(merged.requireProfileAndCoverForLive);
  const nextVersion = Math.max(0, Number(base.configVersion || 0)) + 1;
  merged.configVersion = nextVersion;
  merged.lastChangedDomain = "economy_settings";
  merged.updatedByName = (auth.currentUser?.displayName || auth.currentUser?.email || "CEO Admin").slice(0, 60);
  delete merged.hostRewardPercent;

  await setDoc(
    refDoc,
    {
      ...merged,
      updatedByUid: uid,
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
}

export interface PaymentGatewaySettings {
  merchantEnabled: boolean;
  googlePlayEnabled: boolean;
  localPayEnabled: boolean;
  googlePlayMerchantId: string;
  localPayApiBaseUrl: string;
  localPayWebhookConfigured: boolean;
  autoCreditEnabled: boolean;
}

export const DEFAULT_PAYMENT_GATEWAY_SETTINGS: PaymentGatewaySettings = {
  merchantEnabled: true,
  googlePlayEnabled: false,
  localPayEnabled: false,
  googlePlayMerchantId: "",
  localPayApiBaseUrl: "",
  localPayWebhookConfigured: false,
  autoCreditEnabled: true,
};

export async function fetchPaymentGatewaySettings(): Promise<PaymentGatewaySettings> {
  const { db } = getFirebaseServices();
  const snap = await getDoc(doc(db, "appSettings", "paymentGateways"));
  if (!snap.exists()) return { ...DEFAULT_PAYMENT_GATEWAY_SETTINGS };
  const d = snap.data();
  return {
    merchantEnabled: d.merchantEnabled !== undefined ? Boolean(d.merchantEnabled) : true,
    googlePlayEnabled: d.googlePlayEnabled !== undefined ? Boolean(d.googlePlayEnabled) : false,
    localPayEnabled: d.localPayEnabled !== undefined ? Boolean(d.localPayEnabled) : false,
    googlePlayMerchantId: String(d.googlePlayMerchantId || ""),
    localPayApiBaseUrl: String(d.localPayApiBaseUrl || ""),
    localPayWebhookConfigured: Boolean(d.localPayWebhookConfigured),
    autoCreditEnabled: d.autoCreditEnabled !== undefined ? Boolean(d.autoCreditEnabled) : true,
  };
}

export async function savePaymentGatewaySettings(patch: PaymentGatewaySettings): Promise<void> {
  const { db, auth } = getFirebaseServices();
  await setDoc(
    doc(db, "appSettings", "paymentGateways"),
    {
      merchantEnabled: Boolean(patch.merchantEnabled),
      googlePlayEnabled: Boolean(patch.googlePlayEnabled),
      localPayEnabled: Boolean(patch.localPayEnabled),
      googlePlayMerchantId: String(patch.googlePlayMerchantId || "").trim().slice(0, 120),
      localPayApiBaseUrl: String(patch.localPayApiBaseUrl || "").trim().slice(0, 300),
      localPayWebhookConfigured: Boolean(patch.localPayWebhookConfigured),
      autoCreditEnabled: Boolean(patch.autoCreditEnabled),
      updatedByUid: auth.currentUser?.uid || "",
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
}

export async function fetchCollectionList(colName: string, maxRows = 120): Promise<Array<Record<string, unknown> & { id: string }>> {
  const { db } = getFirebaseServices();
  const snap = await getDocs(query(collection(db, colName), limit(maxRows)));
  return snap.docs.map((d) => ({ id: d.id, ...d.data() }));
}

export async function updateCollectionDoc(colName: string, docId: string, patch: Record<string, unknown>): Promise<void> {
  const { db } = getFirebaseServices();
  await setDoc(doc(db, colName, docId), { ...patch, updatedAt: serverTimestamp() }, { merge: true });
}

export function exportRowsToCsv(filename: string, rows: Array<Record<string, unknown>>): void {
  if (!rows.length) return;
  const headers = Object.keys(rows[0]);
  const escapeCell = (v: unknown) => {
    const s = String(v ?? "").replace(/"/g, '""');
    return /[",\n]/.test(s) ? `"${s}"` : s;
  };
  const csv = [
    headers.join(","),
    ...rows.map((r) => headers.map((h) => escapeCell(r[h])).join(",")),
  ].join("\n");
  const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

export function defaultWealthThresholds(): number[] {
  const exactPrefix = [
    0, 500, 1300, 2500, 4500, 16500, 36500, 66500, 106500, 156500,
    216500, 376500, 556500, 756500, 976500, 1216500, 1480000, 1770000, 2090000, 2440000,
    2830000, 3250000, 3720000, 4240000, 4800000, 5420000, 6110000, 6860000, 7690000, 8600000,
    9600000, 10710000, 11920000, 13250000, 14720000, 16340000, 18110000, 20070000, 22220000, 24580000,
    27180000, 30040000, 33190000, 36650000, 40460000, 44640000, 49250000, 54320000, 59890000, 66020000,
    72770000, 80190000, 88350000, 97320000, 107200000, 118060000, 130010000, 143150000, 157610000, 173510000,
    191010000, 210250000, 231420000, 254700000, 280310000, 308490000, 339480000, 373570000,
    411070000, 452320000, 497700000, 547620000, 602530000, 662930000, 729370000, 802450000,
    882840000, 971270000, 1068540000, 1175540000, 1293240000, 1422710000,
    1565020000, 1721660000, 1893970000, 2083510000, 2292000000, 2521340000,
    2773620000, 3051130000, 3356380000, 3692160000, 4061520000, 4467810000,
    4914740000, 5406350000, 5947130000, 6541990000, 7196330000, 7916100000,
  ];
  const out = [...exactPrefix];
  let current = out[out.length - 1];
  for (let lvl = out.length; lvl <= 150; lvl++) {
    const nextRaw = Math.floor(current * 1.075);
    const rounded = Math.floor((nextRaw + 500000) / 1000000) * 1000000;
    current = Math.max(current + 1000000, rounded);
    out.push(current);
  }
  return out;
}

export function defaultCharmThresholds(): number[] {
  const exactPrefix = [
    0, 15000, 65000, 165000, 465000, 1015000, 2015000, 4015000, 7015000, 11015000,
    16015000, 22015000, 29015000, 37015000, 46015000, 56015000, 67020000, 79120000, 92430000, 107070000,
    123170000, 140890000, 160370000, 181810000, 205390000, 231330000, 259860000, 291240000, 325760000, 363740000,
    405510000, 451460000, 502010000, 557610000,
  ];
  const out = [...exactPrefix];
  let current = out[out.length - 1];
  for (let lvl = out.length; lvl <= 150; lvl++) {
    const nextRaw = Math.floor(current * 1.085);
    const rounded = Math.floor((nextRaw + 50000) / 100000) * 100000;
    current = Math.max(current + 100000, rounded);
    out.push(current);
  }
  return out;
}

function parseNumericThresholds(raw: unknown): number[] | null {
  if (!Array.isArray(raw) || raw.length < 10) return null;
  const nums = raw.map((v) => Math.max(0, Math.floor(Number(v) || 0)));
  if (nums[0] !== 0) return null;
  for (let i = 1; i < nums.length; i++) {
    if (nums[i] <= nums[i - 1]) return null;
  }
  return nums;
}

export function subscribeLevelConfig(
  onData: (cfg: LevelConfigRecord) => void,
  onError?: (err: Error) => void
): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(
    doc(db, "levelConfigs", "current"),
    (snap) => {
      const defWealth = defaultWealthThresholds();
      const defCharm = defaultCharmThresholds();
      if (!snap.exists()) {
        onData({
          version: 1,
          curveMultiplier: 100,
          thresholds: defWealth,
          wealthThresholds: defWealth,
          charmThresholds: defCharm,
          vehicleLv31MinLevel: 31,
          vehicleLv54MinLevel: 54,
          levelRewardsEnabled: true,
          changeNote: "Default LALA LIVE Lv.0–Lv.150 configuration",
          updatedByUid: "",
          updatedByName: "System",
          updatedAtMillis: 0,
        });
        return;
      }
      const d = snap.data();
      const parsedWealth = parseNumericThresholds(d.wealthThresholds);
      const parsedLegacy = parseNumericThresholds(d.thresholds);
      const isOldQuadratic =
        parsedLegacy !== null &&
        parsedLegacy.length === 100 &&
        parsedLegacy[1] === 100 &&
        parsedLegacy[2] === 400;
      const wealthThresholds = parsedWealth || (!isOldQuadratic && parsedLegacy ? parsedLegacy : defWealth);
      const charmThresholds = parseNumericThresholds(d.charmThresholds) || defCharm;
      onData({
        version: Number(d.version || 1),
        curveMultiplier: Math.max(1, Number(d.curveMultiplier || 100)),
        thresholds: wealthThresholds,
        wealthThresholds,
        charmThresholds,
        vehicleLv31MinLevel: Math.max(1, Number(d.vehicleLv31MinLevel || 31)),
        vehicleLv54MinLevel: Math.max(2, Number(d.vehicleLv54MinLevel || 54)),
        levelRewardsEnabled: d.levelRewardsEnabled !== undefined ? Boolean(d.levelRewardsEnabled) : true,
        changeNote: String(d.changeNote || ""),
        updatedByUid: String(d.updatedByUid || ""),
        updatedByName: String(d.updatedByName || "CEO"),
        updatedAtMillis: toMillis(d.updatedAtMillis ?? d.updatedAt),
      });
    },
    (err) => onError?.(err)
  );
}

export async function saveLevelConfig(
  draft: {
    currentVersion: number;
    wealthThresholds: number[];
    charmThresholds: number[];
    vehicleLv31MinLevel: number;
    vehicleLv54MinLevel: number;
    levelRewardsEnabled: boolean;
  },
  changeNote: string
): Promise<number> {
  const { db, auth } = getFirebaseServices();
  const uid = auth.currentUser?.uid;
  if (!uid) throw new Error("Not authenticated as CEO.");

  const validate = (label: string, arr: number[]) => {
    if (arr.length < 10 || arr.length > 301) {
      throw new Error(`${label} must have 10..301 levels (Lv.0..Lv.300).`);
    }
    if (arr[0] !== 0) {
      throw new Error(`${label} Lv.0 threshold must be 0.`);
    }
    for (let i = 1; i < arr.length; i++) {
      if (!Number.isFinite(arr[i]) || arr[i] <= arr[i - 1]) {
        throw new Error(`${label} Lv.${i} (${arr[i]}) must be strictly greater than Lv.${i - 1} (${arr[i - 1]}).`);
      }
    }
  };

  validate("Wealth Levels", draft.wealthThresholds);
  validate("Charm Levels", draft.charmThresholds);

  const lv31 = Math.max(1, Math.min(300, Math.floor(draft.vehicleLv31MinLevel)));
  const lv54 = Math.max(lv31 + 1, Math.min(300, Math.floor(draft.vehicleLv54MinLevel)));
  const nextVersion = Math.max(1, Math.floor(draft.currentVersion)) + 1;
  const note = changeNote.trim() || "CEO Web Level System update";
  const actorName = auth.currentUser?.displayName || auth.currentUser?.email || "CEO";

  await setDoc(
    doc(db, "levelConfigs", "current"),
    {
      version: nextVersion,
      curveMultiplier: 100,
      thresholds: draft.wealthThresholds,
      wealthThresholds: draft.wealthThresholds,
      charmThresholds: draft.charmThresholds,
      vehicleLv31MinLevel: lv31,
      vehicleLv54MinLevel: lv54,
      levelRewardsEnabled: Boolean(draft.levelRewardsEnabled),
      changeNote: note,
      updatedByUid: uid,
      updatedByName: actorName,
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );

  await setDoc(doc(db, "levelConfigVersions", `v_${nextVersion}`), {
    version: nextVersion,
    curveMultiplier: 100,
    thresholds: draft.wealthThresholds,
    wealthThresholds: draft.wealthThresholds,
    charmThresholds: draft.charmThresholds,
    vehicleLv31MinLevel: lv31,
    vehicleLv54MinLevel: lv54,
    changeNote: note,
    publishedByUid: uid,
    publishedByName: actorName,
    createdAt: serverTimestamp(),
  });

  return nextVersion;
}

export function subscribeAgencyBadges(cb: (rows: AgencyBadgeAdminRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(
    query(collection(db, "agency_badges"), limit(150)),
    (snap) => {
      const rows: AgencyBadgeAdminRecord[] = snap.docs.map((d) => {
        const x = d.data();
        return {
          agencyUid: d.id,
          agencyName: String(x.agencyName || "Agency"),
          agencyCode: String(x.agencyCode || ""),
          badgeText: String(x.badgeText || ""),
          badgeLevel: Number(x.badgeLevel || 1),
          badgeColorHex: String(x.badgeColorHex || "#D99B26"),
          status: (x.status === "approved" || x.status === "rejected" ? x.status : "pending"),
          modificationsThisMonth: Number(x.modificationsThisMonth || 1),
          monthKey: String(x.monthKey || ""),
          minMonthlyIncomeRequired: Number(x.minMonthlyIncomeRequired || 5000000),
          current30dIncome: Number(x.current30dIncome || 0),
          reviewNote: String(x.reviewNote || ""),
          reviewedByUid: String(x.reviewedByUid || ""),
          approvedAtMillis: Number(x.approvedAtMillis || 0),
        };
      });
      cb(rows);
    },
    () => cb([])
  );
}

export function subscribeHostInvites(cb: (rows: HostInviteAdminRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(
    query(collection(db, "host_invites"), limit(150)),
    (snap) => {
      const rows: HostInviteAdminRecord[] = snap.docs
        .map((d) => {
          const x = d.data();
          return {
            id: d.id,
            agencyUid: String(x.agencyUid || ""),
            agencyName: String(x.agencyName || "Agency"),
            agencyCode: String(x.agencyCode || ""),
            hostUid: String(x.hostUid || ""),
            hostName: String(x.hostName || "Host"),
            hostLalaId: String(x.hostLalaId || ""),
            status: String(x.status || "pending"),
            note: String(x.note || ""),
            createdAtMillis: toMillis(x.createdAt),
          };
        })
        .sort((a, b) => b.createdAtMillis - a.createdAtMillis);
      cb(rows);
    },
    () => cb([])
  );
}

export function subscribeHostViolations(cb: (rows: HostViolationAdminRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(
    query(collection(db, "host_violations"), limit(150)),
    (snap) => {
      const rows: HostViolationAdminRecord[] = snap.docs
        .map((d) => {
          const x = d.data();
          return {
            id: d.id,
            hostUid: String(x.hostUid || ""),
            hostName: String(x.hostName || "Host"),
            agencyUid: String(x.agencyUid || ""),
            violationType: String(x.violationType || "policy_violation"),
            severity: String(x.severity || "warning"),
            reason: String(x.reason || x.penaltySummary || ""),
            evidenceUrl: String(x.evidenceUrl || ""),
            penaltyDiamonds: Number(x.penaltyDiamonds || 0),
            banDurationHours: Number(x.banDurationHours || 0),
            permanentBan: Boolean(x.permanentBan),
            status: String(x.status || "active"),
            issuedByName: String(x.issuedByName || "CEO"),
            createdAtMillis: Number(x.createdAtMillis || toMillis(x.createdAt)),
          };
        })
        .sort((a, b) => b.createdAtMillis - a.createdAtMillis);
      cb(rows);
    },
    () => cb([])
  );
}

export async function reviewAgencyBadge(
  agencyUid: string,
  approve: boolean,
  reviewNote: string
): Promise<void> {
  try {
    await callCloudFn("ceoReviewAgencyBadge", { agencyUid, approve, reviewNote });
  } catch {
    const { db, auth } = getFirebaseServices();
    const now = Date.now();
    await setDoc(
      doc(db, "agency_badges", agencyUid),
      {
        status: approve ? "approved" : "rejected",
        reviewNote,
        reviewedByUid: auth.currentUser?.uid || "",
        approvedAtMillis: approve ? now : 0,
        updatedAt: serverTimestamp(),
      },
      { merge: true }
    );
  }
}

export async function issueHostViolation(params: {
  hostUid: string;
  hostName: string;
  agencyUid: string;
  violationType: string;
  severity: "warning" | "fine" | "suspend" | "ban";
  reason: string;
  evidenceUrl?: string;
  banDurationHours?: number;
  permanentBan?: boolean;
}): Promise<void> {
  try {
    await callCloudFn("ceoIssueHostViolation", params);
  } catch {
    const { db, auth } = getFirebaseServices();
    const now = Date.now();
    const docId = `vio_${now.toString(36)}`;
    await setDoc(doc(db, "host_violations", docId), {
      ...params,
      evidenceUrl: params.evidenceUrl || "",
      banDurationHours: Number(params.banDurationHours || 0),
      permanentBan: Boolean(params.permanentBan),
      status: "active",
      issuedByUid: auth.currentUser?.uid || "",
      issuedByName: auth.currentUser?.displayName || "CEO",
      createdAtMillis: now,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// PROJECT 7: OWNER-ONLY FINANCIAL SECURITY, FREEZE, RECOVERY & AUDIT SERVICE
// ─────────────────────────────────────────────────────────────────────────────

export function subscribeFinancialFreezeRecords(
  cb: (items: FinancialFreezeRecordDoc[]) => void
): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(
    query(collection(db, "financialFreezeRecords"), orderBy("createdAtMillis", "desc"), limit(200)),
    (snap) => {
      cb(
        snap.docs.map((d) => {
          const x = d.data() as Record<string, unknown>;
          return {
            id: d.id,
            freezeId: String(x.freezeId || d.id),
            targetUid: String(x.targetUid || ""),
            targetAppId: String(x.targetAppId || ""),
            targetName: String(x.targetName || "User"),
            targetAccountType: String(x.targetAccountType || "user"),
            ownerUid: String(x.ownerUid || ""),
            freezeMode: String(x.freezeMode || "none"),
            amountMode: String(x.amountMode || "entire_available"),
            assetType: String(x.assetType || "COINS"),
            frozenCoinsAmount: Number(x.frozenCoinsAmount || 0),
            frozenRechargeCoinsAmount: Number(x.frozenRechargeCoinsAmount || 0),
            frozenDiamondsAmount: Number(x.frozenDiamondsAmount || 0),
            frozenWithdrawalDiamondsAmount: Number(x.frozenWithdrawalDiamondsAmount || 0),
            status: String(x.status || "active"),
            reason: String(x.reason || ""),
            investigationCategory: String(x.investigationCategory || "other_financial_violation"),
            investigationCaseId: String(x.investigationCaseId || ""),
            relatedTransactionId: String(x.relatedTransactionId || ""),
            unfreezeReason: String(x.unfreezeReason || ""),
            unfrozenAtMillis: Number(x.unfrozenAtMillis || 0),
            createdAtMillis: toMillis(x.createdAtMillis ?? x.createdAt),
          };
        })
      );
    },
    () => cb([])
  );
}

export function subscribeFinancialInvestigations(
  cb: (items: FinancialInvestigationCaseDoc[]) => void
): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(
    query(collection(db, "financialInvestigations"), orderBy("updatedAtMillis", "desc"), limit(200)),
    (snap) => {
      cb(
        snap.docs.map((d) => {
          const x = d.data() as Record<string, unknown>;
          return {
            id: d.id,
            caseId: String(x.caseId || d.id),
            targetUid: String(x.targetUid || ""),
            targetAppId: String(x.targetAppId || ""),
            targetName: String(x.targetName || "User"),
            targetAccountType: String(x.targetAccountType || "user"),
            ownerUid: String(x.ownerUid || ""),
            category: String(x.category || "other_financial_violation"),
            status: String(x.status || "pending"),
            restrictionStatus: String(x.restrictionStatus || "none"),
            reason: String(x.reason || ""),
            internalNotes: String(x.internalNotes || ""),
            relatedTransactionId: String(x.relatedTransactionId || ""),
            privateEvidenceUrls: Array.isArray(x.privateEvidenceUrls) ? x.privateEvidenceUrls.map(String) : [],
            humanReviewRequired: Boolean(x.humanReviewRequired ?? true),
            createdAtMillis: toMillis(x.createdAtMillis ?? x.createdAt),
            updatedAtMillis: toMillis(x.updatedAtMillis ?? x.updatedAt),
          };
        })
      );
    },
    () => cb([])
  );
}

export function subscribeFinancialRecoveryRecords(
  cb: (items: FinancialRecoveryRecordDoc[]) => void
): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(
    query(collection(db, "financialRecoveryRecords"), orderBy("createdAtMillis", "desc"), limit(200)),
    (snap) => {
      cb(
        snap.docs.map((d) => {
          const x = d.data() as Record<string, unknown>;
          return {
            id: d.id,
            recoveryId: String(x.recoveryId || d.id),
            ownerUid: String(x.ownerUid || ""),
            sourceUid: String(x.sourceUid || ""),
            sourceAppId: String(x.sourceAppId || ""),
            sourceName: String(x.sourceName || "User"),
            originalTransactionId: String(x.originalTransactionId || ""),
            assetType: String(x.assetType || "COINS").toUpperCase() === "DIAMONDS" ? "DIAMONDS" : "COINS",
            originalAmount: Number(x.originalAmount || 0),
            recoveredAmount: Number(x.recoveredAmount || 0),
            unrecoverableAmount: Number(x.unrecoverableAmount || 0),
            transferredAmount: Number(x.transferredAmount || 0),
            partialRecovery: Boolean(x.partialRecovery),
            status: String(x.status || "recovered"),
            reason: String(x.reason || ""),
            idempotencyKey: String(x.idempotencyKey || ""),
            createdAtMillis: toMillis(x.createdAtMillis ?? x.createdAt),
          };
        })
      );
    },
    () => cb([])
  );
}

export function subscribeFinancialRecoveryPools(
  cb: (pools: Record<string, FinancialRecoveryPoolDoc>) => void
): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(
    collection(db, "financialRecoveryPool"),
    (snap) => {
      const map: Record<string, FinancialRecoveryPoolDoc> = {};
      for (const d of snap.docs) {
        const x = d.data() as Record<string, unknown>;
        const assetType = String(x.assetType || d.id).toUpperCase() === "DIAMONDS" ? "DIAMONDS" : "COINS";
        map[assetType] = {
          id: d.id,
          assetType,
          availableBalance: Number(x.availableBalance || 0),
          totalRecovered: Number(x.totalRecovered || 0),
          totalTransferred: Number(x.totalTransferred || 0),
          updatedAtMillis: toMillis(x.updatedAtMillis ?? x.updatedAt),
        };
      }
      cb(map);
    },
    () => cb({})
  );
}

export function subscribeSuspiciousTransactions(
  cb: (items: SuspiciousTransactionAlertDoc[]) => void
): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(
    query(collection(db, "suspiciousTransactions"), orderBy("createdAtMillis", "desc"), limit(200)),
    (snap) => {
      cb(
        snap.docs.map((d) => {
          const x = d.data() as Record<string, unknown>;
          return {
            id: d.id,
            alertId: String(x.alertId || d.id),
            txId: String(x.txId || ""),
            targetUid: String(x.targetUid || ""),
            targetAppId: String(x.targetAppId || ""),
            targetName: String(x.targetName || "Account"),
            alertType: String(x.alertType || "suspicious_coin_transaction"),
            investigationCategory: String(x.investigationCategory || "unauthorized_coin_transfer"),
            severity: (String(x.severity || "medium") as "low" | "medium" | "high"),
            assetType: String(x.assetType || "COINS").toUpperCase() === "DIAMONDS" ? "DIAMONDS" : "COINS",
            amount: Number(x.amount || 0),
            summary: String(x.summary || ""),
            reviewStatus: String(x.reviewStatus || "pending_review"),
            humanReviewRequired: Boolean(x.humanReviewRequired ?? true),
            createdAtMillis: toMillis(x.createdAtMillis ?? x.createdAt),
          };
        })
      );
    },
    () => cb([])
  );
}

export function subscribeOwnerFinancialAuditLogs(
  cb: (items: OwnerFinancialAuditLogDoc[]) => void
): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(
    query(collection(db, "ownerFinancialAuditLogs"), orderBy("createdAtMillis", "desc"), limit(300)),
    (snap) => {
      cb(
        snap.docs.map((d) => {
          const x = d.data() as Record<string, unknown>;
          return {
            id: d.id,
            actionId: String(x.actionId || d.id),
            ownerUid: String(x.ownerUid || ""),
            targetUid: String(x.targetUid || ""),
            targetAppId: String(x.targetAppId || ""),
            actionType: String(x.actionType || ""),
            assetType: String(x.assetType || "ALL"),
            amount: Number(x.amount || 0),
            previousStatus: String(x.previousStatus || ""),
            newStatus: String(x.newStatus || ""),
            reason: String(x.reason || ""),
            relatedTransactionId: String(x.relatedTransactionId || ""),
            idempotencyKey: String(x.idempotencyKey || ""),
            createdAtMillis: toMillis(x.createdAtMillis ?? x.createdAt),
          };
        })
      );
    },
    () => cb([])
  );
}

export async function ownerSearchFinancialAccount(queryId: string): Promise<OwnerResolvedAccountResult> {
  return callCloudFn<{ queryId: string }, OwnerResolvedAccountResult>("ownerSearchFinancialAccount", { queryId });
}

export async function ownerFreezeAccountAssets(payload: {
  targetUid: string;
  freezeMode: string;
  amountMode: string;
  specificAmount?: number;
  reason: string;
  investigationCategory: string;
  internalNotes?: string;
  relatedTransactionId?: string;
  privateEvidenceUrls?: string[];
  idempotencyKey?: string;
}): Promise<Record<string, unknown>> {
  return callCloudFn("ownerFreezeAccountAssets", { ...payload, confirmedByOwner: true });
}

export async function ownerUnfreezeAccountAssets(payload: {
  targetUid: string;
  unfreezeOption: string;
  specificAmount?: number;
  reason: string;
  originalFreezeId?: string;
  idempotencyKey?: string;
}): Promise<Record<string, unknown>> {
  return callCloudFn("ownerUnfreezeAccountAssets", { ...payload, confirmedByOwner: true });
}

export async function ownerRecoverAccountAssets(payload: {
  sourceUid: string;
  assetType: "COINS" | "DIAMONDS";
  originalTransactionId: string;
  requestedAmount?: number;
  allowPartialRecovery?: boolean;
  reason: string;
  idempotencyKey?: string;
}): Promise<Record<string, unknown>> {
  return callCloudFn("ownerRecoverAccountAssets", { ...payload, confirmedByOwner: true });
}

export async function ownerTransferRecoveredAssets(payload: {
  assetType: "COINS" | "DIAMONDS";
  destinationWallet: string;
  recipientUid: string;
  amount: number;
  reason: string;
  relatedRecoveryId?: string;
  idempotencyKey?: string;
}): Promise<Record<string, unknown>> {
  return callCloudFn("ownerTransferRecoveredAssets", {
    ...payload,
    destinationWalletType: payload.destinationWallet,
    transferAmount: payload.amount,
    recoveryId: payload.relatedRecoveryId || "",
    confirmedByOwner: true,
  });
}

export async function ownerGenerateFinancialAssets(payload: {
  targetUid: string;
  assetType: "COINS" | "DIAMONDS";
  destinationWallet: string;
  amount: number;
  reason: string;
  idempotencyKey?: string;
}): Promise<Record<string, unknown>> {
  return callCloudFn("ownerGenerateFinancialAssets", {
    ...payload,
    destinationWalletType: payload.destinationWallet,
    confirmedByOwner: true,
  });
}

export async function ownerUpdateInvestigationCase(payload: {
  caseId: string;
  status: string;
  internalNotes: string;
  privateEvidenceUrls: string[];
  reason: string;
}): Promise<Record<string, unknown>> {
  return callCloudFn("ownerUpdateInvestigationCase", payload);
}

export async function ownerUpdateSuspiciousAlertStatus(alertId: string, reviewStatus: string): Promise<void> {
  const { db } = getFirebaseServices();
  await updateDoc(doc(db, "suspiciousTransactions", alertId), { reviewStatus });
}



