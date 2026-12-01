# Changelog

butun qeydolunasi deyisiklikler buradadi
format keep a changelog tipindedi

## [Unreleased] — native Android client 2.0.0

Native Kotlin + Compose client in `android-native/` (`az.adiak.teammaker.mobile`). The Capacitor app in
`android/` is untouched and both install side by side. No new tables, RPCs, policies or buckets: the client
only uses the surface the web app already calls.

### Added

- Sign-in with a bare student ID, first-login password change, single-device `claim_session`, and
  `my_access` routing for students and staff.
- Home: points, class rank, class average, podium, group card, weekly points chart.
- Groups: search, filters, capacity, members with avatars, join / leave / cancel, create group.
- Chat: class, group and direct channels, replies, reactions, edit and delete, read receipts,
  photo and file attachments, stickers, unread badges.
- Notifications: `notes_list` panel, unread badge, mark as read.
- Tools: presentation timer with presets, random picker with speaking-order export.
- Profile: wide layout, display name, profile photo from the gallery (add / change / remove),
  rank progress, points history, medals, appearance, language, sounds, password change, log out.
- Full Azerbaijani UI: all 762 dictionary keys of the web app are generated into the client.
- `android-native.yml` CI workflow: unit tests, debug APK, font and permission checks.

### Changed

- Android version 2.0.0 (versionCode 2).

### Notes

- Both OFL families ship as variable TTFs because Android cannot render the vendored WOFF2 subsets;
  licenses live in `android-native/fonts/`.
- Chat polls the open thread every 2.5 s; the `room` realtime channel is the next step.
- The launcher icon is a placeholder until the brand mark is approved.

## [Unreleased] — ADIAK 1.2 (branch `claude/loving-bell-1ydez1`, not deployed)

### Added
- Teacher creates a presentation in two steps: title, then a TXT/DOCX topic list (parsed in the browser, validated on the server).
  Students pick topics (limit per topic, 1 = exclusive, 0 = unlimited); teachers see who picked what, edit/remove topics and release picks.
- Chat read receipts ("Göndərildi" / "Görüldü", group: who has seen it), live; online dots, "last seen" with idle/hidden detection.
- Admin: create empty groups, add students later, supervising teacher per group (can follow the group chat).
- "Günü bitir" archives the day's finished presentations (teams, files, finals, order, topics) together with the chats; teachers can end the day for their class.
- Push texts for the new events (topic list, topic released, supervising teacher).

### Changed
- Speaking order and final presentation take effect without teacher approval (staff can still return/reopen).
- Password change requires the current password, checked on the server (`change_my_password`), feedback #13.
- An admin who is also a student is a normal member of their group (system role and group role are separate).
- Notifications are never sent to the user who triggered the event; no double push for mentions.

### Fixed
- Feedback #11: uploaded presentation files were stored correctly but hidden in two places: Teacher Studio only listed the
  chosen final, and a student who changed team lost sight of their own uploads. Both now show the files.

### Database (7 additive migrations, not applied to production)
`20261117100000_pres_auto_accept` … `20261117100600_push_rules`; rollback `supabase/rollback/v12_restore.sql`.

## [1.1.0] - 2026-11-06

stabillik ve gorunum duzelisleri,server terefi deyisiklik yoxdu

### Added

- svg ikonlari ve favicon
- lokal snapshot'dan suretli yuklenme (data arxaplanda sinxronizasiya olur)
- saniyede 1 mesaj atma istek limiti (istifadeci terefinde)
- medallar ucun profile'da ve home'da tablar
- telefon ve mobil ucun responsiv dizayn
- offlayn admin paneli (deyisiklik etmek ucun internet helede lazimdir)

### Changed

- dizay,rengler,ui ikonlari
- daha tutarli kenar yuvarlaqlasdirmasi ve daha yumsag kolgeler
- her defe yerine yalniz deyisikliklerde supabase sorgulari
- yalniz gorunende yuklenen cat sekilleri
- mobilde admin cedvelleri ve filtrler

### Fixed

- profili acanda artiq animasiyalar tekrarlanmir
- xos gelmisiniz/medallar arasi titreme
- baglanti problemlerinde aydin xeta idareetmesi ve yeniden cehd
- daha tehlukesiz mesaj silme/reaksiya ve admin kopyala/eksport hadiseleri
- canli sessiya yoxlanisi ve yeniden qosulma

### Removed

- home sehifesindeki suretli kecidler
- sag altda duran "yaradanlar" penceresi
- istifade olunmayan asset'ler ve cache-busting parametrleri

### Security

- admin parol kopyalama ve stiker yollari ucun tehlukesiz escaping

### Notes

- Supabase sxemi, RLS prinsipleri ve RPC funksiyalari deyisilmedi
- cat rate-limit'i istifadeci terefindedi
- lokal snapshot her istifadecide ayridir ve hesabdan cixisda silinir
- easter egg:lider taci ikonunun adi "yusf.svg"-dir
- elave qeyd:ui ikonlari hazirlamaq ucun "muse spark 1.3" modelinden,kod tamamlama ucun "deepseek v4.1 flash" modeli istifade olunub
