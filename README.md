# Zeeboard

A fast, 100% offline **English** Android keyboard (`InputMethodService`) plus companion app, built with Kotlin, Jetpack Compose, Material 3 and Room. No `INTERNET` permission.

## What's new in v3
- **Material You companion app** (Mihon / CloudStream style): dynamic color, real app icons as "covers", date-grouped sticky headers, long-press multi-select, search in the top bar, filter bottom sheet with removable filter chips, nav badges, Undo snackbars, kaomoji empty states.
- **Session rewind sheet**: history shows one card per typing session (with a "N versions" tag); tap to scrub through every snapshot.
- **Themes**: pinned live keyboard preview, preset cards, accent swatches, hex validation (`#RRGGBB` / `#AARRGGBB`).
- **Keyboard**: fixed symbol layers (`=\<`), uniform key press feedback on every key, all punctuation reachable with or without the number row, auto-dismissing Restore pill, "Paused" badge on password fields.
- **Reliability**: SESSION_END snapshots now survive service shutdown; CI also builds the release APK.

## Build
Push this folder to GitHub (`main`). Actions builds `assembleDebug` and `assembleRelease` and uploads both APKs. The release APK is signed with the debug key; add your own `signingConfig` before publishing.
Locally: open in Android Studio (JDK 17), or run `gradle assembleDebug` (Gradle 8.9).
