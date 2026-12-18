const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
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

test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = pastDate();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Unauth",
      selectedMode: "NORMAL",
      voiceLanguage: "BILINGUAL",
      autoSpeakEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("sessions").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("skills").get()
  );
});

test("UserAccount: owner create, partial update, get succeed; list/cross-user/ghost/future fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      selectedMode: "JARVIS",
      voiceLanguage: "BILINGUAL",
      autoSpeakEnabled: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      selectedMode: "DEVELOPER",
      autoSpeakEnabled: false,
      updatedAt: pastDate(1000),
    })
  );

  // Listing /users must fail
  await assertFails(aliceDb.collection("users").get());

  // Cross-user read & write must fail (PII protection)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      selectedMode: "NORMAL",
      updatedAt: pastDate(500),
    })
  );

  // Ghost field & immutable createdAt & future timestamp must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      selectedMode: "GENIUS",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("ChatSessions: owner create, query, partial update, delete succeed; invalid payloads & Bob fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastDate(10000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_1")
      .set({
        userId: ALICE_UID,
        title: "Quantum AI Discussion",
        modeName: "GENIUS",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Mirror Kotlin query: users/{uid}/sessions orderBy("updatedAt", DESC)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .orderBy("updatedAt", "desc")
      .get()
  );

  // Partial update
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_1")
      .update({
        title: "Quantum AI & Physics",
        modeName: "GENIUS",
        updatedAt: pastDate(1000),
      })
  );

  // Reject @DocumentId "id" key in write payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_2")
      .set({
        id: "sess_2",
        userId: ALICE_UID,
        title: "Bad Session",
        modeName: "NORMAL",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject invalid mode enum
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_3")
      .set({
        userId: ALICE_UID,
        title: "Invalid Mode",
        modeName: "HACKER",
        createdAt: created,
        updatedAt: created,
      })
  );

  // Bob cannot list, get, update, or delete Alice's sessions
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sessions").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_1")
      .delete()
  );

  // Owner delete succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_1")
      .delete()
  );
});

test("ChatMessages: parent-gated create, list, optional attachmentLabel, immutable updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(8000);

  // Orphan message without existing parent session must fail
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("missing_sess")
      .collection("messages")
      .doc("msg_orphan")
      .set({
        userId: ALICE_UID,
        sessionId: "missing_sess",
        role: "user",
        content: "Hello?",
        modeName: "NORMAL",
        createdAt: ts,
      })
  );

  // Create parent session first
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_chat")
      .set({
        userId: ALICE_UID,
        title: "Hindi Greeting",
        modeName: "FRIENDLY",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Create message without optional attachmentLabel
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_chat")
      .collection("messages")
      .doc("msg_1")
      .set({
        userId: ALICE_UID,
        sessionId: "sess_chat",
        role: "user",
        content: "नमस्ते AIRA!",
        modeName: "FRIENDLY",
        createdAt: pastDate(4000),
      })
  );

  // Create message with optional attachmentLabel
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_chat")
      .collection("messages")
      .doc("msg_2")
      .set({
        userId: ALICE_UID,
        sessionId: "sess_chat",
        role: "model",
        content: "नमस्ते! मैं आपकी क्या मदद कर सकती हूँ?",
        modeName: "FRIENDLY",
        attachmentLabel: "Vision Image",
        createdAt: pastDate(2000),
      })
  );

  // Mirror Kotlin query: orderBy("createdAt", "asc")
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_chat")
      .collection("messages")
      .orderBy("createdAt", "asc")
      .get()
  );

  // Updates are disallowed (append-only)
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_chat")
      .collection("messages")
      .doc("msg_1")
      .update({ content: "Tampered" })
  );

  // Cross-user read denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sessions")
      .doc("sess_chat")
      .collection("messages")
      .get()
  );
});

test("CustomSkills: owner create, update, list, delete succeed; invalid payloads & Bob fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate(9000);

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("skills")
      .doc("skill_1")
      .set({
        userId: ALICE_UID,
        title: "Daily Standup Prep",
        description: "Turn notes into a 3-point standup update.",
        category: "Productivity",
        promptTemplate: "Summarize into Yesterday/Today/Blockers:\n\n{{input}}",
        inputHint: "Paste work notes…",
        modeName: "DEVELOPER",
        iconKey: "code",
        customSkill: true,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // List query matching Kotlin repo
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("skills")
      .orderBy("createdAt", "desc")
      .get()
  );

  // Partial update
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("skills")
      .doc("skill_1")
      .update({
        title: "Engineering Standup Prep",
        updatedAt: pastDate(1000),
      })
  );

  // Reject customSkill: false or invalid iconKey
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("skills")
      .doc("skill_bad")
      .set({
        userId: ALICE_UID,
        title: "Fake Preset",
        description: "Desc",
        category: "Custom",
        promptTemplate: "Prompt {{input}}",
        inputHint: "Hint",
        modeName: "NORMAL",
        iconKey: "auto_awesome",
        customSkill: false,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Reject Bob access
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("skills").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("skills")
      .doc("skill_1")
      .delete()
  );

  // Owner delete succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("skills")
      .doc("skill_1")
      .delete()
  );
});
