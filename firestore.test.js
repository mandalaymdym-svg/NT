const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";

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

function pastDate(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
}

function validProfilePayload(uid, email = "alice@example.com") {
  const now = pastDate(2000);
  return {
    uid,
    email,
    displayName: "Alice",
    photoUrl: "https://lh3.googleusercontent.com/a/alice",
    providerId: "google.com",
    emailVerified: true,
    createdAt: now,
    updatedAt: now,
    lastLoginAt: now,
  };
}

function validPreferencesPayload(userId) {
  const now = pastDate(2000);
  return {
    userId,
    voiceGender: "FEMALE",
    speakingSpeed: 1.0,
    voiceVolume: 1.0,
    subtitleEnabled: true,
    subtitleFont: "ZAWGYI_ONE",
    subtitleSizeSp: 22.0,
    subtitleVerticalPosition: 0.8,
    videoAspectRatio: "ORIGINAL",
    videoQuality: "FHD_1080P",
    watermarkName: "NT Recap",
    createdAt: now,
    updatedAt: now,
  };
}

function validProjectPayload(userId) {
  const now = pastDate(2000);
  return {
    userId,
    projectTitle: "Test Movie Recap",
    videoDisplayName: "movie.mp4",
    videoDurationMs: 120000,
    videoWidth: 1920,
    videoHeight: 1080,
    statusHeadline: "ပြီးစီးပါပြီ",
    progressFraction: 1.0,
    stageStatus: "COMPLETED",
    aspectRatioName: "ORIGINAL",
    qualityName: "FHD_1080P",
    voiceoverSummary: "Nara Mini v1 (YeeNyunn/nara-mini-v1)",
    timingConflictCount: 0,
    validated: true,
    validationSummary: "Validation Passed",
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated users cannot read or write profiles, preferences, or projects", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("preferences").doc("app_settings").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("projects").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").doc("job_1").set(validProjectPayload(ALICE_UID))
  );
});

test("User profile supports valid create and partial update while blocking cross-user PII reads and ghost fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Cross-user PII read, write, list, and delete must fail
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hijacked" }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).delete());

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice Studio",
      updatedAt: pastDate(500),
      lastLoginAt: pastDate(500),
    })
  );

  // Immutable createdAt or uid tamper fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(100),
      updatedAt: pastDate(100),
      lastLoginAt: pastDate(100),
    })
  );

  // Ghost field / API key injection in profile fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      groqKey1: "gsk_leak",
      updatedAt: pastDate(100),
      lastLoginAt: pastDate(100),
    })
  );
});

test("Preferences allow owner create/update for app_settings only and reject API keys or invalid bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const alicePrefRef = aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("app_settings");
  await assertSucceeds(alicePrefRef.set(validPreferencesPayload(ALICE_UID)));

  // Partial update on preferences
  await assertSucceeds(
    alicePrefRef.update({
      voiceGender: "MALE",
      speakingSpeed: 1.15,
      updatedAt: pastDate(400),
    })
  );

  // Out-of-bounds speed rejected
  await assertFails(
    alicePrefRef.update({
      speakingSpeed: 3.0,
      updatedAt: pastDate(300),
    })
  );

  // Storing API key field inside Firestore preferences rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("other_doc").set(validPreferencesPayload(ALICE_UID))
  );
  await assertFails(
    alicePrefRef.update({
      assemblyKey: "secret",
      updatedAt: pastDate(300),
    })
  );

  // Cross-user preference read rejected
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("preferences").doc("app_settings").get()
  );
});

test("Projects subcollection enforces owner isolation, Kotlin payload parity, @DocumentId exclusion, and safe list queries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceProjects = aliceDb.collection("users").doc(ALICE_UID).collection("projects");
  const bobAliceProjects = bobDb.collection("users").doc(ALICE_UID).collection("projects");

  // Empty subcollection list succeeds for owner and fails for other users
  await assertSucceeds(aliceProjects.get());
  await assertFails(bobAliceProjects.get());

  // Valid create (no @DocumentId `id` field)
  await assertSucceeds(aliceProjects.doc("job_abc_1").set(validProjectPayload(ALICE_UID)));

  // Reject payload containing `@DocumentId` `id` key
  await assertFails(
    aliceProjects.doc("job_with_id").set({
      ...validProjectPayload(ALICE_UID),
      id: "job_with_id",
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    aliceProjects.doc("job_future").set({
      ...validProjectPayload(ALICE_UID),
      createdAt: new Date(Date.now() + 120000),
      updatedAt: new Date(Date.now() + 120000),
    })
  );

  // Valid partial update
  await assertSucceeds(
    aliceProjects.doc("job_abc_1").update({
      statusHeadline: "MP4 ထုတ်လုပ်ပြီးပါပြီ",
      progressFraction: 1.0,
      stageStatus: "COMPLETED",
      validated: true,
      updatedAt: pastDate(300),
    })
  );

  // Invalid stageStatus enum fails
  await assertFails(
    aliceProjects.doc("job_abc_1").update({
      stageStatus: "HACKED",
      updatedAt: pastDate(200),
    })
  );

  // Cross-user read/update/delete fails
  await assertFails(bobAliceProjects.doc("job_abc_1").get());
  await assertFails(bobAliceProjects.doc("job_abc_1").update({ projectTitle: "Tampered", updatedAt: pastDate(100) }));
  await assertFails(bobAliceProjects.doc("job_abc_1").delete());

  // Owner list & delete succeed
  await assertSucceeds(aliceProjects.orderBy("updatedAt", "desc").get());
  await assertSucceeds(aliceProjects.doc("job_abc_1").delete());
});
