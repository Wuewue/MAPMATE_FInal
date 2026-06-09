/**
 * MapMate Firebase Emulator Seed Script
 *
 * Connects to the LOCAL emulators (Firestore @ 127.0.0.1:8080, Auth @ 127.0.0.1:9099)
 * and seeds a realistic demo dataset so that logging in as mike@mapmate.dev immediately
 * shows 4 accepted friends with live locations on the map.
 *
 * Run: node firebase/seed/seed.mjs
 * Re-run at any time — all writes use set({merge:true}) with deterministic doc ids (idempotent).
 *
 * UID strategy:
 *   The seed creates the Auth user with an EXPLICIT uid ("mike-mapmate-seed-uid").
 *   When the app calls verifyEmailOtp with mike@mapmate.dev, Auth will find the existing
 *   user by email and return a custom token for that same uid — no mismatch.
 *   Friend uids are also explicit so friendships are stable across re-runs.
 */

// Point the Admin SDK at the local emulators BEFORE importing admin
process.env.FIRESTORE_EMULATOR_HOST = "127.0.0.1:8080";
process.env.FIREBASE_AUTH_EMULATOR_HOST = "127.0.0.1:9099";

// Use firebase-admin from the functions node_modules (already installed)
import { createRequire } from "module";
const require = createRequire(import.meta.url);
const admin = require("../functions/node_modules/firebase-admin/lib/index.js");

admin.initializeApp({ projectId: "mapmate-69a2e" });

const db = admin.firestore();
const auth = admin.auth();

// ---------------------------------------------------------------------------
// Deterministic UIDs
// ---------------------------------------------------------------------------
const SELF_UID = "mike-mapmate-seed-uid";
const SELF_EMAIL = "mike@mapmate.dev";

const FRIENDS = [
  {
    uid: "maya-chen-seed-uid",
    email: "maya@mapmate.dev",
    displayName: "Maya Chen",
    username: "mayachen",
    avatarUrl: null,
    batteryPercent: 76,
    batteryStatus: "normal",
    // How Maya shares her location with Mike (owner privacy from Maya toward Mike)
    privacyMode: "precise",
    streakDays: 14,
    // Live location: slightly north-east of HUST (within 1 km)
    lat: 21.0045 + 0.004,
    lng: 105.8430 + 0.003,
    accuracyMeters: 12,
    speedMps: 1.4,
    headingDegrees: 34.4,
    transportMode: "walk",
    isBackground: false,
  },
  {
    uid: "noah-park-seed-uid",
    email: "noah@mapmate.dev",
    displayName: "Noah Park",
    username: "noahpark",
    avatarUrl: null,
    batteryPercent: 44,
    batteryStatus: "normal",
    // Blurred — Mike sees an approximate position
    privacyMode: "blurred",
    streakDays: 7,
    lat: 21.0045 - 0.0035,
    lng: 105.8430 + 0.0052,
    accuracyMeters: 20,
    speedMps: 6.5,
    headingDegrees: 120.3,
    transportMode: "bike",
    isBackground: false,
  },
  {
    uid: "sofia-reyes-seed-uid",
    email: "sofia@mapmate.dev",
    displayName: "Sofia Reyes",
    username: "sofiareyes",
    avatarUrl: null,
    batteryPercent: 90,
    batteryStatus: "charging",
    // Frozen — Mike sees the last-known position, not the live one
    privacyMode: "frozen",
    streakDays: 21,
    lat: 21.0045 + 0.0061,
    lng: 105.8430 - 0.0044,
    accuracyMeters: 8,
    speedMps: 13.0,
    headingDegrees: 229.0,
    transportMode: "car",
    isBackground: true,
  },
  {
    uid: "leo-tran-seed-uid",
    email: "leo@mapmate.dev",
    displayName: "Leo Tran",
    username: "leotran",
    avatarUrl: null,
    // Low battery — triggers off-grid alert demo; ~1.1 km out (just outside 1 km ring)
    batteryPercent: 12,
    batteryStatus: "low",
    privacyMode: "precise",
    streakDays: 3,
    lat: 21.0045 - 0.008,
    lng: 105.8430 - 0.006,
    accuracyMeters: 35,
    speedMps: 0.2,
    headingDegrees: 57.0,
    transportMode: "still",
    isBackground: true,
  },
];

// Pending friend requesters (incoming requests to Mike)
const PENDING_REQUESTERS = [
  {
    uid: "emma-wright-seed-uid",
    email: "emma@mapmate.dev",
    displayName: "Emma Wright",
    username: "emmawright",
    batteryPercent: 65,
    batteryStatus: "normal",
  },
  {
    uid: "daniel-cruz-seed-uid",
    email: "daniel@mapmate.dev",
    displayName: "Daniel Cruz",
    username: "danielcruz",
    batteryPercent: 80,
    batteryStatus: "normal",
  },
];

// ---------------------------------------------------------------------------
// Helpers
// ---------------------------------------------------------------------------
const NOW = admin.firestore.Timestamp.now();
const MINS = (n) => admin.firestore.Timestamp.fromMillis(Date.now() - n * 60 * 1000);
const DAYS = (n) => admin.firestore.Timestamp.fromMillis(Date.now() - n * 24 * 60 * 60 * 1000);

async function upsertAuthUser({ uid, email, displayName }) {
  try {
    await auth.getUser(uid);
    console.log(`  Auth user exists: ${uid} (${email})`);
  } catch {
    await auth.createUser({ uid, email, emailVerified: true, displayName });
    console.log(`  Auth user created: ${uid} (${email})`);
  }
}

async function setMerge(ref, data) {
  await ref.set(data, { merge: true });
}

// ---------------------------------------------------------------------------
// Seed
// ---------------------------------------------------------------------------
async function seed() {
  console.log("=== MapMate Emulator Seed ===\n");

  // ---- 1. Auth users -------------------------------------------------------
  console.log("[1/6] Creating Auth users...");
  await upsertAuthUser({ uid: SELF_UID, email: SELF_EMAIL, displayName: "Mike" });
  for (const f of FRIENDS) {
    await upsertAuthUser({ uid: f.uid, email: f.email, displayName: f.displayName });
  }
  for (const p of PENDING_REQUESTERS) {
    await upsertAuthUser({ uid: p.uid, email: p.email, displayName: p.displayName });
  }

  // ---- 2. User profiles (users/{uid}) -------------------------------------
  console.log("[2/6] Writing user profiles...");

  // Self profile
  await setMerge(db.collection("users").doc(SELF_UID), {
    displayName: "Mike",
    username: "mike",
    usernameLower: "mike",
    avatarUrl: null,
    bio: "Building MapMate",
    globalLocationSharing: true,
    batteryPercent: 82,
    batteryStatus: "normal",
    batteryUpdatedAt: MINS(2),
    lastActiveAt: MINS(1),
    createdAt: DAYS(30),
    updatedAt: NOW,
    notificationSettings: {
      friendRequests: true,
      emojis: true,
      offGridAlerts: true,
      locationAccuracy: true,
    },
  });
  console.log(`  users/${SELF_UID} (self)`);

  // Usernames index for self
  await setMerge(db.collection("usernames").doc("mike"), { uid: SELF_UID, createdAt: DAYS(30) });

  // Friend profiles
  for (const f of FRIENDS) {
    await setMerge(db.collection("users").doc(f.uid), {
      displayName: f.displayName,
      username: f.username,
      usernameLower: f.username,
      avatarUrl: f.avatarUrl,
      bio: null,
      globalLocationSharing: true,
      batteryPercent: f.batteryPercent,
      batteryStatus: f.batteryStatus,
      batteryUpdatedAt: MINS(5),
      lastActiveAt: MINS(3),
      createdAt: DAYS(60),
      updatedAt: NOW,
    });
    await setMerge(db.collection("usernames").doc(f.username), { uid: f.uid, createdAt: DAYS(60) });
    console.log(`  users/${f.uid} (${f.displayName})`);
  }

  // Pending requester profiles
  for (const p of PENDING_REQUESTERS) {
    await setMerge(db.collection("users").doc(p.uid), {
      displayName: p.displayName,
      username: p.username,
      usernameLower: p.username,
      avatarUrl: null,
      bio: null,
      globalLocationSharing: true,
      batteryPercent: p.batteryPercent,
      batteryStatus: p.batteryStatus,
      batteryUpdatedAt: MINS(10),
      lastActiveAt: MINS(8),
      createdAt: DAYS(10),
      updatedAt: NOW,
    });
    await setMerge(db.collection("usernames").doc(p.username), { uid: p.uid, createdAt: DAYS(10) });
    console.log(`  users/${p.uid} (${p.displayName}, pending requester)`);
  }

  // ---- 3. Friendships: users/{uid}/friends/{friendUid} --------------------
  // getHomeMapFeed queries: users/{SELF_UID}/friends where status=="accepted"
  // For each accepted friend it then reads: users/{friendUid}/friends/{SELF_UID}
  //   to get the OWNER's privacy mode (how the friend shares with Mike).
  console.log("[3/6] Writing friendship edges...");

  for (const f of FRIENDS) {
    // Mike's side: how Mike shares with this friend
    await setMerge(
      db.collection("users").doc(SELF_UID).collection("friends").doc(f.uid),
      {
        status: "accepted",
        privacyMode: "precise",  // Mike shares precisely with all friends
        streakDays: f.streakDays,
        createdAt: DAYS(20),
        updatedAt: NOW,
        acceptedAt: DAYS(20),
      }
    );

    // Friend's side: how the friend shares with Mike (this is what getHomeMapFeed reads
    // via friendRef(friendUid, uid) to determine visibility/privacyMode shown to Mike)
    const friendSideData = {
      status: "accepted",
      privacyMode: f.privacyMode,
      streakDays: f.streakDays,
      createdAt: DAYS(20),
      updatedAt: NOW,
      acceptedAt: DAYS(20),
    };

    // For frozen privacy, include the frozenLocation snapshot
    if (f.privacyMode === "frozen") {
      friendSideData.frozenLocation = {
        lat: f.lat,
        lng: f.lng,
        accuracyMeters: f.accuracyMeters,
        frozenAt: MINS(30),
      };
    }

    await setMerge(
      db.collection("users").doc(f.uid).collection("friends").doc(SELF_UID),
      friendSideData
    );

    console.log(`  users/${SELF_UID}/friends/${f.uid} <-> users/${f.uid}/friends/${SELF_UID} [${f.privacyMode}]`);
  }

  // Pending incoming requests (from Emma and Daniel to Mike)
  for (const p of PENDING_REQUESTERS) {
    // Mike's side: pending_received
    await setMerge(
      db.collection("users").doc(SELF_UID).collection("friends").doc(p.uid),
      {
        status: "pending_received",
        privacyMode: "hidden",
        createdAt: DAYS(1),
        updatedAt: DAYS(1),
      }
    );

    // Requester's side: pending_sent
    await setMerge(
      db.collection("users").doc(p.uid).collection("friends").doc(SELF_UID),
      {
        status: "pending_sent",
        privacyMode: "precise",
        createdAt: DAYS(1),
        updatedAt: DAYS(1),
      }
    );

    console.log(`  users/${SELF_UID}/friends/${p.uid} = pending_received (${p.displayName})`);
  }

  // ---- 4. Live locations: liveLocations/{uid} ------------------------------
  // getHomeMapFeed reads liveLocations/{friendUid}
  console.log("[4/6] Writing live locations...");

  // Self live location
  await setMerge(db.collection("liveLocations").doc(SELF_UID), {
    lat: 21.0045,
    lng: 105.8430,
    accuracyMeters: 10,
    speedMps: 0.0,
    headingDegrees: 0,
    transportMode: "still",
    isBackground: false,
    updatedAt: MINS(1),
  });
  console.log(`  liveLocations/${SELF_UID} (self @ HUST center)`);

  for (const f of FRIENDS) {
    await setMerge(db.collection("liveLocations").doc(f.uid), {
      lat: f.lat,
      lng: f.lng,
      accuracyMeters: f.accuracyMeters,
      speedMps: f.speedMps,
      headingDegrees: f.headingDegrees,
      transportMode: f.transportMode,
      isBackground: f.isBackground,
      updatedAt: MINS(2),
    });
    console.log(`  liveLocations/${f.uid} (${f.displayName}) [${f.transportMode}]`);
  }

  // ---- 5. Notifications: users/{uid}/notifications/{notifId} --------------
  // getNotifications reads users/{uid}/notifications ordered by createdAt desc
  console.log("[5/6] Writing notifications...");

  const notifColl = db.collection("users").doc(SELF_UID).collection("notifications");

  // Unread: friend request from Emma
  await setMerge(notifColl.doc("notif-friend-req-emma"), {
    type: "friend_request",
    actorUid: PENDING_REQUESTERS[0].uid,
    title: "New friend request",
    body: "Emma Wright wants to add you on MAPMATE.",
    read: false,
    createdAt: DAYS(1),
  });

  // Unread: friend request from Daniel
  await setMerge(notifColl.doc("notif-friend-req-daniel"), {
    type: "friend_request",
    actorUid: PENDING_REQUESTERS[1].uid,
    title: "New friend request",
    body: "Daniel Cruz wants to add you on MAPMATE.",
    read: false,
    createdAt: DAYS(1),
  });

  // Read: off-grid alert for Leo (low battery demo)
  await setMerge(notifColl.doc("notif-offgrid-leo"), {
    type: "off_grid",
    actorUid: FRIENDS[3].uid,  // Leo Tran
    title: "Friend went off the grid",
    body: "Their phone may be offline, out of signal, or out of battery.",
    read: true,
    readAt: MINS(15),
    createdAt: MINS(20),
  });

  // Read: emoji from Maya
  await setMerge(notifColl.doc("notif-emoji-maya"), {
    type: "emoji",
    actorUid: FRIENDS[0].uid,  // Maya Chen
    title: "New emoji",
    body: "👋",
    read: true,
    readAt: MINS(60),
    createdAt: MINS(90),
  });

  console.log(`  4 notifications written to users/${SELF_UID}/notifications`);

  // ---- 6. Recent activities: users/{uid}/activities/{activityId} ----------
  // getRecentActivities reads users/{uid}/activities where createdAt >= 7d ago
  console.log("[6/6] Writing recent activities...");

  const actColl = db.collection("users").doc(SELF_UID).collection("activities");

  await setMerge(actColl.doc("act-friend-added-maya"), {
    type: "friend_added",
    title: "You added a new friend",
    metadata: { friendUid: FRIENDS[0].uid },
    createdAt: DAYS(6),
  });

  await setMerge(actColl.doc("act-friend-added-leo"), {
    type: "friend_added",
    title: "You added a new friend",
    metadata: { friendUid: FRIENDS[3].uid },
    createdAt: DAYS(5),
  });

  await setMerge(actColl.doc("act-emoji-sent-noah"), {
    type: "emoji_sent",
    title: "You sent an emoji",
    metadata: { friendUid: FRIENDS[1].uid, emoji: "🔥" },
    createdAt: DAYS(2),
  });

  await setMerge(actColl.doc("act-place-visited-1"), {
    type: "place_visited",
    title: "Visited a saved place",
    metadata: { placeId: "place-riverside-office" },
    createdAt: DAYS(1),
  });

  console.log(`  4 activities written to users/${SELF_UID}/activities`);

  // ---- Done ----------------------------------------------------------------
  console.log("\n=== Seed complete ===");
  console.log(`\nTest login email : ${SELF_EMAIL}`);
  console.log(`Self UID         : ${SELF_UID}`);
  console.log(`\nAccepted friends : ${FRIENDS.length}`);
  FRIENDS.forEach((f) => console.log(`  - ${f.displayName} (${f.uid}) [privacy: ${f.privacyMode}]`));
  console.log(`\nPending requests : ${PENDING_REQUESTERS.length}`);
  PENDING_REQUESTERS.forEach((p) => console.log(`  - ${p.displayName} (incoming)`));
  console.log(`\nRe-seed command  : node firebase/seed/seed.mjs`);
  console.log("\nNote: When the app calls verifyEmailOtp with mike@mapmate.dev,");
  console.log("Auth finds the existing user by email and returns a token for SELF_UID.");
  console.log("No UID mismatch — Firestore docs are already keyed to that uid.");
}

seed().catch((err) => {
  console.error("Seed failed:", err);
  process.exit(1);
});
