# Commute Lock (Android app)

Pick one of your saved commute routes, lock onto it, and Google Maps guides you while
Commute Lock keeps the **live travel time for that exact route** in a notification, updated
every minute, and alerts you if it slows down. It never reroutes on its own.

## Prototype 0.1 features

- Saved routes A, B, C… with Home, Work and via points (coordinates, plus codes or addresses)
- **To work / To home** (to home reverses the route), picked automatically by time of day
- Live travel time per route with traffic delay, and the fastest route highlighted
- **Start**: locks the route, opens Google Maps navigation with every via point, and starts
  the drive notification (travel time, arrival time, delay, End drive / Open Maps)
- Via points you have passed are dropped, so the time is always for the road still ahead
- Slowdown alert when the arrival time slips by 3, 5 or 10 minutes (your choice)
- Ends the drive automatically on arrival

Not yet: in-app map, crash/construction incidents, voice alerts, alternate-route suggestions.

## Google Cloud setup

1. Enable **Routes API** in your Google Cloud project (billing on, with a budget alert).
2. APIs & Services → Credentials → **Create credentials → API key**.
3. Edit the key:
   - **Application restrictions → Android apps → Add**: package `com.csakewitz.commutelock`,
     SHA-1 shown in the app under **Settings** (development builds:
     `4C:71:98:37:F8:D7:C7:6B:F8:CD:F9:92:B2:BF:5D:FD:28:39:4E:F7`).
   - **API restrictions → Restrict key → Routes API**.
4. Copy the key, open Commute Lock → Settings → **Paste key** → Save.

The key is stored only on the phone. Before a Play Store release it moves to a small backend
so it is not in the app at all.

## Build

Open this folder in Android Studio, or with the Android SDK installed:

```bash
./gradlew assembleRelease
```

Builds are signed with the development key `keystore/commutelock-dev.jks` when it is
present (kept out of git; its SHA-1 is the one above). Without it the debug key is used, and
the API key's Android restriction must include that key's SHA-1 instead.

Tests:

```bash
./gradlew testDebugUnitTest
```
