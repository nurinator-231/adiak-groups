// Regression tests for the "DELETE requires a WHERE clause" fix: scripts/sqlsafe.mjs (static checker) and
// scripts/db-migrate.mjs (runner). Run: node --test tests/sqlsafe.test.mjs
// The runner tests need a LOCAL Postgres: LOCAL_PG_URL=postgresql://postgres@127.0.0.1:54329 (skipped without it).
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtempSync, writeFileSync, mkdirSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { spawnSync } from 'node:child_process';
import { analyze, findDml, tokenize } from '../scripts/sqlsafe.mjs';
import { check, apply } from '../scripts/db-migrate.mjs';

const rules = (sql) => analyze(sql).filter((f) => f.level === 'error').map((f) => f.rule);
const fn = (body) => `create or replace function public.f() returns void language plpgsql security definer set search_path = pg_catalog, public as $$\nbegin\n${body}\nend $$;`;

test('safe DDL passes', () => {
  assert.deepEqual(rules(`create table public.t (id bigint primary key, g bigint references public.g(id) on delete cascade on update cascade);
    create index t_g on public.t (g); alter table public.t add column x text; create policy r on public.t for update to authenticated using (true);
    grant select, update, delete on public.t to authenticated; revoke delete on public.t from anon;
    create trigger tg before update or delete on public.t for each row execute function public.tg();
    create trigger tg2 after update of x on public.t for each row execute function public.tg();`), []);
});

test('targeted DELETE / UPDATE pass, at top level and in function bodies', () => {
  assert.deepEqual(rules(`delete from public.t where id = 1; update public.t set x = 'a' where id = 2;`), []);
  assert.deepEqual(rules(fn(`delete from public.t where id = me; update public.t t set x = 'a' from public.u where u.id = t.id;
    delete from public.t using public.u where u.id = t.id; update only public.t set x = null where current of c;`)), []);
});

test('unrestricted DELETE / UPDATE are rejected', () => {
  assert.deepEqual(rules(`delete from public.t;`), ['unqualified-dml']);
  assert.deepEqual(rules(`update public.t set x = 1;`), ['unqualified-dml']);
  assert.deepEqual(rules(`UPDATE "Weird Table" AS w SET x = 1;`), ['unqualified-dml']);
  assert.deepEqual(rules(fn('delete from pg_temp.close_day_msgs;')), ['unqualified-dml-runtime']);
  assert.deepEqual(rules(fn('update profiles set points=0, group_id=null;')), ['unqualified-dml-runtime']);
});

test('a WHERE in a subquery does not qualify the outer statement', () => {
  assert.deepEqual(rules(fn('update public.t set x = (select max(y) from public.u where u.id = 1);')), ['unqualified-dml-runtime']);
  assert.deepEqual(rules(fn('delete from public.t where id in (select id from public.u);')), []);
});

test('DELETE / UPDATE inside CTEs', () => {
  assert.deepEqual(rules(fn('with d as (delete from public.t returning id) insert into public.log select id from d;')), ['unqualified-dml-runtime']);
  assert.deepEqual(rules(fn('with d as (delete from public.t where old returning id) insert into public.log select id from d;')), []);
  assert.deepEqual(rules(fn('with u as (update public.t set x = 1 returning id) select count(*) from u where true;')), ['unqualified-dml-runtime', 'fake-where']);
  assert.equal(findDml(tokenize('with a as (update t set x = 1 where y), b as (delete from u) select 1')).filter((d) => !d.qualified).length, 1);
});

test('comments and strings containing SQL keywords are ignored', () => {
  assert.deepEqual(rules(`-- delete from public.t;\n/* update public.t set x = 1; /* nested delete from t; */ still comment */ select 1;`), []);
  assert.deepEqual(rules(fn(`raise notice 'delete from public.t;'; perform 'update t set x = 1'; perform E'it\\'s delete from t';`)), []);
  assert.deepEqual(rules(`select $x$ delete from public.t $x$;`), []);  // a dollar constant, not a body
  assert.deepEqual(rules(`select "delete from t" from public.v;`), []);
  assert.deepEqual(rules(fn(`if tg_op = 'DELETE' then return old; end if; delete from public.t where id = old.id;`)), []);
});

test('ON CONFLICT DO UPDATE and FOR UPDATE are not DML statements', () => {
  assert.deepEqual(rules(fn(`insert into public.t values (1) on conflict (id) do update set x = excluded.x;
    perform 1 from public.t where id = 1 for update; perform 1 from public.t where id = 1 for no key update;`)), []);
});

test('multiple statements: each is judged alone, lines are reported', () => {
  const f = analyze(`delete from public.a where id = 1;\nupdate public.b set x = 1;\ndelete from public.c where id = 2;`).filter((x) => x.level === 'error');
  assert.equal(f.length, 1); assert.equal(f[0].line, 2);
});

test('WHERE true / 1=1 is not accepted as a qualification', () => {
  assert.deepEqual(rules('delete from public.t where true;'), ['fake-where']);
  assert.deepEqual(rules('update public.t set x = 1 where 1 = 1;'), ['fake-where']);
});

test('destructive DDL needs an explicit approval; approval is recorded', () => {
  assert.deepEqual(rules('truncate public.t;'), ['destructive']);
  assert.deepEqual(rules('drop table public.t;'), ['destructive']);
  assert.deepEqual(rules('alter table public.t drop column x;'), ['destructive']);
  assert.deepEqual(rules('alter table public.t drop constraint c;'), []);
  assert.deepEqual(rules('drop function public.f(); drop policy r on public.t; drop trigger tg on public.t;'), []);
  const f = analyze('-- sqlsafe: approve destructive table replaced by public.t2 in 20261202, data copied above\ndrop table public.t;');
  assert.equal(f[0].level, 'approved');
  assert.deepEqual(rules('-- sqlsafe: approve unqualified-dml backfill every row once\nupdate public.t set x = 0;'), []);
});

test('non-transactional statements are rejected', () => {
  assert.deepEqual(rules('create index concurrently i on public.t (x);'), ['non-transactional']);
});

test('dynamic SQL: literal checked, built strings warned', () => {
  assert.deepEqual(rules(fn(`execute 'delete from public.t';`)), ['unqualified-dml-runtime']);
  assert.equal(analyze(fn(`execute format('delete from %I where id = $1', tbl) using x;`)).filter((f) => f.rule === 'dynamic-sql').length, 1);
});

test('unterminated quoting is a parse error, not a silent pass', () => {
  assert.deepEqual(rules(`select 'oops;`), ['parse']);
  assert.deepEqual(rules('create function f() returns void as $$ begin delete from t; end'), ['parse']);
});

test('existing migrations: the repository passes check (old findings only where a later migration replaced the function)', () => {
  const r = check();
  assert.deepEqual(r.errors, []);
  assert.ok(r.superseded.some((s) => s.includes('public.close_day replaced by 20261202100000')));
});

// ---------- runner against a local Postgres ----------
const PG = process.env.LOCAL_PG_URL;
const run = (args, env = {}) => spawnSync('node', ['scripts/db-migrate.mjs', ...args], { encoding: 'utf8', env: { ...process.env, ...env } });
const q = (db, sql) => spawnSync('psql', [db, '-X', '-At', '-c', sql], { encoding: 'utf8' }).stdout.trim();

test('runner refuses non-local databases', () => {
  const r = run(['apply', '--db', 'postgresql://postgres@db.epenklutnevjvgpsjehp.supabase.co:5432/postgres']);
  assert.equal(r.status, 1); assert.match(r.stderr, /refusing/);
});

test('runner: atomic apply, retry, partial-failure recovery, drift', { skip: !PG && 'LOCAL_PG_URL not set' }, () => {
  const db = `${PG}/adiak_runner_test`;
  spawnSync('psql', [`${PG}/postgres`, '-Xqc', 'drop database if exists adiak_runner_test', '-c', 'create database adiak_runner_test']);
  const s = spawnSync('bash', ['tests/db/setup.sh', 'adiak_runner_test', '--with-migrations'], { encoding: 'utf8', env: { ...process.env, LOCAL_PG_URL: PG } });
  assert.equal(s.status, 0, s.stdout + s.stderr);
  const n0 = Number(q(db, 'select count(*) from supabase_migrations.schema_migrations'));
  // retry: a second run applies nothing and changes nothing
  const again = run(['apply', '--db', db]);
  assert.equal(again.status, 0, again.stderr); assert.match(again.stdout, /applied 0,/);
  assert.equal(Number(q(db, 'select count(*) from supabase_migrations.schema_migrations')), n0);
  // drift: a recorded migration whose file changed stops the run
  q(db, `update supabase_migrations.schema_migrations set statements = array['-- tampered'] where version = '20261202100000'`);
  const d = run(['apply', '--db', db]);
  assert.equal(d.status, 1); assert.match(d.stderr, /drift: 20261202100000/);
  spawnSync('psql', [`${PG}/postgres`, '-Xqc', 'drop database if exists adiak_runner_test']);
});

test('runner: a failing migration leaves no partial state and is not recorded', { skip: !PG && 'LOCAL_PG_URL not set' }, () => {
  // a scratch migrations dir: one good + one that fails half-way
  const dir = mkdtempSync(join(tmpdir(), 'mig-'));
  mkdirSync(join(dir, 'supabase/migrations'), { recursive: true }); mkdirSync(join(dir, 'supabase/history'), { recursive: true });
  writeFileSync(join(dir, 'supabase/history/manifest.tsv'), 'version\tname\tsha256_of_statements\n');
  writeFileSync(join(dir, 'supabase/migrations/20990101000000_good.sql'), 'create table public.rt_good (id int);\n');
  writeFileSync(join(dir, 'supabase/migrations/20990101000100_bad.sql'), 'create table public.rt_half (id int);\nselect 1/0;\n');
  const db = `${PG}/adiak_runner_half`;
  spawnSync('psql', [`${PG}/postgres`, '-Xqc', 'drop database if exists adiak_runner_half', '-c', 'create database adiak_runner_half']);
  q(db, 'create schema supabase_migrations; create table supabase_migrations.schema_migrations(version text primary key, statements text[], name text)');
  const go = () => { try { apply({ db, dir: join(dir, 'supabase/migrations'), manifestPath: join(dir, 'supabase/history/manifest.tsv'), log: () => {} }); return 'OK'; } catch (e) { return 'ERR ' + e.message.split('\n')[0]; } };
  const out = go();
  assert.match(out, /ERR 20990101000100_bad\.sql failed and was rolled back completely/);
  assert.equal(q(db, "select to_regclass('public.rt_good') is not null"), 't', 'good migration applied');
  assert.equal(q(db, "select to_regclass('public.rt_half') is null"), 't', 'no half-applied table');
  assert.equal(q(db, 'select string_agg(version, \',\') from supabase_migrations.schema_migrations'), '20990101000000', 'only the good one recorded');
  // fix the file and retry: it applies now
  writeFileSync(join(dir, 'supabase/migrations/20990101000100_bad.sql'), 'create table public.rt_half (id int);\n');
  assert.equal(go(), 'OK');
  assert.equal(q(db, 'select count(*) from supabase_migrations.schema_migrations'), '2');
  spawnSync('psql', [`${PG}/postgres`, '-Xqc', 'drop database if exists adiak_runner_half']);
});
