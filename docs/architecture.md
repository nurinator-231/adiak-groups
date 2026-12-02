# ADIAK — application architecture (authoritative)

One backend (Supabase project `epenklutnevjvgpsjehp`), one source of truth (its tables + RPCs), several clients.
No client writes tables directly: every write is an RPC (or a Storage upload checked by bucket policies), so the
same rules apply whichever client calls.

| Application | Code | Users | Entry point |
|---|---|---|---|
| **Student app** (web / PWA "ADIAK") | `index.html`, `assets/js/app/` | students; teachers and class reps use the same app inside their class (presentation studio, live mode, topics) | `/` |
| **Admin app** (web / PWA "ADIAK Admin") | `admin/index.html`, `assets/js/admin/` | owner, admins, staff with panel permissions | `/admin/` (own manifest, scope `/admin/`) |
| **Android shell** (Capacitor, `android/`, `az.adiak.teammaker`) | wraps both web apps offline | everyone | launcher icon → student app; staff open `admin/index.html` from Settings |
| **Native student app** (Kotlin/Compose, `android-native/`, `az.adiak.teammaker.mobile`) | student screens only; staff get the class picker | students (+ staff as viewers) | launcher icon |

## Admin separation

- The admin app is a separate application: its own page, login screen (`loginView`/`doLogin` in `admin.js`),
  navigation ("Ledger" spine), modules (`XADM`/`TABS`), manifest and install identity. It can be opened and installed
  directly at `/admin/` without visiting the student app.
- The student app has **no admin item in any navigation** (sidebar, phone drawer, command palette). Staff accounts
  (`can("panel")`) see one launcher on the Settings page and on the staff class picker; students never do
  (`tests/smoke.mjs` asserts both). The native app has no admin screens at all.
- Hiding is not the security boundary. Every privileged RPC checks the caller server-side
  (`_req_admin()`, `_perm(uid, …)`, `_is_teacher_of(class)`, `platform_owner`), tables use RLS, and SECURITY DEFINER
  functions are revoked from `public/anon` and granted per class (A–D). See `docs/1.0/decisions.md`.
- Android: the Capacitor shell keeps shipping `admin/` (verified Back navigation, PR #6). A separate launcher icon
  for "ADIAK Admin" (activity alias opening `admin/index.html`) is a possible next step; it needs an APK build and a
  device test, so it is not part of this change.

## Roles (server-side)

| Role | Source | Can |
|---|---|---|
| Owner | `platform_owner` | everything + owner transfer |
| Admin | `_is_admin()` (`profiles.is_admin` / `admin` perm) | admin app, all classes |
| Teacher | `class_staff.role = 'teacher'` | own classes: presentations, scores, close day, archives |
| Class rep (starosta) | `class_staff.role = 'starosta'` | delegated perms, never `passwords`/`presentations` |
| Student | `role = 'student'` | own data, group, chats in scope |

## Session rule

All clients sign in with `<id>@classroom.app` + password and call `claim_session`; another device's claim signs the
previous one out (`kickedOut()` on the web, the same RPC in the native client). Passwords change through
`change_my_password(cur, pw)` (rate-limited).

## Database operations

Migrations, the pg_safeupdate guard and the "DELETE requires a WHERE clause" fix: `docs/ops/migrations.md`.
