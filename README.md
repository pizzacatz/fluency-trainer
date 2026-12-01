# Fluency Trainer

**[Download the latest APK](https://github.com/pizzacatz/fluency-trainer/releases/latest)** ·
**[User guide](docs/USER_GUIDE.md)** ·
**[Creating study materials](docs/STUDY_MATERIALS.md)** ·
**[Example decks](docs/examples/)**

A Precision Teaching tool for Android with a dark UI: user-defined SAFMEDS decks, a 1-minute
timing engine, and a hand-drawn Standard Celeration Chart. **Release APK ≈ 62 KB.** Decks and
timings never leave the device. The only network use is the built-in updater.

## Build

```
./gradlew assembleRelease        # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest      # JVM unit tests (engine, celeration math, import/export)
```

Requires JDK 17 and Android SDK 36. Without `keystore.properties` the release APK is signed
with the debug key for sideloading. To use your own key, create `keystore.properties`:

```
storeFile=release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

## Updates

The app updates itself from this repo's GitHub Releases:

- **Check:** at most once a day, and when you tap *Check for updates* (home screen footer or the
  About screen), the app requests `api.github.com/repos/pizzacatz/fluency-trainer/releases/latest`.
  It sends no account, analytics or user data. The daily check can be turned off in About.
- **Download:** if the tag is newer than the installed version, a banner and dialog offer the
  update. The APK downloads inside the app with a progress bar. Its size, and the SHA-256 digest
  GitHub publishes for the asset, are checked before it is used.
- **Install:** the APK goes to Android's `PackageInstaller`. The first time, Android asks you to
  allow "Install unknown apps" for Fluency Trainer, and the system confirms each install. Android
  only accepts the update if it is signed with the same key as the installed app. Decks and
  timings are kept.

Permissions, used only by the updater: `INTERNET` and `REQUEST_INSTALL_PACKAGES`.
Import/export still uses the Storage Access Framework and needs no storage permission.

## Publishing a release

Push a version tag. [`release.yml`](.github/workflows/release.yml) runs the tests, builds a
signed APK with that version, and attaches it to a new GitHub Release:

```
git tag v1.0.1 && git push origin v1.0.1
```

The workflow needs four repository secrets: `SIGNING_KEYSTORE_BASE64` (the `.jks` file, base64),
`SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD`. versionCode is
`major·10000 + minor·100 + patch`.

## Layout

```
app/src/main/kotlin/com/fluencytrainer/
  MainActivity.kt         single Activity: screen back stack, SAF pickers, edge-to-edge, back handling
  Model.kt                Card / Deck / Session + org.json mapping
  Store.kt                persistence: one JSON document, written atomically (AtomicFile)
  DeckManager.kt          deck/session CRUD, JSON share + backup format, bulk-paste parser
  DeckScreens.kt          deck list, deck detail, deck editor
  Backup.kt               automatic backup to a user-chosen SAF folder (daily copies kept)
  BackupScreen.kt         backup settings and one-off backup file
  DrillEngine.kt          SAFMEDS timing logic (pure Kotlin, unit-tested)
  DrillScreen.kt          drill UI: 1-minute timing → results (records ms per card)
  Celeration.kt           daily aggregation, log-linear fit, ×/÷ formatting
  CelerationChartView.kt  Canvas SCC renderer
  ChartScreen.kt          chart page, per-phase celeration, phase changes, timing list
  AboutScreen.kt          Precision Teaching primer
  Ui.kt                   tiny programmatic-view helpers
```

## Design decisions

| Decision | Why |
|---|---|
| Always-dark theme | One palette and less code; the chart reads well on dark paper. |
| Platform Views built in code, `android.app.Activity` | Compose or AppCompat adds 1–3 MB after R8; platform widgets add nothing. |
| JSON file instead of Room | Room adds androidx + KSP. The data is small: years of daily timings is a few hundred KB. |
| `org.json`, `AtomicFile`, `java.time` | All built into the platform at minSdk 26. |
| No AndroidX Activity Result API | Uses `startActivityForResult` for SAF; zero dependencies. |
| Updater: `HttpURLConnection` + `PackageInstaller` session | No networking library, and no FileProvider (which would pull in AndroidX). |
| Predictive back via `OnBackInvokedCallback` | When targeting API 36, `onBackPressed` is no longer called on Android 13+. |

## Precision Teaching rules implemented

- **Timing:** 60 s by the monotonic clock, which never stops for Not Yets. If the deck runs out
  early, the timing ends there and counts are divided by the actual minutes.
- **Shuffle:** a fresh shuffle every timing, with never-seen and least-recently-seen cards first
  so large decks rotate through every card.
- **Chart:** 140 successive calendar days, with day 0 on the Sunday on or before the first
  timing. The y-axis is a multiply scale from 0.1 to 1000. The aspect ratio is fixed so a ×2/week
  line rises at about 34°, as on the paper SCC. A Sessions view plots every timing in order.
- **One point per day:** the day's best timing (most corrects, ties broken by fewer Not Yets).
- **Record floor:** 1 ÷ counting minutes, drawn as a dash. A zero count is plotted below the
  floor and left out of the celeration fit.
- **Celeration:** least-squares fit of log10(count/min) against day, shown as 10^(7·slope) per
  week. It needs at least 3 non-zero days in the visible 140-day window. Values are formatted
  like ptvalue: `×1.5` or `÷2`, never `×0.5`.

## Deck file format

```json
{ "format": "fluency-trainer-deck", "version": 1, "name": "Times tables",
  "cards": [ { "front": "6 × 7", "back": "42" } ] }
```

Import also accepts a backup file (`"decks": [...]`, with optional `sessions`), a bare array of
decks, or a deck object without `format`. Imported decks are always added as new decks and never
overwrite existing ones.
