const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_driver_1";
const BOB_UID = "bob_driver_2";
const ADMIN_UID = "admin_rahul_1";
const ADMIN_EMAIL = "rahulking2759@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function tsPast() {
  return new Date(Date.now() - 1000);
}

function tsFuture() {
  return new Date(Date.now() + 60000);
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
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("app_config").doc("global").get());
  await assertFails(unauthDb.collection("broadcasts").where("active", "==", true).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      phone: "9876543210",
      email: "alice@example.com",
      otpVerified: false,
      blocked: false,
      lastActiveOnline: true,
      createdAt: tsPast(),
      updatedAt: tsPast(),
    })
  );
});

test("Users can self-register, manage own OTP challenge, and update own contact/otpVerified but NEVER set blocked or read others", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const created = tsPast();

  // Self-create fails if blocked=true
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      phone: "9876543210",
      email: "alice@example.com",
      otpVerified: false,
      blocked: true,
      lastActiveOnline: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Self-create fails if ghost field / @DocumentId id is included
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      id: ALICE_UID,
      userId: ALICE_UID,
      phone: "9876543210",
      email: "alice@example.com",
      otpVerified: false,
      blocked: false,
      lastActiveOnline: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid self-create succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      phone: "9876543210",
      email: "alice@example.com",
      otpVerified: false,
      blocked: false,
      lastActiveOnline: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Private OTP challenge create + update succeeds for owner only
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("otp_challenge").set({
      userId: ALICE_UID,
      codeHash: "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
      phone: "9876543210",
      email: "alice@example.com",
      expiresAtMs: Date.now() + 300000,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private").doc("otp_challenge").get()
  );

  // Owner verifies OTP and marks otpVerified=true
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      otpVerified: true,
      lastActiveOnline: true,
      updatedAt: tsPast(),
    })
  );

  // Owner cannot modify createdAt or blocked
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      blocked: true,
      updatedAt: tsPast(),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: tsPast(),
      updatedAt: tsPast(),
    })
  );

  // Cross-user PII read and list denied; cross-user delete denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());

  // Phone-only user self-registration succeeds (email empty)
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      phone: "9876500000",
      email: "",
      otpVerified: false,
      blocked: false,
      lastActiveOnline: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Email-only user update succeeds (phone empty)
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).update({
      phone: "",
      email: "bob_only@example.com",
      updatedAt: tsPast(),
    })
  );

  // Neither phone nor email is rejected
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).update({
      phone: "",
      email: "",
      updatedAt: tsPast(),
    })
  );
});

test("Email spoofing with unverified admin email is rejected", async () => {
  const spoofAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();

  await assertFails(spoofAdminDb.collection("users").get());
  await assertFails(
    spoofAdminDb.collection("app_config").doc("global").set({
      autoAcceptEnabled: false,
      routeTrackingEnabled: true,
      broadcastsEnabled: true,
      maintenanceMode: true,
      maintenanceMessage: "Hacked",
      updatedBy: "spoof_uid",
      updatedAt: tsPast(),
    })
  );
});

test("Verified admin can block/unblock users, update global app_config, publish broadcasts, and manage hashed secret", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const nowPast = tsPast();

  // Seed user
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      phone: "9876543210",
      email: "alice@example.com",
      otpVerified: true,
      blocked: false,
      lastActiveOnline: true,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  // Admin stores and rotates hashed admin secret record
  await assertSucceeds(
    adminDb.collection("admins").doc(ADMIN_UID).set({
      adminUid: ADMIN_UID,
      email: ADMIN_EMAIL,
      secretSalt: "0123456789abcdef0123456789abcdef",
      secretHash: "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789",
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );
  await assertSucceeds(
    adminDb.collection("admins").doc(ADMIN_UID).update({
      secretSalt: "fedcba9876543210fedcba9876543210",
      secretHash: "1111111111111111111111111111111111111111111111111111111111111111",
      updatedAt: tsPast(),
    })
  );
  await assertFails(aliceDb.collection("admins").doc(ADMIN_UID).get());

  // Admin lists all users & blocks Alice
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      blocked: true,
      updatedAt: tsPast(),
    })
  );

  // Admin sets global feature & maintenance config
  await assertSucceeds(
    adminDb.collection("app_config").doc("global").set({
      autoAcceptEnabled: true,
      routeTrackingEnabled: true,
      broadcastsEnabled: true,
      maintenanceMode: false,
      maintenanceMessage: "",
      updatedBy: ADMIN_UID,
      updatedAt: tsPast(),
    })
  );

  // Normal signed-in user can read global config doc directly, but cannot update or list
  await assertSucceeds(aliceDb.collection("app_config").doc("global").get());
  await assertFails(aliceDb.collection("app_config").get());
  await assertFails(
    aliceDb.collection("app_config").doc("global").update({
      maintenanceMode: true,
      updatedBy: ALICE_UID,
      updatedAt: tsPast(),
    })
  );

  // Admin publishes active & inactive broadcasts
  await assertSucceeds(
    adminDb.collection("broadcasts").doc("b1").set({
      title: "Peak Hours Alert",
      message: "High surge active near Park Street.",
      priority: "ALERT",
      active: true,
      senderUid: ADMIN_UID,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );
  await assertSucceeds(
    adminDb.collection("broadcasts").doc("b2").set({
      title: "Archived Notice",
      message: "Old hidden notice.",
      priority: "INFO",
      active: false,
      senderUid: ADMIN_UID,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  // Normal user MUST filter active == true (unfiltered list denied)
  await assertSucceeds(aliceDb.collection("broadcasts").where("active", "==", true).get());
  await assertFails(aliceDb.collection("broadcasts").get());
  await assertFails(aliceDb.collection("broadcasts").doc("b2").get());

  // Admin can list all broadcasts unfiltered & delete
  await assertSucceeds(adminDb.collection("broadcasts").get());
  await assertSucceeds(adminDb.collection("broadcasts").doc("b2").delete());

  // Future timestamp tampered payload fails
  await assertFails(
    adminDb.collection("broadcasts").doc("b3").set({
      title: "Future Bad",
      message: "Bad timestamp",
      priority: "INFO",
      active: true,
      senderUid: ADMIN_UID,
      createdAt: tsFuture(),
      updatedAt: tsFuture(),
    })
  );
});

test("Users can submit and read own feedback tickets while admins can list, reply, and resolve; cross-user feedback access is denied", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const nowPast = tsPast();

  // Owner submits valid feedback ticket
  await assertSucceeds(
    aliceDb.collection("feedback").doc("fb_1").set({
      userId: ALICE_UID,
      userPhone: "9876543210",
      userEmail: "alice@example.com",
      category: "FEEDBACK",
      subject: "Faster Porter detection",
      message: "Great app, please add dark route filter.",
      status: "OPEN",
      adminReply: "",
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  // User cannot spoof status RESOLVED or forge adminReply on create
  await assertFails(
    aliceDb.collection("feedback").doc("fb_spoof").set({
      userId: ALICE_UID,
      userPhone: "9876543210",
      userEmail: "alice@example.com",
      category: "BUG",
      subject: "Spoofed",
      message: "Should fail",
      status: "RESOLVED",
      adminReply: "Done",
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  // Scoped user query succeeds; unfiltered list and cross-user reads fail
  await assertSucceeds(aliceDb.collection("feedback").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("feedback").get());
  await assertFails(bobDb.collection("feedback").doc("fb_1").get());
  await assertFails(bobDb.collection("feedback").doc("fb_1").delete());

  // User cannot reply to own feedback
  await assertFails(
    aliceDb.collection("feedback").doc("fb_1").update({
      status: "RESOLVED",
      adminReply: "Self approved",
      updatedAt: tsPast(),
    })
  );

  // Admin can list all feedback and reply/resolve
  await assertSucceeds(adminDb.collection("feedback").get());
  await assertSucceeds(
    adminDb.collection("feedback").doc("fb_1").update({
      status: "RESOLVED",
      adminReply: "Added in upcoming update.",
      updatedAt: tsPast(),
    })
  );

  // Owner can delete own account profile when requesting account deletion
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      phone: "9876543210",
      email: "alice@example.com",
      otpVerified: true,
      blocked: false,
      lastActiveOnline: true,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());
});
