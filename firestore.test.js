const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProperty(ownerId, overrides = {}) {
  const past = new Date(Date.now() - 5000);
  return {
    ownerId,
    ownerDisplayName: "Alice Owner",
    title: "Sunlit 2BHK Corner Flat",
    description: "Bright corner flat with parking and metro water.",
    locality: "Anna Nagar",
    city: "Chennai",
    latitude: 13.085,
    longitude: 80.21,
    bhk: 2,
    propertyType: "APARTMENT",
    monthlyRent: 24000,
    advanceAmount: 100000,
    maintenanceMonthly: 2000,
    otherCharges: 0,
    areaSqFt: 1120,
    furnishing: "SEMI_FURNISHED",
    facilities: ["Covered Parking", "24x7 Water"],
    imageKey: "apartment",
    virtualTourStops: ["Living Room", "Balcony"],
    ownerLanguages: ["en", "ta"],
    listingStatus: "AVAILABLE",
    verifiedStatus: "PENDING_REVIEW",
    reportCount: 0,
    lastConfirmedAt: past,
    createdAt: past,
    updatedAt: past,
    ...overrides,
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any PALASE collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("properties").where("listingStatus", "==", "AVAILABLE").get());
  await assertFails(unauthDb.collection("properties").doc("prop_1").set(validProperty(ALICE_UID)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("enquiries").where("participantUids", "array-contains", ALICE_UID).get());
});

test("User profile, saved properties, and alerts enforce strict per-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      roleMode: "TENANT",
      preferredLanguage: "ta",
      maxBudget: 30000,
      preferredBhk: 2,
      preferredRadiusKm: 5,
      memoryConsent: true,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved").doc("prop_1").set({
      propertyId: "prop_1",
      title: "Sunlit 2BHK",
      locality: "Anna Nagar",
      bhk: 2,
      monthlyRent: 24000,
      advanceAmount: 100000,
      maintenanceMonthly: 2000,
      otherCharges: 0,
      imageKey: "apartment",
      savedAt: past,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("saved").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("saved").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("alerts").doc("alert_1").set({
      locality: "Anna Nagar",
      maxRent: 28000,
      minBhk: 2,
      radiusKm: 5,
      active: true,
      createdAt: past,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("alerts").get());
});

test("Properties enforce owner-only mutation, anti-escalation, and filtered list queries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Reject self-assigned verification badge
  await assertFails(
    aliceDb.collection("properties").doc("prop_bad").set(
      validProperty(ALICE_UID, { verifiedStatus: "OWNER_SELF_VERIFIED" })
    )
  );
  // Reject future timestamp
  await assertFails(
    aliceDb.collection("properties").doc("prop_future").set(
      validProperty(ALICE_UID, { createdAt: new Date(Date.now() + 60000) })
    )
  );
  // Reject unexpected @DocumentId id field
  await assertFails(
    aliceDb.collection("properties").doc("prop_id_field").set(
      validProperty(ALICE_UID, { id: "prop_id_field" })
    )
  );

  // Valid create succeeds
  await assertSucceeds(aliceDb.collection("properties").doc("prop_1").set(validProperty(ALICE_UID)));

  // Filtered queries match allow list
  await assertSucceeds(bobDb.collection("properties").where("listingStatus", "==", "AVAILABLE").get());
  await assertSucceeds(aliceDb.collection("properties").where("ownerId", "==", ALICE_UID).get());
  // Unfiltered query denied
  await assertFails(bobDb.collection("properties").get());

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("properties").doc("prop_1").update({
      listingStatus: "RENTED",
      lastConfirmedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user update and delete denied
  await assertFails(
    bobDb.collection("properties").doc("prop_1").update({
      listingStatus: "AVAILABLE",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.collection("properties").doc("prop_1").delete());
});

test("Enquiries and translated messages enforce participantUids isolation and terminal lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("enquiries").doc("enq_1").set({
      propertyId: "prop_1",
      propertyTitle: "Sunlit 2BHK",
      tenantId: ALICE_UID,
      tenantName: "Alice",
      ownerId: BOB_UID,
      ownerName: "Bob",
      participantUids: [ALICE_UID, BOB_UID],
      enquiryStatus: "OPEN",
      visitNote: "Can we visit tomorrow?",
      lastMessagePreview: "Can we visit tomorrow?",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(bobDb.collection("enquiries").where("participantUids", "array-contains", BOB_UID).get());
  await assertFails(charlieDb.collection("enquiries").doc("enq_1").get());

  // Translated message write by participant succeeds; immutable afterwards
  await assertSucceeds(
    aliceDb.collection("enquiries").doc("enq_1").collection("messages").doc("msg_1").set({
      enquiryId: "enq_1",
      senderId: ALICE_UID,
      senderName: "Alice",
      participantUids: [ALICE_UID, BOB_UID],
      originalText: "Is water 24x7?",
      originalLang: "en",
      translatedText: "24 மணி நேரமும் தண்ணீர் வருமா?",
      targetLang: "ta",
      createdAt: past,
    })
  );
  await assertFails(
    aliceDb.collection("enquiries").doc("enq_1").collection("messages").doc("msg_1").update({
      originalText: "Tampered",
    })
  );
  await assertFails(
    charlieDb.collection("enquiries").doc("enq_1").collection("messages").doc("msg_2").set({
      enquiryId: "enq_1",
      senderId: CHARLIE_UID,
      senderName: "Charlie",
      participantUids: [ALICE_UID, BOB_UID],
      originalText: "Intruder",
      originalLang: "en",
      translatedText: "Intruder",
      targetLang: "en",
      createdAt: past,
    })
  );

  // Terminal state lock
  await assertSucceeds(
    bobDb.collection("enquiries").doc("enq_1").update({
      enquiryStatus: "CLOSED",
      lastMessagePreview: "Closed",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("enquiries").doc("enq_1").update({
      enquiryStatus: "OPEN",
      lastMessagePreview: "Reopen",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Property reports allow creation by reporter and block cross-user reads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("property_reports").doc("rep_1").set({
      propertyId: "prop_1",
      reporterId: ALICE_UID,
      reason: "Outdated rent",
      details: "Owner confirmed higher rent.",
      createdAt: past,
    })
  );
  await assertSucceeds(aliceDb.collection("property_reports").where("reporterId", "==", ALICE_UID).get());
  await assertFails(bobDb.collection("property_reports").doc("rep_1").get());
  await assertFails(aliceDb.collection("property_reports").doc("rep_1").delete());
});
