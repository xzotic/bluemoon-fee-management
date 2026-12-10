import React, { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { accountApi } from "../api/authApi";
import { collectionApi } from "../api/feeApi";
import { householdApi, residentApi } from "../api/residentApi";
import { statisticsApi } from "../api/statisticsApi";
import { useAuth } from "../auth/AuthContext";
import { box, table, th, td, right } from "../ui/theme";
import { PageHeader, SkeletonRows } from "../ui/components";

const money = (v) => `${Number(v || 0).toLocaleString("vi-VN")} đ`;
const fmtTime = (v) => (v ? new Date(v).toLocaleString("vi-VN", { dateStyle: "short", timeStyle: "short" }) : "—");

const SHORTCUTS = [
  { to: "/fees", title: "Thu phí", text: "Ghi nhận tiền nộp, xem công nợ và in thông báo thu phí." },
  { to: "/residents", title: "Cư dân & Căn hộ", text: "Tra cứu hộ, nhân khẩu, tạm trú, tạm vắng." },
  { to: "/extras/utilities", title: "Điện, nước, internet", text: "Nhập chỉ số tháng này để tạo hóa đơn." },
  { to: "/statistics", title: "Thống kê & Báo cáo", text: "Tỷ lệ thu, các khoản đóng góp, xuất Excel." },
];

function Stat({ label, value, hint, tone }) {
  return (
    <div style={{ flex: "1 1 190px", padding: "16px 20px" }}>
      <div style={{ fontSize: 12.5, color: "#64748b" }}>{label}</div>
      <div style={{ fontSize: 24, fontWeight: 650, fontVariantNumeric: "tabular-nums", color: tone || "#0f172a" }}>{value}</div>
      {hint && <div style={{ fontSize: 12.5, color: "#94a3b8" }}>{hint}</div>}
    </div>
  );
}

// Landing page after sign-in: where this month's collection stands, what needs attention, where to go next.
export default function DashboardPage() {
  const { user } = useAuth();
  const now = new Date();
  const year = now.getFullYear();
  const month = now.getMonth() + 1;

  const [overview, setOverview] = useState(null);
  const [counts, setCounts] = useState({ households: null, residents: null, pending: 0 });
  const [recent, setRecent] = useState(null);
  const [error, setError] = useState("");

  useEffect(() => {
    let alive = true;
    const fail = (e) => alive && setError(e?.response?.data?.message || e.message || "Không tải được dữ liệu");
    statisticsApi.overview({ year, month }).then((o) => alive && setOverview(o)).catch(fail);
    Promise.all([householdApi.list(), residentApi.list(), accountApi.pendingCount()])
      .then(([h, r, p]) => alive && setCounts({ households: h.length, residents: r.length, pending: p }))
      .catch(fail);
    collectionApi.history().then((rows) => alive && setRecent(rows.slice(0, 8))).catch(fail);
    return () => {
      alive = false;
    };
  }, [year, month]);

  const rate = overview ? Math.round(overview.collectionRate * 10) / 10 : null;
  const firstName = (user?.fullName || "").split(" ").slice(-1)[0];

  return (
    <div>
      <PageHeader title={`Xin chào${firstName ? `, ${firstName}` : ""}`}
        subtitle={`Tình hình thu phí tháng ${month}/${year} của chung cư BlueMoon.`} />

      {error && <div style={{ ...box, borderColor: "#fecaca", background: "#fef2f2", color: "#991b1b" }}>{error}</div>}

      {counts.pending > 0 && (
        <div style={{ ...box, display: "flex", alignItems: "center", justifyContent: "space-between", gap: 12, borderColor: "#fde68a", background: "#fffbeb" }}>
          <span><strong>{counts.pending} tài khoản</strong> đang chờ được duyệt.</span>
          <Link to="/accounts" style={{ fontWeight: 600 }}>Duyệt ngay →</Link>
        </div>
      )}

      <div style={{ ...box, padding: 0, display: "flex", flexWrap: "wrap" }}>
        <Stat label={`Phải thu tháng ${month}`} value={overview ? money(overview.totalDue) : "…"} hint="Các khoản bắt buộc của kỳ này" />
        <Stat label="Đã thu" value={overview ? money(overview.totalCollected) : "…"} tone="#15803d"
          hint={rate != null ? `Đạt ${rate}%` : null} />
        <Stat label="Còn phải thu" value={overview ? money(overview.totalRemaining) : "…"} tone="#b91c1c"
          hint={overview ? `${overview.incompleteHouseholds} hộ chưa nộp đủ` : null} />
        <Stat label="Hộ / nhân khẩu" value={counts.households == null ? "…" : `${counts.households} / ${counts.residents}`}
          hint="Đang quản lý" />
      </div>

      {overview && (
        <div style={{ ...box, paddingTop: 14, paddingBottom: 14 }}>
          <div style={{ display: "flex", justifyContent: "space-between", fontSize: 13, color: "#475569", marginBottom: 6 }}>
            <span>Tiến độ thu tháng {month}</span>
            <span>{overview.completedHouseholds}/{overview.totalHouseholds} hộ đã nộp đủ</span>
          </div>
          <div style={{ height: 10, borderRadius: 999, background: "#e2e8f0", overflow: "hidden" }}
            role="progressbar" aria-valuenow={rate} aria-valuemin={0} aria-valuemax={100}>
            <div style={{ width: `${Math.min(100, rate)}%`, height: "100%", background: "#1d4ed8" }} />
          </div>
        </div>
      )}

      <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(320px, 1fr))", gap: 16, alignItems: "start" }}>
        <div style={{ ...box, padding: 0, overflow: "hidden" }}>
          <div style={{ display: "flex", justifyContent: "space-between", padding: "14px 16px 10px" }}>
            <h3 style={{ margin: 0 }}>Thanh toán gần đây</h3>
            <Link to="/fees" style={{ fontSize: 13 }}>Xem tất cả</Link>
          </div>
          <table style={table}>
            <thead>
              <tr><th style={th}>Thời gian</th><th style={th}>Phòng</th><th style={th}>Khoản thu</th><th style={{ ...th, ...right }}>Số tiền</th></tr>
            </thead>
            <tbody>
              {recent == null && <SkeletonRows cols={4} rows={4} />}
              {recent?.length === 0 && (
                <tr><td colSpan={4} style={{ ...td, textAlign: "center", color: "#64748b" }}>Chưa có thanh toán nào</td></tr>
              )}
              {recent?.map((p) => (
                <tr key={p.id}>
                  <td style={{ ...td, whiteSpace: "nowrap", fontSize: 13 }}>{fmtTime(p.paidAt)}</td>
                  <td style={td}>{p.roomCode}</td>
                  <td style={{ ...td, fontSize: 13 }}>{p.feeItemName}</td>
                  <td style={{ ...td, ...right, whiteSpace: "nowrap" }}>{money(p.amount)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>

        <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fill, minmax(200px, 1fr))", gap: 12 }}>
          {SHORTCUTS.map((s) => (
            <Link key={s.to} to={s.to} style={{ ...box, marginBottom: 0, textDecoration: "none", color: "inherit", display: "block" }}>
              <div style={{ fontWeight: 600, color: "#1d4ed8", marginBottom: 4 }}>{s.title} →</div>
              <div style={{ fontSize: 13, color: "#64748b" }}>{s.text}</div>
            </Link>
          ))}
        </div>
      </div>
    </div>
  );
}
