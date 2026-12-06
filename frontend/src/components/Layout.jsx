import React from "react";
import { NavLink, Outlet, useNavigate } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";

// One entry per module. Each owner replaces the placeholder page of their entry
// with a real page and keeps the path unchanged.
export const MENU_ITEMS = [
  { to: "/residents", label: "Residents & Apartments" },
  { to: "/fees", label: "Fees & Collection" },
  { to: "/statistics", label: "Thống kê & Báo cáo" },
  { to: "/extras", label: "Parking & Utilities (v2.0)" },
  { to: "/profile", label: "Profile" },
];

const linkStyle = ({ isActive }) => ({
  padding: "10px 16px",
  textDecoration: "none",
  color: isActive ? "#fff" : "#cbd5e1",
  background: isActive ? "#1d4ed8" : "transparent",
  borderRadius: 6,
  display: "block",
});

export default function Layout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = () => {
    logout();
    navigate("/login", { replace: true });
  };

  return (
    <div style={{ display: "flex", minHeight: "100vh" }}>
      <aside style={{ width: 240, background: "#0f172a", color: "#fff", padding: 16, boxSizing: "border-box" }}>
        <h2 style={{ margin: "0 0 4px" }}>BlueMoon</h2>
        <p style={{ margin: "0 0 16px", fontSize: 13, color: "#94a3b8" }}>Management Board</p>
        <nav style={{ display: "flex", flexDirection: "column", gap: 4 }}>
          {MENU_ITEMS.map((item) => (
            <NavLink key={item.to} to={item.to} style={linkStyle}>
              {item.label}
            </NavLink>
          ))}
        </nav>
      </aside>
      <div style={{ flex: 1, display: "flex", flexDirection: "column" }}>
        <header
          style={{
            display: "flex",
            justifyContent: "flex-end",
            alignItems: "center",
            gap: 12,
            padding: "12px 24px",
            borderBottom: "1px solid #e2e8f0",
          }}
        >
          <span>{user?.fullName || user?.username}</span>
          <button onClick={handleLogout}>Logout</button>
        </header>
        <main style={{ padding: 24 }}>
          <Outlet />
        </main>
      </div>
    </div>
  );
}
