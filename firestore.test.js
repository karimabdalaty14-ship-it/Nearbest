const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_1";
const BOB_UID = "bob_buyer_2";
const ADMIN_UID = "admin_user_99";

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

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

function makePlacePayload(ownerId) {
  const now = pastDate();
  return {
    ownerId,
    name: "Nile Roast Cafe",
    category: "Cafes",
    description: "Specialty local coffee",
    countryCode: "EG",
    phoneCode: "+20",
    businessPhone: "01012345678",
    village: "",
    city: "Faqous",
    district: "Faqous",
    governorate: "Ash Sharqia",
    country: "Egypt",
    latitude: 30.73,
    longitude: 31.79,
    status: "active",
    sponsored: false,
    verifiedBadge: false,
    verifiedCount: 0,
    ratingSum: 0,
    recommendCount: 0,
    opinionCount: 0,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated users cannot read or write places or profiles", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("places").where("status", "==", "active").get());
  await assertFails(unauth.collection("places").doc("p1").set(makePlacePayload(ALICE_UID)));
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
});

test("User profile PII is isolated per owner", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      email: "alice@example.com",
      preferredLang: "ar",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(alice.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).update({ displayName: "Hacked", updatedAt: pastDate(1000) })
  );
});

test("Places: owner create, active query alignment, and rejection of fake initial ratings", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(alice.collection("places").doc("place_1").set(makePlacePayload(ALICE_UID)));

  // Reject place created with pre-filled fake ratings or verified badge
  const fakeRated = makePlacePayload(ALICE_UID);
  fakeRated.verifiedCount = 10;
  await assertFails(alice.collection("places").doc("place_fake").set(fakeRated));

  const fakeBadge = makePlacePayload(ALICE_UID);
  fakeBadge.verifiedBadge = true;
  await assertFails(alice.collection("places").doc("place_badge").set(fakeBadge));

  // Aligned query succeeds
  await assertSucceeds(bob.collection("places").where("status", "==", "active").get());
  // Unfiltered top-level query fails
  await assertFails(bob.collection("places").get());
});

test("Trust Rules: single-use invoice required for verified review; owner cannot edit/delete reviews, only reply", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(alice.collection("places").doc("place_1").set(makePlacePayload(ALICE_UID)));

  const now = pastDate();

  // Verified review WITHOUT used_invoices doc in batch must fail
  await assertFails(
    bob.collection("places").doc("place_1").collection("reviews").doc("rev_no_inv").set({
      placeId: "place_1",
      authorId: BOB_UID,
      authorName: "Bob",
      kind: "verified",
      rating: 9,
      recommends: true,
      comment: "Great espresso!",
      invoiceKey: "INV_1001",
      deviceFingerprint: "dev_bob_1",
      suspiciousFlag: false,
      status: "published",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Verified review WITH used_invoices + atomic place counter increment in batch succeeds
  const batch = bob.batch();
  batch.set(
    bob.collection("places").doc("place_1").collection("used_invoices").doc("INV_1001"),
    {
      placeId: "place_1",
      usedBy: BOB_UID,
      reviewId: "rev_1",
      createdAt: now,
    }
  );
  batch.set(
    bob.collection("places").doc("place_1").collection("reviews").doc("rev_1"),
    {
      placeId: "place_1",
      authorId: BOB_UID,
      authorName: "Bob",
      kind: "verified",
      rating: 9,
      recommends: true,
      comment: "Great espresso and fast service!",
      invoiceKey: "INV_1001",
      deviceFingerprint: "dev_bob_1",
      suspiciousFlag: false,
      status: "published",
      createdAt: now,
      updatedAt: now,
    }
  );
  batch.update(bob.collection("places").doc("place_1"), {
    verifiedCount: 1,
    ratingSum: 9,
    recommendCount: 1,
    updatedAt: pastDate(1000),
  });
  await assertSucceeds(batch.commit());

  // Re-using the SAME invoiceKey must fail
  await assertFails(
    bob.collection("places").doc("place_1").collection("used_invoices").doc("INV_1001").set({
      placeId: "place_1",
      usedBy: BOB_UID,
      reviewId: "rev_2",
      createdAt: pastDate(500),
    })
  );

  // Owner CANNOT alter review rating/comment or delete review
  await assertFails(
    alice.collection("places").doc("place_1").collection("reviews").doc("rev_1").update({
      rating: 10,
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    alice.collection("places").doc("place_1").collection("reviews").doc("rev_1").delete()
  );

  // Owner CAN post a public reply
  await assertSucceeds(
    alice.collection("places").doc("place_1").collection("reviews").doc("rev_1").update({
      ownerReply: "Thank you for visiting us!",
      ownerRepliedAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );
});

test("Subscriptions and Reports: owner-only access and admin verification", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const admin = testEnv.authenticatedContext(ADMIN_UID, {
    email: "karimabdalaty2009@gmail.com",
    email_verified: true,
  }).firestore();

  await assertSucceeds(alice.collection("places").doc("place_1").set(makePlacePayload(ALICE_UID)));

  const now = pastDate();
  await assertSucceeds(
    alice.collection("subscriptions").doc("sub_1").set({
      ownerId: ALICE_UID,
      placeId: "place_1",
      planTier: "monthly_sponsored",
      businessSize: "small",
      countryCode: "EG",
      currency: "EGP",
      amountLocal: 188,
      billingPhone: "+201012345678",
      paymentProvider: "paymob_vodafone_cash",
      sponsored: true,
      firstMonthFreeApplied: true,
      status: "active",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user cannot read or cancel Alice's subscription
  await assertFails(bob.collection("subscriptions").doc("sub_1").get());
  await assertFails(
    bob.collection("subscriptions").doc("sub_1").update({ status: "cancelled", updatedAt: pastDate(500) })
  );

  // Alice can cancel her subscription anytime
  await assertSucceeds(
    alice.collection("subscriptions").doc("sub_1").update({
      status: "cancelled",
      updatedAt: pastDate(500),
    })
  );

  // Only admin can publish app_config
  await assertFails(
    alice.collection("app_config").doc("settings").set({
      published: true,
      firstMonthFree: true,
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    admin.collection("app_config").doc("settings").set({
      published: true,
      firstMonthFree: true,
      updatedAt: pastDate(500),
    })
  );
});
