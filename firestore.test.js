const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_001";
const ADMIN_EMAIL = "blessingsserumaga@gmail.com";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validTrackPayload(uid, ts) {
  return {
    title: "MIDNIGHT GROOVE",
    artist: "BB Studios",
    category: "Afrobeats",
    featuredArtists: "",
    album: "",
    releaseDate: "2026-12-16",
    description: "",
    artworkData: "",
    audioFileName: "midnight.mp3",
    audioMimeType: "audio/mpeg",
    audioSizeBytes: 1048576,
    audioChunkCount: 2,
    durationSeconds: 185,
    plays: 0,
    visibility: "public",
    createdBy: uid,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validChunkPayload(uid, index, ts) {
  return {
    index,
    data: "SGVsbG8gV29ybGQ=",
    sizeBytes: 11,
    visibility: "public",
    createdBy: uid,
    createdAt: ts,
  };
}

function validArtistPayload(uid, ts) {
  return {
    name: "Blessing",
    genre: "Afrobeats",
    avatarData: "",
    instagram: "@bbstudios",
    twitter: "",
    spotifyUrl: "",
    bio: "Producer and vocalist.",
    visibility: "public",
    createdBy: uid,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validAnnouncementPayload(uid, ts) {
  return {
    title: "New Single Friday",
    message: "Tune in at midnight for our brand new release.",
    visibility: "public",
    createdBy: uid,
    createdAt: ts,
    updatedAt: ts,
  };
}

function adminDb() {
  return testEnv
    .authenticatedContext(ADMIN_UID, {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
}

function spoofedAdminDb() {
  return testEnv
    .authenticatedContext("spoof_uid", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
}

function listenerDb(uid = ALICE_UID) {
  return testEnv
    .authenticatedContext(uid, {
      email: `${uid}@example.com`,
      email_verified: true,
    })
    .firestore();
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

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(unauth.collection("tracks").where("visibility", "==", "public").get());
  await assertFails(unauth.collection("artists").where("visibility", "==", "public").get());
  await assertFails(unauth.collection("announcements").where("visibility", "==", "public").get());
  await assertFails(unauth.collection("tracks").doc("track_1").set(validTrackPayload(ADMIN_UID, now)));
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
});

test("Verified admin can upload chunks, publish track, list all tracks, and delete track + chunks", async () => {
  const db = adminDb();
  const now = new Date(Date.now() - 2000);
  const trackRef = db.collection("tracks").doc("track_abc123");

  await assertSucceeds(trackRef.collection("audioChunks").doc("chunk_000").set(validChunkPayload(ADMIN_UID, 0, now)));
  await assertSucceeds(trackRef.set(validTrackPayload(ADMIN_UID, now)));
  await assertSucceeds(db.collection("tracks").get());
  await assertSucceeds(trackRef.collection("audioChunks").get());

  // Chunks are immutable
  await assertFails(trackRef.collection("audioChunks").doc("chunk_000").update({ data: "AAAA" }));

  // Admin can delete parent and chunks
  await assertSucceeds(trackRef.delete());
  await assertSucceeds(trackRef.collection("audioChunks").doc("chunk_000").delete());
});

test("Spoofed unverified admin email and regular listeners cannot write or delete catalog", async () => {
  const now = new Date(Date.now() - 2000);
  await assertSucceeds(adminDb().collection("tracks").doc("track_1").set(validTrackPayload(ADMIN_UID, now)));
  await assertSucceeds(adminDb().collection("tracks").doc("track_1").collection("audioChunks").doc("chunk_000").set(validChunkPayload(ADMIN_UID, 0, now)));
  await assertSucceeds(adminDb().collection("artists").doc("artist_1").set(validArtistPayload(ADMIN_UID, now)));

  for (const db of [spoofedAdminDb(), listenerDb(ALICE_UID)]) {
    await assertFails(db.collection("tracks").doc("track_2").set(validTrackPayload("spoof_uid", now)));
    await assertFails(db.collection("tracks").doc("track_1").delete());
    await assertFails(db.collection("tracks").doc("track_1").collection("audioChunks").doc("chunk_001").set(validChunkPayload(ALICE_UID, 1, now)));
    await assertFails(db.collection("tracks").doc("track_1").collection("audioChunks").doc("chunk_000").delete());
    await assertFails(db.collection("tracks").doc("track_1").collection("audioChunks").get());
    await assertFails(db.collection("artists").doc("artist_2").set(validArtistPayload(ALICE_UID, now)));
    await assertFails(db.collection("artists").doc("artist_1").delete());
  }
});

test("Listeners can read public tracks/artists with visibility filter, fetch chunk by ID, and increment plays by +1 only", async () => {
  const now = new Date(Date.now() - 5000);
  await assertSucceeds(adminDb().collection("tracks").doc("track_1").set(validTrackPayload(ADMIN_UID, now)));
  await assertSucceeds(adminDb().collection("tracks").doc("track_1").collection("audioChunks").doc("chunk_000").set(validChunkPayload(ADMIN_UID, 0, now)));
  await assertSucceeds(adminDb().collection("artists").doc("artist_1").set(validArtistPayload(ADMIN_UID, now)));

  const alice = listenerDb(ALICE_UID);
  // Filtered query matches Kotlin repository
  await assertSucceeds(alice.collection("tracks").where("visibility", "==", "public").get());
  await assertSucceeds(alice.collection("artists").where("visibility", "==", "public").get());
  // Unfiltered list rejected for non-admin
  await assertFails(alice.collection("tracks").get());
  await assertFails(alice.collection("artists").get());
  // Get chunk by exact ID succeeds; listing chunks rejected
  await assertSucceeds(alice.collection("tracks").doc("track_1").collection("audioChunks").doc("chunk_000").get());
  await assertFails(alice.collection("tracks").doc("track_1").collection("audioChunks").get());

  // Increment plays by +1 succeeds
  await assertSucceeds(
    alice.collection("tracks").doc("track_1").update({
      plays: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Jump plays by +10 fails
  await assertFails(
    alice.collection("tracks").doc("track_1").update({
      plays: 11,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Editing title fails for listener
  await assertFails(
    alice.collection("tracks").doc("track_1").update({
      title: "HACKED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Track and artist validation rejects ghost fields, id field, future timestamps, and invalid sizes", async () => {
  const db = adminDb();
  const now = new Date(Date.now() - 2000);
  const future = new Date(Date.now() + 60000);

  await assertFails(
    db.collection("tracks").doc("track_bad1").set({
      ...validTrackPayload(ADMIN_UID, now),
      id: "track_bad1",
    })
  );
  await assertFails(
    db.collection("tracks").doc("track_bad2").set({
      ...validTrackPayload(ADMIN_UID, now),
      ghostField: true,
    })
  );
  await assertFails(
    db.collection("tracks").doc("track_bad3").set({
      ...validTrackPayload(ADMIN_UID, future),
    })
  );
  await assertFails(
    db.collection("tracks").doc("track_bad4").set({
      ...validTrackPayload(ADMIN_UID, now),
      audioChunkCount: 0,
    })
  );
  await assertFails(
    db.collection("tracks").doc("track_bad5").set({
      ...validTrackPayload(ADMIN_UID, now),
      audioSizeBytes: 25000000,
    })
  );
  await assertFails(
    db.collection("tracks").doc("track_bad6").set({
      ...validTrackPayload(ADMIN_UID, now),
      plays: 5,
    })
  );
  await assertFails(
    db.collection("artists").doc("artist_bad").set({
      ...validArtistPayload(ADMIN_UID, now),
      name: "",
    })
  );
});

test("User profiles and trackStates remain strictly isolated per owner", async () => {
  const alice = listenerDb(ALICE_UID);
  const bob = listenerDb(BOB_UID);
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      firstName: "Alice",
      lastName: "Listener",
      registrationDate: "12/16/2026",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("trackStates").doc("track_1").set({
      userId: ALICE_UID,
      trackId: "track_1",
      liked: true,
      playCount: 1,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(alice.collection("users").doc(ALICE_UID).collection("trackStates").get());

  // Cross-user access denied
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("trackStates").get());
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Verified admin manages announcements while listeners read public announcements only", async () => {
  const admin = adminDb();
  const alice = listenerDb(ALICE_UID);
  const spoof = spoofedAdminDb();
  const now = new Date(Date.now() - 2000);
  const future = new Date(Date.now() + 60000);

  // Admin creates valid announcement
  await assertSucceeds(
    admin.collection("announcements").doc("ann_001").set(validAnnouncementPayload(ADMIN_UID, now))
  );
  // Validation rejects empty message, ghost field, and future timestamp
  await assertFails(
    admin.collection("announcements").doc("ann_bad1").set({
      ...validAnnouncementPayload(ADMIN_UID, now),
      message: "",
    })
  );
  await assertFails(
    admin.collection("announcements").doc("ann_bad2").set({
      ...validAnnouncementPayload(ADMIN_UID, now),
      pinned: true,
    })
  );
  await assertFails(
    admin.collection("announcements").doc("ann_bad3").set(validAnnouncementPayload(ADMIN_UID, future))
  );

  // Listener reads with visibility filter; unfiltered list and mutations denied
  await assertSucceeds(alice.collection("announcements").where("visibility", "==", "public").get());
  await assertSucceeds(alice.collection("announcements").doc("ann_001").get());
  await assertFails(alice.collection("announcements").get());
  await assertFails(
    alice.collection("announcements").doc("ann_002").set(validAnnouncementPayload(ALICE_UID, now))
  );
  await assertFails(alice.collection("announcements").doc("ann_001").delete());

  // Spoofed unverified admin denied
  await assertFails(
    spoof.collection("announcements").doc("ann_003").set(validAnnouncementPayload("spoof_uid", now))
  );
  await assertFails(spoof.collection("announcements").doc("ann_001").delete());

  // Admin lists all and deletes
  await assertSucceeds(admin.collection("announcements").get());
  await assertSucceeds(admin.collection("announcements").doc("ann_001").delete());
});

function validArtistSubPayload(uid, ts) {
  return {
    userId: uid,
    artistName: "Kampala Star",
    network: "MTN",
    phoneNumber: "+256 770 123 456",
    status: "active",
    billingMode: "preview_no_charge",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSubmissionPayload(uid, ts) {
  return {
    submitterId: uid,
    submitterEmail: "alice@example.com",
    submitterPhone: "0770123456",
    submitterNetwork: "MTN",
    title: "SUNRISE",
    artist: "Kampala Star",
    featuredArtists: "Guest Artist",
    category: "Afrobeats",
    album: "Single",
    releaseDate: "2026-12-20",
    songwriters: "Alice Writer",
    recordLabel: "2026 Independent",
    isrcCode: "UG-BB1-26-00001",
    explicitContent: false,
    description: "Ready for release.",
    artworkData: "",
    audioFileName: "sunrise.mp3",
    audioMimeType: "audio/mpeg",
    audioSizeBytes: 512000,
    audioChunkCount: 1,
    durationSeconds: 180,
    status: "pending",
    reviewNote: "",
    publishedTrackId: "",
    createdAt: ts,
    updatedAt: ts,
  };
}

function validSubmissionChunkPayload(uid, index, ts) {
  return {
    index,
    data: "SGVsbG8gV29ybGQ=",
    sizeBytes: 11,
    submitterId: uid,
    createdAt: ts,
  };
}

test("Owner activates and updates artistAccount; cross-user and invalid network/phone denied", async () => {
  const alice = listenerDb(ALICE_UID);
  const bob = listenerDb(BOB_UID);
  const unauth = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  // Unauthenticated denied
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("artistAccount").doc("profile").set(validArtistSubPayload(ALICE_UID, now))
  );

  // Valid activation by owner succeeds
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("artistAccount").doc("profile").set(validArtistSubPayload(ALICE_UID, now))
  );

  // Owner updates artist name/network/phone
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("artistAccount").doc("profile").update({
      artistName: "Kampala Star Official",
      network: "Airtel",
      phoneNumber: "0750123456",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read/write denied
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("artistAccount").doc("profile").get()
  );
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("artistAccount").doc("profile").update({
      artistName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Invalid network rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("artistAccount").doc("bad1").set({
      ...validArtistSubPayload(ALICE_UID, now),
      network: "OtherTel",
    })
  );
  // Invalid phone rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("artistAccount").doc("bad2").set({
      ...validArtistSubPayload(ALICE_UID, now),
      phoneNumber: "123",
    })
  );
});

test("Artists submit songs for review; admin previews, approves, rejects, or deletes", async () => {
  const alice = listenerDb(ALICE_UID);
  const bob = listenerDb(BOB_UID);
  const admin = adminDb();
  const spoof = spoofedAdminDb();
  const now = new Date(Date.now() - 2000);

  // Artist uploads audio chunk and submission
  await assertSucceeds(
    alice.collection("submissions").doc("sub_001").collection("audioChunks").doc("chunk_000")
      .set(validSubmissionChunkPayload(ALICE_UID, 0, now))
  );
  await assertSucceeds(
    alice.collection("submissions").doc("sub_001").set(validSubmissionPayload(ALICE_UID, now))
  );

  // Cannot self-approve on create or add ghost fields
  await assertFails(
    alice.collection("submissions").doc("sub_bad1").set({
      ...validSubmissionPayload(ALICE_UID, now),
      status: "approved",
    })
  );
  await assertFails(
    alice.collection("submissions").doc("sub_bad2").set({
      ...validSubmissionPayload(ALICE_UID, now),
      id: "sub_bad2",
    })
  );

  // Owner queries own submissions; unfiltered list denied
  await assertSucceeds(alice.collection("submissions").where("submitterId", "==", ALICE_UID).get());
  await assertFails(alice.collection("submissions").get());

  // Cross-user read and non-admin approve denied
  await assertFails(bob.collection("submissions").doc("sub_001").get());
  await assertFails(bob.collection("submissions").doc("sub_001").collection("audioChunks").doc("chunk_000").get());
  await assertFails(
    alice.collection("submissions").doc("sub_001").update({
      status: "approved",
      reviewNote: "",
      publishedTrackId: "track_fake",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    spoof.collection("submissions").doc("sub_001").update({
      status: "approved",
      reviewNote: "",
      publishedTrackId: "track_fake",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin lists all, reads chunk, and approves submission
  await assertSucceeds(admin.collection("submissions").get());
  await assertSucceeds(
    admin.collection("submissions").doc("sub_001").collection("audioChunks").doc("chunk_000").get()
  );
  await assertSucceeds(
    admin.collection("submissions").doc("sub_001").update({
      status: "approved",
      reviewNote: "",
      publishedTrackId: "track_live_001",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner cannot delete an already-approved submission; admin can delete
  await assertFails(alice.collection("submissions").doc("sub_001").delete());
  await assertSucceeds(admin.collection("submissions").doc("sub_001").delete());
});

