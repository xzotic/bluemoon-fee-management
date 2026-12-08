import React from 'react';
import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";
import AuthShell from "../components/AuthShell";

export default function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState({ username: "", password: "" });
  const [error, setError] = useState("");
  const [submitting, setSubmitting] = useState(false);

  const onSubmit = async (e) => {
    e.preventDefault();
    setError("");
    setSubmitting(true);
    try {
      await login(form);
      navigate("/profile");
    } catch (err) {
      setError(err.response?.data?.message || "Sai tên đăng nhập hoặc mật khẩu");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <AuthShell>
      <h2>Đăng nhập</h2>
      <p className="auth-lead">Dành cho ban quản lý chung cư BlueMoon.</p>
      {error && <div className="auth-error" role="alert">{error}</div>}
      <form onSubmit={onSubmit}>
        <label htmlFor="username">Tên đăng nhập</label>
        <input
          id="username"
          type="text"
          autoComplete="username"
          autoFocus
          value={form.username}
          onChange={(e) => setForm({ ...form, username: e.target.value })}
          required
        />
        <label htmlFor="password">Mật khẩu</label>
        <input
          id="password"
          type="password"
          autoComplete="current-password"
          value={form.password}
          onChange={(e) => setForm({ ...form, password: e.target.value })}
          required
        />
        <button type="submit" disabled={submitting}>
          {submitting ? "Đang đăng nhập..." : "Đăng nhập"}
        </button>
      </form>
      <p className="auth-alt">
        Chưa có tài khoản? <Link to="/register">Đăng ký</Link>
      </p>
    </AuthShell>
  );
}
