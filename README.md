# Zeeboard

A fast, offline-first **English-only** Android Keyboard (IME) built with **Kotlin**, **Jetpack Compose**, **Material 3**, and **Room**.

## Key Features
- **Zero Accessibility Service Required:** Runs 100% inside `InputMethodService` with proper `LifecycleOwner`, `ViewModelStoreOwner`, and `SavedStateRegistryOwner` bindings.
- **Smart Typing History:**
  - Saves snapshots after **1.5 seconds** of typing idle.
  - Saves periodic checkpoints every **50 seconds** during continuous typing *only if* the text has changed.
  - Saves immediately on **Enter/Send** or field switch, with hash deduplication.
  - Includes a **Rewind Slider** and search/filter by keyword, date, time, or app.
- **Deleted Text Vault:** Automatically detects large text erasures (e.g. `Select All + Backspace` or 10+ deleted chars) and isolates them in a dedicated recovery vault + shows a one-tap **Restore Deleted** chip on the keyboard toolbar.
- **Three-Tier Clipboard:**
  - **Recent:** Auto-captured clips with configurable expiry.
  - **Pinned:** Permanently visible at the top of the in-keyboard clipboard drawer.
  - **Saved Vault:** Archived clips hidden from the keyboard popup clutter, searchable inside the Zeeboard companion app.
- **Themes & Custom Theme Studio:** Includes Gboard Light/Dark clones, AMOLED Pitch Black, Slate Minimalist, and a live Custom Theme Studio (hex colors, corner radius, borders).
- **100% Offline & Private:** Zero `INTERNET` permission in `AndroidManifest.xml` and automatic logging pause on password/PIN fields.

## Building via GitHub Actions
1. Push this folder to a GitHub repository (`main` branch).
2. GitHub Actions (`.github/workflows/build.yml`) automatically runs `gradle assembleDebug` and uploads `Zeeboard-debug-apk` under **Actions -> Artifacts**.
