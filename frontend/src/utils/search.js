// So khớp không phân biệt hoa thường và dấu: gõ "nguyen" vẫn tìm được "Nguyễn", "p05" tìm được "P0501".
export const fold = (v) =>
  String(v ?? "").normalize("NFD").replace(/[̀-ͯ]/g, "").replace(/đ/g, "d").replace(/Đ/g, "D").toLowerCase();

export const matches = (query, ...fields) => {
  const q = fold(query.trim());
  return !q || fields.some((f) => fold(f).includes(q));
};

// "3 / 36" khi đang lọc, "36" khi không.
export const countLabel = (shown, all, query) => (query.trim() ? `${shown} / ${all}` : `${all}`);
