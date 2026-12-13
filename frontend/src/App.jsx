import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { AuthProvider } from "./auth/AuthContext";
import { FeedbackProvider } from "./ui/feedback";
import ProtectedRoute from "./components/ProtectedRoute";
import Layout from "./components/Layout";
import LoginPage from "./pages/LoginPage";
import RegisterPage from "./pages/RegisterPage";
import ProfilePage from "./pages/ProfilePage";
import ResidentsPage from "./pages/ResidentsPage";
import FeeManagementPage from "./pages/FeeManagementPage";
import StatisticsPage from "./pages/StatisticsPage";
import ExtrasPage from "./pages/ExtrasPage";
import AccountsPage from "./pages/AccountsPage";
import DashboardPage from "./pages/DashboardPage";

export default function App() {
  return (
    <AuthProvider>
      <FeedbackProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />

          {/* Các trang dưới đây cần tài khoản đã duyệt và nằm trong layout chung (sidebar + header).
              Tài khoản đang chờ hoặc bị từ chối sẽ thấy màn hình chờ duyệt (ProtectedRoute). */}
          <Route
            element={
              <ProtectedRoute>
                <Layout />
              </ProtectedRoute>
            }
          >
            <Route path="/dashboard" element={<DashboardPage />} />
            <Route path="/profile" element={<ProfilePage />} />

            {/* Thành viên 2 – Cư dân & Căn hộ */}
            <Route path="/residents" element={<ResidentsPage />} />
            <Route path="/fees" element={<FeeManagementPage />} />
            <Route path="/statistics" element={<StatisticsPage />} />
            <Route path="/extras" element={<Navigate to="/extras/vehicles" replace />} />
            <Route path="/extras/:tab" element={<ExtrasPage />} />
            <Route path="/accounts" element={<AccountsPage />} />
          </Route>

          <Route path="*" element={<Navigate to="/dashboard" replace />} />
        </Routes>
      </BrowserRouter>
      </FeedbackProvider>
    </AuthProvider>
  );
}
