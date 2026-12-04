const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || "http://localhost:8080/api/v1";

function getAuthHeaders() {
  const token = localStorage.getItem("token");
  return {
    "Content-Type": "application/json",
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
  };
}

async function handleResponse(response) {
  if (!response.ok) {
    const message = await response.text();
    throw new Error(message || `Request failed with status ${response.status}`);
  }
  if (response.status === 204) {
    return null;
  }
  return response.json();
}

export async function fetchFeeItems(params = {}) {
  const query = new URLSearchParams();
  if (params.category) query.append("category", params.category);
  if (params.billingType) query.append("billingType", params.billingType);
  const qs = query.toString() ? `?${query.toString()}` : "";
  const response = await fetch(`${API_BASE_URL}/fee-items${qs}`, {
    headers: getAuthHeaders(),
  });
  return handleResponse(response);
}

export async function createFeeItem(payload) {
  const response = await fetch(`${API_BASE_URL}/fee-items`, {
    method: "POST",
    headers: getAuthHeaders(),
    body: JSON.stringify(payload),
  });
  return handleResponse(response);
}

export async function updateFeeItem(id, payload) {
  const response = await fetch(`${API_BASE_URL}/fee-items/${id}`, {
    method: "PUT",
    headers: getAuthHeaders(),
    body: JSON.stringify(payload),
  });
  return handleResponse(response);
}

export async function deleteFeeItem(id) {
  const response = await fetch(`${API_BASE_URL}/fee-items/${id}`, {
    method: "DELETE",
    headers: getAuthHeaders(),
  });
  return handleResponse(response);
}

export async function fetchFeeCollections(params = {}) {
  const query = new URLSearchParams();
  if (params.householdId) query.append("householdId", params.householdId);
  if (params.feeItemId) query.append("feeItemId", params.feeItemId);
  if (params.status) query.append("status", params.status);
  const qs = query.toString() ? `?${query.toString()}` : "";
  const response = await fetch(`${API_BASE_URL}/fee-collections${qs}`, {
    headers: getAuthHeaders(),
  });
  return handleResponse(response);
}

export async function fetchPaymentHistory() {
  const response = await fetch(`${API_BASE_URL}/fee-collections/history`, {
    headers: getAuthHeaders(),
  });
  return handleResponse(response);
}

export async function createFeeCollection(payload) {
  const response = await fetch(`${API_BASE_URL}/fee-collections`, {
    method: "POST",
    headers: getAuthHeaders(),
    body: JSON.stringify(payload),
  });
  return handleResponse(response);
}

export async function payFeeCollection(id, payload) {
  const response = await fetch(`${API_BASE_URL}/fee-collections/${id}/pay`, {
    method: "POST",
    headers: getAuthHeaders(),
    body: JSON.stringify(payload),
  });
  return handleResponse(response);
}