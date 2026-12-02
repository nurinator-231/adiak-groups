# Migrations and "DELETE requires a WHERE clause"

## Root cause (verified 2026-12-02, read-only)

- Production preloads **pg_safeupdate** for the PostgREST login role:
  `authenticator.rolconfig = session_preload_libraries=supautils, safeupdate`.
  Every request from the apps (supabase-js `.rpc()`, `.delete()`, `.update()`) runs in such a session.
- pg_safeupdate rejects every `DELETE`/`UPDATE` without a `WHERE` clause, with SQLSTATE 21000
  `DELETE requires a WHERE clause`. It hooks the parser, so it also fires **inside SECURITY DEFINER RPC bodies**
  and data-modifying CTEs. `WHERE` in a sub-select does not count.
- Migrations (Supabase MCP `apply_migration`/`execute_sql`) run as `postgres` **without** safeupdate, and the local
  test DB did not load it either. So a function with an unqualified statement migrated fine and passed all tests, and
  failed only when a user called it.
- Production log, 2026-12-02 08:15:42 UTC, Galaxy S25 app: `POST /rest/v1/rpc/close_day → 400`,
  `DELETE requires a WHERE clause`, context `delete from pg_temp.close_day_msgs`, `close_day(text,boolean,text)` line 35.
- A scan of all 103 production functions that modify data found three affected RPCs:
  `close_day` (1.2 "Günü bitir"), `admin_clear_all_chats` and `admin_reset_all` (both always failed since safeupdate was
  enabled; `admin_reset_all` would also hit an FK error on `archives` since 1.2).

## Permanent fix

| Layer | Change |
|---|---|
| Functions | `supabase/migrations/20261202100000_safeupdate_fixes.sql`: `close_day` uses an id array instead of a temp table; the two admin wipes state their rows (`created_at <= <call time>`, groups up to the max id under a table lock, profiles that actually change), detach archived presentations before deleting archives, and write `platform_audit`. No guard is disabled, no `WHERE true`. Rollback: `supabase/rollback/v14_safeupdate_restore.sql`. |
| Static check | `scripts/sqlsafe.mjs`: a real SQL lexer (comments incl. nested `/* */`, `'…'`, `E'…'`, `$tag$…$tag$`, `"idents"`), per-statement analysis, recursion into function and `DO` bodies, CTEs, sub-selects, `EXECUTE` literals. Rules: `unqualified-dml-runtime` (error), `unqualified-dml` and `destructive` (need `-- sqlsafe: approve <rule> <reason>` **and** `--approve=<version>`), `fake-where` (`WHERE true`/`1=1`), `non-transactional`, `dynamic-sql` (warning). |
| Runner | `scripts/db-migrate.mjs`: `check` (names, order, duplicates, marker integrity vs `history/manifest.tsv`, sqlsafe, approvals; a finding in an old migration is "superseded" only if a later migration redefines that function), `apply` (local only; file + ledger row in one transaction with an advisory lock; re-runs skip recorded versions; recorded text ≠ file stops with "drift"), `drift-sql`/`drift` (read-only production comparison). |
| Tests | `tests/db/safeupdate/` builds a stand-in of pg_safeupdate (same hook, same error); `tests/db/run.sh` loads it into every test session, like production. `tests/db/32_safeupdate.sql` covers the three RPCs. `tests/sqlsafe.test.mjs` covers the checker and the runner (retry, failed-migration rollback, drift). CI: `.github/workflows/db-safety.yml`. |

## Workflow for a new migration

1. Write `supabase/migrations/<version>_<name>.sql` (version after the last one). Start with a pre-flight `do $$ … $$`
   that raises if the migration was already applied or its prerequisites are missing.
2. `node scripts/db-migrate.mjs check` — must be clean.
3. Build the local DB and run the tests: `(cd tests/db/safeupdate && make && sudo make install)` once, then
   `LOCAL_PG_URL=postgresql://postgres@127.0.0.1:54329 tests/db/run.sh` and `node --test tests/sqlsafe.test.mjs`.
4. Write the rollback in `supabase/rollback/` and apply it once locally (`psql -1 -f`).
5. Production, **only with the owner's approval**: Supabase MCP `apply_migration` with the file's exact text and the
   file's name. Rename the file if MCP stamps another version. Then run `node scripts/db-migrate.mjs drift-sql`
   read-only, save the JSON and `drift --ledger file.json`: the new version must be in `ok`.

Destructive statements (whole-table `DELETE`/`UPDATE`, `TRUNCATE`, `DROP TABLE/COLUMN/…`) are allowed only with the
`sqlsafe: approve` comment stating why, the owner's approval and `--approve=<version>`; take a backup first
(Supabase dashboard → Database → Backups, or `pg_dump` of the affected tables).

## Recovery

- **Failed migration**: each file runs in one transaction (`apply`, and MCP `apply_migration`), so nothing is applied
  and nothing is recorded. Fix the file (it was never recorded, so editing is allowed) and run again.
- **Recorded but wrong**: never edit an applied file (the runner reports drift). Add a new migration, or run the
  rollback script, with approval.
- **Unauditable ledger rows**: the seven 1.2 migrations `20261117100000…20261117100600` are recorded in production with
  empty `statements`, so their text cannot be hash-verified (functions were checked individually; `close_day` matches
  byte for byte). Optional, owner-approved backfill: set `statements = array[<file text>]` for those 7 versions.
