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

## Current scope (2.0.0 — the shell)

| Area | Status |
|---|---|
| Sign-in with class ID + password (`<id>@classroom.app`) | done |
| First-login password change (`must_change`) | done |
| Single-device rule (`claim_session`, takeover detection) | done |
| Class picker for students without a class (`class_choices`) | done |
| Home: points, class rank, class average, group, podium, medals | done |
| Groups: list, search, filters, detail sheet, join/cancel, leave, create | done |
| Create-group entry points when the student has no group (Home + Groups) | done |
| Profile: wide layout, name edit (`update_me`), rank bar, weekly gain, points history, medals with rules | done |
| Notifications: `notes_list` / `notes_read`, unread badge, mark all read | done |
| Tools: presentation timer, random picker, speaking order | done |
| Full Azerbaijani translation (762 dictionary entries, no English fallback) | done |
| Profile photo: pick from the gallery, resize locally, remove | done |
| Offline cold start from the last snapshot | done |
| Chat: group + DM, replies, reactions, receipts, files, stickers | done (2.5 s polling) |
| Live refresh: realtime `room` channel | next phase |
| Requests: join votes, invites, kick ballots | later phase |
| Presentations and class studio (student view) | later phase |
| Live presentation screen | later phase |
| FCM push | out of 2.0.0 (needs server-side changes) |

Everything the student can do on the website is in scope; the admin panel and the
teacher/staff surfaces are deliberately not.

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
│   ├── Chat.kt             messages, reactions, receipts, stickers, channel keys
│   ├── Ranks.kt            the web rank ladder (Newcomer → Maestro) and its progress
│   ├── Stats.kt            point history, weekly gain, "ago" labels
│   ├── Notes.kt            notifications: kind → sentence map and placeholder filling
│   ├── SessionStore.kt     DataStore: tokens, device session id, theme, language, snapshot cache
│   ├── SupabaseApi.kt      GoTrue (auth) + PostgREST (tables, RPCs) + Storage over Ktor
│   ├── AdiakRepository.kt  the only place that knows queries and RPC names
│   └── AppContainer.kt     manual wiring
├── util/
│   ├── Avatars.kt          gallery pick → 192 px JPEG data URL, cached decoding
│   └── ChatFiles.kt        attachments: 25 MB guard, cache file + FileProvider open
├── i18n/Strings.kt         generated AZ dictionary (see Translation)
└── ui/                     theme (tokens), components, screens, AppViewModel, AppRoot
```

* **Auth** — `POST /auth/v1/token?grant_type=password`, refresh 60 s before expiry, `401`
  triggers one refresh-and-retry. `updatePassword` mirrors the web first-login flow
  (`PUT /auth/v1/user` with `data.must_change=false` plus `set_my_password_copy`).
* **Reads** — the same select lists as the `TBL` map in `assets/js/app/core.js`
  (`profiles`, `groups`, `point_events`, `tags`, `user_tags`, `requests`, `app_settings`).
  RLS decides what a user may see; the client never filters by role on its own.
* **Writes** — existing RPCs only (`request_join`, `cancel_request`, `leave_group`,
  `create_group`, `set_my_class_tag`, `set_my_password_copy`, `change_my_password`,
  `update_me`, `notes_read`, `claim_session`, `send_message`, `send_reply`, `send_file`,
  `send_sticker`, `edit_message`, `delete_message`, `toggle_reaction`, `mark_read`,
  `add_sticker`, `presence_ping`, `presence_bye`). After a write the snapshot is reloaded,
  exactly like the web client's `refresh()`.
* **Storage** — uploads go to the same buckets with the same rules (`chat-files` 25 MB,
  `stickers` 1 MB) and the caller's uuid as the first path segment; reads use authenticated
  downloads, never public URLs.
* **Cache** — the last snapshot is stored per user and rendered immediately on start
  (flagged as offline data until the network answers).
* **Session takeover** — after each load the `sessions` row is compared with the local
  device id; a mismatch signs the user out with an explanation, like `kickedOut()`.

## Chat

Same channels as the web client, built with the same key format: `all` (class), `g:<id>`
(group), `d:<uuid>:<uuid>` (DM, the two ids sorted so both sides agree). A message row is
never created by the client — `send_message` / `send_reply` / `send_file` / `send_sticker`
do it, so rate limits (`30/min` messages, `10/min` files, `60/min` reactions) and every
permission check stay server-side.

* **Refresh** — while a thread is open it is polled every 2.5 s (`messagesAfter` for new
  rows, plus a merge of the newest page so edits and soft deletes show up). This is the
  interim transport until the realtime `room` channel lands; the rest of the app refreshes
  on demand instead.
* **Unread** — group and DM channels use `message_reads` (server truth). The class channel
  has no receipt row by design, so its last-seen id is stored on the device, exactly like
  `localStorage['seen:'+uid]` in the web app.
* **Receipts** — own bubbles show one tick, or two when every other member's `last_read_id`
  has passed the message. `mark_read` is only sent for channels that support it.
* **Attachments** — images are picked through the system picker, capped at 25 MB, uploaded
  to `chat-files` and downloaded again with the user's token. Stickers live in the
  `stickers` bucket and are sent with `send_sticker` (`file_type='sticker'`,
  `file_path='s/…'`). Files open through a `FileProvider` from the cache directory.
* **Mentions** — plain text, exactly as on the web; the server trigger notifies the class.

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

## Translation

Azerbaijani is the default language; English is the fallback for keys the dictionary does
not know. `i18n/Strings.kt` is **generated**, never edited by hand:

```bash
node android-native/tools/gen-strings.mjs     # rebuild the dictionary
node android-native/tools/gen-strings.mjs --check
node android-native/tools/check-strings.mjs   # every t("...") literal must resolve
```

`gen-strings.mjs` merges `assets/js/shared/i18n.js` with the per-module
`Object.assign(AZ, …)` blocks in `assets/js/app/*.js`, so the app speaks exactly the
vocabulary of the website (762 keys), and it fails the build when a `{placeholder}` is
missing on either side of a translation. `check-strings.mjs` fails when a screen uses a key
the dictionary does not have — this is what keeps the English fallback from creeping back.

## Tests

* JVM unit tests: `./gradlew testDebugUnitTest` — 31 tests: ID normalisation, channel keys, message kinds, rank ladder,
  class rank/average, medals, cache round-trip, weekly gain, running totals, the
  notification kind map (every key exist in AZ, placeholders filled), dictionary behaviour.
* Dictionary checks: `node android-native/tools/check-strings.mjs` and
  `gen-strings.mjs --check` (see Translation).
* CI: `.github/workflows/android-native.yml` runs the unit tests, builds the debug APK and
  uploads it as `adiak-native-debug-apk-run<N>`. No secrets are involved.
* Manual check: install the APK on a device and sign in with a real class ID.

## Conventions

* No new server surface. If a screen needs data the web client does not already read, add
  it by reading an existing table/RPC — not by adding a migration.
* Keep user-visible strings in the i18n dictionary; default language is Azerbaijani.
* Follow the existing phases: one PR per phase, owner approval before merge.
