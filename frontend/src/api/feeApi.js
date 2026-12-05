import api from "./authApi";

// All calls use the shared axios instance, which adds the login token automatically.

export const feeItemApi = {
  list: (params) => api.get("/fee-items", { params }).then((r) => r.data),
  get: (id) => api.get(`/fee-items/${id}`).then((r) => r.data),
  create: (payload) => api.post("/fee-items", payload).then((r) => r.data),
  update: (id, payload) => api.put(`/fee-items/${id}`, payload).then((r) => r.data),
  remove: (id) => api.delete(`/fee-items/${id}`),
  // Create the amount due for every household (mandatory fees only)
  generate: (id) => api.post(`/fee-items/${id}/generate-collections`).then((r) => r.data),
};

export const collectionApi = {
  list: (params) => api.get("/fee-collections", { params }).then((r) => r.data),
  history: (params) => api.get("/fee-collections/history", { params }).then((r) => r.data),
  payments: (id) => api.get(`/fee-collections/${id}/payments`).then((r) => r.data),
  notice: (params) => api.get("/fee-collections/notice", { params }).then((r) => r.data),
  create: (payload) => api.post("/fee-collections", payload).then((r) => r.data),
  pay: (id, payload) => api.post(`/fee-collections/${id}/pay`, payload).then((r) => r.data),
  remove: (id) => api.delete(`/fee-collections/${id}`),
};
