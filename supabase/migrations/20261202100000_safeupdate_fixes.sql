-- ADIAK 1.4 — "DELETE requires a WHERE clause" fix (root cause: pg_safeupdate).
-- Production preloads pg_safeupdate for every PostgREST session (authenticator.session_preload_libraries =
-- 'supautils, safeupdate'). It rejects any DELETE/UPDATE without a WHERE clause, also inside SECURITY DEFINER
-- RPC bodies. Three live RPCs had one and therefore always failed when called from the apps:
--   close_day           cleared its temp table with "delete from pg_temp.close_day_msgs"  (seen in prod logs 2026-12-02)
--   admin_clear_all_chats  "delete from messages"
--   admin_reset_all     4 unqualified DELETEs + 1 unqualified UPDATE (and an FK error on archives since 1.2)
-- Fix: every statement states the rows it changes; no guard is disabled and no "WHERE true" is used.
-- Signatures, return types, grants and authorization checks are unchanged; the two admin wipes now also write
-- platform_audit and use search_path = pg_catalog, public. Existing data is not changed by this migration.
-- Rollback: supabase/rollback/v14_safeupdate_restore.sql (restores the 3 previous bodies).
do $$ begin
  if to_regprocedure('public.close_day(text,boolean,text)') is null then raise exception 'pre-flight: close_day missing (v12)'; end if;
  if to_regprocedure('public.admin_reset_all()') is null or to_regprocedure('public.admin_clear_all_chats()') is null then
    raise exception 'pre-flight: admin_reset_all / admin_clear_all_chats missing'; end if;
  if to_regprocedure('public._paudit(text,text,jsonb,jsonb,text)') is null then raise exception 'pre-flight: _paudit missing'; end if;
  if position('pg_temp.close_day_msgs' in (select prosrc from pg_proc where oid = 'public.close_day(text,boolean,text)'::regprocedure)) = 0 then
    raise exception 'pre-flight: close_day is not the 1.2 version this migration replaces (already applied?)'; end if;
end $$;

-- ===== 1. close_day: array of message ids instead of a temp table =====
create or replace function public.close_day(lbl text, dissolve boolean default false, cls text default null) returns jsonb
 language plpgsql security definer set search_path = pg_catalog, public as $$
declare u uuid := public._me_ok(); d date := (now() at time zone 'Asia/Baku')::date; a bigint; ctag text := nullif(lower(trim(coalesce(cls, ''))), '');
        evs bigint[]; mids bigint[]; live int; nm int; np int; e bigint;
begin
  if ctag is null then perform public._req_admin();
  else
    if not exists (select 1 from public.classes c where c.tag = ctag) then raise exception 'Class not found'; end if;
    if not public._is_teacher_of(ctag) then raise exception 'You do not have permission for this action'; end if;
  end if;
  -- serialise concurrent closes of the same scope
  perform pg_advisory_xact_lock(hashtext('adiak.close_day:' || coalesce(ctag, '*')));
  select id into a from public.archives where day = d and coalesce(class_tag, '*') = coalesce(ctag, '*');
  if a is null then
    insert into public.archives (label, created_by, day, class_tag)
    values (left(coalesce(nullif(trim(lbl), ''), 'Archive ' || to_char(d, 'YYYY-MM-DD') || coalesce(' · ' || ctag, '')), 120), u, d, ctag) returning id into a;
  end if;

  -- presentations of the day
  select array_agg(ev.id order by ev.id) into evs from public.pres_events ev
   where ev.archived_at is null and ev.status not in ('draft','live') and (ctag is null or ev.class_tag = ctag)
     and (ev.status = 'done' or (ev.starts_at is not null and (ev.starts_at at time zone 'Asia/Baku')::date <= d));
  select count(*) into live from public.pres_events ev where ev.archived_at is null and ev.status = 'live' and (ctag is null or ev.class_tag = ctag);
  foreach e in array coalesce(evs, '{}') loop
    perform public._pres_freeze(e);
    update public.pres_events set status = 'done', updated_at = now() where id = e and status <> 'done';
    insert into public.archived_presentations (archive_id, event_id, class_tag, title, day, snapshot, archived_by)
    select a, ev.id, ev.class_tag, ev.title, d, public._pres_snapshot(ev.id), u from public.pres_events ev where ev.id = e
    on conflict (event_id) do nothing;
    update public.pres_events set archived_at = now(), archive_id = a where id = e;
  end loop;
  np := coalesce(array_length(evs, 1), 0);

  -- chats in scope (+ team chats of the presentations archived now)
  -- message ids collected once (was a temp table cleared with an unqualified DELETE, which pg_safeupdate rejects)
  select coalesce(array_agg(m.id), '{}') into mids from public.messages m
   where (m.channel !~ '^p:' and (ctag is null
           or (m.channel = 'all' and m.class_tag = ctag)
           or (m.channel ~ '^g:[0-9]+$' and exists (select 1 from public.groups g where g.id = split_part(m.channel, ':', 2)::bigint and g.class_tag = ctag))
           or (m.channel ~ '^d:' and (select count(*) from public.profiles p where p.class_tag = ctag
                 and p.id::text in (split_part(m.channel, ':', 2), split_part(m.channel, ':', 3))) = 2)))
      or (m.channel ~ '^p:[0-9]{1,12}:[0-9]{1,12}$' and split_part(m.channel, ':', 2)::bigint = any (coalesce(evs, '{}')));
  insert into public.archived_messages (id, archive_id, channel, channel_label, sender, body, file_path, file_name, file_type, file_size, created_at, participants)
  select m.id, a, m.channel,
    case when m.channel = 'all' then 'Everyone'
         when m.channel like 'g:%' then coalesce((select name from public.groups where id = split_part(m.channel, ':', 2)::bigint), 'Group')
         when m.channel like 'p:%' then coalesce((select ev.title || ' · ' || t.group_name from public.pres_events ev join public.pres_event_teams t on t.event_id = ev.id
                    where ev.id = split_part(m.channel, ':', 2)::bigint and t.group_id = split_part(m.channel, ':', 3)::bigint), 'Presentation team')
         else coalesce((select string_agg(name, ' & ' order by name) from public.profiles
                    where id::text in (split_part(m.channel, ':', 2), split_part(m.channel, ':', 3))), 'Chat') end,
    m.sender, m.body, m.file_path, m.file_name, m.file_type, m.file_size, m.created_at,
    case when m.channel = 'all' then null
         when m.channel like 'g:%' then coalesce((select array_agg(p.id) from public.profiles p where p.group_id = split_part(m.channel, ':', 2)::bigint), '{}')
         when m.channel like 'p:%' then coalesce((select array_agg(distinct r.user_id) from public.pres_roster r
                    where r.event_id = split_part(m.channel, ':', 2)::bigint and r.group_id = split_part(m.channel, ':', 3)::bigint), '{}')
         else array[split_part(m.channel, ':', 2)::uuid, split_part(m.channel, ':', 3)::uuid] end
  from public.messages m where m.id = any (mids)
  on conflict (id) do nothing;
  get diagnostics nm = row_count;
  delete from public.message_reads r where r.channel in (select distinct m.channel from public.messages m where m.id = any (mids));
  delete from public.messages m where m.id = any (mids);

  if dissolve then delete from public.groups g where ctag is null or g.class_tag = ctag; end if;
  return jsonb_build_object('archive_id', a, 'day', d, 'messages', nm, 'presentations', np, 'skipped_live', live);
end $$;

-- ===== 2. admin_clear_all_chats: every message sent up to this request =====
create or replace function public.admin_clear_all_chats() returns void
 language plpgsql security definer set search_path = pg_catalog, public as $$
declare cut timestamptz := now(); n bigint;
begin
  perform public._req_admin();
  delete from public.messages where created_at <= cut;
  get diagnostics n = row_count;
  perform public._paudit('chats.clear_all', null, null, jsonb_build_object('messages', n, 'until', cut));
end $$;

-- ===== 3. admin_reset_all: everything that existed when the admin confirmed =====
create or replace function public.admin_reset_all() returns void
 language plpgsql security definer set search_path = pg_catalog, public as $$
declare cut timestamptz := now(); gmax bigint; nm bigint; na bigint; np bigint; ng bigint; nu bigint;
begin
  perform public._req_admin();
  lock table public.groups in share row exclusive mode;   -- no group is created while the reset runs
  select max(id) into gmax from public.groups;
  delete from public.messages where created_at <= cut;                  get diagnostics nm = row_count;
  update public.pres_events set archive_id = null where archive_id is not null;   -- keeps archived_at; FK has no ON DELETE
  delete from public.archives where created_at <= cut;                  get diagnostics na = row_count;
  delete from public.point_events where created_at <= cut;              get diagnostics np = row_count;
  delete from public.groups where id <= gmax;                           get diagnostics ng = row_count;
  update public.profiles set points = 0, group_id = null where points <> 0 or group_id is not null;
  get diagnostics nu = row_count;
  perform public._paudit('platform.reset_all', null, null,
    jsonb_build_object('messages', nm, 'archives', na, 'point_events', np, 'groups', ng, 'profiles_reset', nu, 'until', cut));
end $$;

-- grants unchanged (create or replace keeps them); restated for a fresh database
revoke all on function public.admin_clear_all_chats(), public.admin_reset_all() from public, anon;
grant execute on function public.admin_clear_all_chats(), public.admin_reset_all() to authenticated, service_role;
