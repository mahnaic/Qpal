const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_sales_1";
const BOB_UID = "bob_sales_2";
const MALLORY_UID = "mallory_outsider_3";
const TEAM_ID = "team_enterprise_1";
const INVITE_CODE = "DP7X9K";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(offsetMs = 2000) {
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

async function seedAliceTeam() {
  const ts = pastTime(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("teams").doc(TEAM_ID).set({
      name: "Enterprise West",
      inviteCode: INVITE_CODE,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      memberNames: ["Alice Chen"],
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("team_invites").doc(INVITE_CODE).set({
      teamId: TEAM_ID,
      teamName: "Enterprise West",
      ownerId: ALICE_UID,
      createdAt: ts,
    });
  });
}

test("Unauthenticated users cannot read or write any CRM collection", async () => {
  await seedAliceTeam();
  const unauth = testEnv.unauthenticatedContext().firestore();
  const ts = pastTime();

  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("teams").doc(TEAM_ID).get());
  await assertFails(unauth.collection("team_invites").doc(INVITE_CODE).get());
  await assertFails(unauth.collection("contacts").get());
  await assertFails(unauth.collection("deals").get());
  await assertFails(unauth.collection("meeting_notes").get());
  await assertFails(unauth.collection("follow_up_tasks").get());
  await assertFails(
    unauth.collection("deals").doc("deal_unauth").set({
      teamId: TEAM_ID,
      ownerId: ALICE_UID,
      ownerName: "Alice",
      memberUids: [ALICE_UID],
      title: "Unauthorized",
      company: "Acme",
      contactId: "",
      contactName: "",
      amountUsd: 10000,
      stage: "LEAD",
      probability: 15,
      expectedCloseDate: "2026-12-31",
      nextStep: "Call",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("User profile enforces owner-only PII isolation and immutable createdAt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Chen",
      email: "alice@dealpulse.io",
      activeTeamId: TEAM_ID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Owner can read & update activeTeamId
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      activeTeamId: "team_2",
      updatedAt: pastTime(1000),
    })
  );

  // Cross-user PII read & list denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get());

  // Shadow update & future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTime(500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Team creation and invite-code join flow works and blocks unauthorized tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTime(5000);

  await assertSucceeds(
    aliceDb.collection("teams").doc(TEAM_ID).set({
      name: "Enterprise West",
      inviteCode: INVITE_CODE,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      memberNames: ["Alice Chen"],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("team_invites").doc(INVITE_CODE).set({
      teamId: TEAM_ID,
      teamName: "Enterprise West",
      ownerId: ALICE_UID,
      createdAt: ts,
    })
  );

  // Invite list enumeration must fail; get by exact code succeeds
  await assertFails(bobDb.collection("team_invites").get());
  await assertSucceeds(bobDb.collection("team_invites").doc(INVITE_CODE).get());

  // Bob cannot hijack team name while joining
  await assertFails(
    bobDb.collection("teams").doc(TEAM_ID).update({
      name: "Hijacked Team",
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: ["Alice Chen", "Bob Lee"],
      updatedAt: pastTime(1000),
    })
  );

  // Bob validly joins by appending only himself
  await assertSucceeds(
    bobDb.collection("teams").doc(TEAM_ID).update({
      memberUids: [ALICE_UID, BOB_UID],
      memberNames: ["Alice Chen", "Bob Lee"],
      updatedAt: pastTime(1000),
    })
  );

  // Filtered memberUids team query succeeds; unfiltered fails
  await assertSucceeds(
    bobDb.collection("teams").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(bobDb.collection("teams").get());
});

test("Contacts, Deals, Meeting Notes, and Follow-Up Tasks match Kotlin payloads and block outsiders", async () => {
  await seedAliceTeam();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const malloryDb = testEnv.authenticatedContext(MALLORY_UID).firestore();
  const ts = pastTime(5000);

  // 1. Contact create + update + query
  await assertSucceeds(
    aliceDb.collection("contacts").doc("contact_1").set({
      teamId: TEAM_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      fullName: "Priya Nair",
      company: "Kestrel Cloud",
      roleTitle: "VP Engineering",
      email: "priya@kestrel.io",
      phone: "+1-415-555-0199",
      leadStatus: "PROSPECT",
      tags: ["Enterprise", "Q4"],
      notesSummary: "Evaluating 150 seats",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("contacts").doc("contact_1").update({
      address: "100 Feet Road, Indiranagar, Bengaluru",
      latitude: 12.9784,
      longitude: 77.6408,
      updatedAt: pastTime(2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("contacts").doc("contact_located").set({
      teamId: TEAM_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      fullName: "Josephine Darakjy",
      company: "Chanay LLC",
      roleTitle: "Director",
      email: "josephine@chanay.example",
      phone: "+1-212-555-0142",
      address: "Spring St, New York, NY 10013",
      latitude: 40.7233,
      longitude: -74.003,
      leadStatus: "LEAD",
      tags: ["Field"],
      notesSummary: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Reject out-of-range coordinates
  await assertFails(
    aliceDb.collection("contacts").doc("contact_1").update({
      latitude: 120.5,
      longitude: 77.6408,
      updatedAt: pastTime(1500),
    })
  );
  await assertFails(
    aliceDb.collection("contacts").doc("contact_1").update({
      latitude: 12.9784,
      longitude: -200.0,
      updatedAt: pastTime(1400),
    })
  );
  await assertSucceeds(
    aliceDb.collection("contacts").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("contacts").get());
  await assertFails(malloryDb.collection("contacts").doc("contact_1").get());

  // Reject @DocumentId 'id' ghost field on create
  await assertFails(
    aliceDb.collection("contacts").doc("contact_bad").set({
      id: "contact_bad",
      teamId: TEAM_ID,
      ownerId: ALICE_UID,
      memberUids: [ALICE_UID],
      fullName: "Bad Payload",
      company: "",
      roleTitle: "",
      email: "",
      phone: "",
      leadStatus: "LEAD",
      tags: [],
      notesSummary: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // 2. Deal create + currency update + invalid currency denial + move stage + outsider denial
  await assertSucceeds(
    aliceDb.collection("deals").doc("deal_1").set({
      teamId: TEAM_ID,
      ownerId: ALICE_UID,
      ownerName: "Alice Chen",
      memberUids: [ALICE_UID],
      title: "Kestrel Annual Platform License",
      company: "Kestrel Cloud",
      contactId: "contact_1",
      contactName: "Priya Nair",
      amountUsd: 4800000,
      currency: "INR",
      stage: "QUALIFIED",
      probability: 35,
      expectedCloseDate: "2026-12-28",
      nextStep: "Send security questionnaire",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("deals").doc("deal_1").update({
      currency: "EUR",
      updatedAt: pastTime(1500),
    })
  );
  await assertFails(
    aliceDb.collection("deals").doc("deal_1").update({
      currency: "FAKE",
      updatedAt: pastTime(1200),
    })
  );
  await assertSucceeds(
    aliceDb.collection("deals").doc("deal_1").update({
      stage: "PROPOSAL",
      probability: 60,
      updatedAt: pastTime(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("deals").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(malloryDb.collection("deals").doc("deal_1").update({
    stage: "LOST",
    probability: 0,
    updatedAt: pastTime(500),
  }));

  // 3. Meeting Note create + query
  await assertSucceeds(
    aliceDb.collection("meeting_notes").doc("note_1").set({
      teamId: TEAM_ID,
      ownerId: ALICE_UID,
      authorName: "Alice Chen",
      memberUids: [ALICE_UID],
      title: "Kestrel Discovery Call",
      rawNotes: "Priya wants SOC2 report by Friday and pricing for 150 seats.",
      aiSummary: "Strong interest in 150-seat annual plan pending SOC2 review.",
      sentiment: "POSITIVE",
      contactId: "contact_1",
      contactName: "Priya Nair",
      dealId: "deal_1",
      dealTitle: "Kestrel Annual Platform License",
      meetingDateMillis: Date.now() - 3600000,
      tasksGeneratedCount: 1,
      calendarEventId: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("meeting_notes").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // 4. Follow-Up Task create + toggle status + calendar sync metadata update
  await assertSucceeds(
    aliceDb.collection("follow_up_tasks").doc("task_1").set({
      teamId: TEAM_ID,
      ownerId: ALICE_UID,
      assigneeName: "Alice Chen",
      memberUids: [ALICE_UID],
      title: "Send SOC2 Type II report to Priya",
      details: "Include security FAQ and 150-seat pricing tier.",
      priority: "HIGH",
      status: "OPEN",
      dueAtMillis: Date.now() + 86400000,
      durationMinutes: 30,
      contactId: "contact_1",
      contactName: "Priya Nair",
      dealId: "deal_1",
      dealTitle: "Kestrel Annual Platform License",
      sourceNoteId: "note_1",
      calendarEventId: "",
      calendarSyncedAtMillis: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("follow_up_tasks").doc("task_1").update({
      calendarEventId: "evt_9821",
      calendarSyncedAtMillis: Date.now(),
      updatedAt: pastTime(1000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("follow_up_tasks").doc("task_1").update({
      status: "DONE",
      updatedAt: pastTime(500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("follow_up_tasks").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(malloryDb.collection("follow_up_tasks").doc("task_1").get());
  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("follow_up_tasks").doc("task_1").update({
      createdAt: pastTime(100),
      updatedAt: pastTime(100),
    })
  );
});
