-- ADIAK 1.3 rollback (non-destructive) for migration 20261125113010_v13_social_topics.
-- Restores the 4 functions v13 replaced (send_feedback, admin_set_setting from the production baseline 20261031205544
-- plus later migrations; pres_topic_pick, pres_topic_limit from 20261117100400), removes the v13 triggers and revokes
-- the v13 RPCs from clients. Tables user_blocks, user_privacy, pres_topic_log and their data stay; nothing is deleted.
-- Settings rows feedback_limit/feedback_period stay (unused by the restored functions).
-- Written 2026-12-02 because the v13 header referenced this file but it was never committed.
-- Run as one transaction, only with the owner's approval: psql -1 -f supabase/rollback/v13_restore.sql
drop trigger if exists v13_dm_guard on public.messages;
drop trigger if exists v13_invite_guard on public.invites;
drop trigger if exists v13_topic_guard on public.pres_topic_picks;

CREATE OR REPLACE FUNCTION public.send_feedback(b text, fp text DEFAULT NULL::text, fn text DEFAULT NULL::text, ft text DEFAULT NULL::text)
 RETURNS bigint
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
declare p profiles; t text:=trim(b); i bigint;
begin
 select * into p from profiles where id=auth.uid(); if not found then raise exception 'Not signed in'; end if;
 if t is null or char_length(t) not between 3 and 2000 then raise exception 'Write between 3 and 2000 characters'; end if;
 if fp is not null and left(fp,length(auth.uid()::text)+1)<>auth.uid()::text||'/' then raise exception 'Invalid file'; end if;
 if (select count(*) from feedback where user_id=p.id and created_at>now()-interval '1 hour')>=5 then raise exception 'Too many feedback messages. Try again later.'; end if;
 insert into feedback(user_id,class_tag,body,file_path,file_name,file_type) values(p.id,p.class_tag,t,fp,left(fn,120),left(ft,120)) returning id into i;
 return i;
end $function$
;

CREATE OR REPLACE FUNCTION public.admin_set_setting(k text, v text)
 RETURNS void
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public'
AS $function$
begin perform _req_admin();
 if k<>'max_groups' then raise exception 'Unknown setting'; end if;
 if v !~ '^[0-9]{1,2}$' or v::int not between 1 and 12 then raise exception 'Choose 1 to 12'; end if;
 if v::int<(select count(*) from groups) then raise exception 'There are already more groups than that'; end if;
 update app_settings set value=v where key=k;
end $function$
;

create or replace function public.pres_topic_pick(tid bigint) returns void
 language plpgsql security definer set search_path = pg_catalog, public as $$
declare u uuid := public._me_ok(); t public.pres_topics; ev public.pres_events; g bigint; n int; nm text;
begin
  perform public._rate('topic_pick', 30, 60);
  select * into t from public.pres_topics where id = tid and removed_at is null for update;
  if not found then raise exception 'Topic not found'; end if;
  select * into ev from public.pres_events where id = t.event_id;
  g := public._pres_my_group(t.event_id);
  if g is null then raise exception 'You are not in a team for this presentation'; end if;
  if ev.frozen_at is not null then raise exception 'Topics are locked: the presentation is live or finished'; end if;
  if exists (select 1 from public.pres_topic_picks where event_id = t.event_id and user_id = u and topic_id = tid) then return; end if;
  if ev.topic_max > 0 then
    select count(*) into n from public.pres_topic_picks where topic_id = tid and user_id <> u;
    if n >= ev.topic_max then raise exception 'This topic is already taken'; end if;
  end if;
  select name into nm from public.profiles where id = u;
  insert into public.pres_topic_picks (event_id, user_id, topic_id, group_id, user_name) values (t.event_id, u, tid, g, nm)
  on conflict (event_id, user_id) do update set topic_id = excluded.topic_id, group_id = excluded.group_id, user_name = excluded.user_name, picked_at = now();
end $$;

create or replace function public.pres_topic_limit(e bigint, n int) returns void
 language plpgsql security definer set search_path = pg_catalog, public as $$
declare ev public.pres_events := public._pres_event_for_staff(e, true); worst int;
begin
  if n is null or n not between 0 and 50 then raise exception 'The limit must be 0 (unlimited) to 50'; end if;
  if n > 0 then
    select max(c) into worst from (select count(*) c from public.pres_topic_picks where event_id = e group by topic_id) x;
    if coalesce(worst, 0) > n then raise exception 'Some topics already have more students than that (%)', worst; end if;
  end if;
  update public.pres_events set topic_max = n, updated_at = now() where id = e;
end $$;

revoke execute on function public.block_user(uuid), public.unblock_user(uuid), public.set_privacy(boolean), public.feedback_quota()
  from authenticated;
-- grants of the restored functions are kept by CREATE OR REPLACE (authenticated + service_role as before v13)
