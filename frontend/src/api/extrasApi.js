import api from "./authApi";

// v2.0: vehicles, parking fee, electricity/water/internet. Uses the shared axios instance (token added automatically).

export const vehicleApi = {
  list: (params) => api.get("/vehicles", { params }).then((r) => r.data),
  create: (payload) => api.post("/vehicles", payload).then((r) => r.data),
  update: (id, payload) => api.put(`/vehicles/${id}`, payload).then((r) => r.data),
  remove: (id) => api.delete(`/vehicles/${id}`),
};

export const parkingApi = {
  preview: () => api.get("/vehicles/parking-fees/preview").then((r) => r.data),
  generate: (payload) => api.post("/vehicles/parking-fees/generate", payload).then((r) => r.data),
  remove: (params) => api.delete("/vehicles/parking-fees", { params }).then((r) => r.data),
};

export const utilityApi = {
  list: (params) => api.get("/utilities/bills", { params }).then((r) => r.data),
  save: (payload) => api.put("/utilities/bills", payload).then((r) => r.data),
  remove: (params) => api.delete("/utilities/bills", { params }).then((r) => r.data),
  tariff: (params) => api.get("/utilities/tariffs", { params }).then((r) => r.data),
  updateTariff: (payload) => api.put("/utilities/tariffs", payload).then((r) => r.data),
  meterRows: (params) => api.get("/utilities/meter-readings", { params }).then((r) => r.data),
  saveMeter: (payload) => api.put("/utilities/meter-readings", payload).then((r) => r.data),
};
