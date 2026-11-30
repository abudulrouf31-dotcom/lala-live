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
import { AgentV1V2Page } from "./pages/AgentV1V2Page";
import { MonthlyCommissionPage } from "./pages/MonthlyCommissionPage";
import { FaceVerificationPage } from "./pages/FaceVerificationPage";
import { VirtualStoreAndGiftsPage } from "./pages/VirtualStoreAndGiftsPage";
import { BannersAndNotificationsPage } from "./pages/BannersAndNotificationsPage";
import { PermissionsAndSettingsPage } from "./pages/PermissionsAndSettingsPage";
import { ReportsAndAuditLogsPage } from "./pages/ReportsAndAuditLogsPage";
import { CeoPolicyCenterPage } from "./pages/CeoPolicyCenterPage";

export function App() {
  const auth = useAdminAuth();
  const [activeNav, setActiveNav] = useState<AdminNavKey>("dashboard");

  if (auth.status !== "authorized") {
    return <CeoLoginGate auth={auth} />;
  }

  return (
    <LuxuryLayout auth={auth} activeNav={activeNav} onSelectNav={setActiveNav}>
      {activeNav === "dashboard" && <DashboardOverviewPage onNavigate={setActiveNav} />}
      {activeNav === "policy_center" && <CeoPolicyCenterPage />}
      {activeNav === "users" && <GlobalUserSearchPage />}
      {activeNav === "coins" && <CoinManagementPage />}
      {activeNav === "withdrawals" && <WithdrawalsAndEarningsPage />}
      {activeNav === "hosts_agencies" && <HostAndAgencyPage />}
      {activeNav === "agents_v1_v2" && <AgentV1V2Page />}
      {activeNav === "commissions" && <MonthlyCommissionPage />}
      {activeNav === "face_verification" && <FaceVerificationPage />}
      {activeNav === "virtual_store" && <VirtualStoreAndGiftsPage />}
      {activeNav === "banners_broadcast" && <BannersAndNotificationsPage />}
      {activeNav === "permissions_settings" && <PermissionsAndSettingsPage />}
      {activeNav === "reports_audit" && <ReportsAndAuditLogsPage />}
    </LuxuryLayout>
  );
}

export default App;
