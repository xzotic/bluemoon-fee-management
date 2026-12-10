import React, { useCallback, useEffect, useState } from "react";
import { accountApi } from "../api/authApi";
import { useAuth } from "../auth/AuthContext";
import { box, btn, btnDanger, btnPrimary, table, th, td } from "../ui/theme";
import { useConfirm, useToast } from "../ui/feedback";
import { PageHeader, Pagination, SkeletonRows, Tabs, usePagination } from "../ui/components";

const FILTERS = [
  { id: "PENDING", label: "Chờ duyệt" },
  { id: "APPROVED", label: "Đã duyệt" },
  { id: "REJECTED", label: "Bị từ chối" },
  { id: "", label: "Tất cả" },
];
const STATUS = {
  PENDING: { label: "Chờ duyệt", bg: "#fffbeb", fg: "#b45309" },
  APPROVED: { label: "Đã duyệt", bg: "#f0fdf4", fg: "#15803d" },
  REJECTED: { label: "Bị từ chối", bg: "#fef2f2", fg: "#b91c1c" },
};

const fmtTime = (v) => (v ? new Date(v).toLocaleString("vi-VN", { dateStyle: "short", timeStyle: "short" }) : "—");

function StatusBadge({ status }) {
  const s = STATUS[status] || { label: status, bg: "#f1f5f9", fg: "#64748b" };
  return (
    <span style={{ display: "inline-block", padding: "2px 10px", borderRadius: 999, fontSize: 12.5, fontWeight: 500, background: s.bg, color: s.fg }}>
      {s.label}
    </span>
  );
}

// Every approved account can use the whole site; this page is where they let new accounts in.
export default function AccountsPage() {
  const { user } = useAuth();
  const toast = useToast();
  const confirm = useConfirm();
  const [filter, setFilter] = useState("PENDING");
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState(null);
  const pager = usePagination(rows);

  const showError = (e) => toast.error(e?.response?.data?.message || e.message || "Có lỗi xảy ra");

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setRows(await accountApi.list(filter ? { status: filter } : {}));
    } catch (e) {
      showError(e);
    } finally {
      setLoading(false);
    }
  }, [filter]);

  useEffect(() => {
    load();
  }, [load]);

  const act = async (account, approve) => {
    const ok = await confirm(approve
      ? {
          title: "Duyệt tài khoản?",
          message: `${account.fullName} (@${account.username}) sẽ dùng được toàn bộ chức năng của hệ thống, kể cả duyệt tài khoản khác.`,
          confirmLabel: "Duyệt",
        }
      : {
          title: account.status === "APPROVED" ? "Khóa tài khoản?" : "Từ chối tài khoản?",
          message: `${account.fullName} (@${account.username}) sẽ không dùng được hệ thống nữa. Bạn có thể duyệt lại sau.`,
          confirmLabel: account.status === "APPROVED" ? "Khóa" : "Từ chối",
          danger: true,
        });
    if (!ok) return;
    setBusyId(account.id);
    try {
      await (approve ? accountApi.approve(account.id) : accountApi.reject(account.id));
      toast.success(approve ? `Đã duyệt @${account.username}` : `Đã từ chối @${account.username}`);
      window.dispatchEvent(new Event("bluemoon:accounts-changed")); // updates the count in the menu
      await load();
    } catch (e) {
      showError(e);
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div>
      <PageHeader title="Duyệt tài khoản"
        subtitle="Tài khoản mới phải được một thành viên đã duyệt chấp nhận. Tài khoản đã duyệt dùng được mọi chức năng." />
      <Tabs tabs={FILTERS} value={filter} onChange={setFilter} />

      <div style={{ ...box, padding: 0, overflowX: "auto" }}>
        <table style={table}>
          <thead>
            <tr>
              <th style={th}>Họ và tên</th>
              <th style={th}>Tên đăng nhập</th>
              <th style={th}>Liên hệ</th>
              <th style={th}>Đăng ký lúc</th>
              <th style={th}>Trạng thái</th>
              <th style={th}>Người duyệt</th>
              <th style={th}></th>
            </tr>
          </thead>
          <tbody>
            {loading && rows.length === 0 && <SkeletonRows cols={7} rows={3} />}
            {!loading && rows.length === 0 && (
              <tr>
                <td colSpan={7} style={{ ...td, textAlign: "center", padding: "28px 10px", color: "#64748b" }}>
                  {filter === "PENDING" ? "Không có tài khoản nào đang chờ duyệt." : "Không có tài khoản nào."}
                </td>
              </tr>
            )}
            {pager.items.map((a) => {
              const self = a.id === user?.id;
              const busy = busyId === a.id;
              return (
                <tr key={a.id}>
                  <td style={td}><strong>{a.fullName}</strong>{self && <span style={{ color: "#64748b" }}> (bạn)</span>}</td>
                  <td style={td}>@{a.username}</td>
                  <td style={{ ...td, fontSize: 13 }}>
                    {a.email || "—"}
                    {a.phone && <div style={{ color: "#64748b" }}>{a.phone}</div>}
                  </td>
                  <td style={td}>{fmtTime(a.createdAt)}</td>
                  <td style={td}><StatusBadge status={a.status} /></td>
                  <td style={{ ...td, fontSize: 13 }}>
                    {a.reviewedByName || "—"}
                    {a.reviewedAt && <div style={{ color: "#64748b" }}>{fmtTime(a.reviewedAt)}</div>}
                  </td>
                  <td style={{ ...td, whiteSpace: "nowrap", textAlign: "right" }}>
                    {!self && a.status !== "APPROVED" && (
                      <button style={btnPrimary} disabled={busy} onClick={() => act(a, true)}>Duyệt</button>
                    )}
                    {!self && a.status === "PENDING" && (
                      <button style={btnDanger} disabled={busy} onClick={() => act(a, false)}>Từ chối</button>
                    )}
                    {!self && a.status === "APPROVED" && (
                      <button style={{ ...btn, marginRight: 0 }} disabled={busy} onClick={() => act(a, false)}>Khóa</button>
                    )}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
      <Pagination pager={pager} />
    </div>
  );
}
