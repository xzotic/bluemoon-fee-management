import React, { useCallback, useEffect, useState } from "react";
import { collectionApi, feeItemApi } from "../api/feeApi";
import { householdApi } from "../api/residentApi";
import { useAuth } from "../auth/AuthContext";
import { downloadCsv } from "../utils/csv";
import { box, btn, btnPrimary, btnDanger, input, label, table, th, td } from "../ui/theme";
import { useConfirm, useToast } from "../ui/feedback";
import { PageHeader, Pagination, Tabs, usePagination } from "../ui/components";

const CATEGORY_LABELS = {
  SERVICE: "Phí dịch vụ",
  MANAGEMENT: "Phí quản lý",
  CONTRIBUTION: "Quỹ đóng góp",
  PARKING: "Gửi xe",
  ELECTRICITY: "Tiền điện",
  WATER: "Tiền nước",
  INTERNET: "Internet",
};
const BILLING_LABELS = {
  MANDATORY_AREA: "Bắt buộc (theo m²)",
  VOLUNTARY: "Tự nguyện",
  PER_VEHICLE: "Theo số xe",
  MANUAL: "BQT nhập tay",
};
const STATUS_LABELS = { UNPAID: "Chưa nộp", PARTIAL: "Nộp một phần", PAID: "Đã nộp" };
const STATUS_COLORS = { UNPAID: "#b91c1c", PARTIAL: "#b45309", PAID: "#15803d" };

const money = (v) => `${Number(v || 0).toLocaleString("vi-VN")} đ`;
const dateTime = (v) => (v ? String(v).replace("T", " ").slice(0, 16) : "—");

const emptyItem = {
  name: "",
  category: "SERVICE",
  unitPrice: "",
  billingCycle: "",
  dueDate: "",
  description: "",
};
const emptyAssign = { feeItemId: "", householdId: "", amountDue: "", payNow: false };

const right = { textAlign: "right" };

function FormRow({ children }) {
  return (
    <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fill, minmax(190px, 1fr))", gap: 12, marginBottom: 12 }}>
      {children}
    </div>
  );
}

function Field({ label: lbl, children }) {
  return (
    <div>
      <label style={label}>{lbl}</label>
      {children}
    </div>
  );
}

function ListHeader({ title, onExport }) {
  return (
    <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 8 }}>
      <h3 style={{ margin: 0 }}>{title}</h3>
      <span className="no-print">
        {onExport && <button style={btn} onClick={onExport}>Xuất CSV</button>}
        <button style={btn} onClick={() => window.print()}>In</button>
      </span>
    </div>
  );
}

function StatusBadge({ status }) {
  return <strong style={{ color: STATUS_COLORS[status] || "#0f172a" }}>{STATUS_LABELS[status] || status}</strong>;
}

export default function FeeManagementPage() {
  const toast = useToast();
  const confirm = useConfirm();
  const { user } = useAuth();
  // Mọi tài khoản đã duyệt đều được sửa dữ liệu (ProtectedRoute chỉ cho tài khoản đã duyệt vào trang này).
  const canEdit = user?.status === "APPROVED";

  const [tab, setTab] = useState("items");
  const [feeItems, setFeeItems] = useState([]);
  const [households, setHouseholds] = useState([]);
  const [collections, setCollections] = useState([]);
  const [history, setHistory] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  const [itemForm, setItemForm] = useState(emptyItem);
  const [editingItem, setEditingItem] = useState(null); // khoản thu đang sửa
  const [itemSearch, setItemSearch] = useState("");

  const [assignForm, setAssignForm] = useState(emptyAssign);
  const [colFilter, setColFilter] = useState({ keyword: "", feeItemId: "", status: "" });
  const [payModal, setPayModal] = useState(null); // { collection, amount, note }
  const [paymentsModal, setPaymentsModal] = useState(null); // { collection, payments }

  const [histFilter, setHistFilter] = useState({ householdId: "", feeItemId: "" });

  const [noticeForm, setNoticeForm] = useState({ householdId: "", billingCycle: "" });
  const [notice, setNotice] = useState(null);

  const showError = (e) => {
    const msg = e?.response?.data?.message || e?.response?.data?.error || e.message || "Có lỗi xảy ra";
    toast.error(typeof msg === "string" ? msg : JSON.stringify(msg));
  };
  const showMsg = (m) => {
    toast.success(m);
  };

  const loadItems = useCallback(async (keyword) => {
    try {
      setLoading(true);
      setFeeItems(await feeItemApi.list({ keyword: keyword || undefined }));
    } catch (e) {
      showError(e);
    } finally {
      setLoading(false);
    }
  }, []);

  const loadHouseholds = useCallback(async () => {
    try {
      setHouseholds(await householdApi.list());
    } catch (e) {
      showError(e);
    }
  }, []);

  const loadCollections = useCallback(async (filter) => {
    try {
      setLoading(true);
      setCollections(
        await collectionApi.list({
          keyword: filter.keyword || undefined,
          feeItemId: filter.feeItemId || undefined,
          status: filter.status || undefined,
        })
      );
    } catch (e) {
      showError(e);
    } finally {
      setLoading(false);
    }
  }, []);

  const loadHistory = useCallback(async (filter) => {
    try {
      setLoading(true);
      setHistory(
        await collectionApi.history({
          householdId: filter.householdId || undefined,
          feeItemId: filter.feeItemId || undefined,
        })
      );
    } catch (e) {
      showError(e);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadItems("");
    loadHouseholds();
  }, [loadItems, loadHouseholds]);

  useEffect(() => {
    if (tab === "items") loadItems(itemSearch);
    if (tab === "collections") loadCollections(colFilter);
    if (tab === "history") loadHistory(histFilter);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [tab]);

  // ---------- Khoản thu ----------
  // Phí gửi xe, điện, nước, internet được tạo và sửa ở các trang "Dịch vụ" (v2.0).
  const FEE_FORM_CATEGORIES = ["SERVICE", "MANAGEMENT", "CONTRIBUTION"];
  const isManagedElsewhere = (f) => !FEE_FORM_CATEGORIES.includes(f.category);
  const billingTypeOf = (category) => (category === "CONTRIBUTION" ? "VOLUNTARY" : "MANDATORY_AREA");

  const submitItem = async (e) => {
    e.preventDefault();
    try {
      const payload = {
        name: itemForm.name.trim(),
        category: itemForm.category,
        billingType: billingTypeOf(itemForm.category),
        unitPrice: Number(itemForm.unitPrice || 0),
        billingCycle: itemForm.billingCycle || null,
        description: itemForm.description || null,
        dueDate: itemForm.dueDate || null,
      };
      if (editingItem) {
        await feeItemApi.update(editingItem.id, payload);
        showMsg("Đã cập nhật khoản thu");
      } else {
        await feeItemApi.create(payload);
        showMsg("Đã tạo khoản thu. Bấm “Sinh danh sách” để tạo số tiền phải nộp cho các hộ.");
      }
      setItemForm(emptyItem);
      setEditingItem(null);
      loadItems(itemSearch);
    } catch (err) {
      showError(err);
    }
  };

  const editItem = (f) => {
    setEditingItem(f);
    setItemForm({
      name: f.name,
      category: f.category,
      unitPrice: f.unitPrice,
      billingCycle: f.billingCycle || "",
      dueDate: f.dueDate || "",
      description: f.description || "",
    });
    window.scrollTo({ top: 0, behavior: "smooth" });
  };

  const deleteItem = async (f) => {
    if (!await confirm({ title: "Xóa khoản thu", message: `Bạn có chắc muốn xóa khoản thu “${f.name}”?`, danger: true })) return;
    try {
      await feeItemApi.remove(f.id);
      showMsg("Đã xóa khoản thu");
      loadItems(itemSearch);
    } catch (err) {
      showError(err);
    }
  };

  const generate = async (f) => {
    if (!await confirm({ title: "Tạo số tiền phải nộp", message: `Tạo số tiền phải nộp của “${f.name}” cho tất cả các hộ?`, confirmLabel: "Tạo" })) return;
    try {
      const r = await feeItemApi.generate(f.id);
      showMsg(`Đã tạo ${r.created} hộ, bỏ qua ${r.skippedExisting} hộ đã có (tổng ${r.totalHouseholds} hộ).`);
      loadItems(itemSearch);
    } catch (err) {
      showError(err);
    }
  };

  // ---------- Thu phí theo hộ ----------
  const selectedAssignFee = feeItems.find((f) => String(f.id) === String(assignForm.feeItemId));
  const assignIsVoluntary = selectedAssignFee?.billingType === "VOLUNTARY";

  const submitAssign = async (e) => {
    e.preventDefault();
    try {
      await collectionApi.create({
        feeItemId: Number(assignForm.feeItemId),
        householdId: Number(assignForm.householdId),
        amountDue: assignIsVoluntary && assignForm.amountDue !== "" ? Number(assignForm.amountDue) : null,
        payNow: assignIsVoluntary ? assignForm.payNow : false,
      });
      showMsg(assignIsVoluntary && assignForm.payNow ? "Đã ghi nhận đóng góp" : "Đã gán khoản thu cho hộ");
      setAssignForm(emptyAssign);
      loadCollections(colFilter);
    } catch (err) {
      showError(err);
    }
  };

  const filterCollections = (e) => {
    e.preventDefault();
    loadCollections(colFilter);
  };

  const submitPayment = async () => {
    if (!payModal) return;
    const amount = Number(payModal.amount);
    if (!amount || amount <= 0) {
      showError(new Error("Vui lòng nhập số tiền hợp lệ"));
      return;
    }
    try {
      await collectionApi.pay(payModal.collection.id, { amount, note: payModal.note || null });
      showMsg("Đã ghi nhận thanh toán");
      setPayModal(null);
      loadCollections(colFilter);
    } catch (err) {
      showError(err);
    }
  };

  const openPayments = async (c) => {
    try {
      setPaymentsModal({ collection: c, payments: await collectionApi.payments(c.id) });
    } catch (err) {
      showError(err);
    }
  };

  const deleteCollection = async (c) => {
    if (!await confirm({ title: "Xóa khoản thu của hộ", message: `Bạn có chắc muốn xóa khoản “${c.feeItemName}” của hộ ${c.roomCode}?`, danger: true })) return;
    try {
      await collectionApi.remove(c.id);
      showMsg("Đã xóa");
      loadCollections(colFilter);
    } catch (err) {
      showError(err);
    }
  };

  // ---------- Thông báo thu phí ----------
  const loadNotice = async () => {
    if (!noticeForm.householdId) {
      showError(new Error("Vui lòng chọn hộ"));
      return;
    }
    try {
      setNotice(
        await collectionApi.notice({
          householdId: noticeForm.householdId,
          billingCycle: noticeForm.billingCycle || undefined,
        })
      );
    } catch (err) {
      showError(err);
    }
  };

  // ---------- Xuất file ----------
  const exportItems = () =>
    downloadCsv(
      "khoan-thu.csv",
      ["Tên", "Loại", "Hình thức", "Đơn giá", "Kỳ", "Hạn nộp", "Số hộ"],
      feeItems.map((f) => [f.name, CATEGORY_LABELS[f.category] || f.category, BILLING_LABELS[f.billingType] || f.billingType, f.unitPrice, f.billingCycle, f.dueDate, f.collectionCount])
    );

  const exportCollections = () =>
    downloadCsv(
      "thu-phi-theo-ho.csv",
      ["Khoản thu", "Phòng", "Chủ hộ", "Phải nộp", "Đã nộp", "Còn lại", "Trạng thái"],
      collections.map((c) => [c.feeItemName, c.roomCode, c.headOfHousehold, c.amountDue, c.amountPaid, c.amountRemaining, STATUS_LABELS[c.status] || c.status])
    );

  const exportHistory = () =>
    downloadCsv(
      "lich-su-nop-tien.csv",
      ["Thời gian", "Khoản thu", "Phòng", "Chủ hộ", "Số tiền", "Người thu", "Ghi chú"],
      history.map((p) => [dateTime(p.paidAt), p.feeItemName, p.roomCode, p.headOfHousehold, p.amount, p.collectedByName, p.note])
    );

  const tabs = [
    { id: "items", label: "Khoản thu" },
    { id: "collections", label: "Thu phí theo hộ" },
    { id: "history", label: "Lịch sử nộp tiền" },
    { id: "notice", label: "Thông báo thu phí" },
  ];

  const householdOptions = households.map((h) => (
    <option key={h.id} value={h.id}>{h.roomCode} — {h.headOfHousehold}</option>
  ));

  const itemPager = usePagination(feeItems);
  const colPager = usePagination(collections);
  const histPager = usePagination(history);
  return (
    <div>
      <style>{`@media print { aside, header, .no-print, button, select, input { display: none !important; } }`}</style>
      <PageHeader title="Khoản thu & Thu phí" subtitle="Tạo khoản thu, ghi nhận thanh toán và theo dõi lịch sử nộp tiền của từng hộ." />


      <Tabs tabs={tabs} value={tab} onChange={setTab} />

      {loading && <div className="loading-note"><span className="spinner" aria-hidden="true" />Đang tải...</div>}

      {/* ---------------- Khoản thu ---------------- */}
      {tab === "items" && (
        <>
          {canEdit ? (
            <div style={box} className="no-print">
              <h3 style={{ marginTop: 0 }}>{editingItem ? `Sửa khoản thu: ${editingItem.name}` : "Tạo khoản thu mới"}</h3>
              <form onSubmit={submitItem}>
                <FormRow>
                  <Field label="Tên khoản thu *">
                    <input style={input} value={itemForm.name} maxLength={120} required
                      onChange={(e) => setItemForm({ ...itemForm, name: e.target.value })}
                      placeholder="VD: Phí dịch vụ tháng 12/2026" />
                  </Field>
                  <Field label="Loại *">
                    <select style={input} value={itemForm.category}
                      disabled={Boolean(editingItem && editingItem.collectionCount > 0)}
                      onChange={(e) => setItemForm({ ...itemForm, category: e.target.value })}>
                      {Object.entries(CATEGORY_LABELS).filter(([v]) => FEE_FORM_CATEGORIES.includes(v)).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
                    </select>
                  </Field>
                  <Field label={itemForm.category === "CONTRIBUTION" ? "Số tiền gợi ý (đ), 0 = tự nguyện" : "Đơn giá (đ/m²/tháng) *"}>
                    <input style={input} type="number" min={0} step="1" required value={itemForm.unitPrice}
                      disabled={Boolean(editingItem && editingItem.collectionCount > 0)}
                      onChange={(e) => setItemForm({ ...itemForm, unitPrice: e.target.value })} />
                  </Field>
                  {itemForm.category === "CONTRIBUTION" ? (
                    <Field label="Kỳ thu (đợt)">
                      <input style={input} value={itemForm.billingCycle} maxLength={7}
                        pattern="\d{4}(-(0[1-9]|1[0-2])|-[Qq][1-4])?" title="Dạng 2026-12, 2026-Q4 hoặc 2026"
                        onChange={(e) => setItemForm({ ...itemForm, billingCycle: e.target.value })}
                        placeholder="VD: 2026-Q4" />
                    </Field>
                  ) : (
                    // Phí hằng tháng: mỗi tháng một khoản, chọn tháng từ lịch nên luôn đúng dạng "2026-12".
                    <Field label="Tháng thu *">
                      <input style={input} type="month" required value={itemForm.billingCycle}
                        onChange={(e) => setItemForm({ ...itemForm, billingCycle: e.target.value })} />
                    </Field>
                  )}
                  <Field label="Hạn nộp">
                    <input style={input} type="date" value={itemForm.dueDate}
                      onChange={(e) => setItemForm({ ...itemForm, dueDate: e.target.value })} />
                  </Field>
                  <Field label="Mô tả">
                    <input style={input} value={itemForm.description} maxLength={255}
                      onChange={(e) => setItemForm({ ...itemForm, description: e.target.value })} />
                  </Field>
                </FormRow>
                <p style={{ fontSize: 12, color: "#64748b", marginTop: 0 }}>
                  Phí dịch vụ: 2.500 – 16.500 đ/m²/tháng. Phí quản lý: từ 7.000 đ/m²/tháng. Quỹ đóng góp là tự nguyện.
                  {editingItem && editingItem.collectionCount > 0 && " Khoản này đã có hộ nộp nên không đổi được loại và đơn giá."}
                </p>
                <button type="submit" style={btnPrimary}>{editingItem ? "Cập nhật" : "Tạo khoản thu"}</button>
                {editingItem && (
                  <button type="button" style={btn} onClick={() => { setEditingItem(null); setItemForm(emptyItem); }}>Hủy</button>
                )}
              </form>
            </div>
          ) : null}

          <div style={box}>
            <ListHeader title={`Danh sách khoản thu (${feeItems.length})`} onExport={exportItems} />
            <form
              className="no-print"
              onSubmit={(e) => { e.preventDefault(); loadItems(itemSearch); }}
              style={{ display: "flex", gap: 8, marginBottom: 12 }}
            >
              <input style={{ ...input, maxWidth: 320 }} value={itemSearch} placeholder="Tìm theo tên khoản thu..."
                onChange={(e) => setItemSearch(e.target.value)} />
              <button type="submit" style={btn}>Tìm</button>
            </form>
            <table style={table}>
              <thead>
                <tr>
                  <th style={th}>Tên</th>
                  <th style={th}>Loại</th>
                  <th style={th}>Hình thức</th>
                  <th style={{ ...th, ...right }}>Đơn giá</th>
                  <th style={th}>Kỳ</th>
                  <th style={th}>Hạn nộp</th>
                  <th style={{ ...th, ...right }}>Số hộ</th>
                  <th style={th}>Người tạo</th>
                  {canEdit && <th style={th} className="no-print">Thao tác</th>}
                </tr>
              </thead>
              <tbody>
                {itemPager.items.map((f) => (
                  <tr key={f.id}>
                    <td style={td}>{f.name}</td>
                    <td style={td}>{CATEGORY_LABELS[f.category] || f.category}</td>
                    <td style={td}>{BILLING_LABELS[f.billingType] || f.billingType}</td>
                    <td style={{ ...td, ...right }}>
                      {f.billingType === "PER_VEHICLE"
                        ? <>Xe máy {money(70000)}<br />Ô tô {money(1200000)}</>
                        : f.billingType === "MANUAL"
                        ? "Nhập tay theo hộ"
                        : f.billingType === "VOLUNTARY"
                          ? Number(f.unitPrice) > 0 ? money(f.unitPrice) : "Tự nguyện"
                          : `${money(f.unitPrice)}/m²`}
                    </td>
                    <td style={td}>{f.billingCycle || "—"}</td>
                    <td style={td}>{f.dueDate || <span style={{ color: "#94a3b8" }}>Chưa đặt hạn</span>}</td>
                    <td style={{ ...td, ...right }}>{f.collectionCount}</td>
                    <td style={td}>{f.createdByName || "—"}</td>
                    {canEdit && (
                      <td style={td} className="no-print">
                        {isManagedElsewhere(f) ? (
                          <span style={{ color: "#64748b", fontSize: 13 }}>Quản lý ở mục Dịch vụ</span>
                        ) : (
                          <>
                            <button style={btn} onClick={() => editItem(f)}>Sửa</button>
                            {f.billingType === "MANDATORY_AREA" && (
                              <button style={btnPrimary} onClick={() => generate(f)}>Sinh danh sách</button>
                            )}
                            <button style={btnDanger} onClick={() => deleteItem(f)}>Xóa</button>
                          </>
                        )}
                      </td>
                    )}
                  </tr>
                ))}
                {feeItems.length === 0 && <tr><td style={td} colSpan={canEdit ? 9 : 8}>Chưa có khoản thu</td></tr>}
              </tbody>
            </table>
            <Pagination pager={itemPager} />
          </div>
        </>
      )}

      {/* ---------------- Thu phí theo hộ ---------------- */}
      {tab === "collections" && (
        <>
          <div style={box} className="no-print">
            <h3 style={{ marginTop: 0 }}>Gán khoản thu / ghi nhận đóng góp cho một hộ</h3>
            <p style={{ fontSize: 13, color: "#64748b", marginTop: 0 }}>
              Khoản bắt buộc thường được sinh tự động cho mọi hộ ở tab “Khoản thu”. Dùng form này cho một hộ riêng lẻ hoặc cho quỹ tự nguyện.
            </p>
            <form onSubmit={submitAssign}>
              <FormRow>
                <Field label="Khoản thu *">
                  <select style={input} required value={assignForm.feeItemId}
                    onChange={(e) => setAssignForm({ ...assignForm, feeItemId: e.target.value })}>
                    <option value="">— Chọn khoản thu —</option>
                    {feeItems.filter((f) => !isManagedElsewhere(f)).map((f) => <option key={f.id} value={f.id}>{f.name}</option>)}
                  </select>
                </Field>
                <Field label="Hộ *">
                  <select style={input} required value={assignForm.householdId}
                    onChange={(e) => setAssignForm({ ...assignForm, householdId: e.target.value })}>
                    <option value="">— Chọn hộ —</option>
                    {householdOptions}
                  </select>
                </Field>
                {assignIsVoluntary && (
                  <Field label="Số tiền đóng góp (đ) *">
                    <input style={input} type="number" min={1} required value={assignForm.amountDue}
                      onChange={(e) => setAssignForm({ ...assignForm, amountDue: e.target.value })} />
                  </Field>
                )}
              </FormRow>
              {assignIsVoluntary && (
                <label style={{ display: "block", marginBottom: 12 }}>
                  <input type="checkbox" checked={assignForm.payNow}
                    onChange={(e) => setAssignForm({ ...assignForm, payNow: e.target.checked })} />{" "}
                  Hộ đã đóng tiền ngay (ghi nhận đã nộp)
                </label>
              )}
              {!assignIsVoluntary && selectedAssignFee && (
                <p style={{ fontSize: 13, color: "#64748b" }}>Số tiền = đơn giá × diện tích căn hộ, hệ thống tự tính.</p>
              )}
              <button type="submit" style={btnPrimary}>Lưu</button>
            </form>
          </div>

          <div style={box}>
            <ListHeader title={`Thu phí theo hộ (${collections.length})`} onExport={exportCollections} />
            <form className="no-print" onSubmit={filterCollections}
              style={{ display: "grid", gridTemplateColumns: "2fr 2fr 1fr auto", gap: 8, marginBottom: 12 }}>
              <input style={input} placeholder="Tìm theo khoản thu, chủ hộ, phòng..." value={colFilter.keyword}
                onChange={(e) => setColFilter({ ...colFilter, keyword: e.target.value })} />
              <select style={input} value={colFilter.feeItemId}
                onChange={(e) => setColFilter({ ...colFilter, feeItemId: e.target.value })}>
                <option value="">Tất cả khoản thu</option>
                {feeItems.map((f) => <option key={f.id} value={f.id}>{f.name}</option>)}
              </select>
              <select style={input} value={colFilter.status}
                onChange={(e) => setColFilter({ ...colFilter, status: e.target.value })}>
                <option value="">Mọi trạng thái</option>
                {Object.entries(STATUS_LABELS).map(([v, l]) => <option key={v} value={v}>{l}</option>)}
              </select>
              <button type="submit" style={btnPrimary}>Lọc</button>
            </form>
            <table style={table}>
              <thead>
                <tr>
                  <th style={th}>Khoản thu</th>
                  <th style={th}>Phòng</th>
                  <th style={th}>Chủ hộ</th>
                  <th style={{ ...th, ...right }}>Phải nộp</th>
                  <th style={{ ...th, ...right }}>Đã nộp</th>
                  <th style={{ ...th, ...right }}>Còn lại</th>
                  <th style={th}>Trạng thái</th>
                  <th style={th} className="no-print">Thao tác</th>
                </tr>
              </thead>
              <tbody>
                {colPager.items.map((c) => (
                  <tr key={c.id}>
                    <td style={td}>{c.feeItemName}</td>
                    <td style={td}>{c.roomCode}</td>
                    <td style={td}>{c.headOfHousehold}</td>
                    <td style={{ ...td, ...right }}>{money(c.amountDue)}</td>
                    <td style={{ ...td, ...right }}>{money(c.amountPaid)}</td>
                    <td style={{ ...td, ...right }}>{money(c.amountRemaining)}</td>
                    <td style={td}><StatusBadge status={c.status} /></td>
                    <td style={td} className="no-print">
                      {c.status !== "PAID" && (
                        <button style={btnPrimary}
                          onClick={() => setPayModal({ collection: c, amount: c.amountRemaining, note: "" })}>
                          Thu tiền
                        </button>
                      )}
                      <button style={btn} onClick={() => openPayments(c)}>Lần nộp</button>
                      {canEdit && Number(c.amountPaid) === 0 && (
                        <button style={btnDanger} onClick={() => deleteCollection(c)}>Xóa</button>
                      )}
                    </td>
                  </tr>
                ))}
                {collections.length === 0 && <tr><td style={td} colSpan={8}>Chưa có dữ liệu</td></tr>}
              </tbody>
            </table>
            <Pagination pager={colPager} />
          </div>
        </>
      )}

      {/* ---------------- Lịch sử nộp tiền ---------------- */}
      {tab === "history" && (
        <div style={box}>
          <ListHeader title={`Lịch sử nộp tiền (${history.length})`} onExport={exportHistory} />
          <form className="no-print" onSubmit={(e) => { e.preventDefault(); loadHistory(histFilter); }}
            style={{ display: "grid", gridTemplateColumns: "2fr 2fr auto", gap: 8, marginBottom: 12 }}>
            <select style={input} value={histFilter.householdId}
              onChange={(e) => setHistFilter({ ...histFilter, householdId: e.target.value })}>
              <option value="">Tất cả các hộ</option>
              {householdOptions}
            </select>
            <select style={input} value={histFilter.feeItemId}
              onChange={(e) => setHistFilter({ ...histFilter, feeItemId: e.target.value })}>
              <option value="">Tất cả khoản thu</option>
              {feeItems.map((f) => <option key={f.id} value={f.id}>{f.name}</option>)}
            </select>
            <button type="submit" style={btnPrimary}>Lọc</button>
          </form>
          <table style={table}>
            <thead>
              <tr>
                <th style={th}>Thời gian</th>
                <th style={th}>Khoản thu</th>
                <th style={th}>Phòng</th>
                <th style={th}>Chủ hộ</th>
                <th style={{ ...th, ...right }}>Số tiền</th>
                <th style={th}>Người thu</th>
                <th style={th}>Ghi chú</th>
              </tr>
            </thead>
            <tbody>
              {histPager.items.map((p) => (
                <tr key={p.id}>
                  <td style={td}>{dateTime(p.paidAt)}</td>
                  <td style={td}>{p.feeItemName}</td>
                  <td style={td}>{p.roomCode}</td>
                  <td style={td}>{p.headOfHousehold}</td>
                  <td style={{ ...td, ...right }}>{money(p.amount)}</td>
                  <td style={td}>{p.collectedByName || "—"}</td>
                  <td style={td}>{p.note || "—"}</td>
                </tr>
              ))}
              {history.length === 0 && <tr><td style={td} colSpan={7}>Chưa có lần nộp nào</td></tr>}
            </tbody>
          </table>
          <Pagination pager={histPager} />
        </div>
      )}

      {/* ---------------- Thông báo thu phí ---------------- */}
      {tab === "notice" && (
        <>
          <div style={box} className="no-print">
            <h3 style={{ marginTop: 0 }}>Thông báo thu phí cho một hộ</h3>
            <FormRow>
              <Field label="Hộ *">
                <select style={input} value={noticeForm.householdId}
                  onChange={(e) => setNoticeForm({ ...noticeForm, householdId: e.target.value })}>
                  <option value="">— Chọn hộ —</option>
                  {householdOptions}
                </select>
              </Field>
              <Field label="Kỳ thu (để trống = các khoản còn nợ)">
                <input style={input} value={noticeForm.billingCycle} placeholder="VD: 2026-11"
                  onChange={(e) => setNoticeForm({ ...noticeForm, billingCycle: e.target.value })} />
              </Field>
            </FormRow>
            <button style={btnPrimary} onClick={loadNotice}>Xem thông báo</button>
          </div>

          {notice && (
            <div style={box}>
              <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
                <h2 style={{ margin: 0 }}>THÔNG BÁO THU PHÍ</h2>
                <span className="no-print"><button style={btn} onClick={() => window.print()}>In</button></span>
              </div>
              <p>
                Kính gửi hộ: <strong>{notice.headOfHousehold}</strong> — Phòng <strong>{notice.roomCode}</strong> (tầng {notice.floorNumber}, {notice.areaM2} m²)
                {notice.phone ? ` — ĐT ${notice.phone}` : ""}
                <br />
                {notice.billingCycle ? `Kỳ thu: ${notice.billingCycle}` : "Các khoản còn phải nộp"}
              </p>
              <table style={table}>
                <thead>
                  <tr>
                    <th style={th}>Khoản thu</th>
                    <th style={th}>Hạn nộp</th>
                    <th style={{ ...th, ...right }}>Phải nộp</th>
                    <th style={{ ...th, ...right }}>Đã nộp</th>
                    <th style={{ ...th, ...right }}>Còn lại</th>
                    <th style={th}>Trạng thái</th>
                  </tr>
                </thead>
                <tbody>
                  {notice.lines.map((l) => (
                    <tr key={l.collectionId}>
                      <td style={td}>{l.feeItemName}</td>
                      <td style={td}>{l.dueDate || "—"}</td>
                      <td style={{ ...td, ...right }}>{money(l.amountDue)}</td>
                      <td style={{ ...td, ...right }}>{money(l.amountPaid)}</td>
                      <td style={{ ...td, ...right }}>{money(l.amountRemaining)}</td>
                      <td style={td}><StatusBadge status={l.status} /></td>
                    </tr>
                  ))}
                  {notice.lines.length === 0 && <tr><td style={td} colSpan={6}>Không có khoản nào.</td></tr>}
                </tbody>
                <tfoot>
                  <tr>
                    <td style={{ ...td, fontWeight: 700 }} colSpan={2}>Tổng cộng</td>
                    <td style={{ ...td, ...right, fontWeight: 700 }}>{money(notice.totalDue)}</td>
                    <td style={{ ...td, ...right, fontWeight: 700 }}>{money(notice.totalPaid)}</td>
                    <td style={{ ...td, ...right, fontWeight: 700 }}>{money(notice.totalRemaining)}</td>
                    <td style={td}></td>
                  </tr>
                </tfoot>
              </table>
              <p style={{ fontSize: 13, color: "#64748b" }}>Ban quản trị chung cư BlueMoon.</p>
            </div>
          )}
        </>
      )}

      {/* ---------------- Hộp thoại nộp tiền ---------------- */}
      {payModal && (
        <div className="no-print" onClick={() => setPayModal(null)}
          style={{ position: "fixed", inset: 0, background: "rgba(0,0,0,0.4)", display: "flex", alignItems: "center", justifyContent: "center", zIndex: 50 }}>
          <div style={{ ...box, width: 440, maxWidth: "92%" }} onClick={(e) => e.stopPropagation()}>
            <h3 style={{ marginTop: 0 }}>Thu tiền</h3>
            <p style={{ fontSize: 14 }}>
              <strong>{payModal.collection.feeItemName}</strong><br />
              Phòng {payModal.collection.roomCode} — {payModal.collection.headOfHousehold}<br />
              Phải nộp {money(payModal.collection.amountDue)}, đã nộp {money(payModal.collection.amountPaid)},
              còn lại <strong>{money(payModal.collection.amountRemaining)}</strong>
            </p>
            <Field label="Số tiền thu (đ) *">
              <input style={input} type="number" min={1} max={Number(payModal.collection.amountRemaining)} value={payModal.amount}
                onChange={(e) => setPayModal({ ...payModal, amount: e.target.value })} />
            </Field>
            <div style={{ marginTop: 8 }}>
              <Field label="Ghi chú">
                <input style={input} maxLength={255} value={payModal.note}
                  onChange={(e) => setPayModal({ ...payModal, note: e.target.value })} placeholder="VD: Nộp tiền mặt" />
              </Field>
            </div>
            <div style={{ marginTop: 12 }}>
              <button style={btnPrimary} onClick={submitPayment}>Xác nhận thu</button>
              <button style={btn} onClick={() => setPayModal(null)}>Hủy</button>
            </div>
          </div>
        </div>
      )}

      {/* ---------------- Các lần nộp của một khoản ---------------- */}
      {paymentsModal && (
        <div className="no-print" onClick={() => setPaymentsModal(null)}
          style={{ position: "fixed", inset: 0, background: "rgba(0,0,0,0.4)", display: "flex", alignItems: "center", justifyContent: "center", zIndex: 50 }}>
          <div style={{ ...box, width: 560, maxWidth: "92%", maxHeight: "90vh", overflowY: "auto" }} onClick={(e) => e.stopPropagation()}>
            <h3 style={{ marginTop: 0 }}>Các lần nộp — {paymentsModal.collection.feeItemName}</h3>
            <p style={{ fontSize: 13, color: "#64748b" }}>
              Phòng {paymentsModal.collection.roomCode} — {paymentsModal.collection.headOfHousehold}
            </p>
            <table style={table}>
              <thead>
                <tr>
                  <th style={th}>Thời gian</th>
                  <th style={{ ...th, ...right }}>Số tiền</th>
                  <th style={th}>Người thu</th>
                  <th style={th}>Ghi chú</th>
                </tr>
              </thead>
              <tbody>
                {paymentsModal.payments.map((p) => (
                  <tr key={p.id}>
                    <td style={td}>{dateTime(p.paidAt)}</td>
                    <td style={{ ...td, ...right }}>{money(p.amount)}</td>
                    <td style={td}>{p.collectedByName || "—"}</td>
                    <td style={td}>{p.note || "—"}</td>
                  </tr>
                ))}
                {paymentsModal.payments.length === 0 && <tr><td style={td} colSpan={4}>Chưa có lần nộp nào</td></tr>}
              </tbody>
            </table>
            <div style={{ marginTop: 12 }}>
              <button style={btn} onClick={() => setPaymentsModal(null)}>Đóng</button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
