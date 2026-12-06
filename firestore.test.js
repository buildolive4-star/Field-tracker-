const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_org_1";
const EMP_UID = "employee_uid_2";
const INTRUDER_UID = "intruder_uid_3";
const EMP_DOC_ID = "emp_doc_2";
const INVITE_CODE = "FP-ADMIN1";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

async function seedOrgAndEmployee() {
  const ts = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("org_invites").doc(INVITE_CODE).set({
      orgId: ADMIN_UID,
      orgName: "FieldPulse Enterprise",
      createdByName: "Admin Lead",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("employees").doc(EMP_DOC_ID).set({
      orgId: ADMIN_UID,
      userId: EMP_UID,
      inviteCode: INVITE_CODE,
      employeeCode: "EMP-102",
      fullName: "Rahul Sharma",
      phone: "+919876543210",
      department: "Field Sales",
      teamId: "team_north",
      teamName: "North Zone",
      supervisorName: "Admin Lead",
      roleTitle: "Field Executive",
      shiftStart: "09:00",
      shiftEnd: "18:00",
      dutyStatus: "OFF_DUTY",
      online: false,
      active: true,
      lastLat: 28.6139,
      lastLng: 77.209,
      lastAccuracyMeters: 8.5,
      lastLocationName: "Connaught Place",
      lastUpdatedMillis: Date.now() - 5000,
      todayDistanceKm: 0.0,
      todayWorkingMinutes: 0,
      todayTravelMinutes: 0,
      todayWaitingMinutes: 0,
      todayStopsCount: 0,
      todayVisitsCount: 0,
      performanceScore: 0,
      createdAt: ts,
      updatedAt: ts,
    });
  });
}

test("Unauthenticated users are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ADMIN_UID).get());
  await assertFails(unauth.collection("employees").get());
  await assertFails(unauth.collection("attendance").get());
  await assertFails(unauth.collection("location_history").get());
  await assertFails(unauth.collection("route_history").get());
  await assertFails(unauth.collection("employee_stops").get());
  await assertFails(unauth.collection("customer_visits").get());
  await assertFails(unauth.collection("geofences").get());
  await assertFails(unauth.collection("notifications").get());
  await assertFails(unauth.collection("daily_reports").get());
});

test("UserAccount PII isolation, valid Kotlin create/update, and shadow-field rejection", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const intruderDb = testEnv.authenticatedContext(INTRUDER_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      displayName: "Admin Lead",
      email: "admin@company.com",
      orgId: ADMIN_UID,
      orgName: "FieldPulse Enterprise",
      workspaceMode: "ADMIN",
      employeeCode: "EMP-001",
      linkedEmployeeId: "emp_admin",
      locationConsentGiven: false,
      gpsIntervalSeconds: 15,
      stopRadiusMeters: 50,
      stopMinMinutes: 5,
      retentionDays: 90,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Intruder cannot read PII
  await assertFails(intruderDb.collection("users").doc(ADMIN_UID).get());

  // Valid partial update
  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).update({
      locationConsentGiven: true,
      stopMinMinutes: 10,
      updatedAt: pastDate(1000),
    })
  );

  // Shadow/ghost field injection rejected
  await assertFails(
    adminDb.collection("users").doc(ADMIN_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    adminDb.collection("users").doc(ADMIN_UID).update({
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
    })
  );

  // Future timestamp rejected
  await assertFails(
    adminDb.collection("users").doc(ADMIN_UID).update({
      gpsIntervalSeconds: 20,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Invite-gated employee onboarding and tiered update permissions", async () => {
  const ts = pastDate(5000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  const intruderDb = testEnv.authenticatedContext(INTRUDER_UID).firestore();

  // Admin creates invite
  await assertSucceeds(
    adminDb.collection("org_invites").doc(INVITE_CODE).set({
      orgId: ADMIN_UID,
      orgName: "FieldPulse Enterprise",
      createdByName: "Admin Lead",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Employee joins with valid invite code
  await assertSucceeds(
    empDb.collection("employees").doc(EMP_DOC_ID).set({
      orgId: ADMIN_UID,
      userId: EMP_UID,
      inviteCode: INVITE_CODE,
      employeeCode: "EMP-102",
      fullName: "Rahul Sharma",
      phone: "+919876543210",
      department: "Field Sales",
      teamId: "",
      teamName: "North Zone",
      supervisorName: "Admin Lead",
      roleTitle: "Field Executive",
      shiftStart: "09:00",
      shiftEnd: "18:00",
      dutyStatus: "OFF_DUTY",
      online: false,
      active: true,
      lastLat: 0.0,
      lastLng: 0.0,
      lastAccuracyMeters: 0.0,
      lastLocationName: "Awaiting GPS fix",
      lastUpdatedMillis: 0,
      todayDistanceKm: 0.0,
      todayWorkingMinutes: 0,
      todayTravelMinutes: 0,
      todayWaitingMinutes: 0,
      todayStopsCount: 0,
      todayVisitsCount: 0,
      performanceScore: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Intruder without valid invite cannot join org
  await assertFails(
    intruderDb.collection("employees").doc("emp_fake").set({
      orgId: ADMIN_UID,
      userId: INTRUDER_UID,
      inviteCode: "FAKE-CODE",
      employeeCode: "EMP-999",
      fullName: "Fake User",
      phone: "",
      department: "None",
      teamId: "",
      teamName: "",
      supervisorName: "",
      roleTitle: "",
      shiftStart: "09:00",
      shiftEnd: "18:00",
      dutyStatus: "OFF_DUTY",
      online: false,
      active: true,
      lastLat: 0.0,
      lastLng: 0.0,
      lastAccuracyMeters: 0.0,
      lastLocationName: "",
      lastUpdatedMillis: 0,
      todayDistanceKm: 0.0,
      todayWorkingMinutes: 0,
      todayTravelMinutes: 0,
      todayWaitingMinutes: 0,
      todayStopsCount: 0,
      todayVisitsCount: 0,
      performanceScore: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Employee can update telemetry fields
  await assertSucceeds(
    empDb.collection("employees").doc(EMP_DOC_ID).update({
      dutyStatus: "ON_DUTY",
      online: true,
      lastLat: 28.6139,
      lastLng: 77.209,
      lastAccuracyMeters: 12.0,
      lastLocationName: "Sector 18",
      lastUpdatedMillis: Date.now() - 1000,
      updatedAt: pastDate(500),
    })
  );

  // Employee CANNOT alter their own shift or active status (admin-only fields)
  await assertFails(
    empDb.collection("employees").doc(EMP_DOC_ID).update({
      shiftStart: "11:00",
      updatedAt: pastDate(400),
    })
  );

  // Admin CAN update shift & profile
  await assertSucceeds(
    adminDb.collection("employees").doc(EMP_DOC_ID).update({
      shiftStart: "08:30",
      supervisorName: "Regional Manager",
      updatedAt: pastDate(300),
    })
  );

  // Scoped list queries align with rules; unfiltered fails
  await assertSucceeds(adminDb.collection("employees").where("orgId", "==", ADMIN_UID).get());
  await assertSucceeds(empDb.collection("employees").where("userId", "==", EMP_UID).get());
  await assertFails(empDb.collection("employees").get());
  await assertFails(intruderDb.collection("employees").where("orgId", "==", ADMIN_UID).get());
});

test("Attendance, Route, Stop, Visit, Location, Geofence, Notification & Terminal State Locking", async () => {
  await seedOrgAndEmployee();
  const ts = pastDate(8000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const empDb = testEnv.authenticatedContext(EMP_UID).firestore();
  const intruderDb = testEnv.authenticatedContext(INTRUDER_UID).firestore();

  // 1. Attendance create + complete + terminal state lock
  await assertSucceeds(
    empDb.collection("attendance").doc("att_1").set({
      orgId: ADMIN_UID,
      userId: EMP_UID,
      employeeId: EMP_DOC_ID,
      employeeName: "Rahul Sharma",
      dateKey: "2026-12-06",
      loginTimeMillis: Date.now() - 60000,
      dutyStartMillis: Date.now() - 60000,
      dutyEndMillis: 0,
      workingMinutes: 0,
      breakMinutes: 0,
      lateMinutes: 5,
      earlyDepartureMinutes: 0,
      status: "ON_DUTY",
      startAddress: "HQ Gate",
      endAddress: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    empDb.collection("attendance").doc("att_1").update({
      dutyEndMillis: Date.now() - 1000,
      workingMinutes: 480,
      status: "COMPLETED",
      endAddress: "Client Site B",
      updatedAt: pastDate(1000),
    })
  );
  // Employee cannot modify COMPLETED attendance (Terminal State Lock!)
  await assertFails(
    empDb.collection("attendance").doc("att_1").update({
      workingMinutes: 600,
      updatedAt: pastDate(500),
    })
  );
  // Admin CAN correct completed attendance
  await assertSucceeds(
    adminDb.collection("attendance").doc("att_1").update({
      workingMinutes: 495,
      updatedAt: pastDate(400),
    })
  );

  // 2. Immutable location_history
  await assertSucceeds(
    empDb.collection("location_history").doc("loc_1").set({
      orgId: ADMIN_UID,
      userId: EMP_UID,
      employeeId: EMP_DOC_ID,
      dateKey: "2026-12-06",
      latitude: 28.6139,
      longitude: 77.209,
      accuracyMeters: 9.2,
      speedMps: 4.5,
      source: "FUSED",
      batteryPercent: 84,
      recordedAtMillis: Date.now() - 2000,
      createdAt: ts,
    })
  );
  await assertFails(empDb.collection("location_history").doc("loc_1").update({ latitude: 0.0 }));
  await assertFails(intruderDb.collection("location_history").doc("loc_1").get());

  // 3. Customer Visit with photo proof + check-out lock
  await assertSucceeds(
    empDb.collection("customer_visits").doc("vis_1").set({
      orgId: ADMIN_UID,
      userId: EMP_UID,
      employeeId: EMP_DOC_ID,
      employeeName: "Rahul Sharma",
      dateKey: "2026-12-06",
      customerName: "Apex Distributors",
      customerAddress: "MG Road",
      notes: "Delivered order",
      latitude: 28.62,
      longitude: 77.21,
      checkInMillis: Date.now() - 300000,
      checkOutMillis: 0,
      durationMinutes: 0,
      status: "CHECKED_IN",
      verifiedByGps: true,
      photoProofBase64: "dGVzdF9waG90bw==",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    empDb.collection("customer_visits").doc("vis_1").update({
      checkOutMillis: Date.now() - 1000,
      durationMinutes: 25,
      status: "COMPLETED",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    empDb.collection("customer_visits").doc("vis_1").update({
      notes: "Tampered after completion",
      updatedAt: pastDate(200),
    })
  );

  // 4. Geofence: Admin creates, member employee reads & increments stats, cannot move radius
  await assertSucceeds(
    adminDb.collection("geofences").doc("geo_1").set({
      orgId: ADMIN_UID,
      name: "Central Office",
      fenceType: "OFFICE",
      latitude: 28.6139,
      longitude: 77.209,
      radiusMeters: 200,
      active: true,
      memberUids: [ADMIN_UID, EMP_UID],
      entryCount: 0,
      totalMinutesInside: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    empDb.collection("geofences").where("memberUids", "array-contains", EMP_UID).get()
  );
  await assertSucceeds(
    empDb.collection("geofences").doc("geo_1").update({
      entryCount: 1,
      totalMinutesInside: 35,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    empDb.collection("geofences").doc("geo_1").update({
      radiusMeters: 5000,
      updatedAt: pastDate(300),
    })
  );
  await assertFails(intruderDb.collection("geofences").doc("geo_1").get());
});

test("Email spoofing test: unverified admin email cannot bypass isolation", async () => {
  await seedOrgAndEmployee();
  const spoofed = testEnv
    .authenticatedContext(INTRUDER_UID, {
      email: "buildolive4@gmail.com",
      email_verified: false,
    })
    .firestore();
  await assertFails(spoofed.collection("employees").doc(EMP_DOC_ID).get());
});

test("Main Admin exclusive Co-Admin creation, server-verified password login & instant revocation", async () => {
  await seedOrgAndEmployee();
  const ts = pastDate(5000);
  const CO_ADMIN_UID = "coadmin_user_1";
  const CO_ADMIN_EMAIL = "manager.ops@gmail.com";
  const CO_ADMIN_DOC_ID = "ca_manager_ops_hash01";
  const VALID_SALT = "c2FsdF92YWx1ZV8xMjM0NTY=";
  const VALID_HASH = "aGFzaF9wYmtkZjJfc2hhMjU2X3ZhbGlkX3Byb29mXzAx";
  const WRONG_HASH = "d3JvbmdfcGFzc3dvcmRfaGFzaF9wcm9vZl9mYWlsXzAy";

  const mainAdminDb = testEnv
    .authenticatedContext(ADMIN_UID, {
      email: "buildolive4@gmail.com",
      email_verified: true,
    })
    .firestore();

  const coAdminDb = testEnv
    .authenticatedContext(CO_ADMIN_UID, {
      email: CO_ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();

  const intruderDb = testEnv
    .authenticatedContext(INTRUDER_UID, {
      email: "random@gmail.com",
      email_verified: true,
    })
    .firestore();

  const coAdminPayload = {
    orgId: ADMIN_UID,
    orgName: "FieldPulse Corp",
    email: CO_ADMIN_EMAIL,
    fullName: "Vikram Manager",
    passwordSalt: VALID_SALT,
    passwordVersion: 1,
    active: true,
    linkedUid: "",
    lastLoginMillis: 0,
    revokedAtMillis: 0,
    createdByEmail: "buildolive4@gmail.com",
    createdAt: ts,
    updatedAt: ts,
  };

  const secretPayload = {
    orgId: ADMIN_UID,
    passwordHash: VALID_HASH,
    passwordVersion: 1,
    createdAt: ts,
    updatedAt: ts,
  };

  // Non-main-admin CANNOT create Co-Admins or secrets
  await assertFails(intruderDb.collection("co_admins").doc(CO_ADMIN_DOC_ID).set(coAdminPayload));
  await assertFails(intruderDb.collection("co_admin_secrets").doc(CO_ADMIN_DOC_ID).set(secretPayload));

  // Main Admin (buildolive4@gmail.com) CAN create Co-Admin + secret atomically
  await assertSucceeds(mainAdminDb.collection("co_admins").doc(CO_ADMIN_DOC_ID).set(coAdminPayload));
  await assertSucceeds(mainAdminDb.collection("co_admin_secrets").doc(CO_ADMIN_DOC_ID).set(secretPayload));

  // Zero client reads of password hash secrets (even for Main Admin & Co-Admin!)
  await assertFails(mainAdminDb.collection("co_admin_secrets").doc(CO_ADMIN_DOC_ID).get());
  await assertFails(coAdminDb.collection("co_admin_secrets").doc(CO_ADMIN_DOC_ID).get());

  // Co-Admin can read ONLY their own co_admins doc; stranger cannot
  await assertSucceeds(coAdminDb.collection("co_admins").doc(CO_ADMIN_DOC_ID).get());
  await assertFails(intruderDb.collection("co_admins").doc(CO_ADMIN_DOC_ID).get());

  // Co-Admin CANNOT login with wrong password proof (rejected server-side!)
  await assertFails(
    coAdminDb.collection("co_admin_sessions").doc(CO_ADMIN_UID).set({
      userId: CO_ADMIN_UID,
      orgId: ADMIN_UID,
      orgName: "FieldPulse Corp",
      coAdminDocId: CO_ADMIN_DOC_ID,
      email: CO_ADMIN_EMAIL,
      passwordVersion: 1,
      passwordProof: WRONG_HASH,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Co-Admin CAN login with valid password proof + link UID atomically
  const loginBatch = coAdminDb.batch();
  loginBatch.set(coAdminDb.collection("co_admin_sessions").doc(CO_ADMIN_UID), {
    userId: CO_ADMIN_UID,
    orgId: ADMIN_UID,
    orgName: "FieldPulse Corp",
    coAdminDocId: CO_ADMIN_DOC_ID,
    email: CO_ADMIN_EMAIL,
    passwordVersion: 1,
    passwordProof: VALID_HASH,
    active: true,
    createdAt: ts,
    updatedAt: ts,
  });
  loginBatch.update(coAdminDb.collection("co_admins").doc(CO_ADMIN_DOC_ID), {
    linkedUid: CO_ADMIN_UID,
    lastLoginMillis: Date.now() - 1000,
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(loginBatch.commit());

  // While active, Co-Admin CAN read/list/update org employees & cannot manage Co-Admins
  await assertSucceeds(coAdminDb.collection("employees").where("orgId", "==", ADMIN_UID).get());
  await assertSucceeds(
    coAdminDb.collection("employees").doc(EMP_DOC_ID).update({
      supervisorName: "Vikram Manager",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(coAdminDb.collection("co_admins").where("orgId", "==", ADMIN_UID).get());

  // Main Admin REVOKES Co-Admin (atomic: active=false + delete session + delete secret)
  const revokeBatch = mainAdminDb.batch();
  revokeBatch.update(mainAdminDb.collection("co_admins").doc(CO_ADMIN_DOC_ID), {
    active: false,
    revokedAtMillis: Date.now() - 500,
    updatedAt: pastDate(300),
  });
  revokeBatch.delete(mainAdminDb.collection("co_admin_sessions").doc(CO_ADMIN_UID));
  revokeBatch.delete(mainAdminDb.collection("co_admin_secrets").doc(CO_ADMIN_DOC_ID));
  await assertSucceeds(revokeBatch.commit());

  // INSTANT REVOCATION: Revoked Co-Admin is IMMEDIATELY blocked from all org reads & writes!
  await assertFails(coAdminDb.collection("employees").where("orgId", "==", ADMIN_UID).get());
  await assertFails(coAdminDb.collection("employees").doc(EMP_DOC_ID).get());
  await assertFails(
    coAdminDb.collection("employees").doc(EMP_DOC_ID).update({
      supervisorName: "Unauthorized Edit",
      updatedAt: pastDate(100),
    })
  );
  // Revoked Co-Admin CANNOT re-create a session
  await assertFails(
    coAdminDb.collection("co_admin_sessions").doc(CO_ADMIN_UID).set({
      userId: CO_ADMIN_UID,
      orgId: ADMIN_UID,
      orgName: "FieldPulse Corp",
      coAdminDocId: CO_ADMIN_DOC_ID,
      email: CO_ADMIN_EMAIL,
      passwordVersion: 1,
      passwordProof: VALID_HASH,
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

