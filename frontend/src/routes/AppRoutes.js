/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: TrongNV
 * Created: 12/10/2026
 * Description: Khai báo điều hướng màn hình trong ứng dụng.
 */

import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { useState } from 'react';
import AuthPage from '../features/auth/pages/AuthPage';
import RoleHomePage from '../features/auth/pages/RoleHomePage';
import BookingManagementPage from '../features/booking/pages/BookingManagementPage';
import RoomOverviewPage from '../features/booking/pages/RoomOverviewPage';
import ReceptionCashHandoverPage from '../features/finance/pages/ReceptionCashHandoverPage';
import ReceptionShiftPage from '../features/workforce/pages/ReceptionShiftPage';
import TaxInvoicePage from '../features/booking/pages/TaxInvoicePage';
import CheckoutPage from '../features/booking/pages/CheckoutPage';
import DepositManagementPage from '../features/booking/pages/DepositManagementPage';
import AccountantRefundPage from '../features/booking/pages/AccountantRefundPage';
import GuestRoomOrderPage from '../features/inventory/pages/GuestRoomOrderPage';
import ReceptionOrdersPage from '../features/inventory/pages/ReceptionOrdersPage';
import ReceptionOrderSound from '../features/inventory/components/ReceptionOrderSound';

import HomePage from '../features/landing/pages/HomePage';

import AccountantFinancePage from '../features/finance/pages/AccountantFinancePage';
import AccountantOverviewPage from '../features/dashboard/pages/AccountantDashboard';
import AccountantReportPage from '../features/dashboard/pages/AccountantFinancePage';
import ExpenseBreakdownReportPage from '../features/dashboard/pages/ExpenseBreakdownReportPage';


// Khai báo các đường dẫn công khai và màn hình theo vai trò.
// GCMB-FLOW: INDEX — dùng Ctrl+Shift+F tìm các nhãn dưới đây để lần từ FE đến controller, service và repository.
// BOOKING-CREATE / BOOKING-CHECKIN / BOOKING-CANCEL / BOOKING-CHECKOUT: tạo, nhận phòng, hủy và thanh toán trả phòng.
// INVENTORY-ITEM / INVENTORY-RECEIPT / INVENTORY-ADJUST / INVENTORY-HISTORY: mặt hàng, nhập kho, kiểm kê, lịch sử.
// ORDER-QR / ORDER-STAFF / ORDER-STOCK: khách gửi món, lễ tân ghi nhận/xác nhận, rồi trừ kho tự động.
// REIMBURSEMENT: quản lý cơ sở gửi hoàn ứng tiền đã chi; người có quyền duyệt và kế toán ghi nhận thanh toán.
export default function AppRoutes() {
  const [recovery, setRecovery] = useState(null);
  return <BrowserRouter><ReceptionOrderSound /><Routes>
    <Route path="/" element={<Navigate to="/dang-nhap" replace />} />
    <Route path="/dang-nhap" element={<AuthPage key="login" mode="login" recovery={recovery} onRecovery={setRecovery} />} />
    <Route path="/quen-mat-khau" element={<AuthPage key="forgot" mode="forgot" recovery={recovery} onRecovery={setRecovery} />} />
    <Route path="/dat-lai-mat-khau" element={<AuthPage key="reset" mode="reset" recovery={recovery} onRecovery={setRecovery} />} />
    {/* Vai trò quản lý qua RoleHomePage. Các mục con điều hướng trong HeadOfficeDashboard và BranchManagerDashboard. */}
    <Route path="/quan-ly-he-thong" element={<RoleHomePage role="HEAD_OFFICE_MANAGER" />} />
    <Route path="/quan-ly-he-thong/phong-bang-gia" element={<RoleHomePage role="HEAD_OFFICE_MANAGER" />} />
    <Route path="/quan-ly-chi-nhanh" element={<RoleHomePage role="BRANCH_MANAGER" />} />
    {/* Đường dẫn QR phòng mở trang giới thiệu hoặc thực đơn gọi món của phòng. */}
    <Route path="/mr/:mrCode" element={<HomePage />} />
    <Route path="/mr/:mrCode/menu" element={<GuestRoomOrderPage />} />
    {/* Lễ tân dùng cùng BookingManagementPage cho danh sách, tạo, sửa và check-in. CheckoutPage xử lý hóa đơn và thanh toán. */}
    <Route path="/le-tan/bookings/new" element={<BookingManagementPage />} />
    <Route path="/le-tan/bookings/:bookingId/edit" element={<BookingManagementPage />} />
    <Route path="/le-tan/bookings/:bookingId/check-in" element={<BookingManagementPage />} />
    <Route path="/le-tan/phong" element={<RoomOverviewPage />} />
    <Route path="/le-tan/bookings/:bookingId/checkout" element={<CheckoutPage />} />
    <Route path="/le-tan/bills/:billId" element={<CheckoutPage />} />
    <Route path="/le-tan/thanh-toan" element={<CheckoutPage />} />
    <Route path="/le-tan/deposits" element={<DepositManagementPage />} />
    <Route path="/le-tan/don-mon" element={<ReceptionOrdersPage />} />
    <Route path="/le-tan/tong-quan" element={<Navigate to="/le-tan/bookings" replace />} />
    <Route path="/le-tan" element={<BookingManagementPage />} />
    <Route path="/le-tan/bookings" element={<BookingManagementPage />} />
    <Route path="/le-tan/su-co" element={<BookingManagementPage />} />
    <Route path="/le-tan/ban-giao-tien" element={<ReceptionCashHandoverPage />} />
    <Route path="/le-tan/ca-lam" element={<ReceptionShiftPage />} />
    <Route path="/le-tan/hoa-don-thue" element={<TaxInvoicePage />} />
    {/* Các màn Kế toán gồm Tổng quan, báo cáo, hoàn cọc, hóa đơn thuế, lương, chốt quỹ và chi phí. */}
    <Route path="/ke-toan/hoa-don-thue" element={<TaxInvoicePage accounting />} />
    <Route path="/ke-toan/bao-cao" element={<AccountantReportPage />} />
    <Route path="/ke-toan/bao-cao-chi-phi" element={<ExpenseBreakdownReportPage />} />
    {/* HuyDV / UC-91..101 */}
    <Route path="/ke-toan/luong" element={<AccountantFinancePage mode="payroll" />} />
    <Route path="/ke-toan/chot-quy" element={<AccountantFinancePage mode="cash-closing" />} />
    <Route path="/ke-toan" element={<AccountantOverviewPage />} />
    <Route path="/ke-toan/hoan-coc" element={<AccountantRefundPage />} />
    <Route path="/ke-toan/chi-phi" element={<AccountantFinancePage />} />
    <Route path="/login" element={<Navigate to="/dang-nhap" replace />} />
    <Route path="*" element={<Navigate to="/" replace />} />
  </Routes></BrowserRouter>;
}
