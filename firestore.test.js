const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_vyro_1";
const BOB_UID = "bob_vyro_2";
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

const pastDate = () => new Date(Date.now() - 2000);

test("Unauthenticated users are denied across videos, channels, and user profiles", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("videos").where("visibility", "==", "PUBLIC").get());
  await assertFails(db.collection("channels").where("publicChannel", "==", true).get());
  await assertFails(db.collection("users").doc(ALICE_UID).get());
});

test("User profile enforces ownership and blocks client premium escalation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      preferredLanguage: "en",
      restrictedMode: false,
      darkTheme: true,
      premiumActive: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject premium self-escalation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      premiumActive: true,
      updatedAt: pastDate(),
    })
  );

  // Reject cross-user read
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
});

test("Creator channel and video CRUD mirror Kotlin repository payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("channels").doc(ALICE_UID).set({
      ownerId: ALICE_UID,
      name: "Alice Studio",
      handle: "@alicestudio",
      description: "Filmmaking and travel",
      language: "en",
      publicChannel: true,
      verified: false,
      monetizationStatus: "NOT_APPLIED",
      subscriberCount: 0,
      totalViews: 0,
      totalWatchMinutes: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject self-verification
  await assertFails(
    aliceDb.collection("channels").doc(ALICE_UID).update({
      verified: true,
      updatedAt: pastDate(),
    })
  );

  // Valid public video create with Firebase Storage metadata (no @DocumentId id field)
  await assertSucceeds(
    aliceDb.collection("videos").doc("vid_1").set({
      ownerId: ALICE_UID,
      channelName: "Alice Studio",
      title: "Morning in Tokyo",
      description: "4K cinematic walkthrough",
      category: "Travel",
      visibility: "PUBLIC",
      videoFormat: "LONG",
      processingStatus: "PUBLISHED",
      tags: ["tokyo", "travel"],
      videoUrl: "https://firebasestorage.googleapis.com/v0/b/demo/o/public%2Fvideos%2Falice_vyro_1%2Fvid_1%2Fvideo.mp4?alt=media&token=test-token",
      thumbnailUrl: "https://firebasestorage.googleapis.com/v0/b/demo/o/public%2Fthumbnails%2Falice_vyro_1%2Fvid_1%2Fthumb.jpg?alt=media&token=thumb-token",
      storageVideoPath: `public/videos/${ALICE_UID}/vid_1/video.mp4`,
      storageThumbPath: `public/thumbnails/${ALICE_UID}/vid_1/thumb.jpg`,
      fileSizeBytes: 1048576,
      durationSec: 120,
      language: "en",
      viewCount: 0,
      likeCount: 0,
      dislikeCount: 0,
      commentCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Private video is strictly owner-only
  await assertSucceeds(
    aliceDb.collection("videos").doc("vid_private").set({
      ownerId: ALICE_UID,
      channelName: "Alice Studio",
      title: "Private Draft",
      description: "Only Alice should see this",
      category: "Technology",
      visibility: "PRIVATE",
      videoFormat: "LONG",
      processingStatus: "PUBLISHED",
      tags: [],
      videoUrl: "https://firebasestorage.googleapis.com/v0/b/demo/o/private%2Fvideos%2Falice_vyro_1%2Fvid_private%2Fvideo.mp4?alt=media&token=priv",
      storageVideoPath: `private/videos/${ALICE_UID}/vid_private/video.mp4`,
      fileSizeBytes: 512000,
      durationSec: 45,
      language: "en",
      viewCount: 0,
      likeCount: 0,
      dislikeCount: 0,
      commentCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(aliceDb.collection("videos").doc("vid_private").get());
  await assertFails(bobDb.collection("videos").doc("vid_private").get());

  // Unlisted video can be fetched by direct ID, never listed publicly
  await assertSucceeds(
    aliceDb.collection("videos").doc("vid_unlisted").set({
      ownerId: ALICE_UID,
      channelName: "Alice Studio",
      title: "Unlisted Preview",
      description: "Link share only",
      category: "Education",
      visibility: "UNLISTED",
      videoFormat: "LONG",
      processingStatus: "PUBLISHED",
      tags: [],
      videoUrl: "https://firebasestorage.googleapis.com/v0/b/demo/o/unlisted%2Fvideos%2Falice_vyro_1%2Fvid_unlisted%2Fvideo.mp4?alt=media&token=unlisted",
      storageVideoPath: `unlisted/videos/${ALICE_UID}/vid_unlisted/video.mp4`,
      fileSizeBytes: 256000,
      durationSec: 30,
      language: "en",
      viewCount: 0,
      likeCount: 0,
      dislikeCount: 0,
      commentCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(bobDb.collection("videos").doc("vid_unlisted").get());
  await assertFails(bobDb.collection("videos").where("visibility", "==", "UNLISTED").get());

  // Reject extra @DocumentId 'id' field
  await assertFails(
    aliceDb.collection("videos").doc("vid_bad").set({
      id: "vid_bad",
      ownerId: ALICE_UID,
      channelName: "Alice Studio",
      title: "Bad Doc",
      description: "",
      category: "Travel",
      visibility: "PUBLIC",
      videoFormat: "LONG",
      processingStatus: "PUBLISHED",
      tags: [],
      durationSec: 10,
      language: "en",
      viewCount: 0,
      likeCount: 0,
      dislikeCount: 0,
      commentCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered query succeeds; unfiltered query fails
  await assertSucceeds(bobDb.collection("videos").where("visibility", "==", "PUBLIC").get());
  await assertFails(bobDb.collection("videos").get());

  // Cross-user metadata edit rejected
  await assertFails(
    bobDb.collection("videos").doc("vid_1").update({
      title: "Hijacked",
      updatedAt: pastDate(),
    })
  );

  // Single view increment succeeds
  await assertSucceeds(
    bobDb.collection("videos").doc("vid_1").update({
      viewCount: 1,
      updatedAt: pastDate(),
    })
  );
});

test("Private payout profiles and monetization applications enforce strict ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("payoutProfile").doc("default").set({
      userId: ALICE_UID,
      payoutType: "UPI",
      accountHolderName: "Alice Creator",
      upiId: "alice@upi",
      country: "India",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("payoutProfile").doc("default").get()
  );

  await assertSucceeds(
    aliceDb.collection("monetizationApplications").doc(ALICE_UID).set({
      userId: ALICE_UID,
      channelName: "Alice Studio",
      payoutType: "UPI",
      status: "PENDING_REVIEW",
      revenueSharePercent: 70,
      platformSharePercent: 30,
      subscriberSnapshot: 0,
      watchHoursSnapshot: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject altered revenue share
  await assertFails(
    bobDb.collection("monetizationApplications").doc(BOB_UID).set({
      userId: BOB_UID,
      channelName: "Bob Studio",
      payoutType: "UPI",
      status: "PENDING_REVIEW",
      revenueSharePercent: 95,
      platformSharePercent: 5,
      subscriberSnapshot: 0,
      watchHoursSnapshot: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Zero client writes to admins
  await assertFails(aliceDb.collection("admins").doc(ALICE_UID).set({ active: true }));
});

test("Admin privileges require verified ghaintyaar5@gmail.com or /admins/{uid}", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const oldAdminDb = testEnv.authenticatedContext("old_admin_uid", {
    email: "ashupuneet345@gmail.com",
    email_verified: true,
  }).firestore();
  const unverifiedNewAdminDb = testEnv.authenticatedContext("unverified_admin_uid", {
    email: "ghaintyaar5@gmail.com",
    email_verified: false,
  }).firestore();
  const verifiedNewAdminDb = testEnv.authenticatedContext("verified_admin_uid", {
    email: "ghaintyaar5@gmail.com",
    email_verified: true,
  }).firestore();
  const now = pastDate();

  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_1").set({
      reporterId: ALICE_UID,
      targetType: "VIDEO",
      targetId: "vid_1",
      reason: "Spam",
      details: "Test report",
      status: "OPEN",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Normal user, former admin email, and unverified new email cannot moderate reports
  await assertFails(aliceDb.collection("reports").doc("rep_1").update({ status: "RESOLVED", updatedAt: pastDate() }));
  await assertFails(oldAdminDb.collection("reports").doc("rep_1").get());
  await assertFails(oldAdminDb.collection("reports").doc("rep_1").update({ status: "RESOLVED", updatedAt: pastDate() }));
  await assertFails(unverifiedNewAdminDb.collection("reports").doc("rep_1").get());
  await assertFails(unverifiedNewAdminDb.collection("reports").doc("rep_1").update({ status: "RESOLVED", updatedAt: pastDate() }));

  // Verified new admin email can review and update report status
  await assertSucceeds(verifiedNewAdminDb.collection("reports").doc("rep_1").get());
  await assertSucceeds(verifiedNewAdminDb.collection("reports").doc("rep_1").update({ status: "IN_REVIEW", updatedAt: pastDate() }));
});
