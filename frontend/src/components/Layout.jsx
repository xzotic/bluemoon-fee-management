import React, { useEffect, useRef, useState } from "react";
import { NavLink, Outlet, useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";
import { accountApi } from "../api/authApi";
import { ErrorBoundary } from "../ui/components";

// The sidebar is grouped by what the office does. Each owner keeps the path of their entry and only
// changes the page it points to. Print styles of the pages hide the <aside> and <header> tags below.
export const MENU_GROUPS = [
  {
    title: "Quản lý",
    items: [
      { to: "/dashboard", label: "Tổng quan", icon: "home" },
      { to: "/residents", label: "Cư dân & Căn hộ", icon: "building" },
    ],
  },
  {
    title: "Tài chính",
    items: [
      { to: "/fees", label: "Khoản thu & Thu phí", icon: "receipt" },
      { to: "/statistics", label: "Thống kê & Báo cáo", icon: "chart" },
    ],
  },
  {
    title: "Dịch vụ",
    items: [
      { to: "/extras/vehicles", label: "Phương tiện", icon: "car" },
      { to: "/extras/parking", label: "Phí gửi xe", icon: "parking" },
      { to: "/extras/utilities", label: "Điện, nước, internet", icon: "bolt" },
    ],
  },
  {
    title: "Hệ thống",
    items: [{ to: "/accounts", label: "Duyệt tài khoản", icon: "users", count: "pendingAccounts" }],
  },
];

const ICONS = {
  home: <path d="M3 11l9-8 9 8M5 9.5V20a1 1 0 0 0 1 1h4v-6h4v6h4a1 1 0 0 0 1-1V9.5" />,
  building: <path d="M4 21V5a1 1 0 0 1 1-1h8a1 1 0 0 1 1 1v16M14 9h5a1 1 0 0 1 1 1v11M2 21h20M8 8h2M8 12h2M8 16h2" />,
  receipt: <path d="M6 3h12v18l-3-2-3 2-3-2-3 2V3zM9 8h6M9 12h6" />,
  chart: <path d="M4 20V4M4 20h16M8 16v-4M12 16V8M16 16v-6" />,
  car: <path d="M5 16V11l2-5h10l2 5v5M3 16h18M7.5 16v2M16.5 16v2M7 12h10" />,
  parking: <path d="M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM9.5 17V7H13a3 3 0 0 1 0 6H9.5" />,
  bolt: <path d="M13 2 4 14h7l-1 8 9-12h-7l1-8z" />,
  user: <path d="M20 21a8 8 0 0 0-16 0M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8z" />,
  users: <path d="M16 21a6 6 0 0 0-12 0M10 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM22 21a6 6 0 0 0-4.5-5.8M15.5 3.2a4 4 0 0 1 0 7.6" />,
  logout: <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9" />,
  collapse: <path d="M11 17l-5-5 5-5M18 17l-5-5 5-5" />,
  menu: <path d="M4 6h16M4 12h16M4 18h16" />,
  chevron: <path d="M6 9l6 6 6-6" />,
};

function Icon({ name, size = 18 }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor"
      strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      {ICONS[name]}
    </svg>
  );
}

export function MoonMark({ size = 20 }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="currentColor" aria-hidden="true">
      <path d="M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z" />
    </svg>
  );
}

const MOBILE_QUERY = "(max-width: 860px)";
const STORAGE_KEY = "bluemoon.sidebar";

function useMediaQuery(query) {
  const [matches, setMatches] = useState(() => window.matchMedia(query).matches);
  useEffect(() => {
    const mq = window.matchMedia(query);
    const onChange = () => setMatches(mq.matches);
    onChange();
    mq.addEventListener("change", onChange);
    return () => mq.removeEventListener("change", onChange);
  }, [query]);
  return matches;
}

function readCollapsed() {
  try {
    return localStorage.getItem(STORAGE_KEY) === "collapsed";
  } catch {
    return false; // storage can be blocked; the menu just starts open
  }
}

function writeCollapsed(value) {
  try {
    localStorage.setItem(STORAGE_KEY, value ? "collapsed" : "open");
  } catch {
    /* nothing to do: the choice is simply not remembered */
  }
}

export default function Layout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const isMobile = useMediaQuery(MOBILE_QUERY);

  const [collapsed, setCollapsed] = useState(readCollapsed);
  const [drawerOpen, setDrawerOpen] = useState(false); // phone: sidebar as a drawer
  const [menuOpen, setMenuOpen] = useState(false); // user menu in the top bar
  const menuRef = useRef(null);
  const [counts, setCounts] = useState({ pendingAccounts: 0 });

  // Number of accounts waiting for approval, shown next to "Duyệt tài khoản". Refreshed on every page change,
  // every minute, and right after someone approves or rejects an account.
  useEffect(() => {
    let alive = true;
    const loadCount = () =>
      accountApi.pendingCount()
        .then((n) => alive && setCounts({ pendingAccounts: n }))
        .catch(() => {});
    loadCount();
    const timer = setInterval(loadCount, 60000);
    window.addEventListener("bluemoon:accounts-changed", loadCount);
    return () => {
      alive = false;
      clearInterval(timer);
      window.removeEventListener("bluemoon:accounts-changed", loadCount);
    };
  }, [pathname]);

  const showCollapsed = collapsed && !isMobile;

  // Close the drawer and the user menu whenever the page changes
  useEffect(() => {
    setDrawerOpen(false);
    setMenuOpen(false);
  }, [pathname]);

  // Esc closes both; a click anywhere outside closes the user menu
  useEffect(() => {
    const onKey = (e) => {
      if (e.key === "Escape") {
        setMenuOpen(false);
        setDrawerOpen(false);
      }
    };
    const onDown = (e) => {
      if (menuRef.current && !menuRef.current.contains(e.target)) setMenuOpen(false);
    };
    document.addEventListener("keydown", onKey);
    document.addEventListener("mousedown", onDown);
    return () => {
      document.removeEventListener("keydown", onKey);
      document.removeEventListener("mousedown", onDown);
    };
  }, []);

  const toggleCollapsed = () => {
    setCollapsed((c) => {
      writeCollapsed(!c);
      return !c;
    });
  };

  const handleLogout = () => {
    logout();
    navigate("/login", { replace: true });
  };

  // Where we are, for the breadcrumb: "Dịch vụ / Phí gửi xe"
  let crumb = null;
  MENU_GROUPS.forEach((group) => {
    group.items.forEach((item) => {
      if (pathname.startsWith(item.to)) crumb = { group: group.title, label: item.label };
    });
  });
  if (!crumb && pathname.startsWith("/profile")) crumb = { group: "Tài khoản", label: "Hồ sơ cá nhân" };

  const name = user?.fullName || user?.username || "";
  const role = "Thành viên ban quản lý";

  return (
    <div className={`shell${showCollapsed ? " collapsed" : ""}${drawerOpen ? " drawer-open" : ""}`}>
      <aside className="sidebar" aria-label="Menu chính">
        <div className="brand">
          <span className="brand-mark"><MoonMark size={20} /></span>
          <div className="brand-text">
            <div className="brand-name">BlueMoon</div>
            <div className="brand-sub">Ban quản lý chung cư</div>
          </div>
        </div>

        <nav className="nav">
          {MENU_GROUPS.map((group) => (
            <div className="nav-group" key={group.title}>
              <div className="nav-group-title">{group.title}</div>
              {group.items.map((item) => (
                <NavLink key={item.to} to={item.to} title={showCollapsed ? item.label : undefined}
                  className={({ isActive }) => `nav-link${isActive ? " active" : ""}`}>
                  <Icon name={item.icon} />
                  <span className="nav-label">{item.label}</span>
                  {item.count && counts[item.count] > 0 && (
                    <span className="nav-count" aria-label={`${counts[item.count]} đang chờ`}>{counts[item.count]}</span>
                  )}
                </NavLink>
              ))}
            </div>
          ))}
        </nav>

        <button className="collapse-btn" onClick={toggleCollapsed}
          aria-label={showCollapsed ? "Mở rộng menu" : "Thu gọn menu"}
          title={showCollapsed ? "Mở rộng menu" : undefined}>
          <Icon name="collapse" />
          <span className="collapse-label">Thu gọn menu</span>
        </button>
      </aside>
      <div className="backdrop" onClick={() => setDrawerOpen(false)} />

      <div className="main-col">
        <header className="topbar">
          <div className="topbar-left">
            <button className="menu-toggle" aria-label="Mở menu" aria-expanded={drawerOpen}
              onClick={() => setDrawerOpen(true)}>
              <Icon name="menu" size={20} />
            </button>
            <nav className="crumbs" aria-label="Vị trí hiện tại">
              {crumb ? (
                <>
                  <span className="crumb-group">{crumb.group}</span>
                  <span className="crumb-sep" aria-hidden="true">/</span>
                  <strong className="crumb-current">{crumb.label}</strong>
                </>
              ) : (
                <strong className="crumb-current">BlueMoon</strong>
              )}
            </nav>
          </div>

          <div className="user-menu" ref={menuRef}>
            <button className="user-btn" aria-haspopup="menu" aria-expanded={menuOpen}
              onClick={() => setMenuOpen((o) => !o)}>
              <span className="avatar">{name.charAt(0).toUpperCase()}</span>
              <span className="user-info">
                <span className="user-name">{name}</span>
                <span className="user-role">{role}</span>
              </span>
              <Icon name="chevron" size={16} />
            </button>
            {menuOpen && (
              <div className="menu-pop" role="menu">
                <div className="menu-pop-head">
                  <span className="user-name">{name}</span>
                  <span className="user-role">{role}</span>
                </div>
                <button className="menu-item" role="menuitem" onClick={() => navigate("/profile")}>
                  <Icon name="user" /> Hồ sơ cá nhân
                </button>
                <button className="menu-item danger" role="menuitem" onClick={handleLogout}>
                  <Icon name="logout" /> Đăng xuất
                </button>
              </div>
            )}
          </div>
        </header>

        <main className="content">
          <ErrorBoundary key={pathname}>
            <Outlet />
          </ErrorBoundary>
        </main>
      </div>
    </div>
  );
}
