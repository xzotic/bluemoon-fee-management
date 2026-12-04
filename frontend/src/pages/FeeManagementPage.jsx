import { useEffect, useState } from "react";
import {
  fetchFeeItems,
  createFeeItem,
  deleteFeeItem,
  fetchFeeCollections,
  fetchPaymentHistory,
  createFeeCollection,
  payFeeCollection,
} from "../api/feeApi";

export default function FeeManagementPage() {
  const [activeTab, setActiveTab] = useState("items");
  const [feeItems, setFeeItems] = useState([]);
  const [collections, setCollections] = useState([]);
  const [history, setHistory] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  const [itemForm, setItemForm] = useState({
    name: "",
    category: "SERVICE",
    billingType: "MANDATORY_AREA",
    unitPrice: "",
    billingCycle: "MONTHLY",
    description: "",
  });

  const [collectionForm, setCollectionForm] = useState({
    feeItemId: "",
    householdId: "",
    amountDue: "",
    amountPaid: "",
  });

  const [filterHouseholdId, setFilterHouseholdId] = useState("");
  const [filterStatus, setFilterStatus] = useState("");
  const [payInputs, setPayInputs] = useState({});

  async function loadAllData() {
    setLoading(true);
    setError("");
    try {
      const [itemsData, collectionsData, historyData] = await Promise.all([
        fetchFeeItems(),
        fetchFeeCollections({
          householdId: filterHouseholdId || undefined,
          status: filterStatus || undefined,
        }),
        fetchPaymentHistory(),
      ]);
      setFeeItems(itemsData || []);
      setCollections(collectionsData || []);
      setHistory(historyData || []);
    } catch (err) {
      setError(err.message || "Failed to load fee data");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadAllData();
  }, []);

  async function handleCreateItem(e) {
    e.preventDefault();
    setError("");
    try {
      await createFeeItem({
        ...itemForm,
        unitPrice: Number(itemForm.unitPrice || 0),
      });
      setItemForm({
        name: "",
        category: "SERVICE",
        billingType: "MANDATORY_AREA",
        unitPrice: "",
        billingCycle: "MONTHLY",
        description: "",
      });
      await loadAllData();
    } catch (err) {
      setError(err.message || "Failed to create fee item");
    }
  }

  async function handleDeleteItem(id) {
    setError("");
    try {
      await deleteFeeItem(id);
      await loadAllData();
    } catch (err) {
      setError(err.message || "Failed to delete fee item");
    }
  }

  async function handleCreateCollection(e) {
    e.preventDefault();
    setError("");
    try {
      await createFeeCollection({
        feeItemId: Number(collectionForm.feeItemId),
        householdId: Number(collectionForm.householdId),
        amountDue: collectionForm.amountDue !== "" ? Number(collectionForm.amountDue) : null,
        amountPaid: collectionForm.amountPaid !== "" ? Number(collectionForm.amountPaid) : 0,
      });
      setCollectionForm({
        feeItemId: "",
        householdId: "",
        amountDue: "",
        amountPaid: "",
      });
      await loadAllData();
    } catch (err) {
      setError(err.message || "Failed to create fee collection");
    }
  }

  async function handlePay(collectionId) {
    const rawAmount = payInputs[collectionId];
    if (!rawAmount || Number(rawAmount) <= 0) {
      setError("Please enter a valid payment amount");
      return;
    }
    setError("");
    try {
      await payFeeCollection(collectionId, {
        amount: Number(rawAmount),
        collectedBy: 1,
      });
      setPayInputs((prev) => ({ ...prev, [collectionId]: "" }));
      await loadAllData();
    } catch (err) {
      setError(err.message || "Failed to record payment");
    }
  }

  async function handleFilterCollections(e) {
    e.preventDefault();
    await loadAllData();
  }

  return (
    <div style={{ padding: "20px", maxWidth: "1100px", margin: "0 auto" }}>
      <h2>Fee Items & Collections</h2>

      <div style={{ display: "flex", gap: "8px", marginBottom: "16px" }}>
        <button type="button" onClick={() => setActiveTab("items")}>
          Fee Items
        </button>
        <button type="button" onClick={() => setActiveTab("collections")}>
          Household Collections
        </button>
        <button type="button" onClick={() => setActiveTab("history")}>
          Payment History
        </button>
      </div>

      {error && (
        <div style={{ color: "red", marginBottom: "12px" }}>{error}</div>
      )}

      {loading && <p>Loading...</p>}

      {activeTab === "items" && (
        <div>
          <h3>Create Fee Item</h3>
          <form onSubmit={handleCreateItem} style={{ display: "grid", gap: "8px", maxWidth: "500px", marginBottom: "24px" }}>
            <input
              type="text"
              placeholder="Fee name (e.g. Service Fee Dec 2026)"
              value={itemForm.name}
              onChange={(e) => setItemForm({ ...itemForm, name: e.target.value })}
              required
            />
            <select
              value={itemForm.category}
              onChange={(e) => setItemForm({ ...itemForm, category: e.target.value })}
            >
              <option value="SERVICE">SERVICE</option>
              <option value="MANAGEMENT">MANAGEMENT</option>
              <option value="CONTRIBUTION">CONTRIBUTION</option>
            </select>
            <select
              value={itemForm.billingType}
              onChange={(e) => setItemForm({ ...itemForm, billingType: e.target.value })}
            >
              <option value="MANDATORY_AREA">MANDATORY_AREA</option>
              <option value="VOLUNTARY">VOLUNTARY</option>
            </select>
            <input
              type="number"
              step="0.01"
              placeholder="Unit price"
              value={itemForm.unitPrice}
              onChange={(e) => setItemForm({ ...itemForm, unitPrice: e.target.value })}
              required
            />
            <input
              type="text"
              placeholder="Billing cycle (e.g. MONTHLY, YEARLY, ONCE)"
              value={itemForm.billingCycle}
              onChange={(e) => setItemForm({ ...itemForm, billingCycle: e.target.value })}
            />
            <textarea
              placeholder="Description"
              value={itemForm.description}
              onChange={(e) => setItemForm({ ...itemForm, description: e.target.value })}
            />
            <button type="submit">Add Fee Item</button>
          </form>

          <h3>Fee Item List</h3>
          <table border="1" cellPadding="8" style={{ width: "100%", borderCollapse: "collapse" }}>
            <thead>
              <tr>
                <th>ID</th>
                <th>Name</th>
                <th>Category</th>
                <th>Billing Type</th>
                <th>Unit Price</th>
                <th>Billing Cycle</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {feeItems.map((item) => (
                <tr key={item.id}>
                  <td>{item.id}</td>
                  <td>{item.name}</td>
                  <td>{item.category}</td>
                  <td>{item.billingType}</td>
                  <td>{Number(item.unitPrice).toLocaleString()}</td>
                  <td>{item.billingCycle}</td>
                  <td>
                    <button type="button" onClick={() => handleDeleteItem(item.id)}>
                      Delete
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {activeTab === "collections" && (
        <div>
          <h3>Assign Fee to Household</h3>
          <form onSubmit={handleCreateCollection} style={{ display: "grid", gap: "8px", maxWidth: "500px", marginBottom: "24px" }}>
            <select
              value={collectionForm.feeItemId}
              onChange={(e) => setCollectionForm({ ...collectionForm, feeItemId: e.target.value })}
              required
            >
              <option value="">-- Select Fee Item --</option>
              {feeItems.map((item) => (
                <option key={item.id} value={item.id}>
                  {item.name} ({item.billingType} - {Number(item.unitPrice).toLocaleString()})
                </option>
              ))}
            </select>
            <input
              type="number"
              placeholder="Household ID"
              value={collectionForm.householdId}
              onChange={(e) => setCollectionForm({ ...collectionForm, householdId: e.target.value })}
              required
            />
            <input
              type="number"
              step="0.01"
              placeholder="Amount due (leave blank to auto-calculate area x unit price)"
              value={collectionForm.amountDue}
              onChange={(e) => setCollectionForm({ ...collectionForm, amountDue: e.target.value })}
            />
            <input
              type="number"
              step="0.01"
              placeholder="Initial amount paid (default 0)"
              value={collectionForm.amountPaid}
              onChange={(e) => setCollectionForm({ ...collectionForm, amountPaid: e.target.value })}
            />
            <button type="submit">Create Collection</button>
          </form>

          <h3>Household Collections</h3>
          <form onSubmit={handleFilterCollections} style={{ display: "flex", gap: "8px", marginBottom: "12px" }}>
            <input
              type="number"
              placeholder="Filter by Household ID"
              value={filterHouseholdId}
              onChange={(e) => setFilterHouseholdId(e.target.value)}
            />
            <select
              value={filterStatus}
              onChange={(e) => setFilterStatus(e.target.value)}
            >
              <option value="">All Statuses</option>
              <option value="UNPAID">UNPAID</option>
              <option value="PARTIAL">PARTIAL</option>
              <option value="PAID">PAID</option>
            </select>
            <button type="submit">Filter</button>
          </form>

          <table border="1" cellPadding="8" style={{ width: "100%", borderCollapse: "collapse" }}>
            <thead>
              <tr>
                <th>ID</th>
                <th>Fee Item ID</th>
                <th>Household ID</th>
                <th>Amount Due</th>
                <th>Amount Paid</th>
                <th>Status</th>
                <th>Record Payment</th>
              </tr>
            </thead>
            <tbody>
              {collections.map((col) => (
                <tr key={col.id}>
                  <td>{col.id}</td>
                  <td>{col.feeItemId}</td>
                  <td>{col.householdId}</td>
                  <td>{Number(col.amountDue).toLocaleString()}</td>
                  <td>{Number(col.amountPaid).toLocaleString()}</td>
                  <td>{col.status}</td>
                  <td>
                    <div style={{ display: "flex", gap: "4px" }}>
                      <input
                        type="number"
                        step="0.01"
                        placeholder="Amount"
                        value={payInputs[col.id] || ""}
                        onChange={(e) =>
                          setPayInputs({ ...payInputs, [col.id]: e.target.value })
                        }
                        style={{ width: "110px" }}
                      />
                      <button type="button" onClick={() => handlePay(col.id)}>
                        Pay
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {activeTab === "history" && (
        <div>
          <h3>Payment History</h3>
          <table border="1" cellPadding="8" style={{ width: "100%", borderCollapse: "collapse" }}>
            <thead>
              <tr>
                <th>ID</th>
                <th>Fee Item ID</th>
                <th>Household ID</th>
                <th>Amount Due</th>
                <th>Amount Paid</th>
                <th>Status</th>
                <th>Paid At</th>
                <th>Collected By</th>
              </tr>
            </thead>
            <tbody>
              {history.map((item) => (
                <tr key={item.id}>
                  <td>{item.id}</td>
                  <td>{item.feeItemId}</td>
                  <td>{item.householdId}</td>
                  <td>{Number(item.amountDue).toLocaleString()}</td>
                  <td>{Number(item.amountPaid).toLocaleString()}</td>
                  <td>{item.status}</td>
                  <td>{item.paidAt || "-"}</td>
                  <td>{item.collectedBy || "-"}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}