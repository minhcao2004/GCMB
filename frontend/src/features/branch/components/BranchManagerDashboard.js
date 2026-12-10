/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: TrongNV
 * Created: 13/10/2026
 * Description: Dashboard, điều hướng, đồng hồ và hồ sơ quản lý cơ sở.
 */

import BranchOverviewDashboard from './BranchOverviewDashboard';
import AppShell from '../../../shared/components/AppShell';
import DashboardTopbar from '../../../shared/components/DashboardTopbar';
import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { authApi, apiErrors } from '../../auth/services/authApi';
import BrandWordmark from '../../../shared/components/BrandWordmark';
import AccountsPage from '../../backoffice/accounts/pages/AccountsPage';
import BranchRoomsPage from '../pages/BranchRoomsPage';

import MenuItemsPage from '../../inventory/pages/MenuItemsPage';
import InventoryPage from '../../inventory/pages/InventoryPage';
import WorkforcePage from '../../workforce/pages/WorkforcePage';
import StaffPage from '../../workforce/pages/StaffPage';
import EquipmentManagementPage from '../../inventory/pages/EquipmentManagementPage';

// HuyDV / UC-98/100: chốt quỹ theo cơ sở đang chọn.
import CashClosingPage from '../../finance/pages/CashClosingPage';

import FinancePage from '../../finance/pages/FinancePage';


import '../pages/branch-rooms.css';

const nav = ['Tổng quan', 'Phòng', 'Thực đơn F&B', 'Kho hàng', 'Thiết bị & sự cố', 'Nhân sự', 'Ca làm & chấm công', 'Chốt quỹ', 'Chi phí & đề nghị'];
const branchNav = [...nav, 'Tài khoản'];
const groups = [
  { id: 'finance', title: 'Tài chính', short: 'TC', items: ['Chốt quỹ', 'Chi phí & đề nghị'] },
  { id: 'operations', title: 'Vận hành', short: 'VH', items: ['Phòng', 'Thực đơn F&B', 'Kho hàng', 'Thiết bị & sự cố'] },
  { id: 'people', title: 'Nhân sự & tài khoản', short: 'NS', items: ['Nhân sự', 'Ca làm & chấm công', 'Tài khoản'] },
];
const screenIds = ['overview', 'rooms', 'menu', 'inventory', 'equipment', 'staff', 'attendance', 'cash-closing', 'expenses', 'accounts'];
const icons = [
  'M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z',
  'M4 21V4h16v17 M8 8h8 M8 12h8',
  'M4 4h16v16H4z M8 8l8 8 M16 8l-8 8',
  'M3 7l9-4 9 4-9 4-9-4z M3 7v10l9 4 9-4V7 M12 11v10',
  'M14 7l3 3m-8 8-3 3m8-14 3-3 4 4-3 3m-8 8 4-4',
  'M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2 M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8',
  'M8 2v4m8-4v4M3 9h18M5 4h14a2 2 0 0 1 2 2v14H3V6a2 2 0 0 1 2-2',
  'M3 7h18v14H3z M7 11h10',
  'M4 4h16v16H4z M8 8h8 M8 12h8 M8 16h5',
  'M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8 M4 21v-2a6 6 0 0 1 6-6h4a6 6 0 0 1 6 6v2',
];

export default function BranchManagerDashboard({ user, busy, onLogout, onProfile, onBranchChange }) {
  const [searchParams, setSearchParams] = useSearchParams();
  const contentRef = useRef(null);
  const [recentReceipt, setRecentReceipt] = useState(null);
  const [menuSeedId, setMenuSeedId] = useState(null);
  const activeIndex = screenIds.indexOf(searchParams.get('screen'));
  const active = branchNav[activeIndex] || 'Tổng quan';
  const activeGroup = groups.find((group) => group.items.includes(active))?.id;
  const [openGroups, setOpenGroups] = useState(() => activeGroup ? { [activeGroup]: true } : {});
  useLayoutEffect(() => {
    setOpenGroups(activeGroup ? { [activeGroup]: true } : {});
  }, [active, activeGroup]);
  useLayoutEffect(() => {
    if (active === 'Thực đơn F&B' || active === 'Kho hàng') window.scrollTo(0, 0);
  }, [active]);
  const [search, setSearch] = useState('');
  const [accountSearch, setAccountSearch] = useState('');
  const [branches, setBranches] = useState([]);
  const [loadingBranches, setLoadingBranches] = useState(true);
  const [switching, setSwitching] = useState(false);
  const [branchError, setBranchError] = useState('');
  useEffect(() => { setRecentReceipt(null); setMenuSeedId(null); }, [user.branchId]);
  const readOnly = user.readOnly || branches.some((branch) => branch.id === user.branchId && branch.status === 'SUSPENDED');
  useEffect(() => {
    document.body.classList.add('branch-manager-open');
    return () => document.body.classList.remove('branch-manager-open');
  }, []);
  useEffect(() => {
    let active = true;
    const load = () => {
      setLoadingBranches(true);
      authApi.managedBranches().then((items) => { if (active) { setBranches(items); setBranchError(''); } })
        .catch((error) => { if (active) setBranchError(Object.values(apiErrors(error))[0]); })
        .finally(() => { if (active) setLoadingBranches(false); });
    };
    load();
    window.addEventListener('focus', load);
    return () => { active = false; window.removeEventListener('focus', load); };
  }, [user.id, user.branchId]);

  // Đổi cơ sở trên phiên trước rồi cập nhật danh tính dùng để tải dữ liệu của các mục quản lý.
  const selectBranch = async (event) => {
    const branchId = event.target.value;
    if (branchId === user.branchId || switching) return;
    setSwitching(true);
    setBranchError('');
    try {
      const identity = await authApi.switchBranch(branchId);
      setSearch('');
      onBranchChange(identity);
    } catch (error) { setBranchError(Object.values(apiErrors(error))[0]); }
    finally { setSwitching(false); }
  };
  const selectScreen = (label, equipmentTab) => {
    if (label === 'Tổng quan') setOpenGroups({});
    const screen = screenIds[branchNav.indexOf(label)];
    setSearchParams((current) => {
      const next = new URLSearchParams(current);
      next.set('screen', screen);
      if (screen === 'equipment' && equipmentTab === 'incidents') next.set('equipmentTab', 'incidents');
      else next.delete('equipmentTab');
      return next;
    });
  };
  const addReceiptItemToMenu = (inventoryItemId) => {
    setMenuSeedId(inventoryItemId);
    selectScreen('Thực đơn F&B');
  };
  const markMenuLinked = (inventoryItemId) => setRecentReceipt((current) => current ? {
    ...current, linkedInventoryIds: [...new Set([...(current.linkedInventoryIds || []), inventoryItemId])],
  } : current);
  const renderItem = (label) => <button key={label} type="button" className="branch-nav__item" aria-label={label} title={label}
    aria-current={active === label ? 'page' : undefined} onClick={() => selectScreen(label)}>
    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={icons[branchNav.indexOf(label)]} /></svg><span>{label}</span>
  </button>;
  useLayoutEffect(() => {
    contentRef.current?.scrollTo({ top: 0, behavior: 'auto' });
  }, [active]);

  return <AppShell
    audience="branch-manager"
    className={`branch-manager-dashboard${active === 'Thực đơn F&B' ? ' has-menu-items' : ''}${active === 'Kho hàng' ? ' has-inventory' : ''}`}
    sidebarLabel="Quản lý cơ sở"
    brand={<div className="manager-brand"><BrandWordmark to="/quan-ly-chi-nhanh" /></div>}
    roleLabel="QUẢN LÝ CƠ SỞ"
    renderNavigation={() => <nav className="manager-navigation branch-nav" aria-label="Chức năng quản lý cơ sở">
        {renderItem('Tổng quan')}
        {groups.map((group) => <div className="branch-nav__group" key={group.id} data-active={activeGroup === group.id || undefined}>
          <button type="button" className="branch-nav__toggle" aria-label={group.title} title={group.title}
            aria-expanded={Boolean(openGroups[group.id])} aria-controls={`branch-nav-${group.id}`}
            onClick={() => setOpenGroups((current) => ({ ...current, [group.id]: !current[group.id] }))}>
            <span className="branch-nav__title">{group.title}</span><span className="branch-nav__short" aria-hidden="true">{group.short}</span>
            <svg className="branch-nav__chevron" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d="m6 9 6 6 6-6" /></svg>
          </button>
          <div id={`branch-nav-${group.id}`} className="branch-nav__items" hidden={!openGroups[group.id]}>{group.items.map(renderItem)}</div>
        </div>)}
      </nav>}
    renderTopbar={({ onToggleSidebar, sidebarExpanded, mobileNavigation }) => (
      <DashboardTopbar role="QUẢN LÝ CƠ SỞ" page={active} user={user} busy={busy || switching} onProfile={onProfile} onLogout={onLogout}
        onToggleSidebar={onToggleSidebar} sidebarExpanded={sidebarExpanded} mobileNavigation={mobileNavigation}
        accountHeader={<label className="manager-branch-selector">Cơ sở đang quản lý
          <select aria-label="Cơ sở đang quản lý" title={user.branchName || 'Cơ sở được phân quyền'}
            value={user.branchId || ''} onChange={selectBranch} disabled={busy || switching || loadingBranches}>
            {!branches.some((branch) => branch.id === user.branchId) && <option value={user.branchId || ''}>{user.branchName || 'Chọn cơ sở'}</option>}
            {branches.map((branch) => <option key={branch.id} value={branch.id}>{branch.name}</option>)}
          </select>
        </label>} />
    )}
    mainClassName="manager-content branch-manager-content"
    mainRef={contentRef}
    mainKey={`${active}-${user.branchId}`}
  >
        {readOnly && <p className="br-warning" role="status">Cơ sở {user.branchName} đang tạm ngừng hoạt động. Bạn có thể xem dữ liệu nhưng không thể thực hiện thay đổi.</p>}
        {branchError && <p className="br-error" role="alert">{branchError}</p>}
        {switching ? <p role="status">Đang chuyển cơ sở…</p>
          : active === 'Tổng quan' ? <BranchOverviewDashboard user={user} onNavigate={selectScreen} />
          : active === 'Chốt quỹ' ? <CashClosingPage user={user} readOnly={readOnly} />
          : active === 'Tài khoản' ? <AccountsPage actorId={user.id} initialSearch={accountSearch} branchScope={user.branchId} readOnly={readOnly} />
            : active === 'Nhân sự' ? <StaffPage user={user} branchScope={user.branchId} readOnly={readOnly} onAccounts={(username) => { setAccountSearch(username); selectScreen('Tài khoản'); }} />
              : active === 'Ca làm & chấm công' ? <WorkforcePage user={user} branchScope={user.branchId} readOnly={readOnly} />
                : active === 'Phòng' ? <BranchRoomsPage user={{ ...user, readOnly }} search={search} onSearchChange={setSearch} />
                  : active === 'Thực đơn F&B' ? <MenuItemsPage user={{ ...user, readOnly }} menuSeedId={menuSeedId} onMenuSeedConsumed={() => setMenuSeedId(null)} onMenuLinked={markMenuLinked} />
                    : active === 'Kho hàng' ? <InventoryPage user={{ ...user, readOnly }} recentReceipt={recentReceipt} onReceiptConfirmed={setRecentReceipt} onAddToMenu={addReceiptItemToMenu} />
                      : active === 'Thiết bị & sự cố' ? <EquipmentManagementPage user={{ ...user, readOnly }} />
                        : active === 'Chi phí & đề nghị' ? <FinancePage user={{ ...user, readOnly }} />
                        : <div className="br-placeholder"><h1>{active}</h1><p>Chức năng này sẽ hiển thị trong phạm vi cơ sở {user.branchName || 'được phân quyền'}.</p></div>}
  </AppShell>;
}
