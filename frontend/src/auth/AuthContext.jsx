import React from 'react';
import { createContext, useCallback, useContext, useEffect, useState } from "react";
import { authApi } from "../api/authApi";

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const token = localStorage.getItem("bluemoon_token");
    if (!token) {
      setLoading(false);
      return;
    }
    authApi
      .me()
      .then((profile) => setUser(profile))
      .catch(() => localStorage.removeItem("bluemoon_token"))
      .finally(() => setLoading(false));
  }, []);

  // Tải lại hồ sơ, ví dụ để xem tài khoản đã được duyệt chưa.
  const refresh = useCallback(async () => {
    const profile = await authApi.me();
    setUser(profile);
    return profile;
  }, []);

  // API trả 403 nghĩa là trạng thái duyệt đã đổi trong lúc đang đăng nhập (xem authApi.js).
  useEffect(() => {
    const onForbidden = () => {
      if (localStorage.getItem("bluemoon_token")) refresh().catch(() => {});
    };
    window.addEventListener("bluemoon:forbidden", onForbidden);
    return () => window.removeEventListener("bluemoon:forbidden", onForbidden);
  }, [refresh]);

  const handleAuthSuccess = (data) => {
    localStorage.setItem("bluemoon_token", data.token);
    setUser(data.user);
    return data.user;
  };

  const login = async (credentials) => handleAuthSuccess(await authApi.login(credentials));
  const register = async (payload) => handleAuthSuccess(await authApi.register(payload));

  const logout = () => {
    localStorage.removeItem("bluemoon_token");
    setUser(null);
  };

  return (
    <AuthContext.Provider value={{ user, setUser, loading, login, register, logout, refresh }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}
