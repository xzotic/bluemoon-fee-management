import api from "./authApi";

function cleanParams(params = {}) {
  const cleaned = {};
  Object.entries(params).forEach(([key, value]) => {
    if (value !== undefined && value !== null && String(value).trim() !== "") {
      cleaned[key] = value;
    }
  });
  return cleaned;
}

function buildFallbackFilename(params, ext) {
  const parts = ["bluemoon-bao-cao-thu-phi"];
  if (params.year) {
    parts.push(String(params.year));
    if (params.month) {
      parts.push(String(params.month).padStart(2, "0"));
    }
  } else if (params.fromDate || params.toDate) {
    parts.push(`${params.fromDate || "start"}_${params.toDate || "end"}`);
  }
  if (params.category) {
    parts.push(String(params.category).toLowerCase());
  }
  return `${parts.join("-")}.${ext}`;
}

function extractFilename(headers, fallback) {
  const disposition = headers?.["content-disposition"];
  if (!disposition) return fallback;
  const utf8Match = /filename\*=UTF-8''([^;]+)/i.exec(disposition);
  if (utf8Match?.[1]) {
    try {
      return decodeURIComponent(utf8Match[1]);
    } catch {
      return utf8Match[1];
    }
  }
  const plainMatch = /filename="?([^";]+)"?/i.exec(disposition);
  return plainMatch?.[1] || fallback;
}

export const statisticsApi = {
  filters: () => api.get("/statistics/filters").then((r) => r.data),
  overview: (params) => api.get("/statistics/overview", { params: cleanParams(params) }).then((r) => r.data),
  monthly: (params) => api.get("/statistics/monthly", { params: cleanParams(params) }).then((r) => r.data),
  byCategory: (params) => api.get("/statistics/by-category", { params: cleanParams(params) }).then((r) => r.data),
  voluntaryCampaigns: (params) =>
    api.get("/statistics/voluntary-campaigns", { params: cleanParams(params) }).then((r) => r.data),
  voluntaryCampaignDetail: (feeItemId, params) =>
    api.get(`/statistics/voluntary-campaigns/${feeItemId}`, { params: cleanParams(params) }).then((r) => r.data),
  details: (params) => api.get("/statistics/details", { params: cleanParams(params) }).then((r) => r.data),
  downloadReport: async (format, params) => {
    const ext = format === "excel" ? "xlsx" : "csv";
    const response = await api.get(`/statistics/export/${format}`, {
      params: cleanParams(params),
      responseType: "blob",
    });
    const fallbackName = buildFallbackFilename(params || {}, ext);
    const filename = extractFilename(response.headers, fallbackName);
    const url = window.URL.createObjectURL(response.data);
    const link = document.createElement("a");
    link.href = url;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    link.remove();
    window.URL.revokeObjectURL(url);
    return filename;
  },
};
