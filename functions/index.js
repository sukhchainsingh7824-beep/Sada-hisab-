const { onRequest } = require("firebase-functions/v2/https");
const { initializeApp } = require("firebase-admin/app");
const { getDatabase } = require("firebase-admin/database");
const crypto = require("node:crypto");

initializeApp({ databaseURL: "https://khata-book-9f493-default-rtdb.firebaseio.com" });

const DB_ROOT = "saada_hisab_v6/9803234408_9877262675";
const hashToken = (value) =>
  crypto.createHash("sha256").update(String(value || "")).digest("hex");

exports.trackComplaint = onRequest({ region: "asia-south1", cors: true }, async (req, res) => {
  res.set("Cache-Control", "no-store");
  if (req.method !== "GET") return res.status(405).json({ error: "Method not allowed" });

  const token = String(req.query.token || "");
  if (token.length < 32 || token.length > 200) {
    return res.status(400).json({ error: "Invalid tracking link" });
  }

  try {
    const hash = hashToken(token);
    const snap = await getDatabase()
      .ref(`${DB_ROOT}/complaints`)
      .orderByChild("trackingTokenHash")
      .equalTo(hash)
      .limitToFirst(1)
      .get();

    if (!snap.exists()) return res.status(404).json({ error: "Complaint not found" });

    const row = Object.values(snap.val())[0];
    const history = Array.isArray(row.statusHistory)
      ? row.statusHistory.map((item) => ({
          status: String(item.status || ""),
          note: String(item.note || ""),
          date: Number(item.date || 0)
        }))
      : [];

    return res.json({
      complaintNo: String(row.cmpNo || ""),
      status: String(row.status || "open"),
      registeredAt: Number(row.date || 0),
      updatedAt: Number(row.updatedAt || row.date || 0),
      technician: String(row.assignedToName || ""),
      resolution: String(row.status === "closed" ? (row.resolution || "") : ""),
      statusHistory: history
    });
  } catch (error) {
    console.error("trackComplaint failed", error);
    return res.status(500).json({ error: "Unable to load complaint right now" });
  }
});
