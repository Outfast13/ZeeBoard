# Zeeboard

A fast, 100% offline **English** Android keyboard (`InputMethodService`) plus companion app, built with Kotlin, Jetpack Compose, Material 3 and Room. No `INTERNET` permission.

## What's new in v5
- **Glide typing learns**: words you type or glide go into a personal dictionary (on-device file), which glide decoding and the new suggestion strip prefer. Clear it in Settings.
- **Suggestion strip** (typed word / best / next) like Gboard.
- **Text Editing panel** (toolbar pencil): Select all, Copy, hold-to-repeat D-pad with SELECT, Paste, Delete.
- **Gboard presets**: Google-grey palette, 48dp keys, 22sp regular-weight letters, pill Enter key, "English (US)" space label, Gboard bottom-row order and key widths.

## What's new in v4
- **Typing lag fixed**: the keyboard no longer reads the whole text field on every keypress (that cross-process call was the delay). Fields are read once after a 120ms pause; backspace uses a native DEL key event.
- **Settings tab**: keyboard height, bottom padding, one-handed mode, key text size, number row, emoji/mic keys, glide typing + trail, auto-capitalize, double-space period, long-press symbols + delay, key hints, space-bar cursor control, swipe-delete, key popup preview, haptic length/strength, key sounds, voice language, app theme (System/Light/Dark/AMOLED), dynamic color.
- **Key popup**: the pressed letter enlarges above the key.
- **Glide typing**: offline decoder with a built-in common-word list.
- **Emoji panel + GIF tab** (GIFs are imported from the device, sent via the keyboard content API), **number/phone pad**, email/URL keys.
- **Voice typing** with optional on-device transliteration to Roman letters (uses the system speech service; no INTERNET permission).
- **Themes**: Material You (wallpaper colors), Ocean Blue, Rose Quartz, Mocha, Forest, closer Gboard colors.
- **Back button**: from any sub-page returns to History (home tab) instead of leaving the app.

## What's new in v3
- **Material You companion app** (Mihon / CloudStream style): dynamic color, real app icons as "covers", date-grouped sticky headers, long-press multi-select, search in the top bar, filter bottom sheet with removable filter chips, nav badges, Undo snackbars, kaomoji empty states.
- **Session rewind sheet**: history shows one card per typing session (with a "N versions" tag); tap to scrub through every snapshot.
- **Themes**: pinned live keyboard preview, preset cards, accent swatches, hex validation (`#RRGGBB` / `#AARRGGBB`).
- **Keyboard**: fixed symbol layers (`=\<`), uniform key press feedback on every key, all punctuation reachable with or without the number row, auto-dismissing Restore pill, "Paused" badge on password fields.
- **Reliability**: SESSION_END snapshots now survive service shutdown; CI also builds the release APK.

## Build
Push this folder to GitHub (`main`). Actions builds `assembleDebug` and `assembleRelease` and uploads both APKs. The release APK is signed with the debug key; add your own `signingConfig` before publishing.
Locally: open in Android Studio (JDK 17), or run `gradle assembleDebug` (Gradle 8.9).
