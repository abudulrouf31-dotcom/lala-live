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
  GiftCatalogRecord,
  HostRecord,
  LiveRoomRecord,
  MonthlyCommissionStatement,
  OfficialAnnouncementRecord,
  PromoBannerRecord,
  SafetyReportRecord,
  StaffPermissionMap,
  StaffRoleRecord,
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

export async function uploadAdminMediaFile(folder: string, file: File): Promise<string> {
  const { storage } = getFirebaseServices();
  const cleanName = file.name.replace(/[^a-zA-Z0-9._-]/g, "_").slice(0, 64);
  const path = `admin_assets/${folder}/${Date.now()}_${cleanName}`;
  const storageRef = ref(storage, path);
  await uploadBytes(storageRef, file, { contentType: file.type || "application/octet-stream" });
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
    onData(
      snap.docs.map((docSnap) => {
        const d = docSnap.data();
        const opts = Array.isArray(d.options) ? d.options : [];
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
          active: d.active !== false,
          featured: Boolean(d.featured),
          storeVisible: d.storeVisible !== false,
          priceCoins: Number(d.priceCoins || opts[0]?.priceCoins || 0),
          durationDays: Number(d.durationDays || opts[0]?.durationDays || 7),
          purchaseCount: Number(d.purchaseCount || 0),
          options: opts,
        };
      })
    );
  });
}

export function subscribeGiftCatalog(onData: (rows: GiftCatalogRecord[]) => void): Unsubscribe {
  const { db } = getFirebaseServices();
  return onSnapshot(query(collection(db, "giftsCatalog"), limit(200)), (snap) => {
    const rows = snap.docs.map((docSnap) => {
      const d = docSnap.data();
      return {
        id: docSnap.id,
        name: String(d.name || "Gift"),
        emoji: String(d.emoji || "🎁"),
        category: String(d.category || "Luxury"),
        priceCoins: Number(d.priceCoins || d.costCoins || 0),
        receiverRewardPercent: Number(d.receiverRewardPercent || 70),
        platformSharePercent: Number(d.platformSharePercent || 30),
        animationUrl: String(d.animationUrl || ""),
        active: d.active !== false,
        featured: Boolean(d.featured),
      };
    });
    rows.sort((a, b) => a.priceCoins - b.priceCoins);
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

export async function saveGiftCatalogItem(item: Partial<GiftCatalogRecord> & { id?: string }): Promise<void> {
  const { db } = getFirebaseServices();
  const id = item.id || `gift_${Date.now().toString(36)}`;
  await setDoc(
    doc(db, "giftsCatalog", id),
    {
      name: String(item.name || "Luxury Gift").trim().slice(0, 60),
      emoji: String(item.emoji || "👑").trim().slice(0, 12),
      category: String(item.category || "Luxury").trim().slice(0, 32),
      priceCoins: Math.max(1, Math.floor(Number(item.priceCoins || 100))),
      costCoins: Math.max(1, Math.floor(Number(item.priceCoins || 100))),
      receiverRewardPercent: Math.max(1, Math.min(95, Number(item.receiverRewardPercent || 70))),
      platformSharePercent: Math.max(5, Math.min(99, Number(item.platformSharePercent || 30))),
      animationUrl: String(item.animationUrl || "").trim(),
      active: item.active !== false,
      featured: Boolean(item.featured),
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
}

export async function saveVirtualStoreItem(item: Partial<VirtualItemRecord> & { itemId?: string }): Promise<string> {
  const { db } = getFirebaseServices();
  const prefixMap: Record<string, string> = {
    profile_frame: "FRM",
    id_frame: "IDF",
    live_frame: "LVF",
    entry_animation: "ENT",
    badge: "BDG",
    bag_item: "BAG",
    unique_id: "UID",
  };
  const prefix = prefixMap[String(item.itemType || "profile_frame")] || "ITM";
  const itemId = item.itemId || `${prefix}-${Date.now().toString(36).toUpperCase()}`;
  const priceCoins = Math.max(0, Math.floor(Number(item.priceCoins || 0)));
  const durationDays = Math.max(0, Math.floor(Number(item.durationDays || 7)));
  const options =
    Array.isArray(item.options) && item.options.length > 0
      ? item.options
      : [
          {
            optionId: "opt_default",
            label: durationDays === 0 ? "Permanent" : `${durationDays} Days`,
            durationDays,
            priceCoins,
            permanent: durationDays === 0,
          },
        ];

  await setDoc(
    doc(db, "virtual_items", itemId),
    {
      itemId,
      name: String(item.name || "VIP Item").trim().slice(0, 80),
      description: String(item.description || "").trim().slice(0, 240),
      itemType: String(item.itemType || "profile_frame"),
      category: String(item.category || "profile_frames"),
      assetUrl: String(item.assetUrl || "").trim(),
      previewUrl: String(item.previewUrl || item.assetUrl || "").trim(),
      fileFormat: String(item.fileFormat || "png"),
      rarity: String(item.rarity || "epic"),
      active: item.active !== false,
      featured: Boolean(item.featured),
      storeVisible: item.storeVisible !== false,
      priceCoins,
      durationDays,
      options,
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
  return itemId;
}

export async function savePromoBanner(banner: Partial<PromoBannerRecord> & { id?: string }): Promise<string> {
  const { db } = getFirebaseServices();
  const id = banner.id || `bnr_${Date.now().toString(36)}`;
  const placements =
    Array.isArray(banner.placements) && banner.placements.length > 0
      ? banner.placements
      : [String(banner.placement || "all")];
  await setDoc(
    doc(db, "promoBanners", id),
    {
      title: String(banner.title || "LALA LIVE Campaign").trim().slice(0, 100),
      subtitle: String(banner.subtitle || "").trim().slice(0, 160),
      description: String(banner.description || "").trim().slice(0, 320),
      placement: placements[0] || "all",
      placements,
      mediaType: String(banner.mediaType || "image"),
      mediaUrl: String(banner.mediaUrl || "").trim(),
      thumbnailUrl: String(banner.thumbnailUrl || banner.mediaUrl || "").trim(),
      actionTarget: String(banner.actionTarget || "").trim(),
      targetAudience: String(banner.targetAudience || "all"),
      priority: Math.max(0, Math.min(1000, Math.floor(Number(banner.priority || 50)))),
      active: banner.active !== false,
      startDate: String(banner.startDate || ""),
      endDate: String(banner.endDate || ""),
      autoPlay: true,
      updatedAt: serverTimestamp(),
    },
    { merge: true }
  );
  return id;
}

export async function deletePromoBanner(id: string): Promise<void> {
  const { db } = getFirebaseServices();
  await deleteDoc(doc(db, "promoBanners", id));
}

export async function terminateLiveRoom(roomId: string, reason: string): Promise<void> {
  const { db } = getFirebaseServices();
  await updateDoc(doc(db, "liveRooms", roomId), {
    status: "ended",
    endedReason: String(reason || "Terminated by CEO Admin").slice(0, 160),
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

export async function fetchGlobalSettings(): Promise<Record<string, unknown>> {
  const { db } = getFirebaseServices();
  const snap = await getDoc(doc(db, "appSettings", "global"));
  return snap.exists() ? snap.data() : {};
}

export async function saveGlobalSettings(patch: Record<string, unknown>): Promise<void> {
  const { db } = getFirebaseServices();
  await setDoc(
    doc(db, "appSettings", "global"),
    { ...patch, updatedAt: serverTimestamp() },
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
