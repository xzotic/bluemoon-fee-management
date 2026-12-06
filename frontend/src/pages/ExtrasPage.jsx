import React, { useCallback, useEffect, useState } from "react";
import { householdApi } from "../api/residentApi";
import { parkingApi, utilityApi, vehicleApi } from "../api/extrasApi";
import { useAuth } from "../auth/AuthContext";
import { downloadCsv } from "../utils/csv";

const VEHICLE_LABELS = { MOTORBIKE: "Xe máy", CAR: "Ô tô" };
const UTILITY_LABELS = { ELECTRICITY: "Tiền điện", WATER: "Tiền nước", INTERNET: "Internet" };
const STATUS_LABELS = { UNPAID: "Chưa nộp", PARTIAL: "Nộp một phần", PAID: "Đã nộp" };
const STATUS_COLORS = { UNPAID: "#b91c1c", PARTIAL: "#b45309", PAID: "#15803d" };

const money = (v) => `${Number(v || 0).toLocaleString("vi-VN")} đ`;
const thisMonth = () => new Date().toISOString().slice(0, 7); // "2026-12", the cycle format of the API

const box = { border: "1px solid #e2e8f0", borderRadius: 8, padding: 16, marginBottom: 16, background: "#fff" };
const btn = { padding: "6px 12px", borderRadius: 6, border: "1px solid #cbd5e1", background: "#f8fafc", cursor: "pointer", marginRight: 6 };
const btnPrimary = { ...btn, background: "#1d4ed8", color: "#fff", borderColor: "#1d4ed8" };
const btnDanger = { ...btn, background: "#dc2626", color: "#fff", borderColor: "#dc2626" };
const input = { padding: "6px 10px", border: "1px solid #cbd5e1", borderRadius: 6, width: "100%", boxSizing: "border-box" };
const label = { display: "block", fontSize: 13, color: "#475569", marginBottom: 4 };
const table = { width: "100%", borderCollapse: "collapse", fontSize: 14 };
const th = { textAlign: "left", padding: "8px 10px", borderBottom: "2px solid #e2e8f0", background: "#f8fafc" };
const td = { padding: "8px 10px", borderBottom: "1px solid #f1f5f9" };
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

export default function ExtrasPage() {
  const { user } = useAuth();
  const isAdmin = user?.role === "BQT_ADMIN";

  const [tab, setTab] = useState("vehicles");
  const [households, setHouseholds] = useState([]);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  const showError = (e) => {
    const msg = e?.response?.data?.message || e?.response?.data?.error || e.message || "Có lỗi xảy ra";
    setError(typeof msg === "string" ? msg : JSON.stringify(msg));
    setTimeout(() => setError(""), 6000);
  };
  const showMsg = (m) => {
    setMessage(m);
    setTimeout(() => setMessage(""), 5000);
  };

  useEffect(() => {
    householdApi.list().then(setHouseholds).catch(showError);
  }, []);

  const tabBtn = (key, text) => (
    <button
      key={key}
      style={{ ...btn, ...(tab === key ? { background: "#1d4ed8", color: "#fff", borderColor: "#1d4ed8" } : {}) }}
      onClick={() => setTab(key)}
    >
      {text}
    </button>
  );

  return (
    <div>
      <h2 style={{ marginTop: 0 }}>Gửi xe & Điện – nước – internet (v2.0)</h2>
      <div style={{ marginBottom: 16 }}>
        {tabBtn("vehicles", "Phương tiện")}
        {tabBtn("parking", "Phí gửi xe")}
        {tabBtn("utilities", "Điện, nước, internet")}
      </div>

      {error && <div style={{ ...box, background: "#fef2f2", borderColor: "#fecaca", color: "#991b1b" }}>{error}</div>}
      {message && <div style={{ ...box, background: "#f0fdf4", borderColor: "#bbf7d0", color: "#166534" }}>{message}</div>}

      {tab === "vehicles" && (
        <VehiclesTab households={households} isAdmin={isAdmin} showError={showError} showMsg={showMsg} />
      )}
      {tab === "parking" && <ParkingTab isAdmin={isAdmin} showError={showError} showMsg={showMsg} />}
      {tab === "utilities" && (
        <UtilitiesTab isAdmin={isAdmin} showError={showError} showMsg={showMsg} />
      )}
    </div>
  );
}

// ---------------------------------------------------------------- Vehicles
const emptyVehicle = { householdId: "", vehicleType: "MOTORBIKE", licensePlate: "" };

function VehiclesTab({ households, isAdmin, showError, showMsg }) {
  const [vehicles, setVehicles] = useState([]);
  const [filter, setFilter] = useState({ keyword: "", vehicleType: "" });
  const [form, setForm] = useState(emptyVehicle);
  const [editing, setEditing] = useState(null);

  const load = useCallback(async (f) => {
    try {
      setVehicles(await vehicleApi.list({ keyword: f.keyword || undefined, vehicleType: f.vehicleType || undefined }));
    } catch (e) {
      showError(e);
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
    if (!window.confirm(`Xóa xe ${v.licensePlate}?`)) return;
    try {
      await vehicleApi.remove(v.id);
      showMsg("Đã xóa phương tiện");
      load(filter);
    } catch (err) {
      showError(err);
    }
  };

  return (
    <>
      {isAdmin && (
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
          <input style={{ ...input, width: 260 }} placeholder="Tìm biển số, chủ hộ, mã phòng" value={filter.keyword}
            onChange={(e) => setFilter({ ...filter, keyword: e.target.value })} />
          <select style={{ ...input, width: 160 }} value={filter.vehicleType} onChange={(e) => setFilter({ ...filter, vehicleType: e.target.value })}>
            <option value="">Mọi loại xe</option>
            <option value="MOTORBIKE">Xe máy</option>
            <option value="CAR">Ô tô</option>
          </select>
          <button style={btn} onClick={() => load(filter)}>Tìm</button>
          <button style={btn} onClick={() =>
            downloadCsv("phuong-tien.csv", ["Phòng", "Chủ hộ", "Loại xe", "Biển số", "Phí/tháng"],
              vehicles.map((v) => [v.roomCode, v.headOfHousehold, VEHICLE_LABELS[v.vehicleType] || v.vehicleType, v.licensePlate, v.monthlyFee]))}>
            Xuất CSV
          </button>
        </div>
        <table style={table}>
          <thead>
            <tr>
              <th style={th}>Phòng</th><th style={th}>Chủ hộ</th><th style={th}>Loại xe</th><th style={th}>Biển số</th>
              <th style={{ ...th, ...right }}>Phí/tháng</th>{isAdmin && <th style={th}></th>}
            </tr>
          </thead>
          <tbody>
            {vehicles.length === 0 && <tr><td style={td} colSpan={6}>Chưa có phương tiện nào.</td></tr>}
            {vehicles.map((v) => (
              <tr key={v.id}>
                <td style={td}>{v.roomCode}</td>
                <td style={td}>{v.headOfHousehold}</td>
                <td style={td}>{VEHICLE_LABELS[v.vehicleType] || v.vehicleType}</td>
                <td style={td}>{v.licensePlate}</td>
                <td style={{ ...td, ...right }}>{money(v.monthlyFee)}</td>
                {isAdmin && (
                  <td style={td}>
                    <button style={btn} onClick={() => edit(v)}>Sửa</button>
                    <button style={btnDanger} onClick={() => remove(v)}>Xóa</button>
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}

// ---------------------------------------------------------------- Parking fee
function ParkingTab({ isAdmin, showError, showMsg }) {
  const [preview, setPreview] = useState({ rows: [], total: 0 });
  const [cycle, setCycle] = useState(thisMonth());
  const [dueDate, setDueDate] = useState("");

  const load = useCallback(async () => {
    try {
      setPreview(await parkingApi.preview());
    } catch (e) {
      showError(e);
    }
  }, []);

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const generate = async () => {
    if (!window.confirm(`Tạo phí gửi xe ${cycle} cho các hộ đã đăng ký xe?`)) return;
    try {
      const r = await parkingApi.generate({ billingCycle: cycle, dueDate: dueDate || null });
      let text = `Đã tạo ${r.created} hộ, cập nhật ${r.updated}, giữ nguyên ${r.unchanged}.`;
      if (r.skippedHasPayments > 0) text += ` ${r.skippedHasPayments} hộ đã có thanh toán nên không đổi số tiền.`;
      showMsg(`${text} Vào mục Fees & Collection để thu tiền.`);
    } catch (e) {
      showError(e);
    }
  };

  return (
    <>
      {isAdmin && (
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
          <span style={{ color: "#64748b", fontSize: 13 }}>
            Chạy lại an toàn: hộ chưa nộp được cập nhật theo số xe mới, hộ đã nộp tiền giữ nguyên.
          </span>
        </div>
      )}

      <div style={box}>
        <h3 style={{ marginTop: 0 }}>Số tiền mỗi hộ phải đóng theo xe đã đăng ký</h3>
        <table style={table}>
          <thead>
            <tr>
              <th style={th}>Phòng</th><th style={th}>Chủ hộ</th>
              <th style={{ ...th, ...right }}>Xe máy</th><th style={{ ...th, ...right }}>Ô tô</th>
              <th style={{ ...th, ...right }}>Phí/tháng</th>
            </tr>
          </thead>
          <tbody>
            {preview.rows.length === 0 && <tr><td style={td} colSpan={5}>Chưa có hộ nào đăng ký xe.</td></tr>}
            {preview.rows.map((r) => (
              <tr key={r.householdId}>
                <td style={td}>{r.roomCode}</td>
                <td style={td}>{r.headOfHousehold}</td>
                <td style={{ ...td, ...right }}>{r.motorbikes}</td>
                <td style={{ ...td, ...right }}>{r.cars}</td>
                <td style={{ ...td, ...right }}>{money(r.amount)}</td>
              </tr>
            ))}
          </tbody>
          {preview.rows.length > 0 && (
            <tfoot>
              <tr>
                <td style={{ ...td, fontWeight: 600 }} colSpan={4}>Tổng</td>
                <td style={{ ...td, ...right, fontWeight: 600 }}>{money(preview.total)}</td>
              </tr>
            </tfoot>
          )}
        </table>
      </div>
    </>
  );
}

// ---------------------------------------------------------------- Electricity / water / internet
function UtilitiesTab({ isAdmin, showError, showMsg }) {
  const [utilityType, setUtilityType] = useState("ELECTRICITY");
  const [cycle, setCycle] = useState(thisMonth());
  const [dueDate, setDueDate] = useState("");
  const [rows, setRows] = useState([]);
  const [amounts, setAmounts] = useState({}); // householdId -> text typed in the box
  const [warnings, setWarnings] = useState([]);

  const load = useCallback(async () => {
    if (!cycle) return;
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
    }
  }, [utilityType, cycle]);

  useEffect(() => {
    load();
  }, [load]);

  const save = async () => {
    const entries = rows
      .filter((r) => Number(amounts[r.householdId]) > 0)
      .map((r) => ({ householdId: r.householdId, amount: Number(amounts[r.householdId]) }));
    if (entries.length === 0) {
      showError({ message: "Nhập số tiền cho ít nhất một hộ" });
      return;
    }
    try {
      const r = await utilityApi.save({ utilityType, billingCycle: cycle, dueDate: dueDate || null, entries });
      showMsg(`${r.feeItemName}: tạo ${r.created}, cập nhật ${r.updated}, giữ nguyên ${r.unchanged}. Vào mục Fees & Collection để thu tiền.`);
      await load();
      setWarnings(r.warnings || []);
    } catch (e) {
      showError(e);
    }
  };

  return (
    <div style={box}>
      <h3 style={{ marginTop: 0 }}>Nhập số tiền thu hộ theo thông báo của nhà cung cấp</h3>
      <FormRow>
        <Field label="Loại">
          <select style={input} value={utilityType} onChange={(e) => setUtilityType(e.target.value)}>
            {Object.entries(UTILITY_LABELS).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
        </Field>
        <Field label="Tháng">
          <input style={input} type="month" value={cycle} onChange={(e) => setCycle(e.target.value)} />
        </Field>
        {isAdmin && (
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

      <table style={table}>
        <thead>
          <tr>
            <th style={th}>Phòng</th><th style={th}>Chủ hộ</th>
            <th style={{ ...th, ...right }}>Số tiền (đ)</th><th style={th}>Trạng thái</th>
          </tr>
        </thead>
        <tbody>
          {rows.length === 0 && <tr><td style={td} colSpan={4}>Chưa có hộ nào.</td></tr>}
          {rows.map((r) => {
            const locked = Number(r.amountPaid || 0) > 0; // money already collected: the amount cannot change
            return (
              <tr key={r.householdId}>
                <td style={td}>{r.roomCode}</td>
                <td style={td}>{r.headOfHousehold}</td>
                <td style={{ ...td, width: 200 }}>
                  <input style={{ ...input, textAlign: "right" }} type="number" min="0" step="1000"
                    disabled={!isAdmin || locked} value={amounts[r.householdId] ?? ""}
                    onChange={(e) => setAmounts({ ...amounts, [r.householdId]: e.target.value })} />
                </td>
                <td style={td}>
                  {r.status
  ? <strong style={{ color: STATUS_COLORS[r.status] }}>{STATUS_LABELS[r.status] || r.status}</strong>
  : <span style={{ color: "#94a3b8" }}>Chưa có khoản thu</span>}
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>

      {isAdmin && (
        <div style={{ marginTop: 12 }}>
          <button style={btnPrimary} onClick={save}>Lưu số tiền</button>
          <span style={{ color: "#64748b", fontSize: 13 }}>Ô để trống = hộ không có khoản này trong tháng.</span>
        </div>
      )}
    </div>
  );
}
