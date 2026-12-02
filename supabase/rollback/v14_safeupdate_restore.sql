-- Rollback for 20261202100000_safeupdate_fixes.sql. Restores the previous bodies of close_day (1.2, 20261117100500)
-- and of admin_clear_all_chats / admin_reset_all (production definitions read on 2026-12-02 with pg_get_functiondef).
-- NOTE: the restored bodies fail again under pg_safeupdate ("DELETE requires a WHERE clause") when called via the API.
-- Data is not touched; platform_audit rows written meanwhile stay (append-only).
-- Run as one transaction, only with the owner's approval: psql -1 -f supabase/rollback/v14_safeupdate_restore.sql
create or replace function public.close_day(lbl text, dissolve boolean default false, cls text default null) returns jsonb
 language plpgsql security definer set search_path = pg_catalog, public as $$
declare u uuid := public._me_ok(); d date := (now() at time zone 'Asia/Baku')::date; a bigint; ctag text := nullif(lower(trim(coalesce(cls, ''))), '');
        evs bigint[]; live int; nm int; np int; e bigint;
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
  create temp table if not exists pg_temp.close_day_msgs (id bigint primary key) on commit drop;
  delete from pg_temp.close_day_msgs;
  insert into pg_temp.close_day_msgs (id)
  select m.id from public.messages m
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
  from public.messages m join pg_temp.close_day_msgs x on x.id = m.id
  on conflict (id) do nothing;
  get diagnostics nm = row_count;
  delete from public.message_reads r where exists (select 1 from public.messages m join pg_temp.close_day_msgs x on x.id = m.id where m.channel = r.channel);
  delete from public.messages m using pg_temp.close_day_msgs x where x.id = m.id;

  if dissolve then delete from public.groups g where ctag is null or g.class_tag = ctag; end if;
  return jsonb_build_object('archive_id', a, 'day', d, 'messages', nm, 'presentations', np, 'skipped_live', live);
end $$;

CREATE OR REPLACE FUNCTION public.admin_clear_all_chats()
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$ begin perform _req_admin(); delete from messages; end $function$;

CREATE OR REPLACE FUNCTION public.admin_reset_all()
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
begin perform _req_admin();
 delete from messages; delete from archives; delete from point_events; delete from groups;
 update profiles set points=0, group_id=null;
end $function$;
