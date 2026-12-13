import React from 'react';
import { Navigate } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";
import PendingApprovalPage from "../pages/PendingApprovalPage";

export default function ProtectedRoute({ children }) {
  const { user, loading } = useAuth();

  if (loading) {
    return <p style={{ padding: 24 }}>Đang tải phiên đăng nhập...</p>;
  }
  if (!user) {
    return <Navigate to="/login" replace />;
  }
  // Khi chưa được duyệt, màn hình này thay cho toàn bộ ứng dụng.
  if (user.status !== "APPROVED") {
    return <PendingApprovalPage />;
  }
  return children;
}
