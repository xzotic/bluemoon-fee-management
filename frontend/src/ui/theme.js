// Shared look of forms, buttons and tables. Pages used to copy these objects; one place keeps them consistent.
// Colors that are not here come from the CSS variables in index.css.

export const box = { border: "1px solid #e3e8f0", borderRadius: 12, padding: 20, marginBottom: 16, background: "#fff" };

export const btn = {
  padding: "7px 14px",
  borderRadius: 8,
  border: "1px solid #cbd5e1",
  background: "#fff",
  color: "#1e293b",
  cursor: "pointer",
  marginRight: 8,
  fontWeight: 500,
  lineHeight: 1.4,
};
export const btnPrimary = { ...btn, background: "#1d4ed8", color: "#fff", borderColor: "#1d4ed8" };
// Destructive actions sit quietly in tables; the confirmation dialog is where red becomes solid.
export const btnDanger = { ...btn, color: "#b91c1c", borderColor: "#fecaca", background: "#fff" };

export const input = {
  padding: "8px 12px",
  border: "1px solid #cbd5e1",
  borderRadius: 8,
  width: "100%",
  boxSizing: "border-box",
  background: "#fff",
};
export const label = { display: "block", fontSize: 13, fontWeight: 500, color: "#475569", marginBottom: 5 };

export const table = { width: "100%", borderCollapse: "collapse", fontSize: 14 };
export const th = {
  textAlign: "left",
  padding: "10px 12px",
  borderBottom: "1px solid #e3e8f0",
  background: "#f8fafc",
  color: "#475569",
  fontSize: 12.5,
  fontWeight: 600,
  letterSpacing: ".02em",
  whiteSpace: "nowrap",
};
export const td = { padding: "11px 12px", borderBottom: "1px solid #eef2f7" };
export const right = { textAlign: "right" };
