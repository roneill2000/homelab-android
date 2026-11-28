# SPEC: Homelab Android app v1.11 (28 Nov 2026, Claude → pi)

Source: agy Neon audit `/mnt/share/notes/reports/agy-android-audit-20261128/REPORT.md` (file:line evidence for every
item; Claude verified items 1-3). Ryan approved; biometrics = action-level prompt, no whole-app lock by default.

**Where to work:** Android code in `/mnt/share/repos/homelab-android` (no other agent works there; GitHub `origin`, never
push it); dashboard code in your usual clone of the dashboard repo (push to n100 main as always). The Android SDK and Java
live on **Proxmox only**: build and test with `ssh proxmox 'cd /mnt/share/repos/homelab-android/android &&
ANDROID_HOME=/opt/android-sdk timeout 1200 ./gradlew assembleDebug testDebugUnitTest lint'`. **Debug builds only**: never
`assembleRelease`, never touch `/root/.config/android-signing`, never install on any device or start the emulator. Claude
builds, signs and releases v1.11 after review when Ryan says so. One commit per item in the repo it touches; no AI credit.

## Android (`homelab-android`)
1. **AI tile → Pause AI / Free GPU** (audit #1). Keep the class name `AiEngineTile` (so Ryan's pinned tile survives),
   read state from `GET /api/ai/queue` (`manual_paused`, `game_paused`, `holder`), label "Paused · tap to resume" /
   "Game paused" / "<model> · tap to free GPU", call `POST /api/action/ai-pause` `{"paused":bool}` with the action header,
   one state refresh after the tap (no 150 s loop). Drop every Strata path.
2. **Deep links** (audit #3): parse the whole path (`view/<page>[/<tab>]`), allow exactly the dashboard's `ANDROID_ALLOWED`
   set (incl. `hosts`, `ops`, `ops/*`, `fleet/*`, `ai/*`); unit tests in `LogicTest`. Alerts send `homelab://view/hosts`
   today and it goes nowhere.
3. **Remove `DownloadProgressService`** (audit #5, option b): it is dead since dashboard `7bccfae` and has the Android 15
   `onTimeout` crash; drop the service, its FGS permissions and any bridge stub (keep `watchDownloads` as a no-op if the
   page could still call it).
4. **Model names** (audit #2): prefer `pc.model_label` from `/api/widget` (dashboard item A); fallback `ModelNames.label()`
   cleaned up (current models, no Strata/`swift-*`, drop `isStrata()`, plain title-case fallback). Fix the widget's
   `" · "` split that assumed the old Strata label.
5. **Biometric action guard** (audit #4 + "Biometrics" section; use its design): `androidx.biometric`, `BiometricGate`
   with `BIOMETRIC_STRONG | DEVICE_CREDENTIAL` on API 30+ (separate checks on 26-29), no negative button with
   DEVICE_CREDENTIAL, `setConfirmationRequired(false)`; 5-minute grace in memory (`elapsedRealtime`), cleared on screen
   off / long background; fail open when the phone has no screen lock (page shows a one-time hint). Bridge:
   `biometricStatus()` and async `requestAuth(reqId, title, subtitle, maxAgeSec)` → `window.__homelabAuthResult(id,
   {ok, reason})` (never block the bridge thread; one prompt at a time). The `homelab://action/wake-pc` shortcut prompts
   natively before running. Modes `off|actions|app` in prefs, default `actions`; `app` (lock on resume) exists but is off.
   Quick-settings tiles and share/Ask AI are NOT gated.
6. **Widget fixes** (audit #6): cancel periodic work in `onDisabled()` unless alerts are on, skip the fetch when neither
   Wi-Fi nor VPN is up, unique expedited refresh with "Refreshing…" feedback, `!pc.isNull("tok_s")` (no "NaN tok/s"),
   no "20780d ago" for `checked_at == 0`, show the date when a reading isn't from today, drop `reconfigurable`.
7. **Hardening** (audit #7): disable file/content access, geolocation and JS-opened windows in the WebView; the bridge
   and in-app navigation only for `http://192.168.0.2` port 80 (not `:8000` etc.); `data_extraction_rules.xml`
   (no cloud backup / device transfer); `text/plain` share matches with MIME parameters; remove the unused FileProvider
   if nothing needs it. Check `error.html` (offline page) still talks to the bridge.
8. **Tiles and Answers cleanup** (audit #8): shared base tile class (one handler/executor, tap-in-flight guard, cancel on
   stop listening), one `vpnActive()`, 120 s freshness for the Snooze tile, fix the `Answers.watch()` race and skip
   `/api/qwen` polling while the app is on screen.
9. **Platform** (audit #9): AndroidX bumps (`work-runtime` 2.10+ etc.), targetSdk/compileSdk **36** (install platform
   36 on Proxmox with `sdkmanager` only if missing, `timeout`), Capacitor 8 if the migration builds cleanly (else stay
   on 7 and say why), proper edge-to-edge insets instead of `setDecorFitsSystemWindows(true)`, monochrome icon layer,
   remove the lint-flagged duplicate splash assets. **Do not target 37** (Android 17 local-network permission not handled).
10. `versionCode 12`, `versionName "1.11"`, CHANGELOG entry. README only if a feature list changes.

## Dashboard (`homelab-dashboard`)
A. `/api/widget` sends `pc.model_label` (the same names the page shows, one source of truth) and `ai_paused` if cheap.
B. Biometric hook: a small helper that, when `window.AndroidBridge?.requestAuth` exists, asks for auth before the
   disruptive confirmations (Sleep PC incl. force, Pause DNS, Pause AI, Force release, Install updates, Clear alerts);
   cancelled = action not sent, with a short snackbar; browsers without the bridge behave exactly as today. Add
   `__homelabAuthResult`. Checks for: no bridge = unchanged; bridge says cancelled = no POST; bridge ok = POST.
C. Add any new route ids the app needs to `ANDROID_ALLOWED` only if item 2 finds a gap.

Done when: Android `assembleDebug testDebugUnitTest lint` pass on Proxmox (lint: no new errors); dashboard `npm run
build`, `npm test`, `npm run check` (ALL CHECKS OK); Android commits on `homelab-android` main (local only, not pushed);
dashboard commits pushed to n100 main. **No release build, no install, no deploy.** Final message: commit hashes per
repo, what each changes, lint/test output summary, anything skipped (e.g. Capacitor 8) and why.
