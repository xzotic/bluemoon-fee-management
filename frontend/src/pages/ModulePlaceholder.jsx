import React from "react";

// Temporary page. The module owner replaces it with the real page.
export default function ModulePlaceholder({ title, owner }) {
  return (
    <div>
      <h2>{title}</h2>
      <p>This module is not built yet.</p>
      <p style={{ color: "#64748b" }}>Owner: {owner}</p>
    </div>
  );
}
