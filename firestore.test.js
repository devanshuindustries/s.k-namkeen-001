const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_1";
const BOB_UID = "bob_owner_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTimestamp(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function futureTimestamp(msAhead = 60000) {
  return new Date(Date.now() + msAhead);
}

function validUserProfile(uid) {
  const now = pastTimestamp();
  return {
    uid,
    email: "owner@example.com",
    displayName: "SK Owner",
    createdAt: now,
    updatedAt: now,
  };
}

function validStaff(empId = "SK101") {
  const now = pastTimestamp();
  return {
    empId,
    name: "Ramesh Kumar",
    phone: "9876543210",
    department: "Production",
    designation: "Operator",
    dailyWage: 550,
    monthlySalary: 16500,
    shiftStart: "09:00",
    shiftEnd: "18:00",
    shiftType: "DAY",
    otHourlyRate: 80,
    faceRegistered: true,
    active: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validAttendance(attendanceId = "SK101_2026-12-18", empId = "SK101") {
  const now = pastTimestamp();
  return {
    attendanceId,
    empId,
    staffName: "Ramesh Kumar",
    date: "2026-12-18",
    checkInTime: "09:02:10",
    checkOutTime: "",
    checkInEpoch: 1797564730000,
    checkOutEpoch: 0,
    status: "PRESENT",
    late: false,
    lateMinutes: 0,
    earlyExit: false,
    earlyExitMinutes: 0,
    workedMinutes: 0,
    overtimeMinutes: 0,
    shiftType: "DAY",
    gpsVerified: true,
    checkInLat: 26.9124,
    checkInLng: 75.7873,
    checkInDistanceMeters: 18,
    checkOutLat: 0,
    checkOutLng: 0,
    checkOutDistanceMeters: -1,
    faceVerified: true,
    notes: "",
    createdAt: now,
    updatedAt: now,
  };
}

function validLeave(leaveId = "LV-SK101-1", empId = "SK101") {
  const now = pastTimestamp();
  return {
    leaveId,
    empId,
    staffName: "Ramesh Kumar",
    startDate: "2026-12-20",
    endDate: "2026-12-21",
    leaveType: "CASUAL",
    reason: "Family function",
    status: "PENDING",
    approvedBy: "",
    clientCreatedAt: 1797564730000,
    createdAt: now,
    updatedAt: now,
  };
}

function validAudit(auditId = "AUD-1") {
  return {
    auditId,
    timestamp: 1797564730000,
    actorRole: "OWNER",
    actorId: "OWNER",
    actorName: "Owner",
    action: "STAFF_ADDED",
    targetId: "SK101",
    details: "Added Ramesh Kumar",
    createdAt: pastTimestamp(),
  };
}

function validSettings() {
  const now = pastTimestamp();
  return {
    workplaceName: "SK Namkeen Unit 1",
    workplaceLat: 26.9124,
    workplaceLng: 75.7873,
    geofenceRadiusMeters: 150,
    shiftStartTime: "09:00",
    shiftEndTime: "18:00",
    lateGraceMinutes: 15,
    halfDayMinutes: 270,
    requireGpsVerification: true,
    requireFaceVerification: true,
    createdAt: now,
    updatedAt: now,
  };
}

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

test("Unauthenticated user: denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validUserProfile(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("staff").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("staff").doc("SK101").set(validStaff()));
});

test("Authenticated owner: valid profile create/update/read succeeds; cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const profileRef = aliceDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(profileRef.set(validUserProfile(ALICE_UID)));
  await assertSucceeds(profileRef.get());
  await assertSucceeds(
    profileRef.update({
      displayName: "SK Namkeen Owner",
      updatedAt: pastTimestamp(1000),
    })
  );

  // Reject cross-user reads/writes and user deletes
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: pastTimestamp(1000),
    })
  );
  await assertFails(profileRef.delete());
});

test("Staff rules: valid create/update, cross-user isolation, and rejects PII or future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const staffCol = aliceDb.collection("users").doc(ALICE_UID).collection("staff");
  const staffRef = staffCol.doc("SK101");

  await assertSucceeds(staffRef.set(validStaff("SK101")));
  await assertSucceeds(staffCol.get());

  // Partial update keeping empId and createdAt immutable
  await assertSucceeds(
    staffRef.update({
      shiftType: "NIGHT",
      shiftStart: "21:00",
      shiftEnd: "06:00",
      otHourlyRate: 100,
      updatedAt: pastTimestamp(1000),
    })
  );

  // Reject sensitive local-only fields like passwordHash
  await assertFails(
    staffCol.doc("SK102").set({
      ...validStaff("SK102"),
      passwordHash: "secret",
    })
  );

  // Reject @DocumentId "id" key leak
  await assertFails(
    staffCol.doc("SK103").set({
      id: "SK103",
      ...validStaff("SK103"),
    })
  );

  // Reject invalid shiftType
  await assertFails(
    staffCol.doc("SK104").set({
      ...validStaff("SK104"),
      shiftType: "EVENING",
    })
  );

  // Reject forged future timestamp
  await assertFails(
    staffCol.doc("SK105").set({
      ...validStaff("SK105"),
      createdAt: futureTimestamp(),
    })
  );

  // Reject createdAt tamper on update
  await assertFails(
    staffRef.update({
      createdAt: pastTimestamp(200),
      updatedAt: pastTimestamp(200),
    })
  );

  // Cross-user isolation and delete denial
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("staff").get());
  await assertFails(staffRef.delete());
});

test("Attendance rules: valid Day/Night & OT updates succeed; immutable keys and invalid OT fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const attRef = aliceDb.collection("users").doc(ALICE_UID).collection("attendance").doc("SK101_2026-12-18");

  await assertSucceeds(attRef.set(validAttendance()));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("attendance").get());
  await assertSucceeds(
    attRef.update({
      checkOutTime: "19:30:00",
      checkOutEpoch: 1797602400000,
      workedMinutes: 628,
      overtimeMinutes: 88,
      updatedAt: pastTimestamp(1000),
    })
  );

  // Reject immutable empId tampering
  await assertFails(
    attRef.update({
      empId: "SK999",
      updatedAt: pastTimestamp(500),
    })
  );

  // Reject out-of-range OT (> 720)
  await assertFails(
    attRef.update({
      overtimeMinutes: 900,
      updatedAt: pastTimestamp(500),
    })
  );
});

test("Leaves, append-only auditLogs, and workplace settings rules enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const leaveRef = aliceDb.collection("users").doc(ALICE_UID).collection("leaves").doc("LV-SK101-1");
  await assertSucceeds(leaveRef.set(validLeave()));
  await assertSucceeds(
    leaveRef.update({
      status: "APPROVED",
      approvedBy: "Owner",
      updatedAt: pastTimestamp(1000),
    })
  );

  const auditRef = aliceDb.collection("users").doc(ALICE_UID).collection("auditLogs").doc("AUD-1");
  await assertSucceeds(auditRef.set(validAudit("AUD-1")));
  await assertFails(auditRef.update({ details: "Tampered" }));
  await assertFails(auditRef.delete());

  // Settings doc ID restricted to 'workplace'
  const settingsCol = aliceDb.collection("users").doc(ALICE_UID).collection("settings");
  await assertSucceeds(settingsCol.doc("workplace").set(validSettings()));
  await assertSucceeds(
    settingsCol.doc("workplace").update({
      geofenceRadiusMeters: 200,
      updatedAt: pastTimestamp(1000),
    })
  );
  await assertFails(settingsCol.doc("other").set(validSettings()));
});
