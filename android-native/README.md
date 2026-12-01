# ADIAK Native — Android client

A native Android client (Kotlin + Jetpack Compose, Material 3) for the student app.

It lives beside the Capacitor shell and does not replace it: `android/` keeps building the
WebView app, `android-native/` builds a separate APK that can be installed next to it
(`applicationId az.adiak.teammaker.mobile`, debug builds get the `.debug` suffix).

## Why a second Android project

The Capacitor app ships the website in a WebView. That is a good fit for the admin panel
(large tables, desktop-first screens, weekly changes) but not for the student app, which is
used on phones every day. The native client gives students instant cold start, real Compose
navigation and system-level behaviour (keyboard, insets, back gesture) without touching the
web app.

Both clients talk to the **same Supabase project** and the **same RPCs**. The native app
introduces no tables, no functions, no migrations and no policy changes; the server stays
the single source of truth. Removing `android-native/` reverts everything.

## Current scope (phase 1)

| Area | Status |
|---|---|
| Sign-in with class ID + password (`<id>@classroom.app`) | done |
| First-login password change (`must_change`) | done |
| Single-device rule (`claim_session`, takeover detection) | done |
| Class picker for students without a class (`class_choices`) | done |
| Home: points, class rank, class average, group, podium, medals | done |
| Groups: list, search, filters, detail sheet, join/cancel, leave, create | done |
| Profile: stats, medals, theme, language, log out | done |
| Offline cold start from the last snapshot | done |
| Realtime chat (`room` channel), receipts, reactions, files | next phase |
| Points chart, timer, random picker, requests | next phase |
| FCM push | later phase |

The admin panel is intentionally not part of the native client.

## Build

Requirements: JDK 21, Android SDK 36. Same toolchain as the Capacitor app
(AGP 8.13.0, Gradle 8.14.3, minSdk 24, targetSdk 36).

```bash
cd android-native
./gradlew testDebugUnitTest     # unit tests
./gradlew assembleDebug         # app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` (SDK path) is git-ignored; CI and Android Studio create it.

## Architecture

```
app/src/main/java/az/adiak/teammaker/mobile/
├── AdiakApp.kt, MainActivity.kt
├── data/
│   ├── Ids.kt              bare ID → classroom email (same rule as the web client)
│   ├── Models.kt           @Serializable rows + Snapshot (one consistent view)
│   ├── SessionStore.kt     DataStore: tokens, device session id, theme, language, snapshot cache
│   ├── SupabaseApi.kt      GoTrue (auth) + PostgREST (tables, RPCs) over Ktor
│   ├── AdiakRepository.kt  the only place that knows queries and RPC names
│   └── AppContainer.kt     manual wiring
├── i18n/Strings.kt         AZ dictionary ported from assets/js/shared/i18n.js
└── ui/                     theme (tokens), components, screens, AppViewModel, AppRoot
```

* **Auth** — `POST /auth/v1/token?grant_type=password`, refresh 60 s before expiry, `401`
  triggers one refresh-and-retry. `updatePassword` mirrors the web first-login flow
  (`PUT /auth/v1/user` with `data.must_change=false` plus `set_my_password_copy`).
* **Reads** — the same select lists as the `TBL` map in `assets/js/app/core.js`
  (`profiles`, `groups`, `point_events`, `tags`, `user_tags`, `requests`, `app_settings`).
  RLS decides what a user may see; the client never filters by role on its own.
* **Writes** — existing RPCs only (`request_join`, `cancel_request`, `leave_group`,
  `create_group`, `set_my_class_tag`, `set_my_password_copy`, `claim_session`). After a
  write the snapshot is reloaded, exactly like the web client's `refresh()`.
* **Cache** — the last snapshot is stored per user and rendered immediately on start
  (flagged as offline data until the network answers).
* **Session takeover** — after each load the `sessions` row is compared with the local
  device id; a mismatch signs the user out with an explanation, like `kickedOut()`.

## Design system

The Purple Edition tokens (`assets/css/tokens.css`) are ported by hand into
`ui/theme/Color.kt` and `ui/theme/Type.kt`: same light canvas `#F4F1FD`, same navy-indigo
dark palette `#1C1F38`, brand `#7959D6`, and the same rule that filled controls always use
`--adia-primary-fill` with `--adia-on-primary` text. Theme modes match the web app
(auto / light / dark) and are stored locally.

Fonts: Plus Jakarta Sans (headings) and Inter (body), both OFL. The repository only ships
WOFF2 subsets, which Android cannot render, so the app bundles the full variable TTFs of the
same upstream families (`app/src/main/res/font/`). Licences are in `fonts/`. The launcher
icon is a deliberate placeholder — the real logo is never redrawn here.

## Tests

* JVM unit tests: `./gradlew testDebugUnitTest` — ID normalisation, rank/average/medal
  calculations, cache round-trip, Azerbaijani dictionary behaviour.
* CI: `.github/workflows/android-native.yml` runs the unit tests, builds the debug APK and
  uploads it as `adiak-native-debug-apk-run<N>`. No secrets are involved.
* Manual check: install the APK on a device and sign in with a real class ID.

## Conventions

* No new server surface. If a screen needs data the web client does not already read, add
  it by reading an existing table/RPC — not by adding a migration.
* Keep user-visible strings in the i18n dictionary; default language is Azerbaijani.
* Follow the existing phases: one PR per phase, owner approval before merge.
