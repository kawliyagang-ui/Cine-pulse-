const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_1";
const BOB_UID = "bob_uid_2";
const ADMIN_UID = "admin_uid_0";
const ADMIN_EMAIL = "patsatbro@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
}

test("Unauthenticated Main App: denied private collections & writes, allowed specific non-secret config get", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("app_config").get());
  await assertFails(db.collection("error_logs").get());
  await assertFails(db.collection("admins").doc(ADMIN_UID).get());
});

test("User profile & subcollections: owner read/write works, cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredTheme: "dark",
      accentId: "scarlet",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accentId: "crimson",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user get/update must fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Watchlist create + list + delete
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("mv_1").set({
      mediaId: "/movie/1",
      title: "Crimson Horizon",
      mediaType: "movie",
      posterUrl: "https://image.tmdb.org/t/p/w500/test.jpg",
      rating: 8.5,
      releaseYear: "2026",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("watchlist").get()
  );

  // Continue watching create + update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("continue_watching").doc("mv_1").set({
      mediaId: "/movie/1",
      title: "Crimson Horizon",
      mediaType: "movie",
      posterUrl: "https://image.tmdb.org/t/p/w500/test.jpg",
      positionMs: 120000,
      durationMs: 7200000,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("continue_watching").doc("mv_1").update({
      positionMs: 240000,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Shadow update & @DocumentId rejection on user profile and watchlist", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Reject ghost field (privilege escalation)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredTheme: "dark",
      accentId: "scarlet",
      isAdmin: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject @DocumentId 'id' inside written document body
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchlist").doc("mv_2").set({
      id: "mv_2",
      mediaId: "/movie/2",
      title: "Bad Doc",
      mediaType: "movie",
      posterUrl: "https://example.com/p.jpg",
      rating: 7.0,
      releaseYear: "2026",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Admin RBAC: verified admin manages app_config and admins; spoofed/normal users blocked", async () => {
  const adminDb = adminContext().firestore();
  const spoofDb = spoofedAdminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  // Spoofed unverified email cannot create admin record or write app_config
  await assertFails(
    spoofDb.collection("admins").doc("spoof_uid").set({
      uid: "spoof_uid",
      email: ADMIN_EMAIL,
      displayName: "Spoof",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(
    spoofDb.collection("app_config").doc("backend").set({
      configType: "backend",
      proxyBaseUrl: "https://evil.workers.dev",
      apiStatus: "connected",
      updatedBy: "spoof_uid",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Normal user cannot write app_config
  await assertFails(
    aliceDb.collection("app_config").doc("backend").set({
      configType: "backend",
      proxyBaseUrl: "https://evil.workers.dev",
      apiStatus: "connected",
      updatedBy: ALICE_UID,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Verified bootstrapped admin writes admin record and app_config
  await assertSucceeds(
    adminDb.collection("admins").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: ADMIN_EMAIL,
      displayName: "Platform Admin",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    adminDb.collection("app_config").doc("backend").set({
      configType: "backend",
      proxyBaseUrl: "https://scarlet-secure-proxy.example.workers.dev",
      apiStatus: "connected",
      keyHint: "••••9a1f",
      lastLatencyMs: 142,
      updatedBy: ADMIN_UID,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Admin can save settings with Main App accent IDs (including rose, amber, violet)
  await assertSucceeds(
    adminDb.collection("app_config").doc("settings").set({
      configType: "settings",
      defaultThemeMode: "dark",
      defaultAccentId: "rose",
      downloadsEnabled: true,
      maintenanceMode: false,
      maintenanceMessage: "",
      updatedBy: ADMIN_UID,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Main App (no login) can get specific non-secret config docs, but cannot list collection
  await assertSucceeds(testEnv.unauthenticatedContext().firestore().collection("app_config").doc("backend").get());
  await assertSucceeds(testEnv.unauthenticatedContext().firestore().collection("app_config").doc("settings").get());
  await assertSucceeds(aliceDb.collection("app_config").doc("backend").get());
  await assertFails(aliceDb.collection("app_config").get());
});

test("Error logs: login-free Main App can report unresolved log; only admin can read or resolve", async () => {
  const guestDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = adminContext().firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    guestDb.collection("error_logs").doc("err_guest_1").set({
      userId: "dev_1234567890abcdef",
      source: "main_app",
      endpoint: "/proxy/v1/home",
      httpStatus: 503,
      message: "Backend proxy unconfigured",
      resolved: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    aliceDb.collection("error_logs").doc("err_1").set({
      userId: ALICE_UID,
      source: "main_app",
      endpoint: "/proxy/v1/home",
      httpStatus: 503,
      message: "Backend proxy unconfigured",
      resolved: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Regular user cannot read error logs or pre-mark resolved
  await assertFails(aliceDb.collection("error_logs").get());
  await assertFails(
    aliceDb.collection("error_logs").doc("err_2").set({
      userId: ALICE_UID,
      source: "main_app",
      endpoint: "/proxy/v1/home",
      httpStatus: 500,
      message: "Forged resolved",
      resolved: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Admin can list and mark resolved
  await assertSucceeds(adminDb.collection("error_logs").get());
  await assertSucceeds(
    adminDb.collection("error_logs").doc("err_1").update({
      resolved: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
