import React from 'react';
import { Navigate } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";
import PendingApprovalPage from "../pages/PendingApprovalPage";

export default function ProtectedRoute({ children }) {
  const { user, loading } = useAuth();

  if (loading) {
    return <p style={{ padding: 24 }}>Loading session...</p>;
  }
  if (!user) {
    return <Navigate to="/login" replace />;
  }
  // Until another member accepts the account, this screen replaces the whole application.
  if (user.status !== "APPROVED") {
    return <PendingApprovalPage />;
  }
  return children;
}
