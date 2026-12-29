/**
 * Khodiyar Round — 24x7 Smart Staff GPS Tracking
 * Deployable Firebase Cloud Functions (Gen 2) Specification.
 *
 * NOTE: This Android build container cannot execute `firebase deploy --only functions`.
 * Deploy from a workstation authenticated with Firebase CLI:
 *   cd functions && npm install && firebase deploy --only functions
 *
 * Uses Asia/Kolkata timezone to build individual + combined team 24-hour GPS reports
 * strictly from real recorded points in `staff_gps_locations`.
 */
const { onSchedule } = require("firebase-functions/v2/scheduler");
const admin = require("firebase-admin");

admin.initializeApp();
const db = admin.firestore();

const MAX_ACCURACY_M = 50;
const MAX_SPEED_KMH = 120;
const MISSING_GAP_MS = 10 * 60 * 1000;

function haversineMeters(lat1, lon1, lat2, lon2) {
  const R = 6371000;
  const toRad = (d) => (d * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return 2 * R * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

function formatIstDate(date) {
  return new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Kolkata",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(date);
}

function summarizePoints(points) {
  const sorted = [...points].sort((a, b) => a.timestamp - b.timestamp);
  const valid = sorted.filter(
    (p) =>
      !p.isDriftFiltered &&
      p.accuracy > 0 &&
      p.accuracy <= MAX_ACCURACY_M &&
      (p.speed || 0) * 3.6 <= MAX_SPEED_KMH
  );

  let totalMeters = 0;
  let moveMs = 0;
  for (let i = 1; i < valid.length; i++) {
    const prev = valid[i - 1];
    const curr = valid[i];
    const d = haversineMeters(prev.latitude, prev.longitude, curr.latitude, curr.longitude);
    const dtMs = Math.max(1000, curr.timestamp - prev.timestamp);
    const impliedKmh = (d / (dtMs / 1000)) * 3.6;
    if (d >= 5 && impliedKmh <= MAX_SPEED_KMH) {
      totalMeters += d;
    }
    if (dtMs <= MISSING_GAP_MS && (d >= 12 || (curr.speed || 0) >= 0.4)) {
      moveMs += dtMs;
    }
  }

  let missingIntervalsCount = 0;
  for (let i = 1; i < sorted.length; i++) {
    if (sorted[i].timestamp - sorted[i - 1].timestamp > MISSING_GAP_MS) {
      missingIntervalsCount++;
    }
  }

  const first = sorted[0] || {};
  const last = sorted[sorted.length - 1] || {};
  const trackedSpanMinutes =
    sorted.length >= 2 ? Math.max(0, Math.round((last.timestamp - first.timestamp) / 60000)) : 0;
  const avgAccuracyMeters = valid.length
    ? valid.reduce((acc, p) => acc + (p.accuracy || 0), 0) / valid.length
    : 0;
  const offlineRecordsCount = sorted.filter((p) => p.networkStatus === "OFFLINE").length;

  return {
    totalRecords: sorted.length,
    validRecords: valid.length,
    totalDistanceKm: totalMeters / 1000,
    movementDurationMinutes: Math.round(moveMs / 60000),
    trackedSpanMinutes,
    firstLat: first.latitude || 0,
    firstLng: first.longitude || 0,
    lastLat: last.latitude || 0,
    lastLng: last.longitude || 0,
    lastSyncAt: Math.max(...sorted.map((p) => p.syncedAtMillis || p.timestamp), 0),
    missingIntervalsCount,
    avgAccuracyMeters,
    offlineRecordsCount,
  };
}

exports.generateDailyStaffGpsReports = onSchedule(
  {
    schedule: "55 23 * * *",
    timeZone: "Asia/Kolkata",
    region: "asia-south1",
  },
  async () => {
    const now = new Date();
    const reportDate = formatIstDate(now);
    const endMs = now.getTime();
    const startMs = endMs - 24 * 60 * 60 * 1000;

    const snap = await db
      .collection("staff_gps_locations")
      .where("timestamp", ">=", startMs)
      .where("timestamp", "<=", endMs)
      .get();

    if (snap.empty) return;

    const byStaff = new Map();
    const allPoints = [];
    snap.forEach((doc) => {
      const p = doc.data();
      allPoints.push(p);
      const key = p.staffId || p.ownerUid || "unknown";
      if (!byStaff.has(key)) byStaff.set(key, []);
      byStaff.get(key).push(p);
    });

    const batch = db.batch();
    let teamDistance = 0;
    let teamMoveMin = 0;

    byStaff.forEach((points, staffId) => {
      const sample = points[0];
      const summary = summarizePoints(points);
      teamDistance += summary.totalDistanceKm;
      teamMoveMin += summary.movementDurationMinutes;

      const safeId = String(staffId).replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 64);
      const reportId = `CF_${reportDate}_${safeId}`;
      batch.set(
        db.collection("gps_daily_reports").doc(reportId),
        {
          id: reportId,
          ownerUid: sample.ownerUid || staffId,
          reportDate,
          scope: "INDIVIDUAL",
          staffId,
          staffName: sample.staffName || "વન સ્ટાફ",
          designation: sample.designation || "વન રક્ષક",
          beatId: sample.beatId || "ખોડિયાર રાઉન્ડ",
          startTimeMillis: startMs,
          endTimeMillis: endMs,
          ...summary,
          stoppageCount: 0,
          outOfBeatCount: 0,
          generatedBy: "CLOUD_FUNCTION_IST",
          createdAtMillis: Date.now(),
          updatedAt: admin.firestore.FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    });

    const teamSummary = summarizePoints(allPoints);
    const teamReportId = `CF_${reportDate}_TEAM_ALL`;
    batch.set(
      db.collection("gps_daily_reports").doc(teamReportId),
      {
        id: teamReportId,
        ownerUid: "TEAM_ADMIN",
        reportDate,
        scope: "TEAM",
        staffId: "TEAM_ALL",
        staffName: "ખોડિયાર રાઉન્ડ સંયુક્ત ટીમ",
        designation: "તમામ સ્ટાફ",
        beatId: "તમામ બીટ અને નાકા પોસ્ટ",
        startTimeMillis: startMs,
        endTimeMillis: endMs,
        ...teamSummary,
        totalDistanceKm: teamDistance,
        movementDurationMinutes: teamMoveMin,
        stoppageCount: 0,
        outOfBeatCount: 0,
        generatedBy: "CLOUD_FUNCTION_IST",
        createdAtMillis: Date.now(),
        updatedAt: admin.firestore.FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    await batch.commit();
  }
);
