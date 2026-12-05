# Commute Lock — Google Maps handoff test

A throwaway Android app that answers the biggest open question in the Commute Lock design:

> When we hand a saved route (with via points) to Google Maps, does Google Maps actually
> navigate *that* route, or does it drop the via points and pick its own?

It stores saved routes A, B, C… (with via points), opens each one in Google Maps in three
different ways, and when you come back it asks what Google Maps did. The answers go into a
log you can share as CSV.

## The three handoff methods

| Button | What it sends | Documented? |
|---|---|---|
| **Navigate** | `https://www.google.com/maps/dir/?api=1&origin=…&destination=…&waypoints=a\|b&travelmode=driving&dir_action=navigate` | Yes ("Maps URLs") |
| **Preview** | The same link without `dir_action=navigate` (opens the route overview; you tap Start) | Yes |
| **Intent** | `google.navigation:q=<destination>&mode=d&waypoints=a\|b` (always starts from your current location) | `waypoints` is **not** documented |

"To home" swaps start and end and reverses the via points.

## Entering points

Home, Work and via points accept:

- coordinates: `30.4512,-97.7921`
- full plus codes: `862FCWC8+R9` (converted to coordinates offline)
- short plus codes as Google Maps shows them: `CWC8+R9 Austin, Texas`. These are placed
  around the nearest earlier coordinate in the route, so keep at least one point (ideally
  Home) as coordinates or a full code
- addresses (Google Maps looks them up)

Use **Paste point** after copying a point in Google Maps (long-press the road, swipe up the
"Dropped pin" card, tap the coordinates or plus code).

## Build and install

You need Android Studio (or the Android SDK command-line tools) and JDK 17+.

1. Open this folder in Android Studio and let Gradle sync. Android Studio installs the SDK
   (API 35) and asks you to accept its licence.
2. Turn on USB debugging on your phone, plug it in and press **Run**.

From the command line, once the SDK is installed and `ANDROID_HOME` is set:

```bash
./gradlew assembleRelease
```

The APK is written to `app/build/outputs/apk/release/app-release.apk`. Release builds are
signed with the **test-only** key in `keystore/` (password `handofftest`) so new versions
install over old ones. Never use this key for the real Play Store app.

Unit tests (plus-code conversion):

```bash
./gradlew testReleaseUnitTest
```

## Test plan

1. Add your real commute as route A with **2, 4 and then 8 via points** (edit and re-test).
   Use `lat,lng` points *on the road you want* (long-press the road in Google Maps to copy them).
   Put one via point on a road Google Maps would normally avoid, so a dropped point is obvious.
2. For each route, try **Navigate**, **Preview** and **Intent**, in both directions.
3. In Google Maps, check whether the route goes through every via point (via points show as
   numbered stops or the route bends through them). Come back and record the result.
4. Repeat on at least 3 phones (different makers and Android versions) and with Google Maps
   up to date. Share the log from each phone (Test log → share icon).

What we learn decides the product design:

- **Navigate keeps all points** → one-tap handoff, as designed.
- **Only Preview keeps them** → the app opens the preview and asks the driver to tap Start.
- **Points get dropped above some count** → limit saved routes to that many via points and
  place them on the turns that matter.
- **Nothing keeps them reliably** → Commute Lock needs its own turn-by-turn guidance (Google
  Navigation SDK or Mapbox), which changes the cost and scope.

## Notes

- No API keys, accounts, network calls or location permission: the app only builds links.
- Data is stored on the phone (SharedPreferences) and can be cleared from the log screen
  or by uninstalling.
