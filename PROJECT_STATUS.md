# BAP Ops Android — Project Status / Handoff Notes

Last updated: December 19, 2026

This file exists so a future Claude session can pick up exactly where this one left off. Keep this file at the root of `bap-ops-android` and update it as work progresses. Companion files: `DJANGO_PROJECT_STATUS.md` in the `bap-ops-django` repo (backend status), and `PUNCH_LIST.md` in this repo (running list of small bugs/gaps across both repos — **note: this file needs to be recreated correctly, see below**).

## ⚠️ Housekeeping note for next session

`PUNCH_LIST.md` was accidentally pushed under the filename `PROJECT_STATUS.md` at some point tonight, overwriting this file's previous content. That punch-list content is real and valuable — it should be recreated as its own file named exactly `PUNCH_LIST.md`, separate from this one. Check whether `PUNCH_LIST.md` exists correctly in the repo; if not, the content needs to be split back out from git history or regenerated. This file (the one you're reading) has now been rewritten from scratch to be the actual comprehensive status file again.

## 🚗 CURRENT STATE (2026-12-19): DRIVING-ONLY MODE + GOOGLE SHEET TRIP LOG

The app is temporarily cut back to **driving only** (`Features.NON_DRIVING_ENABLED = false` hides Expenses, Donations and Vase Activity from Home and Sync — code and local data untouched; flip to `true` to bring them back).

- **Trips** (Home → Trips): list, add, edit, delete. Fields: date, start/end odometer (manual only), start/end GPS + address (Android Geocoder, editable/typeable), tag TBAP (`501`) or HTS/Work (`1099`) — required, no default. Personal trips are **not logged**: unlogged mileage is personal. Start odometer == last trip's end → warn and allow.
- **Trip ID** = `MMDDYYHHMM` of first save + last 3 digits of start odometer (`MileageEntry.tripNumber`); shown with `E-`/`D-` when edited/deleted. The UUID `tripId` is the hidden sync key.
- **Storage**: a Google Sheet on Sean's personal Google account, written by an Apps Script web app (`sheets/TripLog.gs`, shared secret in Script Properties `SECRET`; URL + secret entered in the app's Settings, never in the repo). Tabs: **All Entries** (append-only history; Status Original/Edited/Deleted + Status Date) and **Current Trips** (one row per trip; edits replace, deletes remove — totals come from here). The script finds columns by header name, so columns can be rearranged.
- **Upload is automatic** (`TripUploadWorker`, WorkManager, any network, retries with backoff). The Django sync for mileage is retired.
- Room schema v5 (migrations 3→4→5 keep existing rows). Font: **League Spartan**, bundled as static .ttf (the downloadable Cormorant Garamond / DM Sans fonts crashed on inflate and were removed).
- Redeploying the script: Deploy → Manage deployments → ✏️ → New version (keeps the URL). A *new* deployment changes the URL.

## (Earlier) FULL SYSTEM WORKING END TO END

All four Android data-entry modules (Expenses, Donations, Vases Received/Returned, Mileage) are built and confirmed working on-device. The Django backend (separate repo) is fully built: models, admin, full web dashboard, and a complete DRF API. **Tonight's major milestone: Wi-Fi-gated sync between the two is now built and confirmed working end-to-end** — data entered on the phone successfully syncs to the Django backend over the local network. Visual branding (Bloom Again brand guide colors, League Spartan + Elms Sans font substitution, light and dark theme variants) has also been applied to the Android app.

## What this project is

A four-module system for tracking a 1099 business + the Bloom Again Project (BAP) nonprofit's operations: Expenses, Donations, Vase Inventory, and Auto Mileage. Two repos: `bap-ops-android` (this one) and `bap-ops-django` (the backend + web dashboard).

## Key decisions made (don't re-litigate these)

- Fully separate project from `records_app` (an earlier, similar system). Not a replacement.
- OCR: on-device Google ML Kit, offline-capable.
- **Backend runs on local SQLite**, not Supabase/Postgres — deliberate, since the whole system is designed to run on a private home-network machine, never exposed publicly. (See `DJANGO_PROJECT_STATUS.md` for full reasoning.)
- **Sync is Wi-Fi-SSID-gated and fully user-configurable** — server URL, target Wi-Fi network name, and auth token are all set via an in-app Settings screen, no code changes or rebuilds needed to change any of them. This was an explicit requirement and is now built and working.
- **Typography (superseded 2026-12-19: app now uses bundled League Spartan everywhere).** Earlier note: Previously used League Spartan (headings/buttons) + Elms Sans (body) as a deliberate deviation; as of 2026-08-31 this was reversed — the app now uses **Cormorant Garamond** (headings) + **DM Sans** (body/buttons) per the brand guide, matching the visual sample in `test.txt`. The Django web dashboard still needs the equivalent font swap to stay in sync (tracked in `PUNCH_LIST.md`). All 6 brand colors are applied faithfully. Both light and dark theme variants exist (dark theme uses the brand guide's own "reversed" color pairing — Deep Root background / Ivory Petal text — not an invented palette).
- User wants full copy-paste-ready code for entire files, not fragments (except genuine 1-2 line changes). Near-zero prior Android Studio experience — needs precise, literal UI navigation instructions, exact full file paths, screenshots confirmed at each step.
- **Recurring gotcha:** content has repeatedly been pasted into the wrong file, or a file's real content accidentally overwritten by something else (this happened again tonight, to this very file). When behavior doesn't match expectations, asking for a file's exact current content directly is consistently the fastest diagnostic — don't assume the code is wrong before confirming what's actually saved.

## What's built and working

**Data layer** (`app/src/main/java/com/seanmahaffey/bapops/data/`): Room 3.0 entities/DAOs for all 4 domains (`Expense`, `Donation`, `VaseReceived`, `VaseReturned`, `MileageEntry`), `AppDatabase.kt`, `RecordType.kt` enum. No custom type converters — Room 3.0 handles the `RecordType` enum automatically (a custom converter broke the build badly early on; don't reintroduce one for this).

**Entry screens**: `MainActivity.kt` (home screen, 7 full-width buttons: Add Expense, Add Donation, Add Vases Received, Add Vases Returned, Add Mileage Entry, Sync Now, Settings), plus a ViewModel + Activity + layout for each of the 4 domains. Expense screen includes camera capture + on-device OCR autofill.

**Sync layer (new tonight)**:
- `SettingsManager.kt` — wraps `SharedPreferences` for server URL, target Wi-Fi SSID, and auth token.
- `SettingsActivity.kt` + `activity_settings.xml` — in-app screen to view/edit all three.
- `WifiChecker.kt` — detects the currently-connected Wi-Fi network name. **Important:** uses `ConnectivityManager` + `NetworkCallback` with `FLAG_INCLUDE_LOCATION_INFO`, NOT the older `WifiManager.getConnectionInfo()` (which is deprecated on Android 12+ and silently returns `<unknown ssid>`). Requires the phone's Location permission set to **Precise**, not just granted — this has intermittently reset during testing across reinstalls, worth checking first if sync ever reports `<unknown ssid>` again.
- `ApiService.kt` (Retrofit interface), `RetrofitClient.kt` (client builder with auth token header injection), and one `*ApiPayload.kt` data class per domain (translation layer between Room's local schema and Django's API field names/formats — e.g. dates as ISO strings, decimals formatted explicitly via `String.format(Locale.US, "%.2f", ...)` rather than raw `.toString()`, which was a real bug — `Double.toString()` can produce excess precision that Django's decimal field validation rejects).
- `SyncManager.kt` — one `sync___()` function per domain plus `syncAll()`. Checks Wi-Fi + settings first, then pushes any locally-unsynced rows (via each DAO's existing `getUnsynced()`/`markSynced()`), and surfaces the actual DRF rejection message on failure (not just a generic error) for every domain.
- Manifest requires `android:usesCleartextTraffic="true"` since the Django server is plain HTTP by design (private LAN only, no cert).

**Branding**: `values/colors.xml` (light palette), `values-night/colors.xml` (dark — background/text roles swapped per the brand guide's own "reversed" pairing, accents unchanged), `values/themes.xml` + `values-night/themes.xml` (parent `Theme.AppCompat.DayNight.NoActionBar`, explicit `editTextColor`/`textColorHint` set on both to avoid the readability bug encountered tonight), `font/league_spartan.xml` + `font/elms_sans.xml` (Google Fonts downloadable-fonts provider), `values/type.xml` (text/button styles). All `MainActivity` buttons are now full-width (`match_parent`), matching what every entry-screen button already was.

## Remaining work (none of it requires the dedicated Windows 11 machine — that's only needed for final deployment/hosting)

1. **Receipt image upload isn't built.** Photos are captured and stored locally on the phone; the local file path is never actually sent during sync (`SyncManager` currently hardcodes `receipt_image_url = null`). Needs a multipart upload mechanism, since DRF's default JSON handling doesn't do file uploads.
2. **`Expense.receipt_image_url` (Django side) needs to become a real `ImageField`/`FileField`** — currently a plain `URLField` nothing populates. Tied to #1.
3. **No in-app way to review/delete unsynced entries.** Not required for core function, but useful for catching bad test data (like tonight's amount-precision issue) without needing Android Studio's Database Inspector. Room DAOs already have `delete()` for every entity — just no UI calls them.
4. **Donor receipt generation** for the Donations flow — was deferred early on, never built.
5. **"Lost or broken vases" tracking** — no field exists anywhere (Android or Django) for this, even though it's in the original spec. Needs a schema addition on both sides plus a small UI change to the Vase Returned screen.

Everything else — models, all 4 dashboards, full API, full sync, branding — is done and confirmed working.

## Not started (genuinely blocked on the dedicated machine)

- Getting Django actually running on the dedicated Windows 11 machine (not yet set up/accessible).
- Production hardening (`DEBUG=False`, real `ALLOWED_HOSTS`, etc.) — makes more sense to finalize once the actual target machine/IP is known.
