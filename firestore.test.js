const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OFFICER_A = "officer_alice_101";
const OFFICER_B = "officer_bob_202";
const ADMIN_UID = "admin_forester_001";
const ADMIN_EMAIL = "navinbhaichaudhary108@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(OFFICER_A).get());
  await assertFails(unauthDb.collection("users").doc(OFFICER_A).collection("employees").get());
  await assertFails(
    unauthDb.collection("users").doc(OFFICER_A).collection("sos_alerts").doc("sos_1").set({
      ownerUid: OFFICER_A,
      category: "જંગલમાં આગ",
      dateTime: "2026-12-08 10:00",
      reportingStaff: "Test",
      status: "CREATED",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create and update UserProfile, Employee, Attendance, Diary, Wildlife, Water, Naka, Incident, SOS, Task, Document, Notification, AuditLog", async () => {
  const db = testEnv.authenticatedContext(OFFICER_A).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  // UserProfile
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).set({
      userId: OFFICER_A,
      displayName: "વનપાલ ખોડિયાર",
      role: "FORESTER",
      assignedBeat: "ખોડિયાર રાઉન્ડ",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).update({
      mobileNumber: "9876543210",
      updatedAt: updated,
    })
  );

  // Employee
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("employees").doc("emp_1").set({
      ownerUid: OFFICER_A,
      name: "કર્મચારી ૧",
      staffType: "PERMANENT",
      postOrBeat: "બીટ-1 વન રક્ષક",
      joinDate: "2024-01-15",
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("employees").get()
  );

  // Attendance
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("attendance").doc("emp_1_2026-12-08").set({
      ownerUid: OFFICER_A,
      employeeId: "emp_1",
      employeeName: "કર્મચારી ૧",
      date: "2026-12-08",
      status: "P",
      dutyAllocation: "પેટ્રોલિંગ",
      beat: "બીટ-1",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Daily Diary + terminal APPROVED lock
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("daily_diaries").doc("diary_1").set({
      ownerUid: OFFICER_A,
      date: "2026-12-08",
      post: "બીટ-1",
      employeeName: "કર્મચારી ૧",
      patrolDistanceKm: 6.4,
      workflowStatus: "DRAFT",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("daily_diaries").doc("diary_1").update({
      workflowStatus: "APPROVED",
      reviewedBy: "વનપાલ",
      updatedAt: updated,
    })
  );
  // Approved diary cannot be mutated by non-admin
  await assertFails(
    db.collection("users").doc(OFFICER_A).collection("daily_diaries").doc("diary_1").update({
      dayWork: "Tampered",
      updatedAt: updated,
    })
  );

  // Wildlife Sighting & Biodiversity Register (Fauna + Flora)
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("wildlife_sightings").doc("ws_1").set({
      ownerUid: OFFICER_A,
      species: "એશિયાટિક સિંહ",
      entryCategory: "ANIMALS",
      scientificName: "Panthera leo persica",
      maleCount: 1,
      femaleCount: 2,
      cubsCount: 1,
      totalCount: 4,
      estimatedAge: "પુખ્ત (Adult)",
      physicalCondition: "તંદુરસ્ત",
      habitat: "ગીચ જંગલ",
      indirectSigns: "પગલાં (Pugmarks)",
      date: "2026-12-08",
      beat: "બીટ-1",
      observerName: "કર્મચારી ૧",
      restrictedLocation: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("wildlife_sightings").doc("flora_1").set({
      ownerUid: OFFICER_A,
      species: "સાગ",
      entryCategory: "TREES",
      scientificName: "Tectona grandis",
      totalCount: 1,
      leavesDesc: "મોટા અંડાકાર પાન",
      trunkBarkDesc: "ભૂખરી ખરબચડી છાલ",
      floweringMonths: "જુલાઈ, ઓગસ્ટ",
      fruitingMonths: "નવેમ્બર, ડિસેમ્બર",
      medicinalValue: "છાલ અને બીજનો ઔષધીય ઉપયોગ",
      wildlifeUse: "પક્ષીઓના માળા અને આશ્રય",
      conservationStatus: "સામાન્ય",
      date: "2026-12-08",
      beat: "બીટ-2",
      observerName: "કર્મચારી ૧",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    db.collection("users").doc(OFFICER_A).collection("wildlife_sightings").doc("invalid_cat").set({
      ownerUid: OFFICER_A,
      species: "Unknown",
      entryCategory: "INVALID_CATEGORY",
      totalCount: 1,
      date: "2026-12-08",
      beat: "બીટ-1",
      observerName: "કર્મચારી ૧",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Water Point + Inspection
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("water_points").doc("wp_1").set({
      ownerUid: OFFICER_A,
      name: "ખોડિયાર કુંડ",
      beat: "બીટ-1",
      waterLevel: "LOW",
      inspectionDate: "2026-12-08",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("water_inspections").doc("wi_1").set({
      ownerUid: OFFICER_A,
      waterPointId: "wp_1",
      waterPointName: "ખોડિયાર કુંડ",
      waterLevel: "LOW",
      inspectionDate: "2026-12-08",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Naka + Incident + SOS
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("naka_records").doc("nk_1").set({
      ownerUid: OFFICER_A,
      date: "2026-12-08",
      vehicleNumber: "GJ-11-AB-1234",
      vehicleType: "જીપ",
      visitorCount: 4,
      suspiciousActivity: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("incidents").doc("inc_1").set({
      ownerUid: OFFICER_A,
      incidentType: "ગેરકાયદેસર પ્રવેશ",
      dateTime: "2026-12-08 11:00",
      location: "ખોડિયાર નાકા",
      recordCategory: "PRELIMINARY",
      reportingStaff: "નાકા ગાર્ડ",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("sos_alerts").doc("sos_1").set({
      ownerUid: OFFICER_A,
      category: "સિંહ રેસ્ક્યુ",
      dateTime: "2026-12-08 11:30",
      reportingStaff: "બીટ-1 ગાર્ડ",
      status: "CREATED",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Task + Document + Notification + Audit Log
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("tasks").doc("task_1").set({
      ownerUid: OFFICER_A,
      title: "ફાયર લાઇન સફાઈ",
      category: "ફાયર લાઇન",
      priority: "HIGH",
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("documents").doc("doc_1").set({
      ownerUid: OFFICER_A,
      title: "ફાયર મેનેજમેન્ટ પરિપત્ર",
      category: "ફાયર મેનેજમેન્ટ",
      date: "2026-12-08",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("notifications").doc("notif_1").set({
      ownerUid: OFFICER_A,
      title: "પાણી ઓછું ચેતવણી",
      body: "ખોડિયાર કુંડમાં પાણી ઓછું છે",
      category: "WATER",
      dateTime: "2026-12-08 12:00",
      read: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(OFFICER_A).collection("audit_logs").doc("log_1").set({
      ownerUid: OFFICER_A,
      action: "CREATE",
      module: "SOS",
      actorName: "વનપાલ",
      actorRole: "FORESTER",
      dateTime: "2026-12-08 12:00",
      createdAt: created,
    })
  );
  // Audit logs are immutable
  await assertFails(
    db.collection("users").doc(OFFICER_A).collection("audit_logs").doc("log_1").delete()
  );
});

test("Cross-user isolation, ghost fields, future timestamps, and unverified email spoofing are rejected", async () => {
  const officerADb = testEnv.authenticatedContext(OFFICER_A).firestore();
  const officerBDb = testEnv.authenticatedContext(OFFICER_B).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext(OFFICER_B, {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const now = new Date(Date.now() - 2000);
  const future = new Date(Date.now() + 60000);

  await assertSucceeds(
    officerADb.collection("users").doc(OFFICER_A).collection("employees").doc("emp_1").set({
      ownerUid: OFFICER_A,
      name: "કર્મચારી ૧",
      staffType: "PERMANENT",
      postOrBeat: "બીટ-1 વન રક્ષક",
      joinDate: "2024-01-15",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user access denied
  await assertFails(officerBDb.collection("users").doc(OFFICER_A).collection("employees").doc("emp_1").get());
  await assertFails(officerBDb.collection("users").doc(OFFICER_A).collection("employees").get());
  await assertFails(spoofedAdminDb.collection("users").doc(OFFICER_A).collection("employees").doc("emp_1").get());

  // Ghost field rejected (Shadow Update Test)
  await assertFails(
    officerADb.collection("users").doc(OFFICER_A).collection("employees").doc("emp_2").set({
      ownerUid: OFFICER_A,
      name: "કર્મચારી ૨",
      staffType: "TEMPORARY",
      postOrBeat: "ટ્રેકર",
      joinDate: "2024-01-15",
      status: "ACTIVE",
      isVerified: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Future timestamp rejected
  await assertFails(
    officerADb.collection("users").doc(OFFICER_A).collection("employees").doc("emp_3").set({
      ownerUid: OFFICER_A,
      name: "કર્મચારી ૩",
      staffType: "TEMPORARY",
      postOrBeat: "લેબર",
      joinDate: "2024-01-15",
      status: "ACTIVE",
      createdAt: future,
      updatedAt: future,
    })
  );

  // Verified admin can read
  const realAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  await assertSucceeds(realAdminDb.collection("users").doc(OFFICER_A).collection("employees").doc("emp_1").get());

  // App AI Settings: admin or FORESTER user can write; Beat Guard / Tracker can read but not write/list/delete
  await assertSucceeds(
    realAdminDb.collection("app_config").doc("ai_settings").set({
      geminiApiKey: "AIzaDummyTestKey",
      updatedBy: "વનપાલ",
      updatedAt: now,
    })
  );
  await assertSucceeds(officerADb.collection("app_config").doc("ai_settings").get());
  await assertFails(officerADb.collection("app_config").get());
  await assertFails(
    officerADb.collection("app_config").doc("ai_settings").set({
      geminiApiKey: "Tampered",
      updatedBy: "Staff",
      updatedAt: now,
    })
  );

  // Beat Guard profile (non-FORESTER) can read ai_settings but cannot write/update/delete
  await assertSucceeds(
    officerBDb.collection("users").doc(OFFICER_B).set({
      userId: OFFICER_B,
      displayName: "બીટ-૧ ગાર્ડ",
      role: "BEAT_1_GUARD",
      assignedBeat: "બીટ-1",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(officerBDb.collection("app_config").doc("ai_settings").get());
  await assertFails(
    officerBDb.collection("app_config").doc("ai_settings").set({
      geminiApiKey: "GuardOverwrite",
      updatedBy: "બીટ-૧ ગાર્ડ",
      updatedAt: now,
    })
  );
  await assertFails(officerBDb.collection("app_config").doc("ai_settings").delete());

  // Signed-in FORESTER user profile can update shared app_config/ai_settings
  await assertSucceeds(
    officerADb.collection("users").doc(OFFICER_A).set({
      userId: OFFICER_A,
      displayName: "વનપાલ ખોડિયાર",
      role: "FORESTER",
      assignedBeat: "ખોડિયાર રાઉન્ડ",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    officerADb.collection("app_config").doc("ai_settings").set({
      geminiApiKey: "AIzaForesterSharedKey",
      updatedBy: "વનપાલ ખોડિયાર",
      updatedAt: now,
    })
  );
});

test("Shared global collections sync across signed-in devices while blocking unauthenticated, spoofing, and tampering", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const officerADb = testEnv.authenticatedContext(OFFICER_A).firestore();
  const officerBDb = testEnv.authenticatedContext(OFFICER_B).firestore();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  // Unauthenticated blocked on global collections
  await assertFails(unauthDb.collection("staff").get());
  await assertFails(unauthDb.collection("attendance").get());
  await assertFails(unauthDb.collection("diary").get());
  await assertFails(unauthDb.collection("waterpoints").get());
  await assertFails(unauthDb.collection("sightings").get());

  // Officer A adds N.K. Chaudhari to global /staff
  await assertSucceeds(
    officerADb.collection("staff").doc("emp_nk_1").set({
      ownerUid: OFFICER_A,
      name: "N.K. Chaudhari",
      staffType: "PERMANENT",
      postOrBeat: "વનપાલ • ખોડિયાર રાઉન્ડ",
      joinDate: "2024-01-01",
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Officer B (different device & account) can immediately read & update global /staff while preserving ownerUid & createdAt
  await assertSucceeds(officerBDb.collection("staff").doc("emp_nk_1").get());
  await assertSucceeds(officerBDb.collection("staff").get());
  await assertSucceeds(
    officerBDb.collection("staff").doc("emp_nk_1").update({
      assignedDuty: "પેટ્રોલિંગ",
      updatedAt: updated,
    })
  );

  // Officer B cannot spoof ownerUid when creating or mutating ownerUid on update
  await assertFails(
    officerBDb.collection("staff").doc("emp_spoof").set({
      ownerUid: OFFICER_A,
      name: "Spoof",
      staffType: "PERMANENT",
      postOrBeat: "બીટ-1",
      status: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    officerBDb.collection("staff").doc("emp_nk_1").update({
      ownerUid: OFFICER_B,
      updatedAt: updated,
    })
  );

  // Officer B can mark attendance for N.K. Chaudhari in shared /attendance
  await assertSucceeds(
    officerBDb.collection("attendance").doc("emp_nk_1_2026-12-22").set({
      ownerUid: OFFICER_B,
      employeeId: "emp_nk_1",
      employeeName: "N.K. Chaudhari",
      date: "2026-12-22",
      status: "P",
      dutyAllocation: "પેટ્રોલિંગ",
      beat: "ખોડિયાર રાઉન્ડ",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(officerADb.collection("attendance").get());

  // Global diary, waterpoints, sightings, and immutable audit_logs
  await assertSucceeds(
    officerADb.collection("diary").doc("diary_g1").set({
      ownerUid: OFFICER_A,
      date: "2026-12-22",
      post: "ખોડિયાર રાઉન્ડ",
      employeeName: "N.K. Chaudhari",
      workflowStatus: "DRAFT",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(officerBDb.collection("diary").get());

  await assertSucceeds(
    officerADb.collection("waterpoints").doc("wp_g1").set({
      ownerUid: OFFICER_A,
      name: "ખોડિયાર કુંડ",
      beat: "દુબડી બીટ",
      waterLevel: "FULL",
      inspectionDate: "2026-12-22",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(officerBDb.collection("waterpoints").get());

  await assertSucceeds(
    officerADb.collection("sightings").doc("ws_g1").set({
      ownerUid: OFFICER_A,
      species: "એશિયાટિક સિંહ",
      entryCategory: "ANIMALS",
      totalCount: 2,
      date: "2026-12-22",
      beat: "દુબડી બીટ",
      observerName: "N.K. Chaudhari",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(officerBDb.collection("sightings").get());

  await assertSucceeds(
    officerADb.collection("audit_logs").doc("log_g1").set({
      ownerUid: OFFICER_A,
      action: "CREATE",
      module: "STAFF",
      actorName: "N.K. Chaudhari",
      actorRole: "FORESTER",
      dateTime: "2026-12-22 10:00",
      createdAt: created,
    })
  );
  await assertFails(officerADb.collection("audit_logs").doc("log_g1").delete());
});

test("Creator profile (settings/creatorProfile) and appFeedback strictly enforce Super Admin RBAC", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const officerADb = testEnv.authenticatedContext(OFFICER_A).firestore();
  const superAdminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const now = new Date(Date.now() - 2000);

  // Give OFFICER_A an ADMIN/FORESTER role to confirm even Admin cannot edit creatorProfile or read feedback
  await assertSucceeds(
    officerADb.collection("users").doc(OFFICER_A).set({
      userId: OFFICER_A,
      displayName: "વનપાલ ખોડિયાર",
      role: "FORESTER",
      assignedBeat: "ખોડિયાર રાઉન્ડ",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unauthenticated denied on both
  await assertFails(unauthDb.collection("settings").doc("creatorProfile").get());
  await assertFails(unauthDb.collection("appFeedback").doc("fb_unauth").set({
    message: "Help",
    senderName: "Guest",
    createdAtMillis: Date.now(),
    updatedAt: now,
  }));

  // Non-super-admin (even FORESTER) CANNOT write creatorProfile
  await assertFails(
    officerADb.collection("settings").doc("creatorProfile").set({
      gujaratiName: "Tampered",
      email: "fake@example.com",
      updatedAt: now,
    })
  );

  // Super Admin CAN create and update creatorProfile, CANNOT delete or list settings
  await assertSucceeds(
    superAdminDb.collection("settings").doc("creatorProfile").set({
      gujaratiName: "નવીનભાઈ કાનાભાઈ ચૌધરી",
      designation: "વનરક્ષક (Forest Guard)",
      posting: "દુબડી બીટ",
      nativePlace: "રાણેસરી",
      purpose: "ઓફલાઈન-ફર્સ્ટ ફિલ્ડ એપ",
      email: ADMIN_EMAIL,
      phone: "9876543210",
      photoBase64: "",
      socialLinksJson: "[]",
      updatedAtMillis: Date.now(),
      updatedAt: now,
    })
  );
  await assertSucceeds(officerADb.collection("settings").doc("creatorProfile").get());
  await assertFails(superAdminDb.collection("settings").get());
  await assertFails(superAdminDb.collection("settings").doc("creatorProfile").delete());
  await assertFails(
    officerADb.collection("settings").doc("creatorProfile").update({
      phone: "0000000000",
      updatedAt: now,
    })
  );

  // Any signed-in user CAN create appFeedback, but CANNOT read, list, update, or delete
  await assertSucceeds(
    officerADb.collection("appFeedback").doc("fb_1").set({
      senderName: "રમેશભાઈ",
      beatName: "દુબડી બીટ",
      senderEmail: "ramesh@example.com",
      message: "GPS મેપમાં નાનો સુધારો જોઈએ છે.",
      createdAtMillis: Date.now(),
      ownerUid: OFFICER_A,
      updatedAt: now,
    })
  );
  await assertFails(officerADb.collection("appFeedback").doc("fb_1").get());
  await assertFails(officerADb.collection("appFeedback").get());
  await assertFails(
    officerADb.collection("appFeedback").doc("fb_1").update({
      message: "Edited",
      updatedAt: now,
    })
  );
  await assertFails(officerADb.collection("appFeedback").doc("fb_1").delete());

  // Super Admin CAN read, list, and delete appFeedback (but NOT update)
  await assertSucceeds(superAdminDb.collection("appFeedback").doc("fb_1").get());
  await assertSucceeds(superAdminDb.collection("appFeedback").get());
  await assertFails(
    superAdminDb.collection("appFeedback").doc("fb_1").update({
      message: "Edited by admin",
      updatedAt: now,
    })
  );
  await assertSucceeds(superAdminDb.collection("appFeedback").doc("fb_1").delete());
});
