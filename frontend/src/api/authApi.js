import axios from "axios";

const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || "http://localhost:8080/api/v1",
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem("bluemoon_token");
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// 401: the session expired or the token is no longer valid. Drop it and go back to the sign-in page.
// 403: the account lost its approval while signed in. AuthContext reloads the profile, and the
//      waiting-for-approval screen takes over.
api.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status;
    const url = error.config?.url || "";
    const isSignIn = url.endsWith("/auth/login") || url.endsWith("/auth/register");
    if (status === 401 && !isSignIn && localStorage.getItem("bluemoon_token")) {
      localStorage.removeItem("bluemoon_token");
      if (!["/login", "/register"].includes(window.location.pathname)) {
        window.location.assign("/login?expired=1");
      }
    } else if (status === 403) {
      window.dispatchEvent(new Event("bluemoon:forbidden"));
    }
    return Promise.reject(error);
  }
);

export const authApi = {
  register: (payload) => api.post("/auth/register", payload).then((r) => r.data),
  login: (payload) => api.post("/auth/login", payload).then((r) => r.data),
  me: () => api.get("/auth/me").then((r) => r.data),
  updateProfile: (payload) => api.put("/auth/profile", payload).then((r) => r.data),
  changePassword: (payload) => api.put("/auth/change-password", payload).then((r) => r.data),
};

// Account review: any approved account can accept or reject the others.
export const accountApi = {
  list: (params) => api.get("/accounts", { params }).then((r) => r.data),
  pendingCount: () => api.get("/accounts/pending-count").then((r) => r.data.count),
  approve: (id) => api.post(`/accounts/${id}/approve`).then((r) => r.data),
  reject: (id) => api.post(`/accounts/${id}/reject`).then((r) => r.data),
};

export default api;
