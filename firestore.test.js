const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_welder_123";
const BOB_UID = "bob_welder_456";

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

test("Unauthenticated user cannot read or write customer diary", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("customers").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("customers").doc("cust_1").set({
      userId: ALICE_UID,
      customerName: "Ramesh Verma",
      phone: "9876543210",
      jobType: "GATE",
      status: "NAAP",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can list empty collections, create, partially update, and delete CustomerJob", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Empty list query succeeds without undefined property error
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("customers").get());

  // Create customer matching Kotlin repository payload (no 'id' field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("cust_1").set({
      userId: ALICE_UID,
      customerName: "Rajesh Sharma",
      phone: "9829012345",
      address: "Shastri Nagar, Plot 14",
      jobType: "GATE",
      status: "NAAP",
      ratePerSqFt: 115.0,
      advancePaid: 5000.0,
      notes: "1.5 inch pipe heavy frame",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update preserving createdAt and userId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("cust_1").update({
      status: "WORK",
      advancePaid: 10000.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("cust_1").update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("cust_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid jobType / future timestamp / embedded id
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("cust_bad_id").set({
      id: "cust_bad_id",
      userId: ALICE_UID,
      customerName: "Bad",
      phone: "123",
      jobType: "GATE",
      status: "NAAP",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("cust_future").set({
      userId: ALICE_UID,
      customerName: "Future",
      phone: "123",
      jobType: "GATE",
      status: "NAAP",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("cust_1").delete());
});

test("Cross-user access to customers and measurements is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).collection("customers").doc("bob_cust").set({
      userId: BOB_UID,
      customerName: "Bob Client",
      phone: "9999988888",
      jobType: "GRILL",
      status: "ORDER",
      createdAt: new Date(Date.now() - 10000),
      updatedAt: new Date(Date.now() - 10000),
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("customers").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("customers").doc("bob_cust").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("customers").doc("bob_cust").update({
      status: "DELIVERED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can manage MeasurementItem subcollection only under existing customer", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  // Fails without parent customer
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID)
      .collection("customers").doc("missing_cust")
      .collection("measurements").doc("m_1").set({
        userId: ALICE_UID,
        customerId: "missing_cust",
        label: "Main Gate",
        widthMm: 3048,
        heightMm: 2134,
        quantity: 1,
        source: "LASER_CAM",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Create parent customer first
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("customers").doc("cust_1").set({
      userId: ALICE_UID,
      customerName: "Suresh",
      phone: "9811122233",
      jobType: "GATE",
      status: "NAAP",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Create measurement succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID)
      .collection("customers").doc("cust_1")
      .collection("measurements").doc("m_1").set({
        userId: ALICE_UID,
        customerId: "cust_1",
        label: "Main Gate",
        widthMm: 3048.0,
        heightMm: 2134.0,
        depthMm: 50.0,
        quantity: 1,
        source: "LASER_CAM",
        note: "Two-leaf folding",
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // List succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID)
      .collection("customers").doc("cust_1")
      .collection("measurements").get()
  );

  // Reject quantity = 0
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID)
      .collection("customers").doc("cust_1")
      .collection("measurements").doc("m_bad").set({
        userId: ALICE_UID,
        customerId: "cust_1",
        label: "Zero Qty",
        widthMm: 1000,
        heightMm: 1000,
        quantity: 0,
        source: "MANUAL",
        createdAt: ts,
        updatedAt: ts,
      })
  );
});

test("Owner can save and delete QuickMeasurement; update is denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("quick_measurements").doc("qm_1").set({
      userId: ALICE_UID,
      label: "Front Wall",
      widthMm: 2438.4,
      heightMm: 1828.8,
      distanceCm: 250.0,
      createdAt: ts,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("quick_measurements").doc("qm_1").update({
      label: "Edited",
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("quick_measurements").doc("qm_1").delete()
  );
});
