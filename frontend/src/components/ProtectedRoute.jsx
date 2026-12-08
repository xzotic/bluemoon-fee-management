import React from 'react';
import { Navigate } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";

export default function ProtectedRoute({ children }) {
  const { user, loading } = useAuth();

  if (loading) {
    return <p style={{ padding: 24 }}>Loading session...</p>;
  }
  if (!user) {
    return <Navigate to="/login" replace />;
  }
  return children;
}
