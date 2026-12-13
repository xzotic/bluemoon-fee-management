import React, { useCallback, useEffect, useMemo, useState } from "react";
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { statisticsApi } from "../api/statisticsApi";
import { box as themeBox, btn as themeBtn, input, label, table, th, td } from "../ui/theme";

const CHART_COLORS = ["#1d4ed8", "#0f766e", "#d97706", "#7c3aed", "#db2777", "#0284c7", "#65a30d"];

const STATUS_BADGE_MAP = {
  PAID: { label: "Đã thanh toán", bg: "#dcfce7", color: "#15803d", border: "#bbf7d0" },
  PARTIAL: { label: "Thanh toán một phần", bg: "#fef3c7", color: "#b45309", border: "#fde68a" },
  UNPAID: { label: "Chưa thanh toán", bg: "#fee2e2", color: "#b91c1c", border: "#fecaca" },
};

const EMPTY_FILTER = {
  dateMode: "BILLING_PERIOD",
  year: "",
  month: "",
  fromDate: "",
  toDate: "",
  category: "",
  feeItemId: "",
};

const EMPTY_TABLE_FILTER = {
  status: "",
  keyword: "",
  page: 0,
  size: 10,
  sortBy: "roomCode",
  sortDir: "asc",
};

// Trang thống kê xếp nút bằng flex gap nên bỏ margin phải của style chung.
const box = { ...themeBox, padding: 16, boxSizing: "border-box" };
const btn = { ...themeBtn, marginRight: 0, fontSize: 14 };
const btnPrimary = { ...btn, background: "#1d4ed8", color: "#fff", borderColor: "#1d4ed8" };
const btnSuccess = { ...btn, background: "#15803d", color: "#fff", borderColor: "#15803d" };
const inputStyle = { ...input, fontSize: 14 };
const labelStyle = label;
const tableStyle = table;
const thStyle = th;
const tdStyle = td;

const moneyVnd = (value) => `${Math.round(Number(value || 0)).toLocaleString("vi-VN")} VNĐ`;

const compactVnd = (value) => {
  const num = Number(value || 0);
  if (Math.abs(num) >= 1_000_000_000) return `${(num / 1_000_000_000).toFixed(1)}tỷ`;
  if (Math.abs(num) >= 1_000_000) return `${(num / 1_000_000).toFixed(1)}tr`;
  if (Math.abs(num) >= 1_000) return `${Math.round(num / 1_000)}k`;
  return String(num);
};

const formatDateTime = (v) => (v ? String(v).replace("T", " ").slice(0, 16) : "—");

function StatusBadge({ status, billingType }) {
  if (billingType === "VOLUNTARY") {
    if (status === "PAID") {
      return (
        <span
          style={{
            display: "inline-block",
            padding: "2px 8px",
            borderRadius: 999,
            fontSize: 12,
            fontWeight: 600,
            background: "#dcfce7",
            color: "#15803d",
            border: "1px solid #bbf7d0",
          }}
        >
          Đã đóng góp
        </span>
      );
    }
    return (
      <span
        style={{
          display: "inline-block",
          padding: "2px 8px",
          borderRadius: 999,
          fontSize: 12,
          fontWeight: 600,
          background: "#f1f5f9",
          color: "#475569",
          border: "1px solid #cbd5e1",
        }}
      >
        Chưa đóng góp
      </span>
    );
  }

  const info = STATUS_BADGE_MAP[status] || {
    label: status || "—",
    bg: "#f1f5f9",
    color: "#334155",
    border: "#cbd5e1",
  };
  return (
    <span
      style={{
        display: "inline-block",
        padding: "2px 8px",
        borderRadius: 999,
        fontSize: 12,
        fontWeight: 600,
        background: info.bg,
        color: info.color,
        border: `1px solid ${info.border}`,
        whiteSpace: "nowrap",
      }}
    >
      {info.label}
    </span>
  );
}

function KpiCard({ title, value, subtext, accent = "#1d4ed8", progress }) {
  return (
    <div style={{ ...box, marginBottom: 0, borderTop: `3px solid ${accent}` }}>
      <div style={{ fontSize: 13, color: "#64748b", marginBottom: 6 }}>{title}</div>
      <div style={{ fontSize: 22, fontWeight: 700, color: "#0f172a", marginBottom: 4 }}>{value}</div>
      {typeof progress === "number" && (
        <div style={{ height: 6, background: "#e2e8f0", borderRadius: 999, overflow: "hidden", margin: "6px 0" }}>
          <div
            style={{
              width: `${Math.min(Math.max(progress, 0), 100)}%`,
              height: "100%",
              background: accent,
            }}
          />
        </div>
      )}
      {subtext && <div style={{ fontSize: 12, color: "#64748b" }}>{subtext}</div>}
    </div>
  );
}

function EmptyChart({ text = "Chưa có dữ liệu cho bộ lọc hiện tại" }) {
  return (
    <div
      style={{
        height: 260,
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
        color: "#64748b",
        background: "#f8fafc",
        borderRadius: 6,
        border: "1px dashed #cbd5e1",
        fontSize: 14,
      }}
    >
      {text}
    </div>
  );
}

export default function StatisticsPage() {
  const [filterOptions, setFilterOptions] = useState({ years: [], categories: [], feeItems: [] });
  const [draftFilter, setDraftFilter] = useState(EMPTY_FILTER);
  const [appliedFilter, setAppliedFilter] = useState(EMPTY_FILTER);

  const [tableFilter, setTableFilter] = useState(EMPTY_TABLE_FILTER);
  const [draftKeyword, setDraftKeyword] = useState("");

  const [overview, setOverview] = useState(null);
  const [monthlyStats, setMonthlyStats] = useState([]);
  const [categoryStats, setCategoryStats] = useState([]);
  const [campaigns, setCampaigns] = useState([]);
  const [detailPage, setDetailPage] = useState({
    items: [],
    page: 0,
    size: 10,
    totalElements: 0,
    totalPages: 0,
    summary: { totalDue: 0, totalPaid: 0, totalRemaining: 0, voluntaryCollected: 0 },
  });

  const [selectedCampaign, setSelectedCampaign] = useState(null);
  const [campaignLoading, setCampaignLoading] = useState(false);

  const [loadingDashboard, setLoadingDashboard] = useState(true);
  const [loadingTable, setLoadingTable] = useState(false);
  const [exportingFormat, setExportingFormat] = useState("");
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");

  const notifyError = useCallback((err) => {
    const msg = err?.response?.data?.message || err?.response?.data?.error || err?.message || "Không thể tải dữ liệu thống kê";
    setError(typeof msg === "string" ? msg : JSON.stringify(msg));
  }, []);

  const notifyMessage = useCallback((msg) => {
    setMessage(msg);
    setTimeout(() => setMessage(""), 5000);
  }, []);

  // Tải dữ liệu cho bộ lọc một lần
  useEffect(() => {
    statisticsApi
      .filters()
      .then((opts) => setFilterOptions(opts))
      .catch(notifyError);
  }, [notifyError]);

  // Tải tổng quan, biểu đồ, tổng hợp theo loại và các đợt đóng góp cùng lúc khi appliedFilter đổi
  const fetchDashboard = useCallback(async () => {
    setLoadingDashboard(true);
    setError("");
    try {
      const [ov, mo, cat, camp] = await Promise.all([
        statisticsApi.overview(appliedFilter),
        statisticsApi.monthly(appliedFilter),
        statisticsApi.byCategory(appliedFilter),
        statisticsApi.voluntaryCampaigns(appliedFilter),
      ]);
      setOverview(ov);
      setMonthlyStats(mo);
      setCategoryStats(cat);
      setCampaigns(camp);
    } catch (err) {
      notifyError(err);
    } finally {
      setLoadingDashboard(false);
    }
  }, [appliedFilter, notifyError]);

  useEffect(() => {
    fetchDashboard();
  }, [fetchDashboard]);

  // Tải bảng chi tiết mỗi khi appliedFilter hoặc tableFilter đổi
  const fetchDetails = useCallback(async () => {
    setLoadingTable(true);
    try {
      const data = await statisticsApi.details({
        ...appliedFilter,
        status: tableFilter.status,
        keyword: tableFilter.keyword,
        page: tableFilter.page,
        size: tableFilter.size,
        sortBy: tableFilter.sortBy,
        sortDir: tableFilter.sortDir,
      });
      setDetailPage(data);
    } catch (err) {
      notifyError(err);
    } finally {
      setLoadingTable(false);
    }
  }, [appliedFilter, tableFilter, notifyError]);

  useEffect(() => {
    fetchDetails();
  }, [fetchDetails]);

  const availableFeeItems = useMemo(() => {
    if (!draftFilter.category) return filterOptions.feeItems;
    return filterOptions.feeItems.filter((f) => f.category === draftFilter.category);
  }, [filterOptions.feeItems, draftFilter.category]);

  const handleApplyFilter = (e) => {
    e.preventDefault();
    if (draftFilter.fromDate && draftFilter.toDate && draftFilter.fromDate > draftFilter.toDate) {
      setError("Ngày bắt đầu không được lớn hơn ngày kết thúc.");
      return;
    }
    setError("");
    setSelectedCampaign(null);
    const toCash = draftFilter.dateMode === "PAYMENT_DATE";
    const hiddenSort = ["amountDue", "amountRemaining", "status"];
    setTableFilter((prev) => ({
      ...prev,
      page: 0,
      // Ở chế độ ngày thực thu, lọc trạng thái và các cột về nợ bị ẩn nên không áp dụng nữa
      status: toCash ? "" : prev.status,
      ...(toCash && hiddenSort.includes(prev.sortBy) ? { sortBy: "roomCode", sortDir: "asc" } : {}),
    }));
    setAppliedFilter({ ...draftFilter });
  };

  const handleResetFilter = () => {
    setError("");
    setDraftFilter(EMPTY_FILTER);
    setAppliedFilter(EMPTY_FILTER);
    setDraftKeyword("");
    setTableFilter(EMPTY_TABLE_FILTER);
    setSelectedCampaign(null);
  };

  const handleSearchTable = (e) => {
    e.preventDefault();
    setTableFilter((prev) => ({ ...prev, keyword: draftKeyword.trim(), page: 0 }));
  };

  const handleSort = (column) => {
    setTableFilter((prev) => ({
      ...prev,
      page: 0,
      sortBy: column,
      sortDir: prev.sortBy === column && prev.sortDir === "asc" ? "desc" : "asc",
    }));
  };

  const openCampaignDetail = async (feeItemId) => {
    setCampaignLoading(true);
    setError("");
    try {
      const detail = await statisticsApi.voluntaryCampaignDetail(feeItemId, appliedFilter);
      setSelectedCampaign(detail);
    } catch (err) {
      notifyError(err);
    } finally {
      setCampaignLoading(false);
    }
  };

  const handleExport = async (format) => {
    setExportingFormat(format);
    setError("");
    try {
      const filename = await statisticsApi.downloadReport(format, {
        ...appliedFilter,
        status: tableFilter.status,
        keyword: tableFilter.keyword,
        sortBy: tableFilter.sortBy,
        sortDir: tableFilter.sortDir,
      });
      notifyMessage(`Đã xuất báo cáo thành công: ${filename}`);
    } catch (err) {
      notifyError(err);
    } finally {
      setExportingFormat("");
    }
  };

  // Dữ liệu cho biểu đồ
  const categoryPieData = useMemo(
    () =>
      categoryStats
        .filter((c) => Number(c.totalCollected) > 0)
        .map((c) => ({
          name: c.categoryLabel,
          value: Number(c.totalCollected),
        })),
    [categoryStats]
  );

  const paymentStatusChartData = useMemo(() => {
    if (!overview || overview.totalHouseholds === 0) return [];
    return [
      { name: "Đã hoàn thành", count: overview.completedHouseholds, color: "#15803d" },
      { name: "Đóng một phần", count: overview.partialHouseholds, color: "#d97706" },
      { name: "Chưa đóng", count: overview.unpaidHouseholds, color: "#dc2626" },
    ];
  }, [overview]);

  const voluntaryChartData = useMemo(
    () =>
      campaigns.map((c) => ({
        name: c.name.length > 22 ? `${c.name.slice(0, 22)}...` : c.name,
        fullName: c.name,
        totalCollected: Number(c.totalCollected || 0),
        participatingHouseholds: c.participatingHouseholds,
      })),
    [campaigns]
  );

  const isPaymentDateMode = appliedFilter.dateMode === "PAYMENT_DATE";

  const sortIndicator = (col) => {
    if (tableFilter.sortBy !== col) return "";
    return tableFilter.sortDir === "asc" ? " ▲" : " ▼";
  };

  return (
    <div>
      <style>{`
        @media print {
          aside, header, .no-print { display: none !important; }
        }
      `}</style>

      {/* Tiêu đề */}
      <div
        style={{
          display: "flex",
          justifyContent: "space-between",
          alignItems: "center",
          flexWrap: "wrap",
          gap: 12,
          marginBottom: 16,
        }}
      >
        <div>
          <h1 style={{ margin: 0 }}>Thống kê & Báo cáo</h1>
          <p style={{ margin: "4px 0 0", color: "#64748b", fontSize: 14 }}>
            Tổng hợp hiện trạng thu phí, đóng góp tự nguyện và xuất báo cáo chung cư BlueMoon
          </p>
        </div>
        <div className="no-print" style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
          <button
            type="button"
            style={btnSuccess}
            disabled={Boolean(exportingFormat)}
            onClick={() => handleExport("excel")}
          >
            {exportingFormat === "excel" ? "Đang xuất Excel..." : "Xuất Excel (.xlsx)"}
          </button>
          <button
            type="button"
            style={btnPrimary}
            disabled={Boolean(exportingFormat)}
            onClick={() => handleExport("csv")}
          >
            {exportingFormat === "csv" ? "Đang xuất CSV..." : "Xuất CSV"}
          </button>
          <button type="button" style={btn} onClick={() => window.print()}>
            In báo cáo
          </button>
        </div>
      </div>

      {error && (
        <div style={{ ...box, background: "#fef2f2", borderColor: "#fecaca", color: "#b91c1c" }}>
          <strong>Lỗi:</strong> {error}
        </div>
      )}
      {message && (
        <div style={{ ...box, background: "#f0fdf4", borderColor: "#bbf7d0", color: "#15803d" }}>
          {message}
        </div>
      )}

      {/* Thanh lọc */}
      <form style={box} className="no-print" onSubmit={handleApplyFilter}>
        <div
          style={{
            display: "grid",
            gridTemplateColumns: "repeat(auto-fit, minmax(175px, 1fr))",
            gap: 12,
            marginBottom: 12,
          }}
        >
          <div>
            <label style={labelStyle}>Chế độ thời gian</label>
            <select
              style={inputStyle}
              value={draftFilter.dateMode}
              onChange={(e) => setDraftFilter({ ...draftFilter, dateMode: e.target.value })}
            >
              <option value="BILLING_PERIOD">Theo kỳ khoản thu</option>
              <option value="PAYMENT_DATE">Theo ngày thực thu</option>
            </select>
          </div>
          <div>
            <label style={labelStyle}>Năm</label>
            <select
              style={inputStyle}
              value={draftFilter.year}
              onChange={(e) => setDraftFilter({ ...draftFilter, year: e.target.value })}
            >
              <option value="">Tất cả các năm</option>
              {filterOptions.years.map((y) => (
                <option key={y} value={y}>
                  Năm {y}
                </option>
              ))}
            </select>
          </div>
          <div>
            <label style={labelStyle}>Tháng</label>
            <select
              style={inputStyle}
              value={draftFilter.month}
              onChange={(e) => setDraftFilter({ ...draftFilter, month: e.target.value })}
            >
              <option value="">Tất cả các tháng</option>
              {Array.from({ length: 12 }, (_, idx) => idx + 1).map((m) => (
                <option key={m} value={m}>
                  Tháng {m}
                </option>
              ))}
            </select>
          </div>
          <div>
            <label style={labelStyle}>Từ ngày</label>
            <input
              type="date"
              style={inputStyle}
              value={draftFilter.fromDate}
              onChange={(e) => setDraftFilter({ ...draftFilter, fromDate: e.target.value })}
            />
          </div>
          <div>
            <label style={labelStyle}>Đến ngày</label>
            <input
              type="date"
              style={inputStyle}
              value={draftFilter.toDate}
              onChange={(e) => setDraftFilter({ ...draftFilter, toDate: e.target.value })}
            />
          </div>
          <div>
            <label style={labelStyle}>Loại phí</label>
            <select
              style={inputStyle}
              value={draftFilter.category}
              onChange={(e) => setDraftFilter({ ...draftFilter, category: e.target.value, feeItemId: "" })}
            >
              <option value="">Tất cả loại phí</option>
              {filterOptions.categories.map((c) => (
                <option key={c.code} value={c.code}>
                  {c.label}
                </option>
              ))}
            </select>
          </div>
          <div>
            <label style={labelStyle}>Khoản thu / Đợt đóng góp</label>
            <select
              style={inputStyle}
              value={draftFilter.feeItemId}
              onChange={(e) => setDraftFilter({ ...draftFilter, feeItemId: e.target.value })}
            >
              <option value="">Tất cả khoản / đợt thu</option>
              {availableFeeItems.map((f) => (
                <option key={f.id} value={f.id}>
                  {f.name}
                </option>
              ))}
            </select>
          </div>
        </div>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 8 }}>
          <span style={{ fontSize: 12, color: "#64748b" }}>
            {draftFilter.dateMode === "PAYMENT_DATE"
              ? "Chế độ Theo ngày thực thu: thống kê dòng tiền thực tế thu được dựa trên ngày giao dịch thanh toán."
              : "Chế độ Theo kỳ khoản thu: thống kê nghĩa vụ phải thu và số đã thu theo kỳ/tháng phát sinh khoản thu."}
          </span>
          <div style={{ display: "flex", gap: 8 }}>
            <button type="submit" style={btnPrimary}>
              Áp dụng bộ lọc
            </button>
            <button type="button" style={btn} onClick={handleResetFilter}>
              Xóa bộ lọc
            </button>
          </div>
        </div>
      </form>

      {loadingDashboard && <div style={box}>Đang tải dữ liệu thống kê...</div>}

      {/* Thẻ số liệu tổng quan */}
      {/* Theo ngày thực thu: chỉ hiện tiền đã về quỹ; các chỉ số về nợ thuộc chế độ Theo kỳ khoản thu */}
      {!loadingDashboard && overview && isPaymentDateMode && (
        <div
          style={{
            display: "grid",
            gridTemplateColumns: "repeat(auto-fit, minmax(210px, 1fr))",
            gap: 12,
            marginBottom: 16,
          }}
        >
          <KpiCard
            title="Tổng tiền thực thu"
            value={moneyVnd(overview.totalCollectedAll)}
            subtext="Tiền về quỹ trong khoảng thời gian đã chọn"
            accent="#1d4ed8"
          />
          <KpiCard
            title="Phí bắt buộc đã thu"
            value={moneyVnd(overview.totalCollected)}
            subtext="Dịch vụ, quản lý, gửi xe, điện, nước, internet"
            accent="#334155"
          />
          <KpiCard
            title="Đóng góp tự nguyện đã nhận"
            value={moneyVnd(overview.voluntaryCollected)}
            subtext={`${overview.voluntaryParticipatingHouseholds} hộ tham gia`}
            accent="#15803d"
          />
          <KpiCard
            title="Số lượt nộp tiền"
            value={`${overview.paymentCount} lượt`}
            subtext="Số lần nộp tiền được ghi nhận"
            accent="#0284c7"
          />
        </div>
      )}

      {!loadingDashboard && overview && !isPaymentDateMode && (
        <>
          <div
            style={{
              display: "grid",
              gridTemplateColumns: "repeat(auto-fit, minmax(210px, 1fr))",
              gap: 12,
              marginBottom: 12,
            }}
          >
            <KpiCard
              title="Tổng phải thu (bắt buộc)"
              value={overview.voluntaryOnlyScope ? "Không bắt buộc" : moneyVnd(overview.totalDue)}
              subtext={
                overview.voluntaryOnlyScope
                  ? "Khoản tự nguyện không áp chỉ tiêu nợ"
                  : isPaymentDateMode
                  ? "Tính theo kỳ của khoản thu, giống chế độ Theo kỳ khoản thu"
                  : "Phí dịch vụ, quản lý và các khoản bắt buộc"
              }
              accent="#334155"
            />
            <KpiCard
              title="Tổng đã thu (bắt buộc)"
              value={moneyVnd(overview.totalCollected)}
              subtext={`Tổng thực thu (gồm tự nguyện): ${moneyVnd(overview.totalCollectedAll)}`}
              accent="#1d4ed8"
            />
            <KpiCard
              title="Còn phải thu"
              value={overview.voluntaryOnlyScope ? "0 VNĐ" : moneyVnd(overview.totalRemaining)}
              subtext={overview.voluntaryOnlyScope ? "Đóng góp tự nguyện không tính nợ" : "Phải thu trừ đã thu"}
              accent="#dc2626"
            />
            <KpiCard
              title="Tỷ lệ thu phí"
              value={overview.voluntaryOnlyScope ? "—" : `${overview.collectionRate}%`}
              progress={overview.voluntaryOnlyScope ? undefined : overview.collectionRate}
              subtext={overview.voluntaryOnlyScope ? "Không áp dụng cho khoản tự nguyện" : "Tổng đã thu / Tổng phải thu"}
              accent="#0284c7"
            />
            <KpiCard
              title="Số hộ đã hoàn thành"
              value={`${overview.completedHouseholds} / ${overview.totalHouseholds}`}
              progress={overview.totalHouseholds > 0 ? overview.householdCompletionRate : undefined}
              subtext={`Tỷ lệ hoàn thành: ${overview.householdCompletionRate}%`}
              accent="#15803d"
            />
            <KpiCard
              title="Số hộ chưa hoàn thành"
              value={String(overview.incompleteHouseholds)}
              subtext={`Đóng 1 phần: ${overview.partialHouseholds} · Chưa đóng: ${overview.unpaidHouseholds}`}
              accent="#d97706"
            />
          </div>

          <div
            style={{
              ...box,
              background: "#f8fafc",
              display: "flex",
              justifyContent: "space-between",
              flexWrap: "wrap",
              gap: 12,
              fontSize: 14,
            }}
          >
            <span>
              <strong>Đóng góp tự nguyện đã nhận:</strong>{" "}
              <span style={{ color: "#15803d", fontWeight: 700 }}>{moneyVnd(overview.voluntaryCollected)}</span>
            </span>
            <span>
              <strong>Số hộ tham gia đóng góp tự nguyện:</strong> {overview.voluntaryParticipatingHouseholds} hộ
            </span>
            <span>
              <strong>Tổng lượt giao dịch thành công:</strong> {overview.paymentCount} lượt
            </span>
          </div>
        </>
      )}

      {/* Lưới 4 biểu đồ */}
      {!loadingDashboard && (
        <div
          style={{
            display: "grid",
            gridTemplateColumns: "repeat(auto-fit, minmax(min(100%, 420px), 1fr))",
            gap: 16,
            marginBottom: 16,
          }}
        >
          {/* Biểu đồ 1: theo tháng */}
          <div style={{ ...box, marginBottom: 0, minWidth: 0 }}>
            <h3 style={{ marginTop: 0 }}>
              1. Tình hình thu phí theo tháng ({isPaymentDateMode ? "Ngày thực thu" : "Kỳ khoản thu"})
            </h3>
            {monthlyStats.length === 0 ? (
              <EmptyChart />
            ) : (
              <div style={{ width: "100%", height: 280 }}>
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={monthlyStats} margin={{ top: 10, right: 16, left: 4, bottom: 5 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                    <XAxis dataKey="period" fontSize={12} />
                    <YAxis tickFormatter={compactVnd} fontSize={12} />
                    <Tooltip formatter={(val) => moneyVnd(val)} />
                    <Legend />
                    {!isPaymentDateMode && (
                      <Bar dataKey="totalDue" name="Phải thu (bắt buộc)" fill="#94a3b8" radius={[4, 4, 0, 0]} />
                    )}
                    <Bar dataKey="totalCollected" name="Đã thu (bắt buộc)" fill="#1d4ed8" radius={[4, 4, 0, 0]} />
                    <Bar dataKey="voluntaryCollected" name="Đóng góp tự nguyện" fill="#15803d" radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            )}
          </div>

          {/* Biểu đồ 2: tỷ trọng theo loại phí */}
          <div style={{ ...box, marginBottom: 0, minWidth: 0 }}>
            <h3 style={{ marginTop: 0 }}>2. Cơ cấu tiền đã thu theo loại phí</h3>
            {categoryPieData.length === 0 ? (
              <EmptyChart />
            ) : (
              <div style={{ width: "100%", height: 280 }}>
                <ResponsiveContainer width="100%" height="100%">
                  <PieChart>
                    <Pie
                      data={categoryPieData}
                      dataKey="value"
                      nameKey="name"
                      cx="50%"
                      cy="50%"
                      innerRadius={55}
                      outerRadius={92}
                      paddingAngle={2}
                      label={({ percent }) => `${(percent * 100).toFixed(1)}%`}
                    >
                      {categoryPieData.map((entry, idx) => (
                        <Cell key={entry.name} fill={CHART_COLORS[idx % CHART_COLORS.length]} />
                      ))}
                    </Pie>
                    <Tooltip formatter={(val) => moneyVnd(val)} />
                    <Legend />
                  </PieChart>
                </ResponsiveContainer>
              </div>
            )}
          </div>

          {/* Biểu đồ 3: tình hình nộp của các hộ (chỉ ở chế độ theo kỳ, vì là số liệu về nợ) */}
          {!isPaymentDateMode && (
          <div style={{ ...box, marginBottom: 0, minWidth: 0 }}>
            <h3 style={{ marginTop: 0 }}>3. Tình hình thanh toán của các hộ (phí bắt buộc)</h3>
            {paymentStatusChartData.length === 0 ? (
              <EmptyChart text="Không có dữ liệu nghĩa vụ hộ gia đình trong bộ lọc này" />
            ) : (
              <div style={{ width: "100%", height: 280 }}>
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={paymentStatusChartData} margin={{ top: 10, right: 16, left: 4, bottom: 5 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                    <XAxis dataKey="name" fontSize={12} />
                    <YAxis allowDecimals={false} fontSize={12} />
                    <Tooltip formatter={(val) => `${val} hộ`} />
                    <Bar dataKey="count" name="Số hộ" radius={[4, 4, 0, 0]}>
                      {paymentStatusChartData.map((entry) => (
                        <Cell key={entry.name} fill={entry.color} />
                      ))}
                    </Bar>
                  </BarChart>
                </ResponsiveContainer>
              </div>
            )}
          </div>
          )}

          {/* Biểu đồ 4: các đợt đóng góp */}
          <div style={{ ...box, marginBottom: 0, minWidth: 0 }}>
            <h3 style={{ marginTop: 0 }}>4. So sánh đóng góp tự nguyện theo từng đợt</h3>
            {voluntaryChartData.length === 0 ? (
              <EmptyChart text="Chưa có đợt đóng góp tự nguyện trong bộ lọc này" />
            ) : (
              <div style={{ width: "100%", height: 280 }}>
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={voluntaryChartData} margin={{ top: 10, right: 16, left: 4, bottom: 5 }}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                    <XAxis dataKey="name" fontSize={12} />
                    <YAxis tickFormatter={compactVnd} fontSize={12} />
                    <Tooltip
                      formatter={(val, name) =>
                        name === "totalCollected" ? [moneyVnd(val), "Tổng nhận được"] : [val, name]
                      }
                      labelFormatter={(_, payload) => payload?.[0]?.payload?.fullName || ""}
                    />
                    <Bar dataKey="totalCollected" name="Tổng nhận được" fill="#0f766e" radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Tổng hợp theo loại + các đợt đóng góp */}
      {!loadingDashboard && (
        <div
          style={{
            display: "grid",
            gridTemplateColumns: "repeat(auto-fit, minmax(min(100%, 420px), 1fr))",
            gap: 16,
            marginBottom: 16,
          }}
        >
          {/* Bảng theo loại phí */}
          <div style={{ ...box, marginBottom: 0, overflowX: "auto" }}>
            <h3 style={{ marginTop: 0 }}>Thống kê theo loại phí</h3>
            <table style={tableStyle}>
              <thead>
                <tr>
                  <th style={thStyle}>Loại phí</th>
                  <th style={thStyle}>Tính chất</th>
                  {isPaymentDateMode ? (
                    <>
                      <th style={{ ...thStyle, textAlign: "right" }}>Đã thu</th>
                      <th style={{ ...thStyle, textAlign: "right" }}>Số hộ nộp</th>
                      <th style={{ ...thStyle, textAlign: "right" }}>Số lượt nộp</th>
                    </>
                  ) : (
                    <>
                      <th style={{ ...thStyle, textAlign: "right" }}>Phải thu</th>
                      <th style={{ ...thStyle, textAlign: "right" }}>Đã thu</th>
                      <th style={{ ...thStyle, textAlign: "right" }}>Còn thiếu</th>
                      <th style={{ ...thStyle, textAlign: "right" }}>Tỷ lệ / Tham gia</th>
                    </>
                  )}
                </tr>
              </thead>
              <tbody>
                {categoryStats.map((cat) => (
                  <tr key={cat.category}>
                    <td style={tdStyle}>
                      <strong>{cat.categoryLabel}</strong>
                    </td>
                    <td style={tdStyle}>{cat.mandatory ? "Bắt buộc" : "Tự nguyện"}</td>
                    {isPaymentDateMode ? (
                      <>
                        <td style={{ ...tdStyle, textAlign: "right", fontWeight: 600 }}>{moneyVnd(cat.totalCollected)}</td>
                        <td style={{ ...tdStyle, textAlign: "right" }}>{cat.participatingHouseholds} hộ</td>
                        <td style={{ ...tdStyle, textAlign: "right" }}>{cat.paymentCount} lượt</td>
                      </>
                    ) : (
                    <>
                    <td style={{ ...tdStyle, textAlign: "right" }}>
                      {cat.mandatory && cat.totalDue !== null ? moneyVnd(cat.totalDue) : "Không bắt buộc"}
                    </td>
                    <td style={{ ...tdStyle, textAlign: "right", fontWeight: 600 }}>
                      {moneyVnd(cat.totalCollected)}
                    </td>
                    <td style={{ ...tdStyle, textAlign: "right" }}>
                      {cat.mandatory && cat.totalRemaining !== null ? moneyVnd(cat.totalRemaining) : "—"}
                    </td>
                    <td style={{ ...tdStyle, textAlign: "right" }}>
                      {cat.mandatory ? `${cat.collectionRate}%` : `${cat.participatingHouseholds} hộ tham gia`}
                    </td>
                    </>
                    )}
                  </tr>
                ))}
                {categoryStats.length === 0 && (
                  <tr>
                    <td style={tdStyle} colSpan={6}>
                      Chưa có dữ liệu theo loại phí.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>

          {/* Danh sách đợt đóng góp */}
          <div style={{ ...box, marginBottom: 0, overflowX: "auto" }}>
            <h3 style={{ marginTop: 0 }}>Thống kê các đợt đóng góp tự nguyện</h3>
            <table style={tableStyle}>
              <thead>
                <tr>
                  <th style={thStyle}>Tên đợt đóng góp</th>
                  <th style={thStyle}>Thời gian / Kỳ</th>
                  <th style={{ ...thStyle, textAlign: "right" }}>Số hộ</th>
                  <th style={{ ...thStyle, textAlign: "right" }}>Số lượt</th>
                  <th style={{ ...thStyle, textAlign: "right" }}>Tổng tiền nhận</th>
                  <th style={thStyle} className="no-print">
                    Chi tiết
                  </th>
                </tr>
              </thead>
              <tbody>
                {campaigns.map((camp) => (
                  <tr key={camp.feeItemId}>
                    <td style={tdStyle}>
                      <strong>{camp.name}</strong>
                    </td>
                    <td style={tdStyle}>
                      {camp.billingCycle || "—"}
                      {(camp.startDate || camp.endDate) && (
                        <div style={{ fontSize: 12, color: "#64748b" }}>
                          {camp.startDate || "?"} → {camp.endDate || "Không giới hạn"}
                        </div>
                      )}
                    </td>
                    <td style={{ ...tdStyle, textAlign: "right" }}>{camp.participatingHouseholds}</td>
                    <td style={{ ...tdStyle, textAlign: "right" }}>{camp.contributionCount}</td>
                    <td style={{ ...tdStyle, textAlign: "right", fontWeight: 600, color: "#15803d" }}>
                      {moneyVnd(camp.totalCollected)}
                    </td>
                    <td style={tdStyle} className="no-print">
                      <button type="button" style={btn} onClick={() => openCampaignDetail(camp.feeItemId)}>
                        Xem hộ đóng góp
                      </button>
                    </td>
                  </tr>
                ))}
                {campaigns.length === 0 && (
                  <tr>
                    <td style={tdStyle} colSpan={6}>
                      Chưa có đợt đóng góp tự nguyện nào.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Chi tiết đợt đóng góp đang chọn */}
      {(campaignLoading || selectedCampaign) && (
        <div style={{ ...box, borderColor: "#93c5fd", background: "#f8fafc" }}>
          <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 8 }}>
            <h3 style={{ margin: 0 }}>
              {campaignLoading
                ? "Đang tải chi tiết đợt đóng góp..."
                : `Chi tiết đợt đóng góp: ${selectedCampaign.summary.name}`}
            </h3>
            <button type="button" style={btn} className="no-print" onClick={() => setSelectedCampaign(null)}>
              Đóng
            </button>
          </div>

          {selectedCampaign && (
            <>
              <p style={{ fontSize: 14, color: "#475569", marginTop: 0 }}>
                Kỳ/Đợt: <strong>{selectedCampaign.summary.billingCycle || "—"}</strong> · Thời gian:{" "}
                <strong>
                  {selectedCampaign.summary.startDate || "?"} →{" "}
                  {selectedCampaign.summary.endDate || "Không giới hạn"}
                </strong>{" "}
                · Số hộ tham gia: <strong>{selectedCampaign.summary.participatingHouseholds}</strong> · Tổng nhận:{" "}
                <strong style={{ color: "#15803d" }}>{moneyVnd(selectedCampaign.summary.totalCollected)}</strong> (
                {selectedCampaign.summary.contributionCount} lần đóng góp)
              </p>
              <div style={{ overflowX: "auto", background: "#fff", borderRadius: 6 }}>
                <table style={tableStyle}>
                  <thead>
                    <tr>
                      <th style={thStyle}>Mã căn hộ</th>
                      <th style={thStyle}>Chủ hộ</th>
                      <th style={thStyle}>Điện thoại</th>
                      <th style={{ ...thStyle, textAlign: "right" }}>Số lần đóng góp</th>
                      <th style={{ ...thStyle, textAlign: "right" }}>Tổng tiền đã đóng</th>
                      <th style={thStyle}>Lần đóng gần nhất</th>
                      <th style={thStyle}>Ghi chú</th>
                    </tr>
                  </thead>
                  <tbody>
                    {selectedCampaign.contributors.map((row) => (
                      <tr key={row.householdId}>
                        <td style={tdStyle}>{row.roomCode}</td>
                        <td style={tdStyle}>{row.headOfHousehold}</td>
                        <td style={tdStyle}>{row.phone || "—"}</td>
                        <td style={{ ...tdStyle, textAlign: "right" }}>{row.paymentCount}</td>
                        <td style={{ ...tdStyle, textAlign: "right", fontWeight: 600 }}>
                          {moneyVnd(row.totalContributed)}
                        </td>
                        <td style={tdStyle}>{formatDateTime(row.lastPaidAt)}</td>
                        <td style={tdStyle}>{row.notes || "—"}</td>
                      </tr>
                    ))}
                    {selectedCampaign.contributors.length === 0 && (
                      <tr>
                        <td style={tdStyle} colSpan={7}>
                          Chưa có hộ nào đóng góp cho đợt này trong phạm vi bộ lọc.
                        </td>
                      </tr>
                    )}
                  </tbody>
                </table>
              </div>
            </>
          )}
        </div>
      )}

      {/* Bảng báo cáo chi tiết */}
      <div style={box}>
        <div
          style={{
            display: "flex",
            justifyContent: "space-between",
            alignItems: "center",
            flexWrap: "wrap",
            gap: 8,
            marginBottom: 12,
          }}
        >
          <h3 style={{ margin: 0 }}>Bảng dữ liệu báo cáo chi tiết ({detailPage.totalElements} dòng)</h3>
          <div className="no-print" style={{ display: "flex", gap: 8, flexWrap: "wrap", alignItems: "center" }}>
            <form onSubmit={handleSearchTable} style={{ display: "flex", gap: 6 }}>
              <input
                style={{ ...inputStyle, width: 220 }}
                placeholder="Tìm mã căn hộ, chủ hộ..."
                value={draftKeyword}
                onChange={(e) => setDraftKeyword(e.target.value)}
              />
              <button type="submit" style={btnPrimary}>
                Tìm
              </button>
            </form>
            {!isPaymentDateMode && (
            <select
              style={{ ...inputStyle, width: 170 }}
              value={tableFilter.status}
              onChange={(e) => setTableFilter((prev) => ({ ...prev, status: e.target.value, page: 0 }))}
            >
              <option value="">Mọi trạng thái</option>
              <option value="PAID">Đã thanh toán</option>
              <option value="PARTIAL">Thanh toán một phần</option>
              <option value="UNPAID">Chưa thanh toán</option>
            </select>
            )}
            <select
              style={{ ...inputStyle, width: 110 }}
              value={tableFilter.size}
              onChange={(e) =>
                setTableFilter((prev) => ({ ...prev, size: Number(e.target.value), page: 0 }))
              }
            >
              <option value={10}>10 / trang</option>
              <option value={20}>20 / trang</option>
              <option value={50}>50 / trang</option>
            </select>
          </div>
        </div>

        {loadingTable && <p style={{ color: "#64748b" }}>Đang cập nhật bảng báo cáo...</p>}

        <div style={{ overflowX: "auto" }}>
          <table style={tableStyle}>
            <thead>
              <tr>
                <th style={{ ...thStyle, cursor: "pointer" }} onClick={() => handleSort("roomCode")}>
                  Mã căn hộ{sortIndicator("roomCode")}
                </th>
                <th style={{ ...thStyle, cursor: "pointer" }} onClick={() => handleSort("headOfHousehold")}>
                  Chủ hộ{sortIndicator("headOfHousehold")}
                </th>
                <th style={{ ...thStyle, cursor: "pointer" }} onClick={() => handleSort("feeItemName")}>
                  Tên khoản thu{sortIndicator("feeItemName")}
                </th>
                <th style={{ ...thStyle, cursor: "pointer" }} onClick={() => handleSort("category")}>
                  Loại khoản thu{sortIndicator("category")}
                </th>
                <th style={{ ...thStyle, cursor: "pointer" }} onClick={() => handleSort("periodLabel")}>
                  Tháng / Đợt thu{sortIndicator("periodLabel")}
                </th>
                {!isPaymentDateMode && (
                <th
                  style={{ ...thStyle, textAlign: "right", cursor: "pointer" }}
                  onClick={() => handleSort("amountDue")}
                >
                  Phải đóng{sortIndicator("amountDue")}
                </th>
                )}
                <th
                  style={{ ...thStyle, textAlign: "right", cursor: "pointer" }}
                  onClick={() => handleSort("amountPaid")}
                >
                  {isPaymentDateMode ? "Đã nộp trong khoảng" : "Đã đóng"}{sortIndicator("amountPaid")}
                </th>
                {!isPaymentDateMode && (
                <>
                <th
                  style={{ ...thStyle, textAlign: "right", cursor: "pointer" }}
                  onClick={() => handleSort("amountRemaining")}
                >
                  Còn thiếu{sortIndicator("amountRemaining")}
                </th>
                <th style={{ ...thStyle, cursor: "pointer" }} onClick={() => handleSort("status")}>
                  Trạng thái{sortIndicator("status")}
                </th>
                </>
                )}
                <th style={{ ...thStyle, cursor: "pointer" }} onClick={() => handleSort("lastPaidAt")}>
                  GD gần nhất{sortIndicator("lastPaidAt")}
                </th>
              </tr>
            </thead>
            <tbody>
              {detailPage.items.map((r) => (
                <tr key={r.collectionId}>
                  <td style={tdStyle}>
                    <strong>{r.roomCode}</strong>
                  </td>
                  <td style={tdStyle}>{r.headOfHousehold}</td>
                  <td style={tdStyle}>{r.feeItemName}</td>
                  <td style={tdStyle}>{r.categoryLabel}</td>
                  <td style={tdStyle}>{r.periodLabel}</td>
                  {!isPaymentDateMode && (
                  <td style={{ ...tdStyle, textAlign: "right" }}>
                    {r.amountDue !== null ? moneyVnd(r.amountDue) : "Tự nguyện"}
                  </td>
                  )}
                  <td style={{ ...tdStyle, textAlign: "right", fontWeight: 600 }}>{moneyVnd(r.amountPaid)}</td>
                  {!isPaymentDateMode && (
                  <>
                  <td style={{ ...tdStyle, textAlign: "right" }}>
                    {r.billingType === "VOLUNTARY" ? "—" : moneyVnd(r.amountRemaining)}
                  </td>
                  <td style={tdStyle}>
                    <StatusBadge status={r.status} billingType={r.billingType} />
                  </td>
                  </>
                  )}
                  <td style={tdStyle}>{formatDateTime(r.lastPaidAt)}</td>
                </tr>
              ))}
              {!loadingTable && detailPage.items.length === 0 && (
                <tr>
                  <td style={{ ...tdStyle, textAlign: "center", color: "#64748b", padding: 24 }} colSpan={isPaymentDateMode ? 7 : 10}>
                    Không có dữ liệu báo cáo phù hợp với bộ lọc hiện tại.
                  </td>
                </tr>
              )}
            </tbody>
            {detailPage.totalElements > 0 && (
              <tfoot>
                <tr style={{ background: "#f8fafc", fontWeight: 700 }}>
                  <td style={tdStyle} colSpan={5}>
                    Tổng theo bộ lọc ({detailPage.totalElements} bản ghi) — Đóng góp tự nguyện:{" "}
                    {moneyVnd(detailPage.summary.voluntaryCollected)}
                  </td>
                  {!isPaymentDateMode && (
                    <td style={{ ...tdStyle, textAlign: "right" }}>{moneyVnd(detailPage.summary.totalDue)}</td>
                  )}
                  <td style={{ ...tdStyle, textAlign: "right" }}>
                    {moneyVnd(
                      Number(detailPage.summary.totalPaid || 0) +
                        Number(detailPage.summary.voluntaryCollected || 0)
                    )}
                  </td>
                  {!isPaymentDateMode && (
                    <td style={{ ...tdStyle, textAlign: "right" }}>{moneyVnd(detailPage.summary.totalRemaining)}</td>
                  )}
                  <td style={tdStyle} colSpan={isPaymentDateMode ? 1 : 2} />
                </tr>
              </tfoot>
            )}
          </table>
        </div>

        {/* Phân trang */}
        {detailPage.totalPages > 0 && (
          <div
            className="no-print"
            style={{
              display: "flex",
              justifyContent: "space-between",
              alignItems: "center",
              marginTop: 12,
              flexWrap: "wrap",
              gap: 8,
            }}
          >
            <span style={{ fontSize: 13, color: "#64748b" }}>
              Trang {detailPage.page + 1} / {detailPage.totalPages} · Tổng {detailPage.totalElements} dòng
            </span>
            <div style={{ display: "flex", gap: 6 }}>
              <button
                type="button"
                style={btn}
                disabled={detailPage.page <= 0}
                onClick={() => setTableFilter((prev) => ({ ...prev, page: prev.page - 1 }))}
              >
                ← Trước
              </button>
              <button
                type="button"
                style={btn}
                disabled={detailPage.page + 1 >= detailPage.totalPages}
                onClick={() => setTableFilter((prev) => ({ ...prev, page: prev.page + 1 }))}
              >
                Sau →
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
