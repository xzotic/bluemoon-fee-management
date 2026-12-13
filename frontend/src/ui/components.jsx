import React, { useEffect, useState } from "react";
import { flushSync } from "react-dom";
import { input } from "./theme";

/**
 * Bắt lỗi khi một trang bị crash lúc render (ví dụ dữ liệu sai cấu trúc) để người dùng thấy thông báo
 * và menu vẫn dùng được, thay vì màn hình trắng.
 */
export class ErrorBoundary extends React.Component {
  constructor(props) {
    super(props);
    this.state = { error: null };
  }

  static getDerivedStateFromError(error) {
    return { error };
  }

  componentDidCatch(error, info) {
    console.error("Trang bị lỗi khi hiển thị:", error, info.componentStack);
  }

  render() {
    if (!this.state.error) return this.props.children;
    return (
      <div className="error-panel" role="alert">
        <h3>Trang này gặp sự cố</h3>
        <p>Dữ liệu có thể chưa đúng định dạng hoặc máy chủ đang gặp lỗi. Hãy thử lại; nếu vẫn lỗi, báo cho người quản trị hệ thống.</p>
        <p className="error-detail">{String(this.state.error?.message || this.state.error)}</p>
        <button className="error-retry" onClick={() => this.setState({ error: null })}>Thử lại</button>
      </div>
    );
  }
}

export function PageHeader({ title, subtitle, actions }) {
  return (
    <div className="page-header">
      <div>
        <h2>{title}</h2>
        {subtitle && <p>{subtitle}</p>}
      </div>
      {actions && <div className="page-actions no-print">{actions}</div>}
    </div>
  );
}

/** Ô tìm nhanh trên một danh sách: lọc ngay khi gõ, không phân biệt dấu (xem utils/search.js). */
export function SearchInput({ value, onChange, placeholder, style }) {
  return (
    <input
      className="no-print"
      type="search"
      style={{ ...input, maxWidth: 380, marginBottom: 10, ...style }}
      value={value}
      onChange={(e) => onChange(e.target.value)}
      placeholder={placeholder}
      aria-label={placeholder}
    />
  );
}

/** Thanh tab. tabs = [{ id, label }]; trang tự giữ id đang chọn trong state của mình. */
export function Tabs({ tabs, value, onChange }) {
  return (
    <div className="tabs no-print" role="tablist">
      {tabs.map((t) => (
        <button key={t.id} role="tab" aria-selected={value === t.id}
          className={`tab${value === t.id ? " active" : ""}`} onClick={() => onChange(t.id)}>
          {t.label}
        </button>
      ))}
    </div>
  );
}

/** Các dòng xám giữ chỗ trong bảng khi dữ liệu đang tải. */
export function SkeletonRows({ cols, rows = 5 }) {
  return Array.from({ length: rows }, (_, r) => (
    <tr key={r} aria-hidden="true">
      {Array.from({ length: cols }, (_, c) => (
        <td key={c} style={{ padding: "13px 12px", borderBottom: "1px solid #eef2f7" }}>
          <span className="skeleton" style={{ width: `${55 + ((r * 7 + c * 13) % 40)}%` }} />
        </td>
      ))}
    </tr>
  ));
}

const PAGE_SIZES = [10, 25, 50];

/**
 * Chia danh sách thành trang. Khi in thì hiện toàn bộ danh sách, nên nút "In" vẫn in đủ mọi dòng.
 *   const pager = usePagination(rows);   rows -> pager.items,   <Pagination pager={pager} /> đặt dưới bảng
 */
export function usePagination(items, initialSize = 10) {
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(initialSize);
  const [printing, setPrinting] = useState(false);

  useEffect(() => {
    const before = () => flushSync(() => setPrinting(true));
    const after = () => setPrinting(false);
    window.addEventListener("beforeprint", before);
    window.addEventListener("afterprint", after);
    return () => {
      window.removeEventListener("beforeprint", before);
      window.removeEventListener("afterprint", after);
    };
  }, []);

  const total = items.length;
  const pageCount = Math.max(1, Math.ceil(total / pageSize));
  const current = Math.min(page, pageCount);
  const start = (current - 1) * pageSize;
  return {
    items: printing ? items : items.slice(start, start + pageSize),
    total,
    page: current,
    pageSize,
    pageCount,
    start,
    setPage,
    setPageSize: (n) => {
      setPageSize(n);
      setPage(1);
    },
  };
}

function pageNumbers(page, pageCount) {
  const wanted = new Set([1, pageCount, page - 1, page, page + 1]);
  const list = [...wanted].filter((n) => n >= 1 && n <= pageCount).sort((a, b) => a - b);
  const out = [];
  list.forEach((n, i) => {
    if (i > 0 && n - list[i - 1] > 1) out.push("gap" + n);
    out.push(n);
  });
  return out;
}

export function Pagination({ pager }) {
  if (pager.total <= PAGE_SIZES[0]) return null;
  const from = pager.start + 1;
  const to = Math.min(pager.start + pager.pageSize, pager.total);
  return (
    <div className="pagination no-print">
      <span className="pagination-info">Hiển thị {from}–{to} / {pager.total}</span>
      <div className="pagination-controls">
        <select aria-label="Số dòng mỗi trang" value={pager.pageSize}
          onChange={(e) => pager.setPageSize(Number(e.target.value))}>
          {PAGE_SIZES.map((n) => <option key={n} value={n}>{n} dòng/trang</option>)}
        </select>
        <button className="page-btn" disabled={pager.page <= 1} aria-label="Trang trước"
          onClick={() => pager.setPage(pager.page - 1)}>‹</button>
        {pageNumbers(pager.page, pager.pageCount).map((n) =>
          typeof n === "string"
            ? <span key={n} className="page-gap">…</span>
            : (
              <button key={n} className={`page-btn${n === pager.page ? " current" : ""}`}
                aria-current={n === pager.page ? "page" : undefined} onClick={() => pager.setPage(n)}>
                {n}
              </button>
            ))}
        <button className="page-btn" disabled={pager.page >= pager.pageCount} aria-label="Trang sau"
          onClick={() => pager.setPage(pager.page + 1)}>›</button>
      </div>
    </div>
  );
}
