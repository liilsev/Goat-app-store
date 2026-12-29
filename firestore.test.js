const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_owner_01";
const ADMIN_EMAIL = "bigstou16@gmail.com";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function buildUserPayload(uid, email = "alice@example.com") {
  const ts = pastDate(10000);
  return {
    userId: uid,
    displayName: "Alice Dev",
    email,
    deviceModel: "Pixel 9",
    accountStatus: "ACTIVE",
    autoDownload: true,
    autoInstall: false,
    wifiOnly: true,
    notifyReleases: true,
    notifyInstalls: true,
    notifyCrashes: false,
    checkIntervalMinutes: 60,
    installedCount: 2,
    lastActiveAt: ts,
    createdAt: ts,
    updatedAt: ts,
  };
}

function buildAppPayload(ownerUid, visibility = "STORE") {
  const ts = pastDate(10000);
  return {
    ownerUid,
    visibility,
    name: "Goat Notes",
    packageName: "com.goat.notes",
    category: "PRODUCTIVITY",
    channel: "STABLE",
    description: "Fast offline-ready field notes.",
    latestVersionName: "2.1.0",
    latestVersionCode: 210,
    minSdk: 24,
    sizeBytes: 18432000,
    downloadCount: 10,
    activeUsersCount: 5,
    crashCount: 0,
    releaseNotes: "Improved sync stability.",
    apkUrl: "https://example.com/goat-notes-2.1.0.apk",
    sha256: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
    accentHex: "#10B981",
    iconSymbol: "note",
    forceUpdate: false,
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("apps").where("visibility", "==", "STORE").get());
  await assertFails(db.collection("store_users").doc(ALICE_UID).set(buildUserPayload(ALICE_UID)));
  await assertFails(db.collection("crash_reports").get());
  await assertFails(db.collection("admin_vault").doc("config").get());
});

test("User profile isolation, preferences update, and privilege-escalation guard", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  // Alice creates own profile
  await assertSucceeds(aliceDb.collection("store_users").doc(ALICE_UID).set(buildUserPayload(ALICE_UID)));

  // Alice cannot self-suspend or add ghost field
  await assertFails(
    aliceDb.collection("store_users").doc(ALICE_UID).update({
      accountStatus: "SUSPENDED",
      updatedAt: pastDate(1000),
    })
  );
  await assertFails(
    aliceDb.collection("store_users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Alice can update her own preferences & heartbeat
  await assertSucceeds(
    aliceDb.collection("store_users").doc(ALICE_UID).update({
      autoInstall: true,
      lastActiveAt: pastDate(1000),
      updatedAt: pastDate(1000),
    })
  );

  // Bob cannot read Alice's profile or list users
  await assertFails(bobDb.collection("store_users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("store_users").get());

  // Spoofed unverified admin email is rejected
  const spoofDb = testEnv.authenticatedContext("spoof_99", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  await assertFails(spoofDb.collection("store_users").get());

  // Verified bootstrapped admin can list users and change accountStatus
  await assertSucceeds(adminDb.collection("store_users").get());
  await assertSucceeds(
    adminDb.collection("store_users").doc(ALICE_UID).update({
      accountStatus: "SUSPENDED",
      updatedAt: pastDate(500),
    })
  );
});

test("App catalog visibility, download increment, and admin-only mutations", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();

  // Admin publishes STORE app and ADMIN_ONLY app
  await assertSucceeds(adminDb.collection("apps").doc("app_store_1").set(buildAppPayload(ADMIN_UID, "STORE")));
  await assertSucceeds(adminDb.collection("apps").doc("app_internal_1").set(buildAppPayload(ADMIN_UID, "ADMIN_ONLY")));

  // Alice cannot create ADMIN_ONLY drafts, spoof ownerUid, or list unfiltered apps
  await assertFails(aliceDb.collection("apps").doc("app_evil_draft").set(buildAppPayload(ALICE_UID, "ADMIN_ONLY")));
  await assertFails(aliceDb.collection("apps").doc("app_evil_owner").set({ ...buildAppPayload(ADMIN_UID, "STORE"), downloadCount: 0, activeUsersCount: 0 }));
  await assertFails(aliceDb.collection("apps").get());

  // Alice can query STORE apps and read STORE app
  await assertSucceeds(aliceDb.collection("apps").where("visibility", "==", "STORE").get());
  await assertFails(aliceDb.collection("apps").doc("app_internal_1").get());

  // Alice can increment downloadCount by exactly +1
  await assertSucceeds(
    aliceDb.collection("apps").doc("app_store_1").update({
      downloadCount: 11,
      updatedAt: pastDate(500),
    })
  );

  // Alice cannot jump downloadCount by +100 or overwrite name on another owner's app
  await assertFails(
    aliceDb.collection("apps").doc("app_store_1").update({
      downloadCount: 111,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("apps").doc("app_store_1").update({
      name: "Hijacked App",
      updatedAt: pastDate(500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    adminDb.collection("apps").doc("app_future").set({
      ...buildAppPayload(ADMIN_UID, "STORE"),
      createdAt: new Date(Date.now() + 60000),
    })
  );
});

test("User publisher approval workflow: pending review, admin approve/reject, isolation, and suspension", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(aliceDb.collection("store_users").doc(ALICE_UID).set(buildUserPayload(ALICE_UID)));

  const alicePendingApp = {
    ...buildAppPayload(ALICE_UID, "PENDING_REVIEW"),
    publisherName: "Alice Dev",
    iconUrl: "https://example.com/alice-icon.png",
    downloadCount: 0,
    activeUsersCount: 0,
    crashCount: 0,
    forceUpdate: false,
    reviewNote: "",
  };

  // Alice cannot bypass admin approval, forge counters/forceUpdate/reviewNote, or use insecure icon URLs
  await assertFails(
    aliceDb.collection("apps").doc("alice_bypass_store").set({
      ...alicePendingApp,
      visibility: "STORE",
    })
  );
  await assertFails(
    aliceDb.collection("apps").doc("alice_forged_dl").set({
      ...alicePendingApp,
      downloadCount: 99,
    })
  );
  await assertFails(
    aliceDb.collection("apps").doc("alice_forged_force").set({
      ...alicePendingApp,
      forceUpdate: true,
    })
  );
  await assertFails(
    aliceDb.collection("apps").doc("alice_forged_note").set({
      ...alicePendingApp,
      reviewNote: "Pre-approved",
    })
  );
  await assertFails(
    aliceDb.collection("apps").doc("alice_bad_icon_url").set({
      ...alicePendingApp,
      iconUrl: "http://insecure.example.com/icon.png",
    })
  );

  // Alice submits her own app for admin review
  await assertSucceeds(aliceDb.collection("apps").doc("alice_app_1").set(alicePendingApp));

  // Alice can read her own pending app via ownerUid query; Bob cannot see it
  await assertSucceeds(aliceDb.collection("apps").where("ownerUid", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("apps").doc("alice_app_1").get());

  // Alice pushes a pending release under her own app (cannot bypass approval with STORE or ADMIN_ONLY)
  await assertSucceeds(
    aliceDb.collection("apps").doc("alice_app_1").collection("releases").doc("rel_1").set({
      appId: "alice_app_1",
      visibility: "PENDING_REVIEW",
      versionName: "2.1.0",
      versionCode: 210,
      channel: "STABLE",
      releaseNotes: "Initial submission.",
      apkUrl: "https://example.com/alice-app-2.1.0.apk",
      sha256: "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
      sizeBytes: 18432000,
      publishedBy: ALICE_UID,
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("apps").doc("alice_app_1").collection("releases").doc("rel_bad").set({
      appId: "alice_app_1",
      visibility: "STORE",
      versionName: "2.2.0",
      versionCode: 220,
      channel: "STABLE",
      releaseNotes: "Bypass attempt.",
      sizeBytes: 18432000,
      publishedBy: ALICE_UID,
      createdAt: ts,
    })
  );

  // Alice cannot self-approve her app or spoof reviewNote
  await assertFails(
    aliceDb.collection("apps").doc("alice_app_1").update({
      visibility: "STORE",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("apps").doc("alice_app_1").update({
      reviewNote: "Looks good!",
      updatedAt: pastDate(500),
    })
  );

  // Admin can reject with a note, then approve to STORE
  await assertSucceeds(
    adminDb.collection("apps").doc("alice_app_1").update({
      visibility: "REJECTED",
      reviewNote: "Missing SHA-256 verification.",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    adminDb.collection("apps").doc("alice_app_1").update({
      visibility: "STORE",
      reviewNote: "",
      updatedAt: pastDate(400),
    })
  );
  await assertSucceeds(bobDb.collection("apps").doc("alice_app_1").get());

  // When Alice updates her approved app, it must re-enter PENDING_REVIEW (cannot stay STORE on edit)
  await assertFails(
    aliceDb.collection("apps").doc("alice_app_1").update({
      latestVersionName: "2.2.0",
      latestVersionCode: 220,
      updatedAt: pastDate(350),
    })
  );
  await assertSucceeds(
    aliceDb.collection("apps").doc("alice_app_1").update({
      visibility: "PENDING_REVIEW",
      latestVersionName: "2.2.0",
      latestVersionCode: 220,
      releaseNotes: "Updated build.",
      updatedAt: pastDate(350),
    })
  );

  // Alice cannot elevate forceUpdate or downloadCount on her own app
  await assertFails(
    aliceDb.collection("apps").doc("alice_app_1").update({
      forceUpdate: true,
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    aliceDb.collection("apps").doc("alice_app_1").update({
      downloadCount: 500,
      updatedAt: pastDate(300),
    })
  );

  // Bob cannot modify, publish a release to, or delete Alice's app
  await assertFails(
    bobDb.collection("apps").doc("alice_app_1").update({
      visibility: "PENDING_REVIEW",
      name: "Bob Steals App",
      updatedAt: pastDate(300),
    })
  );
  await assertFails(
    bobDb.collection("apps").doc("alice_app_1").collection("releases").doc("bob_rel").set({
      appId: "alice_app_1",
      visibility: "PENDING_REVIEW",
      versionName: "9.9.9",
      versionCode: 999,
      channel: "STABLE",
      releaseNotes: "Hijack.",
      sizeBytes: 1000,
      publishedBy: BOB_UID,
      createdAt: ts,
    })
  );
  await assertFails(bobDb.collection("apps").doc("alice_app_1").delete());

  // Suspended Alice cannot submit new apps or update her existing app
  await assertSucceeds(
    adminDb.collection("store_users").doc(ALICE_UID).update({
      accountStatus: "SUSPENDED",
      updatedAt: pastDate(250),
    })
  );
  await assertFails(aliceDb.collection("apps").doc("alice_app_2").set(alicePendingApp));
  await assertFails(
    aliceDb.collection("apps").doc("alice_app_1").update({
      visibility: "PENDING_REVIEW",
      releaseNotes: "Blocked while suspended.",
      updatedAt: pastDate(200),
    })
  );

  // Restored Alice can delete her own app
  await assertSucceeds(
    adminDb.collection("store_users").doc(ALICE_UID).update({
      accountStatus: "ACTIVE",
      updatedAt: pastDate(100),
    })
  );
  await assertSucceeds(aliceDb.collection("apps").doc("alice_app_1").delete());
});

test("Crash reports, analytics events, downloads, and admin vault protections", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const ts = pastDate(5000);

  // Alice creates a download record under her own subcollection
  await assertSucceeds(
    aliceDb.collection("store_users").doc(ALICE_UID).collection("downloads").doc("dl_1").set({
      appId: "app_store_1",
      appName: "Goat Notes",
      packageName: "com.goat.notes",
      versionName: "2.1.0",
      versionCode: 210,
      status: "DOWNLOADING",
      progressPercent: 40,
      bytesDownloaded: 4000,
      totalBytes: 10000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("store_users").doc(ALICE_UID).collection("downloads").get());
  await assertFails(bobDb.collection("store_users").doc(ALICE_UID).collection("downloads").get());

  // Alice files a crash report
  await assertSucceeds(
    aliceDb.collection("crash_reports").doc("cr_1").set({
      userId: ALICE_UID,
      userEmail: "alice@example.com",
      appId: "app_store_1",
      appName: "Goat Notes",
      packageName: "com.goat.notes",
      versionName: "2.1.0",
      versionCode: 210,
      severity: "ERROR",
      status: "OPEN",
      title: "NullPointerException in SyncWorker",
      stackTrace: "java.lang.NullPointerException at SyncWorker.kt:42",
      deviceModel: "Pixel 9",
      androidVersion: "15",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Non-admins cannot read private crash reports (only submit them)
  await assertFails(aliceDb.collection("crash_reports").where("userId", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("crash_reports").doc("cr_1").get());
  await assertFails(aliceDb.collection("crash_reports").doc("cr_1").update({ status: "RESOLVED", updatedAt: pastDate(500) }));

  // Admin can triage crash report
  await assertSucceeds(adminDb.collection("crash_reports").get());
  await assertSucceeds(adminDb.collection("crash_reports").doc("cr_1").update({ status: "RESOLVED", updatedAt: pastDate(500) }));

  // Analytics event creation (append-only, admin-only reads)
  await assertSucceeds(
    aliceDb.collection("analytics_events").doc("ev_1").set({
      userId: ALICE_UID,
      appId: "app_store_1",
      eventType: "SESSION_ACTIVE",
      channel: "STABLE",
      dayKey: "2026-12-29",
      createdAt: ts,
    })
  );
  await assertFails(aliceDb.collection("analytics_events").where("userId", "==", ALICE_UID).get());
  await assertSucceeds(adminDb.collection("analytics_events").get());
  await assertFails(aliceDb.collection("analytics_events").doc("ev_1").update({ eventType: "DOWNLOAD_STARTED" }));

  // Admin vault config is strictly admin-only
  const vaultPayload = {
    ownerUid: ADMIN_UID,
    saltBase64: "MTIzNDU2Nzg5MDEyMzQ1Ng==",
    hashBase64: "YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXoxMjM0NTY=",
    iterations: 120000,
    createdAt: ts,
    updatedAt: ts,
  };
  await assertFails(aliceDb.collection("admin_vault").doc("config").set(vaultPayload));
  await assertSucceeds(adminDb.collection("admin_vault").doc("config").set(vaultPayload));
  await assertFails(aliceDb.collection("admin_vault").doc("config").get());
  await assertSucceeds(adminDb.collection("admin_vault").doc("config").get());
});
