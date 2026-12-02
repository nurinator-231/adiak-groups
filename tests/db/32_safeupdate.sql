-- ADIAK 1.4: "DELETE requires a WHERE clause". run.sh loads the pg_safeupdate stand-in (tests/db/safeupdate) into this
-- session, exactly like production's PostgREST role. These checks fail if it is not active or if an RPC regresses.
-- 1. the guard itself is active here (otherwise every other check in this file proves nothing)
select test.throws($q$delete from public.messages$q$, 'DELETE requires a WHERE clause', 'guard active: unqualified DELETE rejected');
select test.throws($q$update public.profiles set points = 0$q$, 'UPDATE requires a WHERE clause', 'guard active: unqualified UPDATE rejected');
select test.throws($q$with x as (delete from public.messages returning id) select count(*) from x$q$, 'DELETE requires a WHERE clause', 'guard active: DELETE in a CTE rejected');
select test.lives($q$delete from public.messages where id = -1$q$, 'targeted DELETE allowed');
select test.lives($q$update public.profiles set points = points where id = '00000000-0000-0000-0000-000000000000'$q$, 'targeted UPDATE allowed');
select test.lives($q$insert into public.app_settings (key, value) values ('max_groups', '6') on conflict (key) do update set value = excluded.value$q$, 'ON CONFLICT DO UPDATE is not affected');

-- 2. close_day (the production failure of 2026-12-02) works through the guard, twice in one transaction
select test.as(test.id('s1'));
select public.send_message('g:1', 'before close');
select test.as(test.id('admin'));
select test.lives($q$select public.close_day('safeupdate', false, null)$q$, 'close_day runs under safeupdate');
select test.lives($q$select public.close_day('safeupdate again', false, null)$q$, 'close_day twice in one transaction (old temp-table path)');
select test.as_db();
select test.eq((select count(*)::int from public.messages where body = 'before close'), 0, 'close_day archived and cleared the chat');
select test.eq((select count(*)::int from public.archived_messages where body = 'before close'), 1, 'message archived exactly once');

-- 3. admin_clear_all_chats: admin only, every message up to the call, audited
select test.as(test.id('s1'));
select public.send_message('g:1', 'to be cleared');
select test.throws($q$select public.admin_clear_all_chats()$q$, 'admin|permission', 'student cannot clear all chats');
select test.as(test.id('admin'));
select test.lives($q$select public.admin_clear_all_chats()$q$, 'admin clears all chats under safeupdate');
select test.as_db();
select test.eq((select count(*)::int from public.messages), 0, 'every message removed');
select test.ok(exists (select 1 from public.platform_audit where action = 'chats.clear_all' and actor = test.id('admin') and (after->>'messages')::int >= 1), 'clear-all written to platform_audit');

-- 4. admin_reset_all: works with an archived presentation present (FK pres_events.archive_id had no ON DELETE)
select test.mk_event() as e \gset
select test.as(test.id('tpres'));
select public.pres_draw(:e, 0); select public.live_start(:e, 0); select public.live_end(:e, 1);
select test.as(test.id('admin'));
select public.close_day('with presentation', false, null);
select public.add_points(test.id('s1'), 5);
select test.as_db();
select test.ok((select archive_id is not null from public.pres_events where id = :e), 'precondition: event linked to an archive');
select test.as(test.id('s1'));
select test.throws($q$select public.admin_reset_all()$q$, 'admin|permission', 'student cannot reset');
select test.as(test.id('admin'));
select test.lives($q$select public.admin_reset_all()$q$, 'admin reset runs under safeupdate with archived presentations');
select test.as_db();
select test.eq((select count(*)::int from public.groups), 0, 'groups removed');
select test.eq((select count(*)::int from public.archives), 0, 'archives removed');
select test.eq((select count(*)::int from public.profiles where points <> 0 or group_id is not null), 0, 'points and memberships reset');
select test.ok((select archived_at is not null and archive_id is null from public.pres_events where id = :e), 'archived event stays archived, detached from the deleted archive');
select test.ok(exists (select 1 from public.platform_audit where action = 'platform.reset_all' and (after ? 'groups')), 'reset written to platform_audit with counts');
