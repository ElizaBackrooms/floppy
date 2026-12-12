const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_dolphy_123";
const BOB_UID = "bob_dolphy_456";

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

function validProfile(uid, now) {
  return {
    userId: uid,
    companionName: "Echo",
    xp: 45,
    irTransmits: 3,
    nfcReads: 1,
    bleScans: 2,
    netProbes: 1,
    darkTheme: true,
    createdAt: now,
    updatedAt: now,
  };
}

function validVaultItem(uid, now) {
  return {
    userId: uid,
    itemType: "IR_SIGNAL",
    title: "Samsung Power",
    subtitle: "Samsung TV",
    category: "TV",
    protocol: "Samsung32",
    frequencyHz: 38000,
    payload: "4500,4500,560,1690,560,560",
    notes: "Living room TV",
    createdAt: now,
    updatedAt: now,
  };
}

function validCommunityPack(uid, now) {
  return {
    authorId: uid,
    authorName: "SonarBuilder",
    title: "LG OLED Power & Source",
    description: "Verified NEC 38kHz power code for LG OLED series TVs.",
    packType: "IR_SIGNAL",
    category: "TV",
    protocol: "NEC",
    frequencyHz: 38000,
    payloadData: "9000,4500,562,562,562,1687",
    visibility: "public",
    importCount: 0,
    createdAt: now,
    updatedAt: now,
  };
}

// --- 1. Unauthenticated Denials ---
test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, now))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("vault_items").get()
  );
  await assertFails(
    unauthDb.collection("community_packs").where("visibility", "==", "public").get()
  );
  await assertFails(
    unauthDb.collection("community_packs").doc("pack_1").set(validCommunityPack(ALICE_UID, now))
  );
});

// --- 2. Private User Profile Ownership, Partial Updates & Shadow Fields ---
test("Owner can create and partially update own UserProfile; cross-user & shadow writes fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, created))
  );

  // Valid partial update preserving createdAt & userId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      companionName: "Nova",
      xp: 120,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      xp: 130,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject shadow ghost field on create
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      ...validProfile(BOB_UID, created),
      isAdmin: true,
    })
  );

  // Cross-user read & write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      companionName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

// --- 3. Private Cloud Vault Subcollection Isolation ---
test("Owner can CRUD own vault_items; cross-user access & extra id field fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // List empty subcollection succeeds for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault_items").get()
  );

  // Create without optional notes succeeds
  const withoutNotes = validVaultItem(ALICE_UID, created);
  delete withoutNotes.notes;
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vault_items")
      .doc("item_1")
      .set(withoutNotes)
  );

  // Create with optional notes succeeds
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vault_items")
      .doc("item_2")
      .set(validVaultItem(ALICE_UID, created))
  );

  // Reject @DocumentId 'id' inside map payload
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("vault_items")
      .doc("item_bad")
      .set({
        id: "item_bad",
        ...validVaultItem(ALICE_UID, created),
      })
  );

  // Cross-user read/list/delete denied
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("vault_items").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("vault_items").doc("item_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("vault_items").doc("item_1").delete()
  );

  // Owner delete succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("vault_items").doc("item_1").delete()
  );
});

// --- 4. Community Signal Packs (Public Filtered List, Author Ownership & +1 Import Action) ---
test("Community packs support public filtered list, author edits, +1 import increment, and reject unfiltered list or spoofing", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Author publishes valid pack with importCount = 0
  await assertSucceeds(
    aliceDb.collection("community_packs").doc("pack_lg").set(validCommunityPack(ALICE_UID, created))
  );

  // Reject spoofing authorId or pre-inflating importCount
  await assertFails(
    bobDb.collection("community_packs").doc("pack_spoof").set(validCommunityPack(ALICE_UID, created))
  );
  await assertFails(
    bobDb.collection("community_packs").doc("pack_inflated").set({
      ...validCommunityPack(BOB_UID, created),
      importCount: 99,
    })
  );

  // Filtered public list query matches Kotlin repository
  await assertSucceeds(
    bobDb.collection("community_packs").where("visibility", "==", "public").get()
  );

  // Unfiltered list query rejected because rule enforces visibility == 'public' || authorId == uid
  await assertFails(bobDb.collection("community_packs").get());

  // Non-author can increment importCount by exactly +1
  await assertSucceeds(
    bobDb.collection("community_packs").doc("pack_lg").update({
      importCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Non-author cannot jump importCount by +5 or edit title
  await assertFails(
    bobDb.collection("community_packs").doc("pack_lg").update({
      importCount: 6,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("community_packs").doc("pack_lg").update({
      title: "Tampered Title",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Non-author cannot delete author's pack
  await assertFails(bobDb.collection("community_packs").doc("pack_lg").delete());

  // Author can edit title (keeping importCount unchanged) and delete
  await assertSucceeds(
    aliceDb.collection("community_packs").doc("pack_lg").update({
      title: "LG OLED Verified Power",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(aliceDb.collection("community_packs").doc("pack_lg").delete());
});
