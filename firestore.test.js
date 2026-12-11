const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_001";
const BOB_UID = "bob_user_002";
const ADMIN_UID = "admin_sagar_001";
const ADMIN_EMAIL = "sagarmthapa09@gmail.com";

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

function validProfilePayload(uid, now) {
  return {
    userId: uid,
    displayName: "Sagar Magar",
    photoUrl: "https://example.com/avatar.png",
    preferredLanguage: "ENGLISH",
    voiceGender: "FEMALE",
    personality: "DARK_ASSISTANT",
    ttsEnabled: true,
    plan: "FREE",
    dailyRequestsUsed: 0,
    lastUsageDate: "2026-12-10",
    totalRequests: 0,
    banned: false,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated users are blocked from all Dark GPT collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("app_config").doc("features").get());
  await assertFails(unauth.collection("system_logs").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, now)));
});

test("User profile prevents self-upgrade to PRO and cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, created)));

  // Allowed user preference & usage counter update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "HINDI",
      personality: "SENIOR_DEV",
      dailyRequestsUsed: 3,
      totalRequests: 3,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Self-upgrading plan to PRO must be rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      plan: "PRO",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Non-admin cannot list /users
  await assertFails(aliceDb.collection("users").get());

  // Cross-user read/write fails
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());

  // Owner can delete own account profile
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).delete());
});

test("Admin RBAC: verified admin can manage users, feature config, and system logs; unverified email fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const spoofedAdminDb = testEnv
    .authenticatedContext("spoof_uid", { email: ADMIN_EMAIL, email_verified: false })
    .firestore();
  const adminDb = testEnv
    .authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true })
    .firestore();

  const created = new Date(Date.now() - 5000);
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, created)));

  // Regular user and unverified email spoof cannot write app_config/features
  const configPayload = {
    imageGenEnabled: true,
    videoGenEnabled: true,
    codeHelperEnabled: true,
    gameCreatorEnabled: true,
    docToolsEnabled: true,
    freeDailyLimit: 25,
    proDailyLimit: 500,
    updatedAt: created,
  };
  await assertFails(aliceDb.collection("app_config").doc("features").set(configPayload));
  await assertFails(spoofedAdminDb.collection("app_config").doc("features").set(configPayload));

  // Verified admin writes feature config and regular user can read it
  await assertSucceeds(adminDb.collection("app_config").doc("features").set(configPayload));
  await assertSucceeds(aliceDb.collection("app_config").doc("features").get());

  // Verified admin can list users and upgrade Alice to PRO
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(
    adminDb.collection("users").doc(ALICE_UID).update({
      plan: "PRO",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // User can log own diagnostic error, only Admin can read logs
  await assertSucceeds(
    aliceDb.collection("system_logs").doc("err_1").set({
      userId: ALICE_UID,
      feature: "IMAGE_GEN",
      severity: "ERROR",
      message: "Timeout after 60s",
      createdAt: created,
    })
  );
  await assertFails(aliceDb.collection("system_logs").get());
  await assertSucceeds(adminDb.collection("system_logs").get());
});

test("Chats, code/game/doc creations, and edits honor strict schema validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 4000);

  // Chat message with DOCS mode + conversationId + text edit + delete
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chats").doc("c1").set({
      userId: ALICE_UID,
      conversationId: "conv_1",
      role: "USER",
      text: "Summarize this PDF in Hindi",
      mode: "DOCS",
      favorite: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chats").doc("c1").update({
      text: "Summarize this PDF in Japanese",
      favorite: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Conversation session create, rename/pin/favorite, cross-user fail, delete
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").set({
      userId: ALICE_UID,
      title: "PDF Summary",
      lastMessagePreview: "Summarize this PDF",
      pinned: false,
      favorite: false,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").update({
      title: "Hindi PDF Notes",
      pinned: true,
      favorite: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chats").doc("c1").delete()
  );

  // Creation with CODE or GAME mediaType
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("creations").doc("game_1").set({
      userId: ALICE_UID,
      mediaType: "GAME",
      prompt: "Neon space shooter in HTML5",
      title: "Neon Blaster HTML",
      aspectRatio: "16:9",
      localFileName: "game_1.html",
      sceneCount: 1,
      scriptSummary: "Canvas arcade shooter",
      favorite: false,
      createdAt: created,
      updatedAt: created,
    })
  );
});
