import React, { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";
import AuthShell from "../components/AuthShell";

const CHECK_EVERY_MS = 30000;

// Shown instead of the whole application while the account is PENDING (or after it was REJECTED).
// It checks again on its own, so the user gets in as soon as another member approves the account.
export default function PendingApprovalPage() {
  const { user, refresh, logout } = useAuth();
  const navigate = useNavigate();
  const [checking, setChecking] = useState(false);
  const [checkedAt, setCheckedAt] = useState(null);
  const rejected = user?.status === "REJECTED";

  const check = async () => {
    setChecking(true);
    try {
      await refresh(); // once the status is APPROVED, ProtectedRoute shows the app instead of this page
      setCheckedAt(new Date());
    } catch {
      /* a 401 already sends the user back to the sign-in page */
    } finally {
      setChecking(false);
    }
  };

  useEffect(() => {
    if (rejected) return undefined;
    const timer = setInterval(check, CHECK_EVERY_MS);
    return () => clearInterval(timer);
  }, [rejected]);

  const handleLogout = () => {
    logout();
    navigate("/login", { replace: true });
  };

  return (
    <AuthShell>
      <h2>{rejected ? "Tài khoản không được duyệt" : "Đang chờ duyệt tài khoản"}</h2>
      <div className={`pending-status ${rejected ? "rejected" : "pending"}`} role="status">
        <span className="dot" aria-hidden="true" />
        {rejected ? "Đã bị từ chối" : "Chờ duyệt"}
      </div>
      <p className="auth-lead">
        {rejected
          ? "Một thành viên ban quản lý đã từ chối hoặc khóa tài khoản này. Nếu đây là nhầm lẫn, hãy liên hệ ban quản lý để được duyệt lại."
          : "Tài khoản của bạn đã được tạo. Một thành viên ban quản lý cần chấp nhận tài khoản trước khi bạn sử dụng các chức năng của hệ thống."}
      </p>

      <div className="pending-facts">
        <div><span>Họ và tên</span><strong>{user?.fullName}</strong></div>
        <div><span>Tên đăng nhập</span><strong>{user?.username}</strong></div>
        {user?.email && <div><span>Email</span><strong>{user.email}</strong></div>}
      </div>

      <div className="pending-actions">
        <button type="button" onClick={check} disabled={checking}>
          {checking ? "Đang kiểm tra..." : "Kiểm tra lại"}
        </button>
        <button type="button" onClick={handleLogout}>Đăng xuất</button>
      </div>
      {!rejected && (
        <p className="pending-hint">
          Trang tự kiểm tra mỗi 30 giây và tự mở hệ thống khi tài khoản được duyệt.
          {checkedAt && ` Lần kiểm tra gần nhất: ${checkedAt.toLocaleTimeString("vi-VN")}.`}
        </p>
      )}
    </AuthShell>
  );
}
