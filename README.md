# MapMate — Merged Android App (CS3332 Software Engineering, Group 4)

MapMate is a real-time social map for Android. Friends share their live location, movement, and
device state with each other, and **each user controls exactly how precisely each friend can see
them** (per-friend "Ghost Mode": Precise / Blurred / Frozen / Hidden). It is one native Android app
(Kotlin + Jetpack Compose) that merges every team member's module into a single product, backed by
Firebase (Cloud Functions + Firestore).

This README explains **what it is, how to install it on your machine, and how several people on the
same Wi-Fi can run it together and see each other live.**

---

## 1. Features

- **Real-time friend map** — friends appear on an OpenStreetMap map with their movement (Walking /
  Cycling / Driving) and battery state, updated every few seconds.
- **Per-friend privacy ("Ghost Mode")** — set each friend independently to **Precise** (exact
  location), **Blurred** (a circle your real point sits somewhere inside), **Frozen** (pinned at a
  chosen point), or **Hidden**. This is *outbound* privacy: it controls what that friend sees of
  **your** location.
- **Off-the-Grid alerts** — you're notified when a friend's phone dies, loses signal, or stops
  updating.
- **Distance & nearby** — straight-line distance to each friend (Haversine) and a "within 1 km"
  nearby list, computed from the **privacy-filtered** location (a blurred/frozen friend never leaks
  their real position, even to the distance calculation).
- **Profile & social** — email-OTP sign-in, profile, user search, friend requests, accept/unfriend,
  block, per-friend streaks, notifications.
- **Navigation** — tap a friend and get a real driving route drawn on the map (via OSRM).

## 2. Who built what

| Module | Owner(s) | Package |
|---|---|---|
| App shell, home map, Firebase data layer | **Tung** (team lead) | `com.mapmate.ui.*`, `com.mapmate.data.remote.*`, `com.mapmate.location.*`, `firebase/` |
| Profile, auth, friends | **Teo & Michael** | `com.mapmate.profile.*` |
| Real-time location & transport | **Mai Nam Khanh** | `com.mapmate.telemetry.*` |
| Privacy modes, device/battery, off-grid alerts | **Tran Thanh Dat** | `com.mapmate.privacy.*`, `com.mapmate.device.*` |
| Distance & nearby | **Vu Tien Tue** | `com.mapmate.distance.*` |

## 3. Architecture (3 layers)

```
Android client (Kotlin + Compose)
        │   every read/write goes through ONE class: MapMateRepository
        ▼
Firebase Cloud Functions  (TypeScript, region asia-southeast1)   ← all business logic + rules
        │
        ▼
Cloud Firestore  (server-authoritative; clients cannot read/write it directly)
```

- The client never touches Firestore directly — it calls Cloud Functions through
  `com.mapmate.data.remote.MapMateRepository`. Firestore security rules deny all direct client
  access (`firebase/firestore.rules`).
- Live location is pushed every 3 seconds by `com.mapmate.location.MapMateSyncCoordinator`
  (Fused Location Provider → `updateMyLocation` → `liveLocations/{uid}`).
- The map is **OpenStreetMap via osmdroid**, and routing is **OSRM** — so **no Google Maps API key
  is required**. (Google Maps/Directions were swapped out because Google billing wasn't available;
  the provider is behind a `USE_OSM` flag and can be flipped back later.)

## 4. Prerequisites

| Tool | Version | Used for |
|---|---|---|
| Android Studio (or Android SDK + an emulator) | latest | building & running the app |
| JDK | **17** | the Android app build (Android Studio's bundled JBR is fine) |
| Node.js | **22** | the Cloud Functions + the Firebase emulator suite |
| `firebase-tools` | latest (`npm i -g firebase-tools`) | running the local backend |
| JDK | **21** | required *only* to launch the Firebase emulator suite |
| An Android emulator (e.g. Pixel 7 Pro) or a phone on **Android 7.0+** | API 24+ | running the app |

> You do **not** need a Google Maps key, and you do **not** need a paid/live Firebase project. The
> whole backend runs locally in the **Firebase Local Emulator Suite**.

## 5. Quick start — run it on ONE machine

```bash
# 1. Clone
git clone https://github.com/mikejames1311005/mapmate-android.git
cd mapmate-android

# 2. Point Gradle at your Android SDK (each person does this once)
cp local.properties.example local.properties
#   then edit local.properties so sdk.dir points at YOUR Android SDK, e.g.:
#   macOS:   sdk.dir=/Users/<you>/Library/Android/sdk
#   Windows: sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
#   (leave MAPS_API_KEY as the placeholder — it isn't used.)

# 3. Install the Cloud Functions deps
cd firebase/functions && npm install && cd ../..

# 4. Start the local Firebase backend (needs JDK 21)
#    macOS, using Android Studio's JDK 21:
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  firebase emulators:start --only auth,functions,firestore,storage --project mapmate-69a2e

# 5. In a second terminal, seed demo data (4 friends, requests, notifications)
cd firebase/functions && npm run seed     # = node ../seed/seed.mjs

# 6. Build + install the app on a RUNNING emulator (in a third terminal)
./gradlew :app:installDebug
#   or just open the folder in Android Studio and press Run.
```

**Log in:** enter any email (e.g. `mike@mapmate.dev`) → tap Request/Sign In → the OTP code is printed
in the **emulator's Functions log** (the terminal from step 4, or the Emulator UI at
`http://localhost:4000`). Enter it to sign in.

**Emulator ports:** Auth 9099 · Functions 5001 · Firestore 8080 · Storage 9199 · Emulator UI 4000.

> **Fully-offline fallback (no backend at all):** set `DEMO_MODE = "true"` in
> `app/build.gradle.kts` and rebuild. The app then runs everyone's real module logic on seeded,
> on-device data with no network — handy if you can't run the emulator suite.

---

## 6. ⭐ Run it TOGETHER on the same Wi-Fi (see each other live)

To see each other on the map, **everyone must talk to the same backend.** Since we use the local
emulator suite (no cloud), the trick is: **one laptop hosts the backend for the whole group over the
LAN**, and everyone else points their app at that laptop's Wi-Fi IP address.

### Step A — pick a "host" laptop and start the backend on the LAN

On the host (the one machine that runs the backend for everyone):

```bash
# bind the emulators to all network interfaces (not just localhost) so phones can reach them
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  firebase emulators:start --host 0.0.0.0 \
    --only auth,functions,firestore,storage --project mapmate-69a2e

# seed once
cd firebase/functions && npm run seed
```

> If `--host 0.0.0.0` is ignored by your firebase-tools version, add `"host": "0.0.0.0"` to each
> emulator block in `firebase.json` instead.

Find the host's Wi-Fi IP and make sure the ports are reachable:

```bash
# macOS
ipconfig getifaddr en0          # e.g. 192.168.1.42
# Windows:  ipconfig   →  IPv4 Address
```

Allow inbound connections on ports **9099, 5001, 8080, 9199** in the host's firewall, and make sure
**everyone is on the same Wi-Fi** (and the network isn't "client-isolation"/guest mode).

### Step B — point each person's app at the host's IP

The app reads its backend host from `EMULATOR_HOST` in `app/build.gradle.kts`:

```kotlin
buildConfigField("String", "EMULATOR_HOST", "\"10.0.2.2\"")
```

| Your device | Set `EMULATOR_HOST` to | Why |
|---|---|---|
| An **Android emulator on the host laptop itself** | `10.0.2.2` (the default — change nothing) | `10.0.2.2` is the emulator's alias for "this machine's localhost" |
| A **real phone**, or an emulator on a **different laptop** | the host's Wi-Fi IP, e.g. `192.168.1.42` | the phone must reach the host across the LAN |

So each teammate on a real phone (or a second laptop) edits that one line to the **host's** IP, then
rebuilds and installs:

```bash
./gradlew :app:installDebug
```

### Step C — everyone signs in and adds each other

1. Each person opens the app and signs in with their **own** email. The OTP for every login shows up
   in the **host's** Functions log / Emulator UI (`http://<host-ip>:4000`), so read it from there.
2. After sign-in, set a username, then **Add Friend → search by username** → send a request; the
   other person **accepts** it.
3. Once accepted, you'll see each other on the live map with movement, battery, distance, and
   whatever Ghost Mode precision each of you allows. Tap a friend to change their precision or get a
   route.

That's it — a same-room, same-Wi-Fi live demo with no cloud and no billing. For an
internet-wide deployment you'd instead deploy the Cloud Functions to a real Firebase project
(`npm run deploy`, requires Firebase billing) and set `USE_EMULATOR = false`.

> Tip: there's a small chore — seeded `liveLocations` go stale after ~10 min and friends drop to
> "offline". Re-run `npm run seed` on the host if that happens during a long session.

---

## 7. Project layout

```
mapmate-android/
├── app/src/main/java/com/mapmate/
│   ├── ui/            ← NavX design in Compose (screens, map, nav, theme)   [Tung]
│   ├── data/remote/   ← MapMateRepository (single Cloud-Functions gateway) + models  [Tung]
│   ├── location/      ← MapMateSyncCoordinator (Fused Location, 3s push)    [Tung]
│   ├── profile/       ← auth, friends, profile, use-cases                   [Teo & Michael]
│   ├── telemetry/     ← SpeedSmoother, TransportClassifier, battery         [Khanh]
│   ├── privacy/       ← PrivacyResolver, AlertDetector, Visibility          [Dat]
│   ├── device/        ← DeviceSnapshot, BatteryStatus, Coordinates          [Dat]
│   ├── distance/      ← Haversine distance + nearby (1:1 Kotlin port)       [Tue]
│   └── demo/          ← MapMateEngine: offline-demo path (DEMO_MODE only)
├── firebase/
│   ├── functions/src/index.ts   ← all Cloud Functions (TypeScript)
│   ├── firestore.rules          ← deny-by-default security rules
│   ├── storage.rules
│   └── seed/seed.mjs            ← seeds demo users/friends/notifications
├── app/google-services.json     ← Firebase client config (committed on purpose; see §8)
└── local.properties.example     ← copy to local.properties and set your SDK path
```

## 8. Configuration & keys (read this)

- **`app/google-services.json` is committed** so the project builds with no extra setup. It is the
  Firebase **client** config for project `mapmate-69a2e`. The API key inside it is an Android client
  key — that kind of key is meant to ship inside apps; data access is protected by the Firestore
  security rules in `firebase/firestore.rules`, not by hiding this file.
- **`local.properties` is NOT committed** (it hard-codes one machine's SDK path). Copy
  `local.properties.example` to `local.properties` and set `sdk.dir`. The `MAPS_API_KEY` entry is a
  leftover placeholder and is unused (the map is OpenStreetMap).
- **No service-account / admin credentials** are in this repo, and none are needed for the emulator.

## 9. Tech stack

Kotlin 2.2.21 · JDK 17 toolchain (`java.time` desugared to minSdk 24) · Jetpack Compose (BOM
2025.10.00), Material 3 · AGP 9.2.1 / Gradle 9.4.1 · compileSdk 36 · minSdk 24 (Android 7.0) ·
Firebase (Auth/Firestore/Functions/Storage, BOM 34.14.0) · Play Services Location 21.3.0 ·
osmdroid 6.1.20 (map) + OSRM (routing) · Cloud Functions on Node.js 22 + TypeScript.

## 10. Troubleshooting

- **Friends show offline** → re-seed on the host (`npm run seed`); `liveLocations` go stale after
  ~10 min.
- **App can't reach the backend on a phone** → confirm the phone is on the same Wi-Fi, the host ran
  with `--host 0.0.0.0`, `EMULATOR_HOST` is the host's IP, and the firewall allows the ports.
- **Soft keyboard intercepts taps on the emulator** → press Back to dismiss it before tapping
  buttons underneath.
- **Map briefly freezes on rapid navigation taps** → known osmdroid hiccup; it recovers. Drive the
  route demo at a calm pace.
