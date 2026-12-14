/**
 * Copyright (c) 2026 SEP490-G12.
 *
 * Author: HuyDV
 * Created: 12/10/2026
 * Description: Xem, sửa và hủy chỉnh sửa thông tin của chính người đang đăng nhập.
 */
import { useEffect, useRef, useState } from 'react';
import { ToastStack } from '../../../../shared/components/Feedback';
import BankNameInput from '../../../../shared/components/BankNameInput';
import { apiErrors } from '../../../auth/services/authApi';
import { accountProfileApi } from '../services/accountProfileApi';
import { roleNames } from '../services/accountAccessApi';
import '../styles/accounts.css';
import '../styles/account-access.css';
import '../styles/account-profile.css';
import ChangePasswordForm from './ChangePasswordForm';

const statuses = { ACTIVE: 'Hoạt động', LOCKED: 'Đã khóa', REVOKED: 'Đã thu hồi' };

export default function AccountProfileDialog({ onClose }) {
  const dialog = useRef(null);
  const [profile, setProfile] = useState(null);
  const [form, setForm] = useState({
    fullName: '', phone: '', email: '', currentPassword: '',
    bankName: '', bankAccount: '', bankHolder: '',
  });
  const [editing, setEditing] = useState(false);
  const [tab, setTab] = useState('profile');
  const [busy, setBusy] = useState(false);
  const [errors, setErrors] = useState({});
  const [notice, setNotice] = useState('');
  const [retry, setRetry] = useState(0);
  const emailChanged = profile && form.email.trim().toLowerCase() !== profile.account.email;
  const hasBankDetails = !!(form.bankName.trim() || form.bankAccount.trim() || form.bankHolder.trim());

  useEffect(() => {
    const element = dialog.current;
    const previousFocus = document.activeElement;
    const overflow = document.body.style.overflow;
    element.showModal();
    document.body.style.overflow = 'hidden';
    return () => {
      element.close();
      document.body.style.overflow = overflow;
      previousFocus?.focus();
    };
  }, []);

  useEffect(() => {
    let active = true;
    setErrors({});
    accountProfileApi
      .view()
      .then((data) => {
        if (active) setProfile(data);
      })
      .catch((error) => {
        if (active) setErrors(apiErrors(error));
      });
    return () => {
      active = false;
    };
  }, [retry]);

  function beginEdit(event) {
    // Chặn hành vi mặc định của lần bấm mở form khi nút Lưu được hiển thị.
    event.preventDefault();
    setForm({
      fullName: profile.fullName || '',
      phone: profile.phone || '',
      email: profile.account.email,
      currentPassword: '',
      bankName: profile.bankName || '',
      bankAccount: profile.bankAccount || '',
      bankHolder: profile.bankHolder || '',
    });
    setNotice('');
    setErrors({});
    setEditing(true);
  }

  function cancelEdit() {
    setEditing(false);
    setErrors({});
    setForm((old) => ({ ...old, currentPassword: '' }));
  }

  // Cập nhật thông tin tài khoản gửi dữ liệu hồ sơ đã chỉnh sửa lên API hồ sơ.
  async function save(event) {
    event.preventDefault();
    if (!editing || busy) return;
    setBusy(true);
    setErrors({});
    try {
      // [Cập nhật thông tin tài khoản] Gửi thông tin đã sửa và mật khẩu xác nhận, rồi nhận lại hồ sơ đã lưu.
      const data = await accountProfileApi.update({
        fullName: profile.linkedEmployee ? form.fullName : null,
        phone: profile.linkedEmployee ? form.phone : null,
        email: form.email,
        currentPassword: emailChanged ? form.currentPassword : null,
        bankName: profile.linkedEmployee ? form.bankName : null,
        bankAccount: profile.linkedEmployee ? form.bankAccount : null,
        bankHolder: profile.linkedEmployee ? form.bankHolder : null,
      });
      setProfile(data);
      setEditing(false);
      setNotice('Đã cập nhật thông tin tài khoản.');
    } catch (error) {
      setErrors(apiErrors(error));
    } finally {
      // Không giữ mật khẩu xác nhận sau khi gửi yêu cầu.
      setForm((old) => ({ ...old, currentPassword: '' }));
      setBusy(false);
    }
  }

  // Đổi mật khẩu gửi mật khẩu hiện tại và mật khẩu mới từ hộp thoại tài khoản.
  function change(event) {
    const { name, value } = event.target;
    setForm((old) => ({ ...old, [name]: value }));
  }

  const information = profile
    ? [
        ['Tên đăng nhập', profile.account.username],
        ['Mã nhân viên', profile.account.employeeCode || 'Chưa liên kết'],
        ['Họ và tên', profile.fullName || 'Chưa có hồ sơ nhân viên'],
        ['Email', profile.account.email],
        ['Số điện thoại', profile.phone || 'Chưa cập nhật'],
        ['Vai trò', roleNames[profile.account.role] || profile.account.role],
        ['Phạm vi cơ sở', profile.account.branchName],
        ['Trạng thái', statuses[profile.account.status] || profile.account.status],
        ...(profile.linkedEmployee ? [
          ['Ngân hàng nhận lương', profile.bankName || 'Chưa cập nhật'],
          ['Số tài khoản nhận lương', profile.bankAccount || 'Chưa cập nhật'],
          ['Tên chủ tài khoản', profile.bankHolder || 'Chưa cập nhật'],
        ] : []),
      ]
    : [];

  return (
    <dialog
      ref={dialog}
      className="account-drawer profile-dialog"
      aria-labelledby="profile-title"
      onCancel={(event) => {
        event.preventDefault();
        if (!busy) onClose();
      }}
    >
      <div className="account-drawer-heading">
        <div>
          <h2 id="profile-title">Thông tin tài khoản</h2>
        </div>
        <button onClick={onClose} disabled={busy} aria-label="Đóng">
          ×
        </button>
      </div>
      <div className="profile-tabs" aria-label="Mục tài khoản">
        <button
          type="button"
          disabled={busy}
          aria-pressed={tab === 'profile'}
          onClick={() => setTab('profile')}
        >
          Thông tin cá nhân
        </button>
        <button
          type="button"
          disabled={busy}
          aria-pressed={tab === 'password'}
          onClick={() => {
            cancelEdit();
            setNotice('');
            setTab('password');
          }}
        >
          Đổi mật khẩu
        </button>
      </div>
      {tab === 'password' ? (
        <ChangePasswordForm busy={busy} onBusyChange={setBusy} onCancel={() => setTab('profile')} />
      ) : (
        <form className="account-create-form" onSubmit={save}>
          <div className="account-form-body">
            {Object.entries(errors).map(([field, message]) => (
              <p key={field} className="account-error" role="alert">
                {message}
              </p>
            ))}
            <ToastStack notice={notice} onCloseNotice={() => setNotice('')} />
            {!profile ? (
              Object.keys(errors).length ? (
                <button type="button" onClick={() => setRetry((value) => value + 1)}>
                  Thử lại
                </button>
              ) : (
                <p role="status">Đang tải thông tin…</p>
              )
            ) : !editing ? (
              <dl className="profile-information">
                {information.map(([label, value]) => (
                  <div key={label}>
                    <dt>{label}</dt>
                    <dd>{value}</dd>
                  </div>
                ))}
              </dl>
            ) : (
              <fieldset className="profile-fields" disabled={busy}>
                <div className="account-field">
                  <label htmlFor="profile-name">Họ và tên</label>
                  <input
                    id="profile-name"
                    name="fullName"
                    value={form.fullName}
                    onChange={change}
                    disabled={!profile.linkedEmployee}
                    required={profile.linkedEmployee}
                    maxLength={200}
                    autoComplete="name"
                  />
                </div>
                <div className="account-field">
                  <label htmlFor="profile-phone">Số điện thoại</label>
                  <input
                    id="profile-phone"
                    name="phone"
                    type="tel"
                    value={form.phone}
                    onChange={change}
                    disabled={!profile.linkedEmployee}
                    maxLength={30}
                    autoComplete="tel"
                  />
                </div>
                {!profile.linkedEmployee && (
                  <p className="account-access-note">
                    Tài khoản chưa liên kết hồ sơ nhân viên. Liên hệ quản lý để cập nhật họ tên và
                    số điện thoại.
                  </p>
                )}
                <div className="account-field">
                  <label htmlFor="profile-email">Email</label>
                  <input
                    id="profile-email"
                    name="email"
                    type="email"
                    value={form.email}
                    onChange={change}
                    required
                    maxLength={254}
                    autoComplete="email"
                  />
                </div>
                {emailChanged && (
                  <div className="account-field">
                    <label htmlFor="profile-password">Mật khẩu hiện tại</label>
                    <input
                      id="profile-password"
                      name="currentPassword"
                      type="password"
                      value={form.currentPassword}
                      onChange={change}
                      required
                      maxLength={128}
                      autoComplete="current-password"
                      aria-describedby="profile-email-note"
                    />
                    <p id="profile-email-note">
                      Xác nhận mật khẩu để đổi email dùng khôi phục tài khoản.
                    </p>
                  </div>
                )}
                {profile.linkedEmployee && (
                  <section className="profile-payroll-section" aria-labelledby="profile-payroll-title">
                    <h3 id="profile-payroll-title">Tài khoản nhận lương</h3>
                    {[
                      ['bankName', 'Ngân hàng', 200],
                      ['bankAccount', 'Số tài khoản', 60],
                      ['bankHolder', 'Tên chủ tài khoản', 200],
                    ].map(([key, label, max]) => (
                      <div className="account-field" key={key}>
                        <label htmlFor={'profile-' + key}>{label}</label>
                        {key === 'bankName' ? <BankNameInput id={'profile-' + key} name={key}
                          value={form[key]} onChange={change} maxLength={max}
                          required={hasBankDetails} autoComplete="off" />
                          : <input id={'profile-' + key} name={key} type="text"
                            value={form[key]} onChange={change} maxLength={max}
                            required={hasBankDetails}
                            pattern={key === 'bankAccount' ? '[A-Za-z0-9 ]{3,60}' : undefined}
                            autoComplete="off" />}
                      </div>
                    ))}
                  </section>
                )}
              </fieldset>
            )}
          </div>
          <div className="account-drawer-footer">
            <button type="button" disabled={busy} onClick={editing ? cancelEdit : onClose}>
              {editing ? 'Hủy chỉnh sửa' : 'Đóng'}
            </button>
            {profile &&
              (editing ? (
                <button
                  key="save-profile"
                  type="submit"
                  className="account-primary"
                  disabled={busy}
                >
                  {busy ? 'Đang lưu…' : 'Lưu thay đổi'}
                </button>
              ) : (
                <button
                  key="edit-profile"
                  type="button"
                  className="account-primary"
                  onClick={beginEdit}
                >
                  Chỉnh sửa thông tin
                </button>
              ))}
          </div>
        </form>
      )}
    </dialog>
  );
}
