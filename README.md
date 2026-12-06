# Zeeboard

A fast, 100% offline Android keyboard (`InputMethodService`) with a companion app, built with Kotlin, Jetpack Compose, Material 3 and Room. It declares no `INTERNET` permission.

## Highlights
- **Material Tonal theme** (the only built-in theme): flat tonal surfaces, no shadows. Wallpaper-based dynamic color on Android 12+, a Material 3 fallback palette below. Optional custom colors on top.
- **Motion**: key press/release morphs, key-preview pop, glide ribbon that fades per point, animated strip/panel transitions. All tunable or switchable off.
- **Glide typing** that matches your finger path against real key centers, learns your words, and auto-spaces.
- **Suggestions**: completions while typing and next-word prediction (learned bigrams + built-in table).
- **Text Editing panel**: select all / cut / copy / paste, hold-to-repeat D-pad with SELECT, word and line jumps, selection-aware DELETE, CLEAR ALL.
- **Emoji + offline GIF library**, number/phone pad, voice typing with optional on-device transliteration.
- **Settings hub** with live search: layout, geometry, one-handed mode, typing and prediction, haptics, sound, animation, toolbar order, text-editing chips, privacy, per-app exclusion, retention rules, clipboard limits, export and wipe.
- **Performance**: all database and disk work runs on `Dispatchers.IO`; typing history is flushed on pauses; clipboard text is read off the main thread and large clips are truncated in SQL for list previews.

## Build
Push this folder to a Git host. The workflow in `.github/workflows/build.yml` builds `assembleDebug` and `assembleRelease` and uploads both APKs. The release APK is signed with the debug key; add your own `signingConfig` before publishing. Locally: Android Studio (JDK 17) or `gradle assembleDebug` (Gradle 8.9).
