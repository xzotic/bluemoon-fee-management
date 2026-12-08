import React from "react";
import { MoonMark } from "./Layout";

// Shared frame for the sign-in and register pages: night panel on the left, form on the right.
export default function AuthShell({ children }) {
  return (
    <div className="auth">
      <section className="auth-side">
        <div className="brand">
          <span className="brand-mark"><MoonMark size={20} /></span>
          <div>
            <div className="brand-name">BlueMoon</div>
            <div className="brand-sub">Ban quản lý chung cư</div>
          </div>
        </div>
        <div className="auth-pitch">
          <h1>Khoản thu của từng hộ, rõ ràng mỗi tháng.</h1>
          <p>Quản lý cư dân, tạo khoản thu, ghi nhận thanh toán và xem thống kê tại một nơi.</p>
        </div>
        <svg className="auth-moon" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
          <path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z" />
        </svg>
      </section>
      <main className="auth-main">
        <div className="auth-card">{children}</div>
      </main>
    </div>
  );
}
