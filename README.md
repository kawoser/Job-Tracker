# Job Tracker

Android companion app for tracking job applications, deadlines, exams, documents, and applying faster on Teletalk portals.

## Key Features (v3.4)
- **Built-in Job Browser** — Multi-tab Chromium WebView (up to 10 tabs), Desktop mode, bookmarks & history, find-in-page, downloads manager (HTTP, `blob:`, `data:`), and one-tap job saving.
- **Govt Jobs Explorer** — Live Teletalk govt jobs browser with pull-to-refresh, themed tinted cards, auto-hiding floating dock, Phosphor duotone drone icon, and one-tap **Save to Job Information** auto-filling Job Title, Position, Apply Link, Total Vacancy, and Deadline Date.
- **Teletalk Auto-fill** — Embedded auto-fill engine with multiple applicant profiles, photo & signature support, JSON import/export, and User ID / fee SMS status tracking.
- **Personal Vault & Deadlines** — Categorized document vault with drag-to-reorder tiles, exam mark tracking, live countdown badges, and reboot-safe deadline reminder alerts.
- **Google Drive Sync, Themes & Updates** — Private automatic cloud backup/restore (`appDataFolder`), tappable **Themes** picker (Monet + presets + Light/Dark/System), and rate-limit-free **Updates** hub (GitHub Releases CDN `update.json` + Atom feed) with Update Status, manual Check for updates, animated **Smart updates** toggle, and Update History.
- **Onboarding & Permissions Preview** — First-launch 4-page feature showcase with a transparent permissions window (replay anytime from **Profile → Preview & Permissions · v3.4**).

## Automatic Builds & Releases
This repository builds directly from the source files (no zip uploads needed):
1. Update `versionCode` and `versionName` in `app/build.gradle.kts` when releasing a new version.
2. Push or commit changes to `main`.
3. GitHub Actions automatically builds **`JobTracker-v<version>.apk`** and publishes it to the **Releases** tab (and as an Actions artifact).
