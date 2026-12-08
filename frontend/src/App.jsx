import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { AuthProvider } from "./auth/AuthContext";
import { FeedbackProvider } from "./ui/feedback";
import ProtectedRoute from "./components/ProtectedRoute";
import Layout from "./components/Layout";
import LoginPage from "./pages/LoginPage";
import RegisterPage from "./pages/RegisterPage";
import ProfilePage from "./pages/ProfilePage";
import ModulePlaceholder from "./pages/ModulePlaceholder";
import ResidentsPage from "./pages/ResidentsPage";
import FeeManagementPage from "./pages/FeeManagementPage";
import StatisticsPage from "./pages/StatisticsPage";
import ExtrasPage from "./pages/ExtrasPage";

export default function App() {
  return (
    <AuthProvider>
      <FeedbackProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />

          {/* Everything below requires login and is shown inside the shared layout (sidebar + header). */}
          <Route
            element={
              <ProtectedRoute>
                <Layout />
              </ProtectedRoute>
            }
          >
            <Route path="/profile" element={<ProfilePage />} />

            {/* Member 2 – Residents & Apartments */}
            <Route path="/residents" element={<ResidentsPage />} />
            <Route path="/fees" element={<FeeManagementPage />} />
            <Route path="/statistics" element={<StatisticsPage />} />
            <Route path="/extras" element={<Navigate to="/extras/vehicles" replace />} />
            <Route path="/extras/:tab" element={<ExtrasPage />} />
          </Route>

          <Route path="*" element={<Navigate to="/profile" replace />} />
        </Routes>
      </BrowserRouter>
      </FeedbackProvider>
    </AuthProvider>
  );
}
