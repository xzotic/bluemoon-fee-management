import React, { useCallback, useEffect, useState } from "react";
import { apartmentApi, householdApi, residentApi } from "../api/residentApi";
import { downloadCsv } from "../utils/csv";
import { useAuth } from "../auth/AuthContext";
import { box, btn, btnPrimary, btnDanger, input, label, table, th, td } from "../ui/theme";
import { useConfirm, useToast } from "../ui/feedback";
import { PageHeader, Pagination, SearchInput, Tabs, usePagination } from "../ui/components";
import { countLabel, matches } from "../utils/search";

const STATUS_LABELS = {
  THUONG_TRU: "Thường trú",
  TAM_TRU: "Tạm trú",
  TAM_VANG: "Tạm vắng",
  DA_CHUYEN_DI: "Đã chuyển đi",
  KHAC: "Khác",
};

const CHANGE_TYPE_LABELS = {
  TAM_TRU: "Đăng ký tạm trú",
  TAM_VANG: "Đăng ký tạm vắng",
  TRO_VE: "Trở lại (hết tạm vắng)",
  CHUYEN_DEN: "Chuyển đến",
  CHUYEN_DI: "Chuyển đi",
  KHAC: "Khác",
};

const APARTMENT_TYPE_LABELS = { RESIDENTIAL: "Nhà ở", KIOT: "Kiot", PENTHOUSE: "Penthouse" };

const emptyChange = { changeType: "TAM_VANG", fromDate: "", toDate: "", reason: "" };

const exportApartments = (list) =>
  downloadCsv(
    "can-ho.csv",
    ["Mã phòng", "Tầng", "Diện tích (m2)", "Loại", "Chủ sở hữu"],
    list.map((a) => [a.roomCode, a.floorNumber, a.areaM2, APARTMENT_TYPE_LABELS[a.apartmentType] || a.apartmentType, a.ownerName])
  );

const exportHouseholds = (list) =>
  downloadCsv(
    "ho-gia-dinh.csv",
    ["Phòng", "Chủ hộ", "Điện thoại", "Ngày chuyển vào", "Số thành viên"],
    list.map((h) => [h.roomCode, h.headOfHousehold, h.phone, h.moveInDate, h.memberCount])
  );

const exportResidents = (list) =>
  downloadCsv(
    "nhan-khau.csv",
    ["Họ tên", "Phòng", "Chủ hộ", "CCCD/CMND", "Ngày sinh", "Tình trạng cư trú", "Ghi chú"],
    list.map((r) => [r.fullName, r.roomCode, r.headOfHousehold, r.idNumber, r.dateOfBirth, STATUS_LABELS[r.residencyStatus] || r.residencyStatus, r.note])
  );

const STATUS_OPTIONS = Object.entries(STATUS_LABELS).map(([value, label]) => ({ value, label }));

const emptyApartment = { roomCode: "", floorNumber: "", areaM2: "", apartmentType: "RESIDENTIAL", ownerName: "" };
const emptyHousehold = { apartmentId: "", headOfHousehold: "", phone: "", moveInDate: "" };
const emptyResident = {
  householdId: "",
  fullName: "",
  idNumber: "",
  dateOfBirth: "",
  residencyStatus: "THUONG_TRU",
  note: "",
};


function FormRow({ children }) {
  return <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fill, minmax(180px, 1fr))", gap: 12, marginBottom: 12 }}>{children}</div>;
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
        <button style={btn} onClick={onExport}>Xuất CSV</button>
        <button style={btn} onClick={() => window.print()}>In</button>
      </span>
    </div>
  );
}

export default function ResidentsPage() {
  const toast = useToast();
  const confirm = useConfirm();
  const { user } = useAuth();
  // Mọi tài khoản đã duyệt đều được sửa dữ liệu (ProtectedRoute chỉ cho tài khoản đã duyệt vào trang này).
  const canEdit = user?.status === "APPROVED";
  const [tab, setTab] = useState("apartments");
  const [apartments, setApartments] = useState([]);
  const [households, setHouseholds] = useState([]);
  const [residents, setResidents] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  const [aptForm, setAptForm] = useState(emptyApartment);
  const [editingAptId, setEditingAptId] = useState(null);
  const [hhForm, setHhForm] = useState(emptyHousehold);
  const [editingHhId, setEditingHhId] = useState(null);
  const [resForm, setResForm] = useState(emptyResident);
  const [editingResId, setEditingResId] = useState(null);

  // Ô tìm nhanh trong từng tab (lọc ngay trên danh sách đã tải)
  const [aptQuery, setAptQuery] = useState("");
  const [hhQuery, setHhQuery] = useState("");
  const [resQuery, setResQuery] = useState("");

  const [searchKeyword, setSearchKeyword] = useState("");
  const [searchStatus, setSearchStatus] = useState("");
  const [searchResults, setSearchResults] = useState({ apartments: [], households: [], residents: [] });

  const [searched, setSearched] = useState(false);
  const [searchFloor, setSearchFloor] = useState("");
  const [searchType, setSearchType] = useState("");

  // { resident, history, form } khi đang mở hộp thoại biến động nhân khẩu
  const [changeModal, setChangeModal] = useState(null);

  const showError = (e) => {
    const msg = e?.response?.data?.message || e?.response?.data?.error || e.message || "Có lỗi xảy ra";
    toast.error(typeof msg === "string" ? msg : JSON.stringify(msg));
  };
  const showMsg = (m) => {
    toast.success(m);
  };

  const loadApartments = useCallback(async () => {
    try {
      setLoading(true);
      setApartments(await apartmentApi.list());
    } catch (e) {
      showError(e);
    } finally {
      setLoading(false);
    }
  }, []);

  const loadHouseholds = useCallback(async () => {
    try {
      setLoading(true);
      setHouseholds(await householdApi.list());
    } catch (e) {
      showError(e);
    } finally {
      setLoading(false);
    }
  }, []);

  const loadResidents = useCallback(async () => {
    try {
      setLoading(true);
      setResidents(await residentApi.list());
    } catch (e) {
      showError(e);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (tab === "apartments") loadApartments();
    if (tab === "households") {
      loadHouseholds();
      loadApartments();
    }
    if (tab === "residents") {
      loadResidents();
      loadHouseholds();
    }
  }, [tab, loadApartments, loadHouseholds, loadResidents]);

  const submitApartment = async (e) => {
    e.preventDefault();
    try {
      const payload = {
        roomCode: aptForm.roomCode.trim(),
        floorNumber: Number(aptForm.floorNumber),
        areaM2: Number(aptForm.areaM2),
        apartmentType: aptForm.apartmentType,
        ownerName: aptForm.ownerName || null,
      };
      if (editingAptId) {
        await apartmentApi.update(editingAptId, payload);
        showMsg("Cập nhật căn hộ thành công");
      } else {
        await apartmentApi.create(payload);
        showMsg("Thêm căn hộ thành công");
      }
      setAptForm(emptyApartment);
      setEditingAptId(null);
      loadApartments();
    } catch (err) {
      showError(err);
    }
  };

  const editApartment = (a) => {
    setEditingAptId(a.id);
    setAptForm({
      roomCode: a.roomCode,
      floorNumber: a.floorNumber,
      areaM2: a.areaM2,
      apartmentType: a.apartmentType,
      ownerName: a.ownerName || "",
    });
  };

  const deleteApartment = async (id) => {
    if (!await confirm({ title: "Xóa căn hộ", message: "Bạn có chắc muốn xóa căn hộ này? Thao tác không thể hoàn tác.", danger: true })) return;
    try {
      await apartmentApi.remove(id);
      showMsg("Đã xóa căn hộ");
      loadApartments();
    } catch (err) {
      showError(err);
    }
  };

  const submitHousehold = async (e) => {
    e.preventDefault();
    try {
      const payload = {
        apartmentId: Number(hhForm.apartmentId),
        headOfHousehold: hhForm.headOfHousehold.trim(),
        phone: hhForm.phone || null,
        moveInDate: hhForm.moveInDate || null,
      };
      if (editingHhId) {
        await householdApi.update(editingHhId, payload);
        showMsg("Cập nhật hộ gia đình thành công");
      } else {
        await householdApi.create(payload);
        showMsg("Thêm hộ gia đình thành công");
      }
      setHhForm(emptyHousehold);
      setEditingHhId(null);
      loadHouseholds();
    } catch (err) {
      showError(err);
    }
  };

  const editHousehold = (h) => {
    setEditingHhId(h.id);
    setHhForm({
      apartmentId: h.apartmentId,
      headOfHousehold: h.headOfHousehold,
      phone: h.phone || "",
      moveInDate: h.moveInDate || "",
    });
  };

  const deleteHousehold = async (id) => {
    if (!await confirm({ title: "Xóa hộ gia đình", message: "Bạn có chắc muốn xóa hộ gia đình này? Thao tác không thể hoàn tác.", danger: true })) return;
    try {
      await householdApi.remove(id);
      showMsg("Đã xóa hộ gia đình");
      loadHouseholds();
    } catch (err) {
      showError(err);
    }
  };

  const submitResident = async (e) => {
    e.preventDefault();
    try {
      const payload = {
        householdId: Number(resForm.householdId),
        fullName: resForm.fullName.trim(),
        idNumber: resForm.idNumber || null,
        dateOfBirth: resForm.dateOfBirth || null,
        residencyStatus: resForm.residencyStatus,
        note: resForm.note || null,
      };
      if (editingResId) {
        await residentApi.update(editingResId, payload);
        showMsg("Cập nhật nhân khẩu thành công");
      } else {
        await residentApi.create(payload);
        showMsg("Thêm nhân khẩu thành công");
      }
      setResForm(emptyResident);
      setEditingResId(null);
      loadResidents();
    } catch (err) {
      showError(err);
    }
  };

  const editResident = (r) => {
    setEditingResId(r.id);
    setResForm({
      householdId: r.householdId,
      fullName: r.fullName,
      idNumber: r.idNumber || "",
      dateOfBirth: r.dateOfBirth || "",
      residencyStatus: r.residencyStatus,
      note: r.note || "",
    });
  };

  const deleteResident = async (id) => {
    if (!await confirm({ title: "Xóa nhân khẩu", message: "Bạn có chắc muốn xóa nhân khẩu này? Thao tác không thể hoàn tác.", danger: true })) return;
    try {
      await residentApi.remove(id);
      showMsg("Đã xóa nhân khẩu");
      loadResidents();
    } catch (err) {
      showError(err);
    }
  };

  const openChangeModal = async (r) => {
    try {
      const history = await residentApi.changes(r.id);
      setChangeModal({ resident: r, history, form: emptyChange });
    } catch (err) {
      showError(err);
    }
  };

  const submitChange = async () => {
    if (!changeModal) return;
    const { resident, form } = changeModal;
    if (!form.fromDate) {
      showError(new Error("Vui lòng chọn ngày bắt đầu"));
      return;
    }
    try {
      await residentApi.addChange(resident.id, {
        changeType: form.changeType,
        fromDate: form.fromDate,
        toDate: form.toDate || null,
        reason: form.reason || null,
      });
      showMsg("Đã ghi nhận biến động nhân khẩu");
      const [history, updated] = await Promise.all([residentApi.changes(resident.id), residentApi.get(resident.id)]);
      setChangeModal({ resident: updated, history, form: emptyChange });
      loadResidents();
    } catch (err) {
      showError(err);
    }
  };

  const doSearch = async () => {
    try {
      setLoading(true);
      const [apts, hhs, res] = await Promise.all([
        apartmentApi.list({
          keyword: searchKeyword || undefined,
          floor: searchFloor || undefined,
          type: searchType || undefined,
        }),
        householdApi.list({ keyword: searchKeyword || undefined }),
        residentApi.list({ keyword: searchKeyword || undefined, status: searchStatus || undefined }),
      ]);
      setSearchResults({ apartments: apts, households: hhs, residents: res });
      setSearched(true);
    } catch (err) {
      showError(err);
    } finally {
      setLoading(false);
    }
  };

  const tabs = [
    { id: "apartments", label: "Căn hộ / Phòng" },
    { id: "households", label: "Hộ gia đình" },
    { id: "residents", label: "Nhân khẩu" },
    { id: "search", label: "Tra cứu / Lọc" },
  ];

  const aptList = apartments.filter((a) => matches(aptQuery, a.roomCode, a.ownerName));
  const hhList = households.filter((h) => matches(hhQuery, h.roomCode, h.headOfHousehold, h.phone));
  const resList = residents.filter((x) => matches(resQuery, x.fullName, x.roomCode, x.headOfHousehold, x.idNumber));

  const aptPager = usePagination(aptList);
  const hhPager = usePagination(hhList);
  const resPager = usePagination(resList);
  return (
    <div>
      <PageHeader title="Quản lý Cư dân & Căn hộ" subtitle="Quản lý căn hộ, hộ gia đình và nhân khẩu của chung cư." />
      <style>{`@media print { aside, header, .no-print, button, select, input { display: none !important; } }`}</style>


      <Tabs tabs={tabs} value={tab} onChange={setTab} />

      {loading && <div className="loading-note"><span className="spinner" aria-hidden="true" />Đang tải...</div>}

      {tab === "apartments" && (
        <>
          {canEdit ? (
          <div style={box}>
            <h3 style={{ marginTop: 0 }}>{editingAptId ? "Sửa căn hộ" : "Thêm căn hộ mới"}</h3>
            <form onSubmit={submitApartment}>
              <FormRow>
                <Field label="Mã phòng *">
                  <input style={input} value={aptForm.roomCode} onChange={(e) => setAptForm({ ...aptForm, roomCode: e.target.value })} required />
                </Field>
                <Field label="Tầng *">
                  <input style={input} type="number" min={1} max={30} value={aptForm.floorNumber} onChange={(e) => setAptForm({ ...aptForm, floorNumber: e.target.value })} required />
                </Field>
                <Field label="Diện tích (m²) *">
                  <input style={input} type="number" step="0.01" min={0.01} value={aptForm.areaM2} onChange={(e) => setAptForm({ ...aptForm, areaM2: e.target.value })} required />
                </Field>
                <Field label="Loại">
                  <select style={input} value={aptForm.apartmentType} onChange={(e) => setAptForm({ ...aptForm, apartmentType: e.target.value })}>
                    {Object.entries(APARTMENT_TYPE_LABELS).map(([value, lbl]) => (
                      <option key={value} value={value}>{lbl}</option>
                    ))}
                  </select>
                </Field>
                <Field label="Chủ sở hữu">
                  <input style={input} value={aptForm.ownerName} onChange={(e) => setAptForm({ ...aptForm, ownerName: e.target.value })} />
                </Field>
              </FormRow>
              <button type="submit" style={btnPrimary}>{editingAptId ? "Cập nhật" : "Thêm"}</button>
              {editingAptId && (
                <button type="button" style={btn} onClick={() => { setEditingAptId(null); setAptForm(emptyApartment); }}>
                  Hủy
                </button>
              )}
            </form>
          </div>
          ) : null}

          <div style={box}>
            <ListHeader title={`Danh sách căn hộ (${countLabel(aptList.length, apartments.length, aptQuery)})`} onExport={() => exportApartments(aptList)} />
            <SearchInput value={aptQuery} onChange={(v) => { setAptQuery(v); aptPager.setPage(1); }}
              placeholder="Tìm theo mã phòng hoặc tên chủ sở hữu..." />
            <table style={table}>
              <thead>
                <tr>
                  <th style={th}>Mã phòng</th>
                  <th style={th}>Tầng</th>
                  <th style={th}>Diện tích</th>
                  <th style={th}>Loại</th>
                  <th style={th}>Chủ sở hữu</th>
                  {canEdit && <th style={th}>Thao tác</th>}
                </tr>
              </thead>
              <tbody>
                {aptPager.items.map((a) => (
                  <tr key={a.id}>
                    <td style={td}>{a.roomCode}</td>
                    <td style={td}>{a.floorNumber}</td>
                    <td style={td}>{a.areaM2} m²</td>
                    <td style={td}>{APARTMENT_TYPE_LABELS[a.apartmentType] || a.apartmentType}</td>
                    <td style={td}>{a.ownerName || "—"}</td>
{canEdit && (
                    <td style={td}>
                      <button style={btn} onClick={() => editApartment(a)}>Sửa</button>
                      <button style={btnDanger} onClick={() => deleteApartment(a.id)}>Xóa</button>
                    </td>
                    )}
                  </tr>
                ))}
                {aptList.length === 0 && (
                  <tr><td style={td} colSpan={6}>{apartments.length === 0 ? "Chưa có dữ liệu" : "Không tìm thấy căn hộ phù hợp"}</td></tr>
                )}
              </tbody>
            </table>
            <Pagination pager={aptPager} />
          </div>
        </>
      )}

      {tab === "households" && (
        <>
          {canEdit ? (
          <div style={box}>
            <h3 style={{ marginTop: 0 }}>{editingHhId ? "Sửa hộ gia đình" : "Thêm hộ gia đình"}</h3>
            <form onSubmit={submitHousehold}>
              <FormRow>
                <Field label="Căn hộ *">
                  <select style={input} value={hhForm.apartmentId} onChange={(e) => setHhForm({ ...hhForm, apartmentId: e.target.value })} required>
                    <option value="">— Chọn căn hộ —</option>
                    {apartments.map((a) => (
                      <option key={a.id} value={a.id}>{a.roomCode} (Tầng {a.floorNumber})</option>
                    ))}
                  </select>
                </Field>
                <Field label="Chủ hộ *">
                  <input style={input} value={hhForm.headOfHousehold} onChange={(e) => setHhForm({ ...hhForm, headOfHousehold: e.target.value })} required />
                </Field>
                <Field label="Điện thoại">
                  <input style={input} value={hhForm.phone} onChange={(e) => setHhForm({ ...hhForm, phone: e.target.value })} />
                </Field>
                <Field label="Ngày chuyển vào">
                  <input style={input} type="date" value={hhForm.moveInDate} onChange={(e) => setHhForm({ ...hhForm, moveInDate: e.target.value })} />
                </Field>
              </FormRow>
              <button type="submit" style={btnPrimary}>{editingHhId ? "Cập nhật" : "Thêm"}</button>
              {editingHhId && (
                <button type="button" style={btn} onClick={() => { setEditingHhId(null); setHhForm(emptyHousehold); }}>
                  Hủy
                </button>
              )}
            </form>
          </div>
          ) : null}

          <div style={box}>
            <ListHeader title={`Danh sách hộ gia đình (${countLabel(hhList.length, households.length, hhQuery)})`} onExport={() => exportHouseholds(hhList)} />
            <SearchInput value={hhQuery} onChange={(v) => { setHhQuery(v); hhPager.setPage(1); }}
              placeholder="Tìm theo phòng, tên chủ hộ hoặc số điện thoại..." />
            <table style={table}>
              <thead>
                <tr>
                  <th style={th}>Phòng</th>
                  <th style={th}>Chủ hộ</th>
                  <th style={th}>Điện thoại</th>
                  <th style={th}>Ngày vào</th>
                  <th style={th}>Số thành viên</th>
                  {canEdit && <th style={th}>Thao tác</th>}
                </tr>
              </thead>
              <tbody>
                {hhPager.items.map((h) => (
                  <tr key={h.id}>
                    <td style={td}>{h.roomCode}</td>
                    <td style={td}>{h.headOfHousehold}</td>
                    <td style={td}>{h.phone || "—"}</td>
                    <td style={td}>{h.moveInDate || "—"}</td>
                    <td style={td}>{h.memberCount}</td>
{canEdit && (
                    <td style={td}>
                      <button style={btn} onClick={() => editHousehold(h)}>Sửa</button>
                      <button style={btnDanger} onClick={() => deleteHousehold(h.id)}>Xóa</button>
                    </td>
                    )}
                  </tr>
                ))}
                {hhList.length === 0 && (
                  <tr><td style={td} colSpan={6}>{households.length === 0 ? "Chưa có dữ liệu" : "Không tìm thấy hộ phù hợp"}</td></tr>
                )}
              </tbody>
            </table>
            <Pagination pager={hhPager} />
          </div>
        </>
      )}

      {tab === "residents" && (
        <>
          {canEdit ? (
          <div style={box}>
            <h3 style={{ marginTop: 0 }}>{editingResId ? "Sửa nhân khẩu" : "Thêm nhân khẩu"}</h3>
            <form onSubmit={submitResident}>
              <FormRow>
                <Field label="Hộ gia đình *">
                  <select style={input} value={resForm.householdId} onChange={(e) => setResForm({ ...resForm, householdId: e.target.value })} required>
                    <option value="">— Chọn hộ —</option>
                    {households.map((h) => (
                      <option key={h.id} value={h.id}>{h.roomCode} — {h.headOfHousehold}</option>
                    ))}
                  </select>
                </Field>
                <Field label="Họ tên *">
                  <input style={input} value={resForm.fullName} onChange={(e) => setResForm({ ...resForm, fullName: e.target.value })} required />
                </Field>
                <Field label="CCCD/CMND">
                  <input style={input} value={resForm.idNumber} onChange={(e) => setResForm({ ...resForm, idNumber: e.target.value })} />
                </Field>
                <Field label="Ngày sinh">
                  <input style={input} type="date" value={resForm.dateOfBirth} onChange={(e) => setResForm({ ...resForm, dateOfBirth: e.target.value })} />
                </Field>
                <Field label="Tình trạng cư trú *">
                  <select style={input} disabled={Boolean(editingResId)} title={editingResId ? "Dùng nút Biến động để đổi tình trạng cư trú" : ""} value={resForm.residencyStatus} onChange={(e) => setResForm({ ...resForm, residencyStatus: e.target.value })}>
                    {STATUS_OPTIONS.map((o) => (
                      <option key={o.value} value={o.value}>{o.label}</option>
                    ))}
                  </select>
                </Field>
                <Field label="Ghi chú">
                  <input style={input} value={resForm.note} onChange={(e) => setResForm({ ...resForm, note: e.target.value })} />
                </Field>
              </FormRow>
              <button type="submit" style={btnPrimary}>{editingResId ? "Cập nhật" : "Thêm"}</button>
              {editingResId && (
                <button type="button" style={btn} onClick={() => { setEditingResId(null); setResForm(emptyResident); }}>
                  Hủy
                </button>
              )}
            </form>
          </div>
          ) : null}

          <div style={box}>
            <ListHeader title={`Danh sách nhân khẩu (${countLabel(resList.length, residents.length, resQuery)})`} onExport={() => exportResidents(resList)} />
            <SearchInput value={resQuery} onChange={(v) => { setResQuery(v); resPager.setPage(1); }}
              placeholder="Tìm theo họ tên, phòng, chủ hộ hoặc số CCCD..." />
            <table style={table}>
              <thead>
                <tr>
                  <th style={th}>Họ tên</th>
                  <th style={th}>Phòng</th>
                  <th style={th}>Chủ hộ</th>
                  <th style={th}>CCCD</th>
                  <th style={th}>Ngày sinh</th>
                  <th style={th}>Tình trạng</th>
                  <th style={th}>Ghi chú</th>
                  {canEdit && <th style={th}>Thao tác</th>}
                </tr>
              </thead>
              <tbody>
                {resPager.items.map((r) => (
                  <tr key={r.id}>
                    <td style={td}>{r.fullName}</td>
                    <td style={td}>{r.roomCode}</td>
                    <td style={td}>{r.headOfHousehold}</td>
                    <td style={td}>{r.idNumber || "—"}</td>
                    <td style={td}>{r.dateOfBirth || "—"}</td>
                    <td style={td}>{STATUS_LABELS[r.residencyStatus] || r.residencyStatus}</td>
                    <td style={td} title={r.note}>{r.note ? (r.note.length > 30 ? r.note.slice(0, 30) + "…" : r.note) : "—"}</td>
{canEdit && (
                    <td style={td}>
                      <button style={btn} onClick={() => editResident(r)}>Sửa</button>
                      <button style={btn} onClick={() => openChangeModal(r)}>Biến động</button>
                      <button style={btnDanger} onClick={() => deleteResident(r.id)}>Xóa</button>
                    </td>
                    )}
                  </tr>
                ))}
                {resList.length === 0 && (
                  <tr><td style={td} colSpan={8}>{residents.length === 0 ? "Chưa có dữ liệu" : "Không tìm thấy nhân khẩu phù hợp"}</td></tr>
                )}
              </tbody>
            </table>
            <Pagination pager={resPager} />
          </div>
        </>
      )}

      {tab === "search" && (
        <>
          <div style={box}>
            <h3 style={{ marginTop: 0 }}>Tra cứu / Lọc thông tin</h3>
            <FormRow>
              <Field label="Từ khóa (tên, chủ sở hữu, phòng, CCCD, SĐT…)">
                <input style={input} value={searchKeyword} onChange={(e) => setSearchKeyword(e.target.value)} placeholder="Nhập từ khóa..." />
              </Field>
              <Field label="Tầng (căn hộ)">
                <input style={input} type="number" min={1} max={30} value={searchFloor} onChange={(e) => setSearchFloor(e.target.value)} />
              </Field>
              <Field label="Loại căn hộ">
                <select style={input} value={searchType} onChange={(e) => setSearchType(e.target.value)}>
                  <option value="">— Tất cả —</option>
                  {Object.entries(APARTMENT_TYPE_LABELS).map(([value, lbl]) => (
                    <option key={value} value={value}>{lbl}</option>
                  ))}
                </select>
              </Field>
              <Field label="Tình trạng cư trú">
                <select style={input} value={searchStatus} onChange={(e) => setSearchStatus(e.target.value)}>
                  <option value="">— Tất cả —</option>
                  {STATUS_OPTIONS.map((o) => (
                    <option key={o.value} value={o.value}>{o.label}</option>
                  ))}
                </select>
              </Field>
            </FormRow>
            <button style={btnPrimary} onClick={doSearch}>Tìm kiếm</button>
          </div>

          {searched &&
            !loading &&
            searchResults.residents.length === 0 &&
            searchResults.households.length === 0 &&
            searchResults.apartments.length === 0 && (
              <div style={box}>Không tìm thấy kết quả phù hợp.</div>
            )}

          {searchResults.residents.length > 0 && (
            <div style={box}>
              <ListHeader title={`Nhân khẩu (${searchResults.residents.length})`} onExport={() => exportResidents(searchResults.residents)} />
              <table style={table}>
                <thead>
                  <tr>
                    <th style={th}>Họ tên</th>
                    <th style={th}>Phòng</th>
                    <th style={th}>Chủ hộ</th>
                    <th style={th}>CCCD</th>
                    <th style={th}>Tình trạng</th>
                    <th style={th}>Ghi chú</th>
                  </tr>
                </thead>
                <tbody>
                  {searchResults.residents.map((r) => (
                    <tr key={r.id}>
                      <td style={td}>{r.fullName}</td>
                      <td style={td}>{r.roomCode}</td>
                      <td style={td}>{r.headOfHousehold}</td>
                      <td style={td}>{r.idNumber || "—"}</td>
                      <td style={td}>{STATUS_LABELS[r.residencyStatus] || r.residencyStatus}</td>
                      <td style={td}>{r.note || "—"}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {searchResults.households.length > 0 && (
            <div style={box}>
              <ListHeader title={`Hộ gia đình (${searchResults.households.length})`} onExport={() => exportHouseholds(searchResults.households)} />
              <table style={table}>
                <thead>
                  <tr>
                    <th style={th}>Phòng</th>
                    <th style={th}>Chủ hộ</th>
                    <th style={th}>Điện thoại</th>
                    <th style={th}>Số thành viên</th>
                  </tr>
                </thead>
                <tbody>
                  {searchResults.households.map((h) => (
                    <tr key={h.id}>
                      <td style={td}>{h.roomCode}</td>
                      <td style={td}>{h.headOfHousehold}</td>
                      <td style={td}>{h.phone || "—"}</td>
                      <td style={td}>{h.memberCount}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {searchResults.apartments.length > 0 && (
            <div style={box}>
              <ListHeader title={`Căn hộ (${searchResults.apartments.length})`} onExport={() => exportApartments(searchResults.apartments)} />
              <table style={table}>
                <thead>
                  <tr>
                    <th style={th}>Mã phòng</th>
                    <th style={th}>Tầng</th>
                    <th style={th}>Diện tích</th>
                    <th style={th}>Loại</th>
                    <th style={th}>Chủ sở hữu</th>
                  </tr>
                </thead>
                <tbody>
                  {searchResults.apartments.map((a) => (
                    <tr key={a.id}>
                      <td style={td}>{a.roomCode}</td>
                      <td style={td}>{a.floorNumber}</td>
                      <td style={td}>{a.areaM2} m²</td>
                      <td style={td}>{APARTMENT_TYPE_LABELS[a.apartmentType] || a.apartmentType}</td>
                      <td style={td}>{a.ownerName || "—"}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </>
      )}

      {changeModal && (
        <div
          className="no-print"
          style={{
            position: "fixed",
            inset: 0,
            background: "rgba(0,0,0,0.4)",
            display: "flex",
            alignItems: "center",
            justifyContent: "center",
            zIndex: 50,
          }}
          onClick={() => setChangeModal(null)}
        >
          <div
            style={{ ...box, width: 600, maxWidth: "92%", maxHeight: "90vh", overflowY: "auto" }}
            onClick={(e) => e.stopPropagation()}
          >
            <h3 style={{ marginTop: 0 }}>Biến động nhân khẩu — {changeModal.resident.fullName}</h3>
            <p style={{ fontSize: 13, color: "#64748b" }}>
              Phòng {changeModal.resident.roomCode}. Tình trạng hiện tại:{" "}
              <strong>{STATUS_LABELS[changeModal.resident.residencyStatus] || changeModal.resident.residencyStatus}</strong>
            </p>

            <FormRow>
              <Field label="Loại biến động *">
                <select
                  style={input}
                  value={changeModal.form.changeType}
                  onChange={(e) => setChangeModal({ ...changeModal, form: { ...changeModal.form, changeType: e.target.value } })}
                >
                  {Object.entries(CHANGE_TYPE_LABELS).map(([value, lbl]) => (
                    <option key={value} value={value}>{lbl}</option>
                  ))}
                </select>
              </Field>
              <Field label="Từ ngày *">
                <input
                  style={input}
                  type="date"
                  value={changeModal.form.fromDate}
                  onChange={(e) => setChangeModal({ ...changeModal, form: { ...changeModal.form, fromDate: e.target.value } })}
                />
              </Field>
              <Field label="Đến ngày">
                <input
                  style={input}
                  type="date"
                  value={changeModal.form.toDate}
                  onChange={(e) => setChangeModal({ ...changeModal, form: { ...changeModal.form, toDate: e.target.value } })}
                />
              </Field>
            </FormRow>
            <Field label="Lý do / Ghi chú">
              <input
                style={input}
                value={changeModal.form.reason}
                maxLength={255}
                onChange={(e) => setChangeModal({ ...changeModal, form: { ...changeModal.form, reason: e.target.value } })}
                placeholder="VD: Về quê chăm người thân"
              />
            </Field>
            <div style={{ marginTop: 12, marginBottom: 16 }}>
              <button style={btnPrimary} onClick={submitChange}>Lưu biến động</button>
              <button style={btn} onClick={() => setChangeModal(null)}>Đóng</button>
            </div>

            <h4 style={{ margin: "8px 0" }}>Lịch sử biến động ({changeModal.history.length})</h4>
            <table style={table}>
              <thead>
                <tr>
                  <th style={th}>Loại</th>
                  <th style={th}>Từ ngày</th>
                  <th style={th}>Đến ngày</th>
                  <th style={th}>Lý do</th>
                  <th style={th}>Người ghi</th>
                </tr>
              </thead>
              <tbody>
                {changeModal.history.map((c) => (
                  <tr key={c.id}>
                    <td style={td}>{CHANGE_TYPE_LABELS[c.changeType] || c.changeType}</td>
                    <td style={td}>{c.fromDate}</td>
                    <td style={td}>{c.toDate || "—"}</td>
                    <td style={td}>{c.reason || "—"}</td>
                    <td style={td}>{c.recordedBy || "—"}</td>
                  </tr>
                ))}
                {changeModal.history.length === 0 && (
                  <tr><td style={td} colSpan={5}>Chưa có biến động nào</td></tr>
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
