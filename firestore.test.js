const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_coder_123";
const BOB_UID = "bob_coder_456";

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

function validProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "Alice Dev",
    darkTheme: true,
    fontSizeSp: 14,
    tabSize: 2,
    wordWrap: false,
    realTimeCheck: true,
    autoSaveOnFix: false,
    showLineNumbers: true,
    autoCloseBrackets: true,
    autoIndent: true,
    showBeginnerHints: true,
    bugsFixed: 0,
    filesCreated: 1,
    aiBuilds: 0,
    challengesCompleted: 0,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validProject(uid, ts) {
  return {
    userId: uid,
    title: "Portfolio Starter",
    description: "Responsive landing page with dark theme.",
    primaryLanguage: "web",
    fileCount: 2,
    files: [
      {
        name: "index.html",
        relativePath: "index.html",
        language: "html",
        content: "<h1>Hello</h1>",
      },
      {
        name: "styles.css",
        relativePath: "styles.css",
        language: "css",
        content: "body { color: white; }",
      },
    ],
    createdAt: ts,
    updatedAt: ts,
  };
}

test("Unauthenticated users cannot read or write user data or subcollections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, ts)));
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("cloudProjects").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("challenges").get());
});

test("Owner can create, read, and partially update profile; rejects ghost fields & future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 10000);
  const profileRef = aliceDb.collection("users").doc(ALICE_UID);

  await assertSucceeds(profileRef.set(validProfile(ALICE_UID, ts)));
  await assertSucceeds(profileRef.get());

  await assertSucceeds(
    profileRef.update({
      fontSizeSp: 16,
      bugsFixed: 4,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    profileRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject shadow/ghost field
  await assertFails(
    profileRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    profileRef.update({
      fontSizeSp: 15,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject out-of-range fontSizeSp
  await assertFails(
    profileRef.update({
      fontSizeSp: 40,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation blocks reading or mutating another user's profile and projects", async () => {
  const ts = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set(validProfile(BOB_UID, ts));
    await db.collection("users").doc(BOB_UID).collection("cloudProjects").doc("bob_proj").set(validProject(BOB_UID, ts));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("cloudProjects").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("cloudProjects").doc("bob_proj").delete());
});

test("Owner can CRUD cloudProjects and rejects mismatched fileCount or extra id field", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 10000);
  const projectsCol = aliceDb.collection("users").doc(ALICE_UID).collection("cloudProjects");

  await assertSucceeds(projectsCol.doc("proj_1").set(validProject(ALICE_UID, ts)));
  await assertSucceeds(projectsCol.get());
  await assertSucceeds(
    projectsCol.doc("proj_1").update({
      title: "Portfolio v2",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject @DocumentId 'id' leaking into document payload
  await assertFails(
    projectsCol.doc("proj_2").set({
      id: "proj_2",
      ...validProject(ALICE_UID, ts),
    })
  );

  // Reject mismatched fileCount
  await assertFails(
    projectsCol.doc("proj_3").set({
      ...validProject(ALICE_UID, ts),
      fileCount: 9,
    })
  );

  await assertSucceeds(projectsCol.doc("proj_1").delete());
});

test("Owner can record and list completed challenges; rejects invalid language", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  const challengesCol = aliceDb.collection("users").doc(ALICE_UID).collection("challenges");

  await assertSucceeds(
    challengesCol.doc("html_hero_card").set({
      userId: ALICE_UID,
      challengeKey: "html_hero_card",
      title: "Accessible Image Card",
      language: "html",
      score: 100,
      completedAt: ts,
    })
  );
  await assertSucceeds(challengesCol.get());

  await assertFails(
    challengesCol.doc("bad_lang").set({
      userId: ALICE_UID,
      challengeKey: "bad_lang",
      title: "Invalid Language",
      language: "ruby",
      score: 100,
      completedAt: ts,
    })
  );
});
