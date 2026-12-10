/**
 * Copyright (c) 2026 SEP490-G12.
 *

 * Author: HuyDV
 * Created: 10/10/2026
 * Updated: 12/10/2026
 * Description: Hiển thị khung quản lý cấp cao với menu chọn mục, thông tin tài khoản, lời chào và nút đăng xuất.
 */

import ExecutiveDashboard from '../../dashboard/pages/ExecutiveDashboard';
import AccountantFinancePage from '../../dashboard/pages/AccountantFinancePage';
import ExpenseBreakdownReportPage from '../../dashboard/pages/ExpenseBreakdownReportPage';
import DashboardTopbar from '../../../shared/components/DashboardTopbar';
import AppShell from '../../../shared/components/AppShell';
import SidebarNavigationGroup from '../../../shared/components/SidebarNavigationGroup';
import { useState } from 'react';
import { NavLink, useLocation, useNavigate } from 'react-router-dom';
import BrandWordmark from '../../../shared/components/BrandWordmark';
import RoomCatalogPage from '../../pricing/pages/RoomCatalogPage';
import BranchManagementPage from '../../branch/pages/BranchManagementPage';
import AccountsPage from '../../backoffice/accounts/pages/AccountsPage';
import AuditLogPage from '../../backoffice/accounts/pages/AuditLogPage';
import BusinessAssistant from '../../dashboard/pages/BusinessAssistant';

import StaffPage from '../../workforce/pages/StaffPage';

import EquipmentManagementPage from '../../inventory/pages/EquipmentManagementPage';
import FinancePage from '../../finance/pages/FinancePage';
import OperatingPolicyPage from '../../finance/pages/OperatingPolicyPage';


const fundApprovalTab = 'Cấp quỹ và phê duyệt chi';
const tabs = ['Tổng quan', 'Cơ sở', 'Tài khoản & phân quyền', 'Báo cáo kinh doanh', 'Báo cáo chi phí', fundApprovalTab, 'Nhân sự', 'Phòng & bảng giá', 'Thiết bị', 'Nhật ký hệ thống', 'Chính sách vận hành'];
const navigationGroups = [
  { label: 'Tổng quan', items: ['Tổng quan'] },
  { label: 'Quản trị hệ thống', items: ['Cơ sở', 'Tài khoản & phân quyền', 'Chính sách vận hành', 'Nhật ký hệ thống'] },
  { label: 'Vận hành', items: ['Nhân sự', 'Phòng & bảng giá', 'Thiết bị'] },
  { label: 'Kiểm soát & báo cáo', items: ['Báo cáo kinh doanh', 'Báo cáo chi phí', fundApprovalTab] },
];
const catalogPath = '/quan-ly-he-thong/phong-bang-gia';
const dashboardPath = '/quan-ly-he-thong';
const icons = [
  'M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z',
  'M4 21V5l8-3 8 3v16 M9 21v-5h6v5 M8 7h1 M15 7h1 M8 11h1 M15 11h1',
  'M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2 M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8 M18 8v6 M15 11h6',
  'M4 3v18h17 M8 16v-4 M13 16V8 M18 16V5',
  'M4 4h16v16H4z M8 8h8M8 12h8M8 16h5',
  'M8 3H5v18h14V3h-3 M8 2h8v4H8z M8 13l3 3 5-6',
  'M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2 M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8 M17 4a4 4 0 0 1 0 7 M22 21v-2a4 4 0 0 0-3-4',
  'M3 21V3h12v18 M7 7h4 M7 11h4 M18 8h3v13 M2 21h20',
  'M3 4h18v13H3z M8 21h8 M12 17v4',
  'M4 4h16v16H4z M8 8h8 M8 12h8 M8 16h5',
  'M4 7h16 M4 17h16 M8 4v6 M16 14v6',
];

// Trang tổng quan cho vai trò quản lý cấp cao.
export default function HeadOfficeDashboard({ user, busy, onLogout, onProfile }) {
  const location = useLocation();
  const navigate = useNavigate();
  const screenParam = new URLSearchParams(location.search).get('screen');
  const requestedTab = screenParam === 'Phê duyệt chi' ? fundApprovalTab : screenParam;
  const [accountSearch, setAccountSearch] = useState('');
  const activeTab = location.pathname === catalogPath
    ? 'Phòng & bảng giá'
    : tabs.includes(requestedTab) && requestedTab !== 'Phòng & bảng giá' ? requestedTab : 'Tổng quan';
  // Lưu mục quản lý trên URL để có thể quay lại đúng màn hình sau khi tải lại hoặc bấm Back.
  const selectTab = (tab) => {
    const params = new URLSearchParams(location.search);
    if (tab === 'Tổng quan' || tab === 'Phòng & bảng giá') params.delete('screen');
    else params.set('screen', tab);
    const targetPath = tab === 'Phòng & bảng giá' ? catalogPath : dashboardPath;
    const search = params.toString();
    navigate({ pathname: targetPath, search: search ? `?${search}` : '' });
  };
  const openPendingApprovals = () => {
    const params = new URLSearchParams(location.search);
    params.set('screen', fundApprovalTab);
    params.set('tab', 'expense_requests');
    params.delete('section');
    navigate({ pathname: dashboardPath, search: `?${params.toString()}` });
  };
  const openAlertDestination = (alert) => {
    const params = new URLSearchParams();
    if (alert.id?.startsWith('finance-')) {
      params.set('screen', alert.id.includes('profit') ? 'Báo cáo chi phí' : 'Báo cáo kinh doanh');
      if (alert.from && alert.to) { params.set('from', alert.from); params.set('to', alert.to); }
      if (alert.from) params.set('month', alert.from.slice(0, 7));
      if (alert.periodType) params.set('period', alert.periodType);
      if (alert.branchId) params.set('branchId', alert.branchId);
    } else if (alert.kind === 'Sự cố thiết bị') {
      params.set('screen', 'Thiết bị'); params.set('equipmentTab', 'incidents');
      if (alert.id) params.set('incidentId', alert.id);
      if (alert.branchId) params.set('equipmentBranchId', alert.branchId);
    } else {
      params.set('screen', 'Cơ sở');
      if (alert.branchId) params.set('branchId', alert.branchId);
      params.set('alertKind', alert.kind || 'Cảnh báo vận hành');
      params.set('alertDetail', alert.detail || '');
    }
    navigate({ pathname: dashboardPath, search: `?${params.toString()}` });
  };
  return <AppShell
    audience="head-office-manager"
    sidebarLabel="Quản lý cấp cao"
    brand={<div className="manager-brand"><BrandWordmark to={dashboardPath} /></div>}
    roleLabel="QUẢN LÝ CẤP CAO"
    renderNavigation={({ sidebarExpanded }) => <nav className="manager-navigation manager-navigation--grouped" aria-label="Chức năng quản lý cấp cao">
        {navigationGroups.map((group) => <SidebarNavigationGroup key={group.label} label={group.label} isActive={group.items.includes(activeTab)} compact={!sidebarExpanded}>
          {group.items.map((tab) => {
            const index = tabs.indexOf(tab);
            return tab === 'Phòng & bảng giá' ? <NavLink key={tab} to={catalogPath} aria-label={tab} title={tab} aria-current={activeTab === tab ? 'page' : undefined}>
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={icons[index]} /></svg>
              <span>{tab}</span>
            </NavLink> : <button key={tab} aria-label={tab} title={tab} aria-current={activeTab === tab ? 'page' : undefined} onClick={() => selectTab(tab)}>
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={icons[index]} /></svg>
              <span>{tab}</span>
            </button>;
          })}
        </SidebarNavigationGroup>)}
      </nav>}
    footer={<div className="manager-sidebar-footer"><strong>GenZ Cinema &amp; Music Box</strong><p>Phạm vi: toàn hệ thống</p></div>}
    renderTopbar={({ onToggleSidebar, sidebarExpanded, mobileNavigation }) => (
      <DashboardTopbar role="QUẢN LÝ CẤP CAO" page={activeTab} user={user} busy={busy} onProfile={onProfile} onLogout={onLogout} onToggleSidebar={onToggleSidebar} sidebarExpanded={sidebarExpanded} mobileNavigation={mobileNavigation} />
    )}
  >
    {activeTab === 'Tổng quan' ? (
        <ExecutiveDashboard user={user} onNavigate={openPendingApprovals} onAlertNavigate={openAlertDestination} />
      ) : activeTab === 'Báo cáo kinh doanh' ? (
        <AccountantFinancePage reportsOnly />
      ) : activeTab === 'Báo cáo chi phí' ? (
        <ExpenseBreakdownReportPage initialUser={user} />
      ) : activeTab === 'Cơ sở' ? (
        <BranchManagementPage initialBranchId={new URLSearchParams(location.search).get('branchId')} initialAlert={{ kind: new URLSearchParams(location.search).get('alertKind'), detail: new URLSearchParams(location.search).get('alertDetail') }} onAccounts={() => selectTab('Tài khoản & phân quyền')} />
      ) : activeTab === 'Phòng & bảng giá' ? (
        <section className="manager-content manager-content-catalog">
          <RoomCatalogPage />
        </section>
      ) : activeTab === 'Tài khoản & phân quyền' ? (
        <AccountsPage actorId={user.id} initialSearch={accountSearch} onAudit={() => selectTab('Nhật ký hệ thống')} />
      ) : activeTab === 'Nhân sự' ? (
        <StaffPage
          user={user}
          onAccounts={(username) => {
            setAccountSearch(username);
            selectTab('Tài khoản & phân quyền');
          }}
          onBranches={() => selectTab('Cơ sở')}
          onPolicies={() => selectTab('Chính sách vận hành')}
        />
      ) : activeTab === 'Nhật ký hệ thống' ? (
        <AuditLogPage onAccounts={() => selectTab('Tài khoản & phân quyền')} />
      ) : activeTab === 'Thiết bị' ? (
        <section className="manager-content manager-content-catalog"><EquipmentManagementPage user={user} headOffice initialSection={new URLSearchParams(location.search).get('equipmentTab')} initialIncidentId={new URLSearchParams(location.search).get('incidentId')} initialBranchId={new URLSearchParams(location.search).get('equipmentBranchId')} /></section>
      ) : activeTab === fundApprovalTab ? (
        <section className="manager-content manager-content-catalog"><FinancePage user={user} onPolicies={() => selectTab('Chính sách vận hành')} /></section>
      ) : activeTab === 'Chính sách vận hành' ? (
        <OperatingPolicyPage />
      ) : <section className="manager-content" aria-labelledby="manager-greeting"><h1 id="manager-greeting">Xin chào quản lý cấp cao.</h1></section>}
    {/* Đặt trợ lý ngoài các nhánh activeTab để giữ cuộc chat khi đổi mục trong cùng dashboard. */}
    <BusinessAssistant key={user.id} user={user} />
  </AppShell>;
}
