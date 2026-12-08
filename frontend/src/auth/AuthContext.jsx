import React from 'react';
import { createContext, useContext, useEffect, useState } from "react";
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
    <AuthContext.Provider value={{ user, setUser, loading, login, register, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}
