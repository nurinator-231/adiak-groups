-- ADIAK 1.3: personal blocking, "only my group" privacy, admin-controlled feedback limit, one team per topic.
-- Additive: two new tables (user_blocks, user_privacy), one history table (pres_topic_log), one trigger on messages,
-- one trigger on invites, one trigger on pres_topic_picks, new RPCs, and 4 replaced functions
-- (send_feedback, admin_set_setting, pres_topic_pick, pres_topic_limit). Existing data is not changed.
-- Rollback: supabase/rollback/v13_restore.sql (restores the 4 functions, drops triggers, revokes new RPCs, keeps data).
do $$ begin
  if to_regclass('public.user_blocks') is not null then raise exception 'pre-flight: v13 already applied'; end if;
  if to_regclass('public.pres_topic_picks') is null then raise exception 'pre-flight: v12 (pres_topics) missing'; end if;
  if to_regprocedure('public._paudit(text,text,jsonb,jsonb,text)') is null then raise exception 'pre-flight: _paudit missing'; end if;
end $$;

-- ===== 1. Blocking =====
create table public.user_blocks (
  blocker uuid not null references public.profiles (id) on delete cascade,
  blocked uuid not null references public.profiles (id) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (blocker, blocked),
  check (blocker <> blocked)
);
create index user_blocks_blocked on public.user_blocks (blocked);
alter table public.user_blocks enable row level security;
-- a user sees only the people they blocked (never who blocked them)
create policy r on public.user_blocks for select to authenticated using (blocker = auth.uid());
revoke all on public.user_blocks from public, anon, authenticated;
grant select on public.user_blocks to authenticated;

-- staff/admin of the target's class: moderation and teaching are never blocked
create or replace function public._v13_staff_over(o uuid, v uuid) returns boolean
 language sql stable security definer set search_path = pg_catalog, public as $$
  select public._perm(v, 'admin') or exists (
    select 1 from public.class_staff s join public.profiles p on p.id = o
     where s.user_id = v and (s.class_tag = p.class_tag or exists (select 1 from public.class_staff s2 where s2.user_id = o and s2.class_tag = s.class_tag))) $$;

create or replace function public._blocked_pair(a uuid, b uuid) returns boolean
 language sql stable security definer set search_path = pg_catalog, public as $$
  select exists (select 1 from public.user_blocks where (blocker = a and blocked = b) or (blocker = b and blocked = a)) $$;

-- ===== 2. Privacy: visible only to my group =====
create table public.user_privacy (
  user_id uuid primary key references public.profiles (id) on delete cascade,
  group_only boolean not null default false,
  updated_at timestamptz not null default now()
);
alter table public.user_privacy enable row level security;
-- the flag itself is not secret (the app needs it to hide details); everything else stays in profiles' own rules
create policy r on public.user_privacy for select to authenticated using (true);
revoke all on public.user_privacy from public, anon, authenticated;
grant select on public.user_privacy to authenticated;

-- may viewer v reach user o directly (start a DM, invite)? false when o is group-only and v is outside o's group
create or replace function public._v13_reach(o uuid, v uuid) returns boolean
 language sql stable security definer set search_path = pg_catalog, public as $$
  select o = v or public._v13_staff_over(o, v)
    or not coalesce((select group_only from public.user_privacy where user_id = o), false)
    or exists (select 1 from public.profiles po, public.profiles pv where po.id = o and pv.id = v and po.group_id is not null and po.group_id = pv.group_id) $$;

-- DMs: one trigger covers send_message, send_reply, send_file and send_sticker. Old messages stay readable.
create or replace function public._tg_v13_dm_guard() returns trigger
 language plpgsql security definer set search_path = pg_catalog, public as $$
declare a uuid; b uuid; other uuid;
begin
  if new.channel not like 'd:%' or new.sender is null then return new; end if;
  a := split_part(new.channel, ':', 2)::uuid; b := split_part(new.channel, ':', 3)::uuid;
  other := case when a = new.sender then b else a end;
  if public._v13_staff_over(other, new.sender) then return new; end if;
  if public._blocked_pair(new.sender, other) then raise exception 'You cannot message this person' using errcode = 'P0403'; end if;
  -- group-only users can be messaged by outsiders only in a conversation they started themselves
  if not public._v13_reach(other, new.sender)
     and not exists (select 1 from public.messages m where m.channel = new.channel and m.sender = other) then
    raise exception 'This person only accepts messages from their group' using errcode = 'P0403';
  end if;
  return new;
end $$;
create trigger v13_dm_guard before insert on public.messages for each row execute function public._tg_v13_dm_guard();

-- group invitations follow the same rules (send_invite is not replaced)
create or replace function public._tg_v13_invite_guard() returns trigger
 language plpgsql security definer set search_path = pg_catalog, public as $$
declare by_ uuid := coalesce(new.invited_by, auth.uid());
begin
  if by_ is null or public._v13_staff_over(new.user_id, by_) then return new; end if;
  if public._blocked_pair(by_, new.user_id) then raise exception 'You cannot invite this person' using errcode = 'P0403'; end if;
  return new;
end $$;
create trigger v13_invite_guard before insert on public.invites for each row execute function public._tg_v13_invite_guard();

create or replace function public.block_user(u uuid) returns void
 language plpgsql security definer set search_path = pg_catalog, public as $$
declare me uuid := public._me_ok();
begin
  perform public._rate('block', 20, 60);
  if u is null or u = me then raise exception 'You cannot block yourself'; end if;
  if not exists (select 1 from public.profiles where id = u) then raise exception 'User not found'; end if;
  if public._v13_staff_over(me, u) then raise exception 'You cannot block your teacher or an admin'; end if;
  insert into public.user_blocks (blocker, blocked) values (me, u) on conflict do nothing;
  -- pending invites between the two are withdrawn
  delete from public.invites where (user_id = me and invited_by = u) or (user_id = u and invited_by = me);
end $$;

create or replace function public.unblock_user(u uuid) returns void
 language plpgsql security definer set search_path = pg_catalog, public as $$
declare me uuid := public._me_ok();
begin
  delete from public.user_blocks where blocker = me and blocked = u;
end $$;

create or replace function public.set_privacy(group_only boolean) returns void
 language plpgsql security definer set search_path = pg_catalog, public as $$
declare me uuid := public._me_ok();
begin
  perform public._rate('privacy', 20, 60);
  insert into public.user_privacy (user_id, group_only, updated_at) values (me, coalesce(group_only, false), now())
  on conflict (user_id) do update set group_only = excluded.group_only, updated_at = now();
end $$;

-- ===== 3. Feedback limit (admin setting) =====
-- feedback_limit: 0 = unlimited (default), N = at most N per feedback_period (hour/day/week/month).
insert into public.app_settings (key, value) values ('feedback_limit', '0'), ('feedback_period', 'day') on conflict (key) do nothing;

create or replace function public._v13_fb_since(per text) returns timestamptz
 language sql stable set search_path = pg_catalog as $$
  select now() - case per when 'hour' then interval '1 hour' when 'week' then interval '7 days' when 'month' then interval '30 days' else interval '1 day' end $$;

create or replace function public.feedback_quota() returns jsonb
 language plpgsql stable security definer set search_path = pg_catalog, public as $$
declare me uuid := public._me_ok(); lim int; per text;
begin
  select coalesce(nullif(value, '')::int, 0) into lim from public.app_settings where key = 'feedback_limit';
  select coalesce(value, 'day') into per from public.app_settings where key = 'feedback_period';
  lim := coalesce(lim, 0); per := coalesce(per, 'day');
  return jsonb_build_object('limit', lim, 'period', per,
    'used', (select count(*) from public.feedback where user_id = me and created_at > public._v13_fb_since(per)));
end $$;

create or replace function public.send_feedback(b text, fp text default null, fn text default null, ft text default null) returns bigint
 language plpgsql security definer set search_path = pg_catalog, public as $$
declare p public.profiles; t text := trim(b); i bigint; q jsonb;
begin
 select * into p from public.profiles where id = auth.uid(); if not found then raise exception 'Not signed in'; end if;
 if t is null or char_length(t) not between 3 and 2000 then raise exception 'Write between 3 and 2000 characters'; end if;
 if fp is not null and left(fp, length(auth.uid()::text) + 1) <> auth.uid()::text || '/' then raise exception 'Invalid file'; end if;
 perform public._rate('feedback', 3, 60);   -- burst guard against accidental double sends only
 q := public.feedback_quota();
 if (q->>'limit')::int > 0 and (q->>'used')::int >= (q->>'limit')::int then
   raise exception 'Feedback limit reached (% per %). Try again later.', q->>'limit', q->>'period';
 end if;
 insert into public.feedback (user_id, class_tag, body, file_path, file_name, file_type) values (p.id, p.class_tag, t, fp, left(fn, 120), left(ft, 120)) returning id into i;
 return i;
end $$;

create or replace function public.admin_set_setting(k text, v text) returns void
 language plpgsql security definer set search_path = pg_catalog, public as $$
declare old text;
begin perform public._req_admin();
 select value into old from public.app_settings where key = k;
 if k = 'max_groups' then
   if v !~ '^[0-9]{1,2}$' or v::int not between 1 and 12 then raise exception 'Choose 1 to 12'; end if;
   if v::int < (select count(*) from public.groups) then raise exception 'There are already more groups than that'; end if;
 elsif k = 'feedback_limit' then
   if v !~ '^[0-9]{1,3}$' or v::int > 999 then raise exception 'Choose 0 (unlimited) to 999'; end if;
   v := v::int::text;
 elsif k = 'feedback_period' then
   if v not in ('hour', 'day', 'week', 'month') then raise exception 'Choose hour, day, week or month'; end if;
 else raise exception 'Unknown setting'; end if;
 insert into public.app_settings (key, value) values (k, v) on conflict (key) do update set value = excluded.value;
 if k <> 'max_groups' then perform public._paudit('setting.' || k, k, to_jsonb(old), to_jsonb(v)); end if;
end $$;

-- ===== 4. One team per topic =====
-- topic_max now counts TEAMS per topic (1 = exclusive, the default). A team holds one topic: when a member picks another
-- topic, the team's previous picks move with it. Every change is kept in pres_topic_log.
create table public.pres_topic_log (
  id bigint generated always as identity primary key,
  event_id bigint not null, topic_id bigint, group_id bigint, user_id uuid, actor uuid,
  action text not null, at timestamptz not null default now()
);
create index pres_topic_log_event on public.pres_topic_log (event_id, at);
alter table public.pres_topic_log enable row level security;
create policy r on public.pres_topic_log for select to authenticated using (public._pres_class(event_id));
revoke all on public.pres_topic_log from public, anon, authenticated;
grant select on public.pres_topic_log to authenticated;

-- database-level rule (independent of the RPC): a topic never holds more teams than topic_max
create or replace function public._tg_v13_topic_guard() returns trigger
 language plpgsql security definer set search_path = pg_catalog, public as $$
declare mx int; n int;
begin
  if tg_op = 'DELETE' then
    insert into public.pres_topic_log (event_id, topic_id, group_id, user_id, actor, action) values (old.event_id, old.topic_id, old.group_id, old.user_id, auth.uid(), 'release');
    return old;
  end if;
  perform 1 from public.pres_topics where id = new.topic_id for update;   -- serialises concurrent picks of one topic
  select topic_max into mx from public.pres_events where id = new.event_id;
  if coalesce(mx, 1) > 0 then
    select count(distinct coalesce(group_id::text, user_id::text)) into n from public.pres_topic_picks
     where topic_id = new.topic_id and user_id <> new.user_id and coalesce(group_id::text, user_id::text) <> coalesce(new.group_id::text, new.user_id::text);
    if n >= coalesce(mx, 1) then raise exception 'This topic is already taken'; end if;
  end if;
  if tg_op = 'INSERT' or old.topic_id is distinct from new.topic_id then
    insert into public.pres_topic_log (event_id, topic_id, group_id, user_id, actor, action) values (new.event_id, new.topic_id, new.group_id, new.user_id, auth.uid(), 'pick');
  end if;
  return new;
end $$;
create trigger v13_topic_guard before insert or update or delete on public.pres_topic_picks for each row execute function public._tg_v13_topic_guard();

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
  if ev.topic_max > 0 then
    select count(distinct group_id) into n from public.pres_topic_picks where topic_id = tid and group_id is distinct from g;
    if n >= ev.topic_max then raise exception 'This topic is already taken'; end if;
  end if;
  -- the team moves to the new topic together
  delete from public.pres_topic_picks where event_id = t.event_id and group_id = g and topic_id <> tid and user_id <> u;
  if exists (select 1 from public.pres_topic_picks where event_id = t.event_id and user_id = u and topic_id = tid) then return; end if;
  select name into nm from public.profiles where id = u;
  insert into public.pres_topic_picks (event_id, user_id, topic_id, group_id, user_name) values (t.event_id, u, tid, g, nm)
  on conflict (event_id, user_id) do update set topic_id = excluded.topic_id, group_id = excluded.group_id, user_name = excluded.user_name, picked_at = now();
end $$;

create or replace function public.pres_topic_limit(e bigint, n integer) returns void
 language plpgsql security definer set search_path = pg_catalog, public as $$
declare ev public.pres_events := public._pres_event_for_staff(e, true); worst int;
begin
  if n is null or n not between 0 and 50 then raise exception 'The limit must be 0 (unlimited) to 50'; end if;
  if n > 0 then
    select max(c) into worst from (select count(distinct coalesce(group_id::text, user_id::text)) c from public.pres_topic_picks where event_id = e group by topic_id) x;
    if coalesce(worst, 0) > n then raise exception 'Some topics already have more teams than that (%)', worst; end if;
  end if;
  update public.pres_events set topic_max = n, updated_at = now() where id = e;
end $$;

-- ===== grants (class A: signed-in users; class D: internal) =====
revoke all on function public._v13_staff_over(uuid, uuid), public._blocked_pair(uuid, uuid), public._v13_reach(uuid, uuid),
  public._tg_v13_dm_guard(), public._tg_v13_invite_guard(), public._tg_v13_topic_guard(), public._v13_fb_since(text),
  public.block_user(uuid), public.unblock_user(uuid), public.set_privacy(boolean), public.feedback_quota(),
  public.send_feedback(text, text, text, text), public.admin_set_setting(text, text),
  public.pres_topic_pick(bigint), public.pres_topic_limit(bigint, integer)
  from public, anon, authenticated, service_role;
grant execute on function public.block_user(uuid), public.unblock_user(uuid), public.set_privacy(boolean), public.feedback_quota(),
  public.send_feedback(text, text, text, text), public.admin_set_setting(text, text),
  public.pres_topic_pick(bigint), public.pres_topic_limit(bigint, integer) to authenticated;
grant execute on function public.send_feedback(text, text, text, text), public.admin_set_setting(text, text) to service_role;   -- as before
