import React from 'react';
import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";
import AuthShell from "../components/AuthShell";
import PasswordInput from "../components/PasswordInput";

export default function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState({
    username: "",
    password: "",
    fullName: "",
    email: "",
    phone: "",
  });
  const [error, setError] = useState("");
  const [submitting, setSubmitting] = useState(false);

  const set = (key) => (e) => setForm({ ...form, [key]: e.target.value });

  const onSubmit = async (e) => {
    e.preventDefault();
    setError("");
    setSubmitting(true);
    try {
      await register(form);
      navigate("/dashboard");
    } catch (err) {
      setError(err.response?.data?.message || "Đăng ký không thành công");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <AuthShell>
      <h2>Tạo tài khoản</h2>
      <p className="auth-lead">Sau khi đăng ký, một thành viên ban quản lý cần duyệt tài khoản trước khi bạn sử dụng hệ thống.</p>
      {error && <div className="auth-error" role="alert">{error}</div>}
      <form onSubmit={onSubmit}>
        <label htmlFor="fullName">Họ và tên</label>
        <input id="fullName" type="text" value={form.fullName} onChange={set("fullName")} required />
        <label htmlFor="username">Tên đăng nhập</label>
        <input id="username" type="text" autoComplete="username" value={form.username} onChange={set("username")} required />
        <label htmlFor="email">Email</label>
        <input id="email" type="email" value={form.email} onChange={set("email")} />
        <label htmlFor="phone">Số điện thoại</label>
        <input id="phone" type="text" value={form.phone} onChange={set("phone")} />
        <label htmlFor="password">Mật khẩu (ít nhất 6 ký tự)</label>
        <PasswordInput id="password" autoComplete="new-password" value={form.password}
          onChange={set("password")} minLength={6} required />
        <button type="submit" disabled={submitting}>
          {submitting ? "Đang tạo..." : "Đăng ký"}
        </button>
      </form>
      <p className="auth-alt">
        Đã có tài khoản? <Link to="/login">Đăng nhập</Link>
      </p>
    </AuthShell>
  );
}
