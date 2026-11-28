# Changelog

All notable changes to the Homelab Android app. Versions match `versionName` in `android/app/build.gradle`.

## 1.11 — 2026-11-28

### Added
- Action-level biometric confirmations for destructive actions and the Wake PC shortcut (5-minute grace, off|actions|app modes; default actions).
- Two-segment deep links (`hosts`, `ops/*`, `fleet/*`, `ai/*`) for Uptime Kuma alerts and launcher shortcuts.

### Changed
- AI engine tile is now Pause AI: it freezes or resumes the AI services and frees the GPU (state from `/api/ai/queue`).
- Widget prefers the dashboard `pc.model_label`; refresh button shows "Refreshing…".
- Capacitor 8, AGP 8.13.0, Gradle 8.14.3, compileSdk/targetSdk 36.
- Edge-to-edge inset handling; monochrome launcher icon.
- Fixed during review: Capacitor 8's own system-bar insets doubled the gap under the status bar; the app keeps its single top inset as in 1.10. Biometric prompt on Android 8-10 gets the required Cancel button.
- Hardening: no file/content access, no geolocation, no JS window opening in the WebView; only the dashboard origin (`192.168.0.2:80`) loads inside it.

### Removed
- Download progress service (dead since dashboard 7bccfae; its Android 15 foreground timeout crashed).
- Strata engine paths (`swift-*` model naming, `isStrata()`).

## 1.10 — 2026-11-01

### Changed
- **Status-first home-screen widget.** The header says *All clear* or names the problems. A Gaming PC card shows the loaded model or state, with GPU power, temperature, load and VRAM only while it is generating or busy. Below it: storage (array and cache), internet speed, DNS blocking, now playing, downloads and pending updates. Every cell opens its page.
- Three sizes: one-line status, a 2 × 2 summary (PC, storage, internet, DNS), and the full widget.
- Friendly names for Qwen3.8 Flash and Qwen3.8 Coder.

## 1.9 — 2026-11-01

### Added
- **Answer ready notification.** After asking a question, leave the app: a notification with the model and the start of the answer appears when it is done and opens the Local AI page. Nothing is posted while the app is on screen.
- **Ask AI from anywhere.** "Ask AI" in the text selection menu and as a launcher shortcut (opens an empty Ask box).
- **AI engine tile** in Quick Settings: shows Strata, the loaded llama.cpp model, Nothing loaded or PC asleep. Tap loads Strata or unloads it to free the GPU (refused while a game runs).
- Friendly model names everywhere a model is shown.

## 1.8 — 2026-11-01

### Added
- **Share to Ask AI.** Share text from any app to Homelab: the Local AI page opens with it in the Ask box. Nothing is sent until you choose.
- **Snooze alerts tile.** Lit while snoozed with the time left; tap snoozes every homelab alert for 2 hours or ends the snooze.
- **Offline page.** Says whether your VPN is on, opens WireGuard (or AmneziaWG, else Android's VPN settings) and retries every 5 s and on every network change.

### Fixed
- Status and navigation bar colours on Android 15+, which ignores window bar colours.
- Splash no longer hangs when the app starts offline.
- Back is decided by the page, so sheets, dialogs and search close before a page is left.

## 1.7 — 2026-10-30

### Fixed
- Download progress service always starts in the foreground (no crash when a download starts as another ends).
- Back returns to Android after a reload or the offline page.
- Restored activities no longer replay Wake PC.
- DNS tile stays tappable while its state loads; the Wake PC tile reports a cancelled sleep.

## 1.6 — 2026-10-30

### Added
- ntfy alerts open the app on the matching page (`homelab://view/<page>`).
- DNS and Gaming PC tiles show the live state (On, Paused · N min left, Asleep).

### Changed
- The app's own 15-minute problem check is off by default (ntfy delivers alerts instantly).

## 1.5 — 2026-10-30

### Changed
- Wake PC tile requires an unlocked phone.
- Minimum Android version raised to 8.0 (API 26).

### Fixed
- Alerts found while notifications were off still show once allowed.
- Download service stops immediately on the Android 15 foreground-service timeout.

## 1.4 — 2026-10-29

### Added
- Problem alerts, Quick Settings tiles (Wake PC, Pause DNS), live download progress notification.
- Exact Material You colours from the system's colour roles on Android 14+.

## 1.3 — 2026-10-28
- Extra-large widget fills tall sizes.

## 1.2 — 2026-10-28
- Widget leads with the gaming PC, then downloads and problems.

## 1.1 — 2026-10-27
- Home-screen widget, launcher shortcuts, theme-matched system bars, splash until the dashboard has drawn.

## 1.0 — 2026-10-27
- First release: full-screen dashboard, edge-to-edge layout, predictive back, haptics, offline page, no WebView cache, hardened release build.
