const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_1";
const BOB_UID = "bob_student_2";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write user tasks", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("tasks").get());
});

test("Owner can create and partially update profile and task", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد",
      email: "ahmed@example.com",
      xp: 0,
      level: 1,
      streakDays: 0,
      totalFocusMinutes: 0,
      tasksCompletedCount: 0,
      dailyDistractingLimitMinutes: 60,
      themeMode: "DARK",
      strictLockEnabled: true,
      onboardingComplete: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").set({
      userId: ALICE_UID,
      title: "حل التمارين من صفحة 1 إلى 20",
      description: "تمارين الوحدة الأولى",
      subject: "الرياضيات",
      category: "STUDY",
      requiredCount: 20,
      pageStart: 1,
      pageEnd: 20,
      requiredContent: "كتابة خطوات الحل",
      dueDateMillis: Date.now() + 86400000,
      expectedMinutes: 60,
      proofType: "PAGES_SOLVED",
      priority: "HIGH",
      status: "PENDING",
      completedUnits: 0,
      elapsedSeconds: 0,
      xpReward: 200,
      subtasks: ["0|الجزء الأول"],
      pageStatuses: ["MISSING", "MISSING"],
      startedAtMillis: 0,
      completedAtMillis: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Partial update preserves immutable fields
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").update({
      status: "IN_FOCUS",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // List subcollection query matching Kotlin repository
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).collection("tasks").get()
  );

  // Reject ghost field & future timestamp
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").update({
      ghostField: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Cross-user access is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const past = new Date(Date.now() - 5000);
    await ctx.firestore().collection("users").doc(BOB_UID).collection("tasks").doc("t1").set({
      userId: BOB_UID,
      title: "مهمة خاصة",
      description: "",
      subject: "فيزياء",
      category: "STUDY",
      requiredCount: 1,
      pageStart: 1,
      pageEnd: 1,
      requiredContent: "",
      dueDateMillis: 0,
      expectedMinutes: 30,
      proofType: "PAGES_SOLVED",
      priority: "MEDIUM",
      status: "PENDING",
      completedUnits: 0,
      elapsedSeconds: 0,
      xpReward: 100,
      subtasks: [],
      pageStatuses: ["MISSING"],
      startedAtMillis: 0,
      completedAtMillis: 0,
      createdAt: past,
      updatedAt: past,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("tasks").doc("t1").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("tasks").get());
});

test("Verifications and focus sessions are immutable once created", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 3000);
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).collection("verifications").doc("v1").set({
      userId: ALICE_UID,
      taskId: "task_1",
      taskTitle: "واجب الفيزياء",
      verdict: "ACCEPTED",
      summary: "تم التحقق من الحلول",
      rejectionReasons: [],
      acceptedPages: ["ص 1"],
      missingPages: [],
      retakePages: [],
      duplicateNotes: [],
      evidenceCount: 1,
      xpAwarded: 150,
      createdAt: past,
    })
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("verifications").doc("v1").update({
      xpAwarded: 9999,
    })
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("verifications").doc("v1").delete()
  );
});
