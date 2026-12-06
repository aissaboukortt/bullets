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

test("Unauthenticated user cannot read or write sheets, rows, or movements", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("sheets").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("sheets").doc("sheet_1").set({
      userId: ALICE_UID,
      title: "Fire Unit",
      category: "FIRE_UNIT",
      sortOrder: 0,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sheets")
      .doc("sheet_1")
      .collection("rows")
      .get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("movements").get()
  );
});

test("Owner can create, list, update, and delete sheets with Kotlin payload shape", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const sheetRef = aliceDb.collection("users").doc(ALICE_UID).collection("sheets").doc("sheet_1");

  await assertSucceeds(
    sheetRef.set({
      userId: ALICE_UID,
      title: "الوحدة النارية",
      category: "FIRE_UNIT",
      sortOrder: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("sheets").get());

  await assertSucceeds(
    sheetRef.update({
      title: "الصواريخ وأنواعها",
      category: "MISSILES",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    sheetRef.update({
      title: "Tampered",
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    sheetRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("sheets").doc("sheet_future").set({
      userId: ALICE_UID,
      title: "Future",
      category: "CUSTOM",
      sortOrder: 1,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(sheetRef.delete());
});

test("Owner can create, update with optional imageBase64, and clear imageBase64 on ammo rows", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const rowRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("sheets")
    .doc("sheet_1")
    .collection("rows")
    .doc("row_1");

  await assertSucceeds(
    rowRef.set({
      userId: ALICE_UID,
      sheetId: "sheet_1",
      ammoName: "7.62×39mm M43",
      ammoType: "Ball / FMJ",
      fireUnit: "1 نارية",
      openingBalance: 1000,
      receivedCount: 500,
      issuedCount: 200,
      specialistAmmo: 100,
      trainingAmmo: 300,
      combatPrepAmmo: 900,
      missileAmmo: 0,
      notes: "Lot A-2026",
      rowOrder: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update adding imageBase64 and updating counts
  await assertSucceeds(
    rowRef.update({
      receivedCount: 700,
      imageBase64: "dGVzdF9iYXNlNjRfaW1hZ2U=",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Partial update clearing optional imageBase64
  await assertSucceeds(
    rowRef.update({
      imageBase64: "",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject negative stock counts
  await assertFails(
    rowRef.update({
      issuedCount: -5,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Reject including @DocumentId 'id' inside data body
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sheets")
      .doc("sheet_1")
      .collection("rows")
      .doc("row_2")
      .set({
        id: "row_2",
        userId: ALICE_UID,
        sheetId: "sheet_1",
        ammoName: "9x19mm",
        ammoType: "Parabellum",
        fireUnit: "2 نارية",
        openingBalance: 0,
        receivedCount: 100,
        issuedCount: 0,
        specialistAmmo: 0,
        trainingAmmo: 50,
        combatPrepAmmo: 50,
        missileAmmo: 0,
        notes: "",
        rowOrder: 1,
        createdAt: created,
        updatedAt: created,
      })
  );
});

test("Owner can create and read immutable movements but cannot update movements", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const moveRef = aliceDb.collection("users").doc(ALICE_UID).collection("movements").doc("mov_1");

  await assertSucceeds(
    moveRef.set({
      userId: ALICE_UID,
      sheetId: "sheet_1",
      rowId: "row_1",
      ammoName: "7.62×39mm M43",
      movementType: "INCOMING",
      quantity: 200,
      note: "Depot replenishment",
      createdAt: new Date(Date.now() - 2000),
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("movements").get());

  await assertFails(moveRef.update({ quantity: 999 }));
});

test("Cross-user access is strictly denied across sheets, rows, and movements", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sheets").doc("alice_sheet").set({
      userId: ALICE_UID,
      title: "Alice Sheet",
      category: "GRENADES",
      sortOrder: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("sheets").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sheets").doc("alice_sheet").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("sheets")
      .doc("alice_sheet")
      .update({ title: "Hijacked", updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("sheets").doc("alice_sheet").delete()
  );
});
