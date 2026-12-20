import React, { useCallback, useEffect, useState } from "react";
import { Navigate, useParams } from "react-router-dom";
import { householdApi } from "../api/residentApi";
import { parkingApi, utilityApi, vehicleApi } from "../api/extrasApi";
import { useAuth } from "../auth/AuthContext";
import { downloadCsv } from "../utils/csv";
import { box, btn, btnPrimary, btnDanger, input, label, table, th, td } from "../ui/theme";
import { useConfirm, useToast } from "../ui/feedback";
import { PageHeader, Pagination, SearchInput, SkeletonRows, usePagination } from "../ui/components";
import { countLabel, matches } from "../utils/search";

const TAB_SUBTITLES = {
  vehicles: "Đăng ký xe của từng hộ để tính phí gửi xe hằng tháng.",
  parking: "Tính và tạo khoản thu phí gửi xe theo số xe đã đăng ký.",
  utilities: "Nhập chỉ số điện, nước hoặc cước internet của từng hộ để tạo khoản thu.",
};
const TAB_TITLES = {
  vehicles: "Phương tiện",
  parking: "Phí gửi xe",
  utilities: "Điện, nước, internet",
};
const VEHICLE_LABELS = { MOTORBIKE: "Xe máy", CAR: "Ô tô" };
const UTILITY_LABELS = { ELECTRICITY: "Tiền điện", WATER: "Tiền nước", INTERNET: "Internet" };
const STATUS_LABELS = { UNPAID: "Chưa nộp", PARTIAL: "Nộp một phần", PAID: "Đã nộp" };
const STATUS_COLORS = { UNPAID: "#b91c1c", PARTIAL: "#b45309", PAID: "#15803d" };

const money = (v) => `${Number(v || 0).toLocaleString("vi-VN")} đ`;
// Tháng hiện tại theo giờ máy (không dùng toISOString vì đó là giờ UTC).
const thisMonth = () => {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}`;
}; // "2026-12", định dạng kỳ thu của API

const right = { textAlign: "right" };

function FormRow({ children }) {
  return (
    <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fill, minmax(230px, 1fr))", gap: 12, marginBottom: 12 }}>
      {children}
    </div>
  );
}

const TONES = {
  unpaid: { bg: "#fef2f2", fg: "#b91c1c" },
  partial: { bg: "#fffbeb", fg: "#b45309" },
  paid: { bg: "#f0fdf4", fg: "#15803d" },
  none: { bg: "#f1f5f9", fg: "#64748b" },
  bike: { bg: "#eff6ff", fg: "#1d4ed8" },
  car: { bg: "#e8ecf5", fg: "#14244a" },
};

function Badge({ tone, children }) {
  const t = TONES[tone] || TONES.none;
  return (
    <span style={{ display: "inline-block", padding: "2px 10px", borderRadius: 999, fontSize: 12.5, fontWeight: 500, background: t.bg, color: t.fg }}>
      {children}
    </span>
  );
}

// Một hàng số liệu chính; vạch ngăn cho thấy chúng thuộc cùng một nhóm.
function StatStrip({ items }) {
  return (
    <div style={{ ...box, display: "flex", flexWrap: "wrap", padding: 0, overflow: "hidden" }}>
      {items.map((it, i) => (
        <div key={it.label} style={{ flex: "1 1 180px", padding: "14px 20px", borderLeft: i ? "1px solid #e2e8f0" : "none" }}>
          <div style={{ fontSize: 12.5, color: "#64748b" }}>{it.label}</div>
          <div style={{ fontSize: 22, fontWeight: 600, fontVariantNumeric: "tabular-nums" }}>{it.value}</div>
          {it.hint && <div style={{ fontSize: 12.5, color: "#94a3b8" }}>{it.hint}</div>}
        </div>
      ))}
    </div>
  );
}

function EmptyRow({ colSpan, title, hint }) {
  return (
    <tr>
      <td colSpan={colSpan} style={{ ...td, textAlign: "center", padding: "28px 10px" }}>
        <div style={{ fontWeight: 600, color: "#334155" }}>{title}</div>
        {hint && <div style={{ fontSize: 13, color: "#64748b" }}>{hint}</div>}
      </td>
    </tr>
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

export default function ExtrasPage() {
  const toast = useToast();
  const { user } = useAuth();
  // Mọi tài khoản đã duyệt đều được sửa dữ liệu (ProtectedRoute chỉ cho tài khoản đã duyệt vào trang này).
  const canEdit = user?.status === "APPROVED";

  const { tab } = useParams(); // "vehicles" | "parking" | "utilities", chọn từ sidebar
  const [households, setHouseholds] = useState([]);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  const showError = (e) => {
    const msg = e?.response?.data?.message || e?.response?.data?.error || e.message || "Có lỗi xảy ra";
    toast.error(typeof msg === "string" ? msg : JSON.stringify(msg));
  };
  const showMsg = (m) => {
    toast.success(m);
  };

  useEffect(() => {
    householdApi.list().then(setHouseholds).catch(showError);
  }, []);

  useEffect(() => {
    setError("");
    setMessage("");
  }, [tab]);

  if (!TAB_TITLES[tab]) return <Navigate to="/extras/vehicles" replace />;

  return (
    <div>
      <PageHeader title={TAB_TITLES[tab]} subtitle={TAB_SUBTITLES[tab]} />


      {tab === "vehicles" && (
        <VehiclesTab households={households} canEdit={canEdit} showError={showError} showMsg={showMsg} />
      )}
      {tab === "parking" && <ParkingTab canEdit={canEdit} showError={showError} showMsg={showMsg} />}
      {tab === "utilities" && (
        <UtilitiesTab canEdit={canEdit} showError={showError} showMsg={showMsg} />
      )}
    </div>
  );
}

// ---------------------------------------------------------------- Xe
const emptyVehicle = { householdId: "", vehicleType: "MOTORBIKE", licensePlate: "" };

function VehiclesTab({ households, canEdit, showError, showMsg }) {
  const confirm = useConfirm();
  const [vehicles, setVehicles] = useState([]);
  const [filter, setFilter] = useState({ keyword: "", vehicleType: "" });
  const [form, setForm] = useState(emptyVehicle);
  const [editing, setEditing] = useState(null);
  const [loading, setLoading] = useState(true);
  const shown = vehicles.filter((v) => matches(filter.keyword, v.roomCode, v.headOfHousehold, v.licensePlate));
  const pager = usePagination(shown);

  const load = useCallback(async (f) => {
    setLoading(true);
    try {
      setVehicles(await vehicleApi.list({ vehicleType: f.vehicleType || undefined }));
    } catch (e) {
      showError(e);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load(filter);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const submit = async (e) => {
    e.preventDefault();
    try {
      const payload = { householdId: Number(form.householdId), vehicleType: form.vehicleType, licensePlate: form.licensePlate };
      if (editing) {
        await vehicleApi.update(editing.id, payload);
        showMsg("Đã cập nhật phương tiện");
      } else {
        await vehicleApi.create(payload);
        showMsg("Đã đăng ký phương tiện");
      }
      setForm(emptyVehicle);
      setEditing(null);
      load(filter);
    } catch (err) {
      showError(err);
    }
  };

  const edit = (v) => {
    setEditing(v);
    setForm({ householdId: String(v.householdId), vehicleType: v.vehicleType, licensePlate: v.licensePlate });
  };

  const remove = async (v) => {
    if (!await confirm({ title: "Xóa phương tiện", message: `Bạn có chắc muốn xóa xe ${v.licensePlate}?`, danger: true })) return;
    try {
      await vehicleApi.remove(v.id);
      showMsg("Đã xóa phương tiện");
      load(filter);
    } catch (err) {
      showError(err);
    }
  };

  const motorbikes = vehicles.filter((v) => v.vehicleType === "MOTORBIKE").length;
  const cars = vehicles.length - motorbikes;
  const monthly = vehicles.reduce((sum, v) => sum + Number(v.monthlyFee || 0), 0);

  return (
    <>
      <StatStrip items={[
        { label: "Phương tiện trong danh sách", value: vehicles.length, hint: `${motorbikes} xe máy, ${cars} ô tô` },
        { label: "Số hộ có xe", value: new Set(vehicles.map((v) => v.householdId)).size },
        { label: "Phí gửi xe mỗi tháng", value: money(monthly) },
      ]} />
      {canEdit && (
        <form style={box} onSubmit={submit}>
          <h3 style={{ marginTop: 0 }}>{editing ? "Sửa phương tiện" : "Đăng ký phương tiện"}</h3>
          <FormRow>
            <Field label="Hộ gia đình *">
              <select style={input} required value={form.householdId} onChange={(e) => setForm({ ...form, householdId: e.target.value })}>
                <option value="">-- Chọn hộ --</option>
                {households.map((h) => (
                  <option key={h.id} value={h.id}>
                    {h.roomCode} – {h.headOfHousehold}
                  </option>
                ))}
              </select>
            </Field>
            <Field label="Loại xe *">
              <select style={input} value={form.vehicleType} onChange={(e) => setForm({ ...form, vehicleType: e.target.value })}>
                <option value="MOTORBIKE">Xe máy (70.000 đ/tháng)</option>
                <option value="CAR">Ô tô (1.200.000 đ/tháng)</option>
              </select>
            </Field>
            <Field label="Biển số *">
              <input style={input} required maxLength={20} value={form.licensePlate}
                onChange={(e) => setForm({ ...form, licensePlate: e.target.value })} placeholder="29A1-123.45" />
            </Field>
          </FormRow>
          <button type="submit" style={btnPrimary}>{editing ? "Lưu" : "Đăng ký"}</button>
          {editing && (
            <button type="button" style={btn} onClick={() => { setEditing(null); setForm(emptyVehicle); }}>Hủy</button>
          )}
        </form>
      )}

      <div style={box}>
        <div style={{ display: "flex", gap: 8, marginBottom: 12, alignItems: "center", flexWrap: "wrap" }}>
          <SearchInput style={{ width: 300, marginBottom: 0 }} placeholder="Tìm theo phòng, tên chủ hộ hoặc biển số..."
            value={filter.keyword} onChange={(v) => { setFilter({ ...filter, keyword: v }); pager.setPage(1); }} />
          <select style={{ ...input, width: 160 }} value={filter.vehicleType}
            onChange={(e) => { const f = { ...filter, vehicleType: e.target.value }; setFilter(f); load(f); }}>
            <option value="">Mọi loại xe</option>
            <option value="MOTORBIKE">Xe máy</option>
            <option value="CAR">Ô tô</option>
          </select>
          {filter.keyword.trim() && <span style={{ color: "#64748b", fontSize: 13 }}>{countLabel(shown.length, vehicles.length, filter.keyword)} xe</span>}
          <button style={btn} onClick={() =>
            downloadCsv("phuong-tien.csv", ["Phòng", "Chủ hộ", "Loại xe", "Biển số", "Phí/tháng"],
              shown.map((v) => [v.roomCode, v.headOfHousehold, VEHICLE_LABELS[v.vehicleType] || v.vehicleType, v.licensePlate, v.monthlyFee]))}>
            Xuất CSV
          </button>
        </div>
        <table style={table}>
          <thead>
            <tr>
              <th style={th}>Phòng</th><th style={th}>Chủ hộ</th><th style={th}>Loại xe</th><th style={th}>Biển số</th>
              <th style={{ ...th, ...right }}>Phí/tháng</th>{canEdit && <th style={th}></th>}
            </tr>
          </thead>
          <tbody>
            {loading && vehicles.length === 0 && <SkeletonRows cols={canEdit ? 6 : 5} />}
            {!loading && vehicles.length > 0 && shown.length === 0 && (
              <EmptyRow colSpan={6} title="Không tìm thấy xe phù hợp" hint="Thử tìm theo mã phòng, tên chủ hộ hoặc biển số khác." />
            )}
            {!loading && vehicles.length === 0 && (
              <EmptyRow colSpan={6} title="Chưa có phương tiện nào"
                hint={canEdit ? "Đăng ký xe đầu tiên bằng biểu mẫu phía trên." : "Ban quản lý chưa đăng ký xe nào."} />
            )}
            {pager.items.map((v) => (
              <tr key={v.id}>
                <td style={td}>{v.roomCode}</td>
                <td style={td}>{v.headOfHousehold}</td>
                <td style={td}><Badge tone={v.vehicleType === "CAR" ? "car" : "bike"}>{VEHICLE_LABELS[v.vehicleType] || v.vehicleType}</Badge></td>
                <td style={td}>{v.licensePlate}</td>
                <td style={{ ...td, ...right }}>{money(v.monthlyFee)}</td>
                {canEdit && (
                  <td style={td}>
                    <button style={btn} onClick={() => edit(v)}>Sửa</button>
                    <button style={btnDanger} onClick={() => remove(v)}>Xóa</button>
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
        <Pagination pager={pager} />
      </div>
    </>
  );
}

// ---------------------------------------------------------------- Phí gửi xe
function ParkingTab({ canEdit, showError, showMsg }) {
  const confirm = useConfirm();
  const [preview, setPreview] = useState({ rows: [], total: 0 });
  const [loading, setLoading] = useState(true);
  const [query, setQuery] = useState("");
  const shownRows = preview.rows.filter((r) => matches(query, r.roomCode, r.headOfHousehold));
  const shownTotal = shownRows.reduce((sum, r) => sum + Number(r.amount || 0), 0);
  const pager = usePagination(shownRows);
  const [cycle, setCycle] = useState(thisMonth());
  const [dueDate, setDueDate] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setPreview(await parkingApi.preview());
    } catch (e) {
      showError(e);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const generate = async () => {
    if (!await confirm({ title: "Tạo phí gửi xe", message: `Tạo phí gửi xe tháng ${cycle} cho các hộ đã đăng ký xe?`, confirmLabel: "Tạo" })) return;
    try {
      const r = await parkingApi.generate({ billingCycle: cycle, dueDate: dueDate || null });
      let text = `Đã tạo ${r.created} hộ, cập nhật ${r.updated}, giữ nguyên ${r.unchanged}.`;
      if (r.removed > 0) text += ` Xóa ${r.removed} hộ không còn xe.`;
      if (r.skippedHasPayments > 0) text += ` ${r.skippedHasPayments} hộ đã có thanh toán nên không đổi số tiền.`;
      showMsg(`${text} Vào mục Khoản thu & Thu phí để thu tiền.`);
    } catch (e) {
      showError(e);
    }
  };

  const sum = (key) => preview.rows.reduce((n, r) => n + Number(r[key] || 0), 0);

  const removeMonth = async () => {
    if (!await confirm({ title: "Xóa phí gửi xe tháng này", message: `Xóa phí gửi xe ${cycle} của tất cả các hộ?\nChỉ xóa được khi chưa hộ nào nộp tiền.`, confirmLabel: "Xóa phí gửi xe", danger: true })) return;
    try {
      const r = await parkingApi.remove({ billingCycle: cycle });
      showMsg(`Đã xóa "${r.feeItemName}" (${r.removedCollections} hộ).`);
    } catch (e) {
      showError(e);
    }
  };

  return (
    <>
      <StatStrip items={[
        { label: "Hộ có đăng ký xe", value: preview.rows.length },
        { label: "Xe máy", value: sum("motorbikes") },
        { label: "Ô tô", value: sum("cars") },
        { label: "Tổng phí mỗi tháng", value: money(preview.total) },
      ]} />
      {canEdit && (
        <div style={box}>
          <h3 style={{ marginTop: 0 }}>Sinh phí gửi xe theo tháng</h3>
          <FormRow>
            <Field label="Tháng *">
              <input style={input} type="month" value={cycle} onChange={(e) => setCycle(e.target.value)} />
            </Field>
            <Field label="Hạn nộp (không bắt buộc)">
              <input style={input} type="date" value={dueDate} onChange={(e) => setDueDate(e.target.value)} />
            </Field>
          </FormRow>
          <button style={btnPrimary} disabled={!cycle} onClick={generate}>Sinh phí gửi xe</button>
          <button style={btnDanger} disabled={!cycle} onClick={removeMonth}>Xóa phí gửi xe tháng này</button>
          <span style={{ color: "#64748b", fontSize: 13 }}>
            Chạy lại an toàn: hộ chưa nộp được cập nhật theo số xe mới, hộ đã nộp tiền giữ nguyên.
          </span>
        </div>
      )}

      <div style={box}>
        <h3 style={{ marginTop: 0 }}>Số tiền mỗi hộ phải đóng theo xe đã đăng ký ({countLabel(shownRows.length, preview.rows.length, query)} hộ)</h3>
        <SearchInput value={query} onChange={(v) => { setQuery(v); pager.setPage(1); }} placeholder="Tìm theo phòng hoặc tên chủ hộ..." />
        <table style={table}>
          <thead>
            <tr>
              <th style={th}>Phòng</th><th style={th}>Chủ hộ</th>
              <th style={{ ...th, ...right }}>Xe máy</th><th style={{ ...th, ...right }}>Ô tô</th>
              <th style={{ ...th, ...right }}>Phí/tháng</th>
            </tr>
          </thead>
          <tbody>
            {loading && preview.rows.length === 0 && <SkeletonRows cols={5} />}
            {!loading && preview.rows.length === 0 && (
              <EmptyRow colSpan={5} title="Chưa có hộ nào đăng ký xe" hint="Vào mục Phương tiện để đăng ký xe cho hộ." />
            )}
            {!loading && preview.rows.length > 0 && shownRows.length === 0 && (
              <EmptyRow colSpan={5} title="Không tìm thấy hộ phù hợp" hint="Thử tìm theo mã phòng hoặc tên chủ hộ khác." />
            )}
            {pager.items.map((r) => (
              <tr key={r.householdId}>
                <td style={td}>{r.roomCode}</td>
                <td style={td}>{r.headOfHousehold}</td>
                <td style={{ ...td, ...right }}>{r.motorbikes}</td>
                <td style={{ ...td, ...right }}>{r.cars}</td>
                <td style={{ ...td, ...right }}>{money(r.amount)}</td>
              </tr>
            ))}
          </tbody>
          {shownRows.length > 0 && (
            <tfoot>
              <tr>
                <td style={{ ...td, fontWeight: 600 }} colSpan={4}>{query.trim() ? "Tổng các hộ đang lọc" : "Tổng"}</td>
                <td style={{ ...td, ...right, fontWeight: 600 }}>{money(query.trim() ? shownTotal : preview.total)}</td>
              </tr>
            </tfoot>
          )}
        </table>
        <Pagination pager={pager} />
      </div>
    </>
  );
}

// ---------------------------------------------------------------- Điện / nước / internet
// ---------------------------------------------------------------------------------------------
// Điện / nước: tính theo chỉ số công tơ với giá bậc thang. Internet: nhập số tiền.
// ---------------------------------------------------------------------------------------------

const unitLabel = (u) => (u === "m3" ? "m³" : u);
const num = (v) => (v === "" || v == null ? null : Number(v));
const fmtQty = (v) => Number(v).toLocaleString("vi-VN", { maximumFractionDigits: 2 });
const linkBtn = { border: "none", background: "none", padding: 0, cursor: "pointer", color: "#1d4ed8", font: "inherit", fontWeight: 600, textDecoration: "underline dotted", textUnderlineOffset: 3 };

// Phần chú thích dưới bảng giá để ở đây (không lưu DB) để viết tiếng Việt có dấu.
const TARIFF_NOTES = {
  ELECTRICITY: "Biểu giá điện sinh hoạt 5 bậc theo Quyết định 2892/QĐ-BCT, hiệu lực từ 01/11/2026. VAT 8% áp dụng đến hết 31/12/2026, cần cập nhật khi thuế suất thay đổi.",
  WATER: "Đây là biểu giá nước mẫu. Hãy cập nhật theo thông báo của đơn vị cấp nước tại địa phương.",
};

// Cách tính giống server (TieredPricing.java): mỗi bậc chỉ tính phần nằm trong bậc, sau đó cộng VAT và
// phí môi trường. Ở đây chỉ để ước tính khi đang nhập; số tiền lưu lại luôn do server tính.
function priceBill(tariff, consumption) {
  let base = 0;
  const lines = [];
  [...tariff.tiers].sort((a, b) => Number(a.fromQty) - Number(b.fromQty)).forEach((t) => {
    const upper = t.toQty == null ? consumption : Math.min(consumption, Number(t.toQty));
    const qty = Math.round((upper - Number(t.fromQty)) * 100) / 100;
    if (qty > 0) {
      const amount = Math.round(qty * Number(t.unitPrice));
      lines.push({ tierNo: t.tierNo, qty, unitPrice: Number(t.unitPrice), amount });
      base += amount;
    }
  });
  const vat = Math.round((base * Number(tariff.vatPercent)) / 100);
  const env = Math.round((base * Number(tariff.envFeePercent)) / 100);
  return { lines, base, vat, env, total: base + vat + env };
}

function TariffPanel({ type, tariff, canEdit, onSaved, showError, showMsg }) {
  const confirm = useConfirm();
  const [editing, setEditing] = useState(false);
  const [form, setForm] = useState(null);
  const [saving, setSaving] = useState(false);
  const unit = unitLabel(tariff.unit);
  const range = (t) => {
    const from = Number(t.fromQty);
    if (t.toQty == null) return `Trên ${fmtQty(from)} ${unit}`;
    return from === 0 ? `0 – ${fmtQty(t.toQty)} ${unit}` : `${fmtQty(from + 1)} – ${fmtQty(t.toQty)} ${unit}`;
  };
  const note = tariff.note || TARIFF_NOTES[type];

  const startEdit = () => {
    setForm({
      vatPercent: String(Number(tariff.vatPercent)),
      envFeePercent: String(Number(tariff.envFeePercent)),
      note: tariff.note || "",
      tiers: tariff.tiers.map((t) => ({ toQty: t.toQty == null ? "" : String(Number(t.toQty)), unitPrice: String(Number(t.unitPrice)) })),
    });
    setEditing(true);
  };

  // Mỗi bậc bắt đầu ở chỗ bậc trước kết thúc, nên chỉ cần nhập "đến" và đơn giá.
  const fromOf = (i) => (i === 0 ? 0 : num(form.tiers[i - 1].toQty));
  const setTier = (i, field, value) =>
    setForm({ ...form, tiers: form.tiers.map((t, j) => (j === i ? { ...t, [field]: value } : t)) });
  const addTier = () => {
    const tiers = [...form.tiers];
    const lastFrom = fromOf(tiers.length - 1) ?? 0;
    // bậc cuối cũ được thêm mức trên, bậc mới thành "trở lên"
    tiers[tiers.length - 1] = { ...tiers[tiers.length - 1], toQty: tiers[tiers.length - 1].toQty || String(lastFrom + 100) };
    tiers.push({ toQty: "", unitPrice: "" });
    setForm({ ...form, tiers });
  };
  const removeTier = (i) => {
    const tiers = form.tiers.filter((_, j) => j !== i);
    tiers[tiers.length - 1] = { ...tiers[tiers.length - 1], toQty: "" };
    setForm({ ...form, tiers });
  };

  const save = async () => {
    const problems = [];
    const tiers = form.tiers.map((t, i) => {
      const last = i === form.tiers.length - 1;
      const from = fromOf(i);
      const to = last ? null : num(t.toQty);
      const price = num(t.unitPrice);
      if (!last && (to == null || from == null || to <= from)) problems.push(`Bậc ${i + 1}: "đến" phải lớn hơn ${fmtQty(from ?? 0)}`);
      if (price == null || price < 0) problems.push(`Bậc ${i + 1}: nhập đơn giá`);
      return { fromQty: from, toQty: to, unitPrice: price };
    });
    const vat = num(form.vatPercent);
    const env = num(form.envFeePercent);
    if (vat == null || vat < 0 || vat > 100) problems.push("VAT phải từ 0 đến 100%");
    if (env == null || env < 0 || env > 100) problems.push("Phí môi trường phải từ 0 đến 100%");
    if (problems.length) {
      showError({ message: problems.join("; ") });
      return;
    }
    const ok = await confirm({
      title: "Lưu biểu giá mới?",
      message: "Các hóa đơn đã lưu giữ nguyên số tiền. Biểu giá mới áp dụng từ lần lưu chỉ số tiếp theo (kể cả khi lưu lại tháng chưa thu tiền).",
      confirmLabel: "Lưu biểu giá",
    });
    if (!ok) return;
    setSaving(true);
    try {
      const updated = await utilityApi.updateTariff({
        utilityType: type, vatPercent: vat, envFeePercent: env, note: form.note.trim() || null, tiers,
      });
      showMsg("Đã cập nhật biểu giá");
      setEditing(false);
      onSaved(updated);
    } catch (e) {
      showError(e);
    } finally {
      setSaving(false);
    }
  };

  return (
    <details style={{ margin: "4px 0 14px" }} open={editing || undefined}>
      <summary style={{ cursor: "pointer", fontWeight: 600 }}>
        Biểu giá đang áp dụng ({tariff.tiers.length} bậc, VAT {Number(tariff.vatPercent)}%
        {Number(tariff.envFeePercent) > 0 ? `, phí bảo vệ môi trường ${Number(tariff.envFeePercent)}%` : ""})
      </summary>

      {!editing && (
        <>
          <table style={{ ...table, marginTop: 8, maxWidth: 520 }}>
            <thead>
              <tr><th style={th}>Bậc</th><th style={th}>Mức sử dụng</th><th style={{ ...th, ...right }}>Đơn giá (chưa VAT)</th></tr>
            </thead>
            <tbody>
              {tariff.tiers.map((t) => (
                <tr key={t.tierNo}>
                  <td style={td}>{t.tierNo}</td>
                  <td style={td}>{range(t)}</td>
                  <td style={{ ...td, ...right }}>{money(t.unitPrice)}/{unit}</td>
                </tr>
              ))}
            </tbody>
          </table>
          {note && <div style={{ marginTop: 8, fontSize: 13, color: "#64748b" }}>{note}</div>}
          {canEdit && <button style={{ ...btn, marginTop: 10 }} onClick={startEdit}>Sửa biểu giá</button>}
        </>
      )}

      {editing && form && (
        <div style={{ ...box, marginTop: 10, maxWidth: 640 }}>
          <table style={{ ...table, marginBottom: 10 }}>
            <thead>
              <tr>
                <th style={th}>Bậc</th><th style={th}>Từ ({unit})</th><th style={th}>Đến ({unit})</th>
                <th style={th}>Đơn giá (đ/{unit}, chưa VAT)</th><th style={th}></th>
              </tr>
            </thead>
            <tbody>
              {form.tiers.map((t, i) => {
                const last = i === form.tiers.length - 1;
                return (
                  <tr key={i}>
                    <td style={td}>{i + 1}</td>
                    <td style={{ ...td, color: "#64748b" }}>{fromOf(i) == null ? "—" : fmtQty(fromOf(i))}</td>
                    <td style={{ ...td, width: 140 }}>
                      {last
                        ? <span style={{ color: "#64748b" }}>trở lên</span>
                        : <input style={input} type="number" min="0" step="any" aria-label={`Bậc ${i + 1} đến`}
                            value={t.toQty} onChange={(e) => setTier(i, "toQty", e.target.value)} />}
                    </td>
                    <td style={{ ...td, width: 170 }}>
                      <input style={input} type="number" min="0" step="any" aria-label={`Bậc ${i + 1} đơn giá`}
                        value={t.unitPrice} onChange={(e) => setTier(i, "unitPrice", e.target.value)} />
                    </td>
                    <td style={{ ...td, textAlign: "right" }}>
                      {form.tiers.length > 1 && (
                        <button type="button" style={{ ...btnDanger, marginRight: 0 }} onClick={() => removeTier(i)}>Xóa</button>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
          <button type="button" style={btn} onClick={addTier}>+ Thêm bậc</button>
          <FormRow>
            <Field label="VAT (%)">
              <input style={input} type="number" min="0" max="100" step="any" value={form.vatPercent}
                onChange={(e) => setForm({ ...form, vatPercent: e.target.value })} />
            </Field>
            <Field label="Phí bảo vệ môi trường (%)">
              <input style={input} type="number" min="0" max="100" step="any" value={form.envFeePercent}
                onChange={(e) => setForm({ ...form, envFeePercent: e.target.value })} />
            </Field>
          </FormRow>
          <Field label="Ghi chú (căn cứ, ngày hiệu lực)">
            <input style={input} maxLength={255} value={form.note} onChange={(e) => setForm({ ...form, note: e.target.value })} />
          </Field>
          <div style={{ marginTop: 14 }}>
            <button style={btnPrimary} disabled={saving} onClick={save}>{saving ? "Đang lưu..." : "Lưu biểu giá"}</button>
            <button style={btn} disabled={saving} onClick={() => setEditing(false)}>Hủy</button>
          </div>
        </div>
      )}
    </details>
  );
}

function MeterSheet({ utilityType, cycle, dueDate, canEdit, tariff, version, showError, showMsg, onSaved, children }) {
  const [rows, setRows] = useState([]);
  const [inputs, setInputs] = useState({}); // householdId -> { previous, current } đang nhập
  const [open, setOpen] = useState({}); // householdId -> đang mở chi tiết cách tính
  const [loading, setLoading] = useState(true);
  // Lọc chỉ ẩn bớt dòng; số đã nhập nằm trong inputs nên hộ bị ẩn vẫn được lưu.
  const [query, setQuery] = useState("");
  const shownRows = rows.filter((r) => matches(query, r.roomCode, r.headOfHousehold));
  const unit = unitLabel(tariff.unit);

  const load = useCallback(async () => {
    if (!cycle) return;
    setLoading(true);
    try {
      const data = await utilityApi.meterRows({ utilityType, billingCycle: cycle });
      setRows(data);
      const start = {};
      data.forEach((r) => {
        start[r.householdId] = {
          previous: r.previousIndex != null ? String(Number(r.previousIndex)) : "",
          current: r.currentIndex != null ? String(Number(r.currentIndex)) : "",
        };
      });
      setInputs(start);
      setOpen({});
    } catch (e) {
      showError(e);
    } finally {
      setLoading(false);
    }
  }, [utilityType, cycle, version]);

  useEffect(() => {
    load();
  }, [load]);

  const setField = (id, field, value) => setInputs({ ...inputs, [id]: { ...inputs[id], [field]: value } });

  const calc = (r) => {
    const inp = inputs[r.householdId] || { previous: "", current: "" };
    const prev = num(inp.previous);
    const cur = num(inp.current);
    if (cur == null) return { state: "empty" };
    if (prev == null) return { state: "needPrevious" };
    if (cur < prev) return { state: "tooLow", prev };
    const consumption = Math.round((cur - prev) * 100) / 100;
    return { state: "ok", consumption, bill: priceBill(tariff, consumption) };
  };

  const estimated = rows.reduce((n, r) => {
    const c = calc(r);
    return n + (c.state === "ok" ? c.bill.total : 0);
  }, 0);

  const save = async () => {
    const entries = [];
    const problems = [];
    rows.forEach((r) => {
      if (Number(r.amountPaid || 0) > 0 || r.lockedByLaterMonth) return; // chỉ số đã khóa thì không gửi
      const c = calc(r);
      if (c.state === "empty") return;
      if (c.state === "needPrevious") problems.push(`${r.roomCode}: nhập chỉ số cũ`);
      else if (c.state === "tooLow") problems.push(`${r.roomCode}: chỉ số mới nhỏ hơn chỉ số cũ`);
      else {
        entries.push({
          householdId: r.householdId,
          previousIndex: r.previousEditable ? num(inputs[r.householdId].previous) : null,
          currentIndex: num(inputs[r.householdId].current),
        });
      }
    });
    if (problems.length > 0) {
      showError({ message: problems.join("; ") });
      return;
    }
    if (entries.length === 0) {
      showError({ message: "Nhập chỉ số mới cho ít nhất một hộ" });
      return;
    }
    try {
      const r = await utilityApi.saveMeter({ utilityType, billingCycle: cycle, dueDate: dueDate || null, entries });
      showMsg(`Đã lưu chỉ số: tạo ${r.created}, cập nhật ${r.updated}, giữ nguyên ${r.unchanged}. Vào mục Khoản thu & Thu phí để thu tiền.`);
      await onSaved(r.warnings || []);
    } catch (e) {
      showError(e);
    }
  };

  return (
    <>
      <SearchInput value={query} onChange={setQuery} placeholder="Tìm theo phòng hoặc tên chủ hộ..." />
      {query.trim() && (
        <div style={{ color: "#64748b", fontSize: 13, margin: "-4px 0 8px" }}>
          Đang hiện {countLabel(shownRows.length, rows.length, query)} hộ. Số đã nhập cho các hộ bị ẩn vẫn được lưu.
        </div>
      )}
      <table style={table}>
        <thead>
          <tr>
            <th style={th}>Phòng</th><th style={th}>Chủ hộ</th>
            <th style={{ ...th, ...right }}>Chỉ số cũ</th>
            <th style={{ ...th, ...right }}>Chỉ số mới</th>
            <th style={{ ...th, ...right }}>Tiêu thụ</th>
            <th style={{ ...th, ...right }}>Thành tiền</th>
            <th style={th}>Trạng thái</th>
          </tr>
        </thead>
        <tbody>
          {loading && rows.length === 0 && <SkeletonRows cols={7} />}
          {!loading && rows.length === 0 && <EmptyRow colSpan={7} title="Chưa có hộ nào" hint="Thêm hộ gia đình ở mục Cư dân & Căn hộ." />}
          {!loading && rows.length > 0 && shownRows.length === 0 && <EmptyRow colSpan={7} title="Không tìm thấy hộ phù hợp" hint="Thử tìm theo mã phòng hoặc tên chủ hộ khác." />}
          {shownRows.map((r) => {
            // Khóa khi đã thu tiền, hoặc khi tháng sau đã tính tiếp từ chỉ số này.
            const locked = Number(r.amountPaid || 0) > 0 || r.lockedByLaterMonth;
            const inp = inputs[r.householdId] || { previous: "", current: "" };
            const c = calc(r);
            const editable = canEdit && !locked;
            return (
              <React.Fragment key={r.householdId}>
                <tr>
                  <td style={td}>{r.roomCode}</td>
                  <td style={td}>{r.headOfHousehold}</td>
                  <td style={{ ...td, ...right, width: 150 }}>
                    {r.previousEditable && editable ? (
                      <input style={{ ...input, textAlign: "right" }} type="number" min="0" step="any" placeholder="Chỉ số đầu kỳ"
                        value={inp.previous} onChange={(e) => setField(r.householdId, "previous", e.target.value)} />
                    ) : (
                      <span style={{ color: "#64748b" }}>{inp.previous === "" ? "—" : fmtQty(inp.previous)}</span>
                    )}
                  </td>
                  <td style={{ ...td, width: 150 }}>
                    <input style={{ ...input, textAlign: "right", ...(c.state === "tooLow" ? { borderColor: "#dc2626" } : {}) }}
                      type="number" min="0" step="any" disabled={!editable} value={inp.current}
                      onChange={(e) => setField(r.householdId, "current", e.target.value)} />
                    {c.state === "tooLow" && <div style={{ color: "#b91c1c", fontSize: 12, textAlign: "right" }}>Nhỏ hơn chỉ số cũ</div>}
                  </td>
                  <td style={{ ...td, ...right }}>{c.state === "ok" ? `${fmtQty(c.consumption)} ${unit}` : "—"}</td>
                  <td style={{ ...td, ...right }}>
                    {c.state === "ok" ? (
                      <button type="button" style={linkBtn} title="Xem chi tiết cách tính"
                        onClick={() => setOpen({ ...open, [r.householdId]: !open[r.householdId] })}>
                        {money(c.bill.total)}
                      </button>
                    ) : "—"}
                  </td>
                  <td style={td}>
                    {r.status
                      ? <Badge tone={r.status.toLowerCase()}>{STATUS_LABELS[r.status] || r.status}</Badge>
                      : <Badge tone="none">Chưa có khoản thu</Badge>}
                    {r.lockedByLaterMonth && (
                      <div style={{ fontSize: 12, color: "#64748b", marginTop: 2 }}>Đã khóa: tháng sau đã nhập chỉ số</div>
                    )}
                  </td>
                </tr>
                {open[r.householdId] && c.state === "ok" && (
                  <tr>
                    <td colSpan={7} style={{ ...td, background: "#f8fafc", fontSize: 13 }}>
                      {c.bill.lines.map((l) => (
                        <div key={l.tierNo} style={{ display: "flex", justifyContent: "space-between", maxWidth: 460 }}>
                          <span>Bậc {l.tierNo}: {fmtQty(l.qty)} {unit} × {money(l.unitPrice)}</span>
                          <span>{money(l.amount)}</span>
                        </div>
                      ))}
                      <div style={{ display: "flex", justifyContent: "space-between", maxWidth: 460, borderTop: "1px solid #e2e8f0", marginTop: 4, paddingTop: 4 }}>
                        <span>Cộng {UTILITY_LABELS[utilityType].toLowerCase()}</span><span>{money(c.bill.base)}</span>
                      </div>
                      {Number(tariff.vatPercent) > 0 && (
                        <div style={{ display: "flex", justifyContent: "space-between", maxWidth: 460 }}>
                          <span>VAT {Number(tariff.vatPercent)}%</span><span>{money(c.bill.vat)}</span>
                        </div>
                      )}
                      {Number(tariff.envFeePercent) > 0 && (
                        <div style={{ display: "flex", justifyContent: "space-between", maxWidth: 460 }}>
                          <span>Phí bảo vệ môi trường {Number(tariff.envFeePercent)}%</span><span>{money(c.bill.env)}</span>
                        </div>
                      )}
                      <div style={{ display: "flex", justifyContent: "space-between", maxWidth: 460, fontWeight: 600 }}>
                        <span>Tổng phải nộp</span><span>{money(c.bill.total)}</span>
                      </div>
                    </td>
                  </tr>
                )}
              </React.Fragment>
            );
          })}
        </tbody>
        {rows.length > 0 && (
          <tfoot>
            <tr>
              <td style={{ ...td, fontWeight: 600 }} colSpan={5}>Tổng ước tính các hộ đã nhập chỉ số</td>
              <td style={{ ...td, ...right, fontWeight: 600 }}>{money(estimated)}</td>
              <td style={td} />
            </tr>
          </tfoot>
        )}
      </table>

      {canEdit && (
        <div style={{ marginTop: 12 }}>
          <button style={btnPrimary} onClick={save}>Lưu chỉ số</button>
          {children}
          <span style={{ color: "#64748b", fontSize: 13 }}>
            Chỉ số cũ lấy từ tháng trước; hộ nhập lần đầu cần nhập chỉ số đầu kỳ. Ô chỉ số mới để trống = giữ nguyên.
          </span>
        </div>
      )}
    </>
  );
}

function UtilitiesTab({ canEdit, showError, showMsg }) {
  const confirm = useConfirm();
  const [utilityType, setUtilityType] = useState("ELECTRICITY");
  const [cycle, setCycle] = useState(thisMonth());
  const [dueDate, setDueDate] = useState("");
  const [rows, setRows] = useState([]);
  const [amounts, setAmounts] = useState({}); // chỉ cho internet: householdId -> nội dung ô nhập
  const [query, setQuery] = useState(""); // tìm nhanh trong bảng internet; số đã nhập của hộ bị ẩn vẫn được lưu
  const shownRows = rows.filter((r) => matches(query, r.roomCode, r.headOfHousehold));
  const [bulk, setBulk] = useState("");
  const [warnings, setWarnings] = useState([]);
  const [tariff, setTariff] = useState(null);
  const [version, setVersion] = useState(0); // tăng lên để bảng chỉ số tải lại
  const [loading, setLoading] = useState(true);
  const metered = utilityType !== "INTERNET";

  const load = useCallback(async () => {
    if (!cycle) return;
    setLoading(true);
    try {
      const data = await utilityApi.list({ utilityType, billingCycle: cycle });
      setRows(data);
      const start = {};
      data.forEach((r) => {
        start[r.householdId] = r.amountDue != null ? String(Number(r.amountDue)) : "";
      });
      setAmounts(start);
      setWarnings([]);
    } catch (e) {
      showError(e);
    } finally {
      setLoading(false);
    }
  }, [utilityType, cycle]);

  useEffect(() => {
    load();
  }, [load]);

  useEffect(() => {
    setTariff(null);
    if (!metered) return undefined;
    let alive = true;
    utilityApi.tariff({ utilityType }).then((t) => alive && setTariff(t)).catch((e) => alive && showError(e));
    return () => { alive = false; };
  }, [utilityType]);

  const save = async () => {
    // Ô có số tiền thì lưu; ô để trống của hộ đã có khoản tháng này thì gửi lên để xóa khoản đó.
    const entries = rows
      .filter((r) => Number(amounts[r.householdId]) > 0 || r.collectionId != null)
      .map((r) => {
        const amount = Number(amounts[r.householdId]);
        return { householdId: r.householdId, amount: amount > 0 ? amount : null };
      });
    if (entries.length === 0) {
      showError({ message: "Nhập số tiền cho ít nhất một hộ" });
      return;
    }
    try {
      const r = await utilityApi.save({ utilityType, billingCycle: cycle, dueDate: dueDate || null, entries });
      const removedText = r.removed > 0 ? `, xóa ${r.removed}` : "";
      showMsg(`${r.feeItemName}: tạo ${r.created}, cập nhật ${r.updated}${removedText}, giữ nguyên ${r.unchanged}. Vào mục Khoản thu & Thu phí để thu tiền.`);
      await load();
      setWarnings(r.warnings || []);
    } catch (e) {
      showError(e);
    }
  };

  const fillAll = () => {
    const v = Number(bulk);
    if (!(v > 0)) {
      showError({ message: "Nhập mức tiền lớn hơn 0" });
      return;
    }
    const next = { ...amounts };
    rows.forEach((r) => {
      if (Number(r.amountPaid || 0) === 0) next[r.householdId] = String(v);
    });
    setAmounts(next);
  };

  const billed = rows.filter((r) => r.status);
  const due = rows.reduce((n, r) => n + Number(r.amountDue || 0), 0);
  const paid = rows.reduce((n, r) => n + Number(r.amountPaid || 0), 0);

  const removeMonth = async () => {
    const name = `${UTILITY_LABELS[utilityType]} ${cycle}`;
    if (!await confirm({ title: "Xóa khoản thu tháng này", message: `Xóa khoản thu "${name}" của ${billed.length} hộ?\nChỉ xóa được khi chưa hộ nào nộp tiền.`, confirmLabel: "Xóa khoản thu", danger: true })) return;
    try {
      const r = await utilityApi.remove({ utilityType, billingCycle: cycle });
      showMsg(`Đã xóa "${r.feeItemName}" (${r.removedCollections} hộ).`);
      await load();
      setVersion((v) => v + 1);
    } catch (e) {
      showError(e);
    }
  };

  const deleteButton = canEdit && billed.length > 0
    ? <button style={btnDanger} onClick={removeMonth}>Xóa khoản thu tháng này</button>
    : null;

  return (
    <>
    <StatStrip items={[
      { label: "Hộ đã có khoản thu", value: `${billed.length}/${rows.length}` },
      { label: "Tổng phải thu", value: money(due) },
      { label: "Đã thu", value: money(paid) },
      { label: "Còn lại", value: money(due - paid) },
    ]} />
    <div style={box}>
      <h3 style={{ marginTop: 0 }}>
        {metered ? "Nhập chỉ số công tơ, hệ thống tự tính tiền theo bậc thang" : "Nhập số tiền thu hộ theo thông báo của nhà cung cấp"}
      </h3>
      <FormRow>
        <Field label="Loại">
          <select style={input} value={utilityType} onChange={(e) => setUtilityType(e.target.value)}>
            {Object.entries(UTILITY_LABELS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </Field>
        <Field label="Tháng">
          <input style={input} type="month" value={cycle} onChange={(e) => setCycle(e.target.value)} />
        </Field>
        {canEdit && (
          <Field label="Hạn nộp (không bắt buộc)">
            <input style={input} type="date" value={dueDate} onChange={(e) => setDueDate(e.target.value)} />
          </Field>
        )}
      </FormRow>

      {warnings.length > 0 && (
        <div style={{ ...box, background: "#fffbeb", borderColor: "#fde68a", color: "#92400e" }}>
          {warnings.map((w) => <div key={w}>{w}</div>)}
        </div>
      )}

      {metered && tariff && (
        <TariffPanel type={utilityType} tariff={tariff} canEdit={canEdit} showError={showError} showMsg={showMsg}
          onSaved={(t) => { setTariff(t); setVersion((v) => v + 1); }} />
      )}

      {metered && !tariff && (
        <div style={{ color: "#64748b", padding: "12px 0" }}>Chưa tải được biểu giá của loại này.</div>
      )}

      {metered && tariff && (
        <MeterSheet utilityType={utilityType} cycle={cycle} dueDate={dueDate} canEdit={canEdit} tariff={tariff}
          version={version} showError={showError} showMsg={showMsg}
          onSaved={async (w) => { await load(); setWarnings(w); setVersion((v) => v + 1); }}>
          {deleteButton}
        </MeterSheet>
      )}

      {!metered && (
        <>
          {canEdit && (
            <div style={{ display: "flex", gap: 8, alignItems: "center", marginBottom: 12, flexWrap: "wrap" }}>
              <input style={{ ...input, width: 290 }} type="number" min="0" step="1000" placeholder="Cước gói chung, ví dụ 220000"
                value={bulk} onChange={(e) => setBulk(e.target.value)} />
              <button style={btn} onClick={fillAll}>Điền cho mọi hộ chưa nộp</button>
            </div>
          )}
          <SearchInput value={query} onChange={setQuery} placeholder="Tìm theo phòng hoặc tên chủ hộ..." />
          {query.trim() && (
            <div style={{ color: "#64748b", fontSize: 13, margin: "-4px 0 8px" }}>
              Đang hiện {countLabel(shownRows.length, rows.length, query)} hộ. Số đã nhập cho các hộ bị ẩn vẫn được lưu.
            </div>
          )}
          <table style={table}>
            <thead>
              <tr>
                <th style={th}>Phòng</th><th style={th}>Chủ hộ</th>
                <th style={{ ...th, ...right }}>Số tiền (đ)</th><th style={th}>Trạng thái</th>
              </tr>
            </thead>
            <tbody>
              {loading && rows.length === 0 && <SkeletonRows cols={4} />}
              {!loading && rows.length === 0 && <EmptyRow colSpan={4} title="Chưa có hộ nào" hint="Thêm hộ gia đình ở mục Cư dân & Căn hộ." />}
              {!loading && rows.length > 0 && shownRows.length === 0 && <EmptyRow colSpan={4} title="Không tìm thấy hộ phù hợp" hint="Thử tìm theo mã phòng hoặc tên chủ hộ khác." />}
              {shownRows.map((r) => {
                const locked = Number(r.amountPaid || 0) > 0; // đã thu tiền nên không đổi được số tiền
                return (
                  <tr key={r.householdId}>
                    <td style={td}>{r.roomCode}</td>
                    <td style={td}>{r.headOfHousehold}</td>
                    <td style={{ ...td, width: 200 }}>
                      <input style={{ ...input, textAlign: "right" }} type="number" min="0" step="1000"
                        disabled={!canEdit || locked} value={amounts[r.householdId] ?? ""}
                        onChange={(e) => setAmounts({ ...amounts, [r.householdId]: e.target.value })} />
                    </td>
                    <td style={td}>
                      {r.status
                        ? <Badge tone={r.status.toLowerCase()}>{STATUS_LABELS[r.status] || r.status}</Badge>
                        : <Badge tone="none">Chưa có khoản thu</Badge>}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>

          {canEdit && (
            <div style={{ marginTop: 12 }}>
              <button style={btnPrimary} onClick={save}>Lưu số tiền</button>
              {deleteButton}
              <span style={{ color: "#64748b", fontSize: 13 }}>Ô để trống = hộ không có khoản này trong tháng.</span>
            </div>
          )}
        </>
      )}
    </div>
    </>
  );
}
