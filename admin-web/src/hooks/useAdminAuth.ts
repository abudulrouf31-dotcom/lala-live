import { useEffect, useState } from "react";
import {
  onAuthStateChanged,
  signInWithPopup,
  signInWithEmailAndPassword,
  signOut,
  type User,
} from "firebase/auth";
import { doc, getDoc } from "firebase/firestore";
import { CEO_EMAIL, initFirebaseAdminWeb, type FirebaseRuntimeServices } from "../lib/firebase";
import type { StaffPermissionKey, StaffPermissionMap } from "../types/admin";

const EMPTY_PERMS: StaffPermissionMap = {
  permUserManagement: false,
  permCoinManagement: false,
  permCoinSellerManagement: false,
  permGiftManagement: false,
  permHostAgencyManagement: false,
  permAgentManagement: false,
  permCommissionManagement: false,
  permWithdrawalManagement: false,
  permFaceVerification: false,
  permBannerManagement: false,
  permVirtualStoreManagement: false,
  permBroadcastNotifications: false,
  permReportsAnalytics: false,
  permAuditLogs: false,
};

const ALL_PERMS: StaffPermissionMap = Object.keys(EMPTY_PERMS).reduce((acc, k) => {
  acc[k as StaffPermissionKey] = true;
  return acc;
}, {} as StaffPermissionMap);

export interface AdminAuthState {
  status: "initializing" | "needs_config" | "signed_out" | "unauthorized" | "authorized";
  configError: string;
  user: User | null;
  isCeo: boolean;
  roleTitle: string;
  permissions: StaffPermissionMap;
  error: string;
  services: FirebaseRuntimeServices | null;
  hasPermission: (key?: StaffPermissionKey) => boolean;
  loginWithGoogle: () => Promise<void>;
  loginWithEmail: (email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
}

export function useAdminAuth(): AdminAuthState {
  const [status, setStatus] = useState<AdminAuthState["status"]>("initializing");
  const [configError, setConfigError] = useState("");
  const [services, setServices] = useState<FirebaseRuntimeServices | null>(null);
  const [user, setUser] = useState<User | null>(null);
  const [isCeo, setIsCeo] = useState(false);
  const [roleTitle, setRoleTitle] = useState("");
  const [permissions, setPermissions] = useState<StaffPermissionMap>(EMPTY_PERMS);
  const [error, setError] = useState("");

  useEffect(() => {
    let unsubAuth: (() => void) | null = null;
    let active = true;

    initFirebaseAdminWeb().then((res) => {
      if (!active) return;
      if (!res.ready) {
        setConfigError(res.reason);
        setStatus("needs_config");
        return;
      }
      setServices(res.services);
      unsubAuth = onAuthStateChanged(res.services.auth, async (fbUser) => {
        if (!active) return;
        if (!fbUser) {
          setUser(null);
          setIsCeo(false);
          setRoleTitle("");
          setPermissions(EMPTY_PERMS);
          setStatus("signed_out");
          return;
        }

        setUser(fbUser);
        const emailLower = String(fbUser.email || "").trim().toLowerCase();
        if (emailLower === CEO_EMAIL && fbUser.emailVerified) {
          setIsCeo(true);
          setRoleTitle("CEO Super Admin");
          setPermissions(ALL_PERMS);
          setError("");
          setStatus("authorized");
          return;
        }

        // Check authorized staffRoles/{uid} with active == true
        try {
          const staffSnap = await getDoc(doc(res.services.db, "staffRoles", fbUser.uid));
          if (staffSnap.exists() && staffSnap.data().active === true) {
            const d = staffSnap.data();
            const perms: StaffPermissionMap = {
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
            const hasAnyPerm = Object.values(perms).some(Boolean);
            if (hasAnyPerm) {
              setIsCeo(false);
              setRoleTitle(String(d.roleTitle || "Admin Manager"));
              setPermissions(perms);
              setError("");
              setStatus("authorized");
              return;
            }
          }
          setIsCeo(false);
          setPermissions(EMPTY_PERMS);
          setError(
            "Access Denied: This account is not an authorized LALA LIVE CEO or active Staff Admin."
          );
          setStatus("unauthorized");
        } catch (err) {
          setIsCeo(false);
          setPermissions(EMPTY_PERMS);
          setError(
            err instanceof Error
              ? `Verification failed: ${err.message}`
              : "Unable to verify admin privileges."
          );
          setStatus("unauthorized");
        }
      });
    });

    return () => {
      active = false;
      unsubAuth?.();
    };
  }, []);

  const loginWithGoogle = async () => {
    if (!services) return;
    setError("");
    try {
      await signInWithPopup(services.auth, services.googleProvider);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Google sign-in failed.");
    }
  };

  const loginWithEmail = async (email: string, password: string) => {
    if (!services) return;
    setError("");
    try {
      await signInWithEmailAndPassword(services.auth, email.trim(), password);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Email sign-in failed.");
    }
  };

  const logout = async () => {
    if (!services) return;
    setError("");
    await signOut(services.auth);
  };

  const hasPermission = (key?: StaffPermissionKey) => {
    if (isCeo) return true;
    if (!key) return true;
    return Boolean(permissions[key]);
  };

  return {
    status,
    configError,
    user,
    isCeo,
    roleTitle,
    permissions,
    error,
    services,
    hasPermission,
    loginWithGoogle,
    loginWithEmail,
    logout,
  };
}
