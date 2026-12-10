import { useState } from "react";
import { useAdminAuth } from "./hooks/useAdminAuth";
import { CeoLoginGate } from "./components/CeoLoginGate";
import { LuxuryLayout } from "./components/LuxuryLayout";
import type { AdminNavKey } from "./types/admin";
import { DashboardOverviewPage } from "./pages/DashboardOverviewPage";
import { GlobalUserSearchPage } from "./pages/GlobalUserSearchPage";
import { CoinManagementPage } from "./pages/CoinManagementPage";
import { WithdrawalsAndEarningsPage } from "./pages/WithdrawalsAndEarningsPage";
import { HostAndAgencyPage } from "./pages/HostAndAgencyPage";
import { FaceVerificationPage } from "./pages/FaceVerificationPage";
import { VirtualStoreAndGiftsPage } from "./pages/VirtualStoreAndGiftsPage";
import { BannersAndNotificationsPage } from "./pages/BannersAndNotificationsPage";
import { PermissionsAndSettingsPage } from "./pages/PermissionsAndSettingsPage";
import { ReportsAndAuditLogsPage } from "./pages/ReportsAndAuditLogsPage";
import { CeoPolicyCenterPage } from "./pages/CeoPolicyCenterPage";
import { LevelManagementPage } from "./pages/LevelManagementPage";
import { OwnerFinancialSecurityPage } from "./pages/OwnerFinancialSecurityPage";
import { FruitRollerAdminPage } from "./pages/FruitRollerAdminPage";

export function App() {
  const auth = useAdminAuth();
  const [activeNav, setActiveNav] = useState<AdminNavKey>("dashboard");

  if (auth.status !== "authorized") {
    return <CeoLoginGate auth={auth} />;
  }

  return (
    <LuxuryLayout auth={auth} activeNav={activeNav} onSelectNav={setActiveNav}>
      {activeNav === "dashboard" && <DashboardOverviewPage onNavigate={setActiveNav} />}
      {activeNav === "owner_financial_security" && <OwnerFinancialSecurityPage auth={auth} />}
      {activeNav === "policy_center" && <CeoPolicyCenterPage />}
      {activeNav === "levels" && <LevelManagementPage />}
      {activeNav === "users" && <GlobalUserSearchPage />}
      {activeNav === "coins" && <CoinManagementPage />}
      {activeNav === "withdrawals" && <WithdrawalsAndEarningsPage />}
      {activeNav === "hosts_agencies" && <HostAndAgencyPage />}
      {activeNav === "face_verification" && <FaceVerificationPage />}
      {activeNav === "virtual_store" && <VirtualStoreAndGiftsPage />}
      {activeNav === "fruit_roller" && <FruitRollerAdminPage auth={auth} />}
      {activeNav === "banners_broadcast" && <BannersAndNotificationsPage />}
      {activeNav === "permissions_settings" && <PermissionsAndSettingsPage />}
      {activeNav === "reports_audit" && <ReportsAndAuditLogsPage />}
    </LuxuryLayout>
  );
}

export default App;
