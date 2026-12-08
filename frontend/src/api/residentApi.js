import api from "./authApi";

export const apartmentApi = {
  list: (params) => api.get("/apartments", { params }).then((r) => r.data),
  get: (id) => api.get(`/apartments/${id}`).then((r) => r.data),
  create: (payload) => api.post("/apartments", payload).then((r) => r.data),
  update: (id, payload) => api.put(`/apartments/${id}`, payload).then((r) => r.data),
  remove: (id) => api.delete(`/apartments/${id}`),
};

export const householdApi = {
  list: (params) => api.get("/households", { params }).then((r) => r.data),
  get: (id) => api.get(`/households/${id}`).then((r) => r.data),
  create: (payload) => api.post("/households", payload).then((r) => r.data),
  update: (id, payload) => api.put(`/households/${id}`, payload).then((r) => r.data),
  remove: (id) => api.delete(`/households/${id}`),
};

export const residentApi = {
  list: (params) => api.get("/residents", { params }).then((r) => r.data),
  get: (id) => api.get(`/residents/${id}`).then((r) => r.data),
  create: (payload) => api.post("/residents", payload).then((r) => r.data),
  update: (id, payload) => api.put(`/residents/${id}`, payload).then((r) => r.data),
  changes: (id) => api.get(`/residents/${id}/changes`).then((r) => r.data),
  addChange: (id, payload) => api.post(`/residents/${id}/changes`, payload).then((r) => r.data),
  remove: (id) => api.delete(`/residents/${id}`),
};
