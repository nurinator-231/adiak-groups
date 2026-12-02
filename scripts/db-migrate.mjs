#!/usr/bin/env node
// ADIAK migration runner (dev tool, not deployed). Deterministic, atomic and auditable migrations.
//
//   node scripts/db-migrate.mjs check
//       Offline. File names, version order, duplicates, marker integrity (18 pre-repo markers vs history/manifest.tsv),
//       sqlsafe on every real migration, approvals the pending files need. Exit 1 on any error. Runs in CI.
//   node scripts/db-migrate.mjs apply --db postgresql://…local… [--approve=<version>,…] [--dry-run]
//       LOCAL databases only (refuses *.supabase.co / pooler URLs). Per pending file, ONE transaction runs the file AND
//       records it in supabase_migrations.schema_migrations (statements = file text, like the Supabase MCP), so a
//       migration is either fully applied and recorded or not at all; re-running skips what is recorded. A recorded
//       version whose text differs from the file stops the run (drift). A session advisory lock prevents two runners.
//   node scripts/db-migrate.mjs drift-sql
//       Prints a READ-ONLY query for production. Save its JSON result to a file, then:
//   node scripts/db-migrate.mjs drift --ledger result.json
//       Compares production's ledger with the repo: missing files, unapplied files, text drift, unauditable rows.
//
// Production is never written by this tool. Production applies stay a manual, owner-approved step
// (Supabase MCP apply_migration with the file's exact text), see docs/ops/migrations.md.

import { readFileSync, readdirSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { spawnSync } from 'node:child_process';
import { join, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';
import { analyze, definedRoutines } from './sqlsafe.mjs';

const ROOT = join(dirname(fileURLToPath(import.meta.url)), '..');
const MIG = join(ROOT, 'supabase/migrations');
const LAST_MARKER = '20261031205544';
const NAME_RE = /^(\d{14})_([a-z0-9_]+)\.sql$/;
const md5 = (s) => createHash('md5').update(s).digest('hex');
const sha256 = (s) => createHash('sha256').update(s).digest('hex');

export function loadMigrations(dir = MIG) {
  const files = readdirSync(dir).filter((f) => f.endsWith('.sql')).sort();
  return files.map((f) => {
    const m = NAME_RE.exec(f);
    const text = readFileSync(join(dir, f), 'utf8');
    return { file: f, path: join(dir, f), version: m?.[1], name: m?.[2], text, marker: m ? m[1] <= LAST_MARKER : false, valid: !!m };
  });
}

function approvalsNeeded(findings) {
  return findings.filter((x) => x.level === 'approved').map((x) => `${x.rule} (line ${x.line}): ${x.msg}`);
}

export function check(dir = MIG, manifestPath = join(ROOT, 'supabase/history/manifest.tsv')) {
  const errors = [], warnings = [], approvals = {};
  const migs = loadMigrations(dir);
  const seen = new Map();
  let prev = '';
  for (const m of migs) {
    if (!m.valid) { errors.push(`${m.file}: name must be <14-digit version>_<snake_case>.sql`); continue; }
    if (seen.has(m.version)) errors.push(`${m.file}: duplicate version ${m.version} (also ${seen.get(m.version)})`);
    seen.set(m.version, m.file);
    if (m.version <= prev) errors.push(`${m.file}: versions must increase`);
    prev = m.version;
  }
  // markers: exact template, sha matches the manifest, every manifest row has its marker
  let manifest = [];
  try {
    manifest = readFileSync(manifestPath, 'utf8').trim().split('\n').slice(1).map((l) => l.split('\t'));
  } catch { errors.push('history/manifest.tsv missing'); }
  for (const [v, n, sha] of manifest) {
    const m = migs.find((x) => x.version === v);
    if (!m) { errors.push(`marker ${v}_${n}.sql missing`); continue; }
    if (m.name !== n) errors.push(`${m.file}: marker name differs from manifest (${n})`);
    const body = m.text.split('\n').filter((l) => l && !l.startsWith('--')).join('\n').trim();
    if (body !== 'select 1 where false;') errors.push(`${m.file}: a marker must contain only comments and "select 1 where false;"`);
    if (!m.text.includes(sha)) errors.push(`${m.file}: marker does not carry its manifest sha256`);
  }
  for (const m of migs.filter((x) => x.valid && x.marker)) {
    if (!manifest.some(([v]) => v === m.version)) errors.push(`${m.file}: version <= ${LAST_MARKER} but not in the manifest`);
  }
  // real migrations: sqlsafe. A runtime finding in an older migration is "superseded" when a LATER migration
  // redefines that function (the old body no longer exists in a database migrated to the end).
  const real = migs.filter((x) => x.valid && !x.marker);
  const defs = real.map((m) => ({ version: m.version, routines: definedRoutines(m.text) }));
  const superseded = [];
  for (const m of real) {
    const f = analyze(m.text, { file: m.file });
    for (const x of f) {
      if (x.level === 'error' && x.rule === 'unqualified-dml-runtime' && x.routine) {
        const by = defs.find((d) => d.version > m.version && d.routines.has(x.routine));
        if (by) { superseded.push(`${m.file}:${x.line}: ${x.routine} replaced by ${by.version}`); continue; }
      }
      if (x.level === 'error') errors.push(`${m.file}:${x.line}: [${x.rule}] ${x.msg}`);
      if (x.level === 'warning') warnings.push(`${m.file}:${x.line}: [${x.rule}] ${x.msg}`);
    }
    const ap = approvalsNeeded(f);
    if (ap.length) approvals[m.version] = ap;
  }
  return { errors, warnings, approvals, superseded, migrations: migs };
}

// ---------- local apply ----------
function isLocal(url) {
  return !/supabase\.(co|com)|pooler|amazonaws|\.cloud/i.test(url) && /@(127\.0\.0\.1|localhost|\[::1\])(:\d+)?\//.test(url);
}

function psql(url, sql, { opts = [] } = {}) {
  const r = spawnSync('psql', [url, '-X', '-q', '-A', '-t', '-v', 'ON_ERROR_STOP=1', ...opts], { input: sql, encoding: 'utf8' });
  return { ok: r.status === 0, out: (r.stdout || '').trim(), err: (r.stderr || '').trim() };
}

const lit = (s) => "'" + s.replace(/'/g, "''") + "'";

export function apply({ db, approve = [], dryRun = false, log = console.log, dir = MIG, manifestPath }) {
  if (!db || !isLocal(db)) throw new Error('refusing: apply only runs against a LOCAL database URL (127.0.0.1/localhost)');
  const res = manifestPath ? check(dir, manifestPath) : check(dir);
  if (res.errors.length) throw new Error('check failed:\n  ' + res.errors.join('\n  '));
  const led = psql(db, `select json_agg(json_build_object('v', version, 'md5', case when coalesce(array_length(statements,1),0) = 0 then null else md5(array_to_string(statements, E'\\n')) end)) from supabase_migrations.schema_migrations`);
  if (!led.ok) throw new Error('cannot read supabase_migrations.schema_migrations: ' + led.err);
  const ledger = new Map((JSON.parse(led.out || 'null') || []).map((r) => [r.v, r.md5]));
  const applied = [], skipped = [];
  for (const m of res.migrations.filter((x) => !x.marker)) {
    if (ledger.has(m.version)) {
      const rec = ledger.get(m.version);
      if (rec && rec !== md5(m.text)) throw new Error(`drift: ${m.file} differs from the text recorded when it was applied (md5 ${rec}). Never edit an applied migration; add a new one.`);
      skipped.push(m.version); continue;
    }
    const need = res.approvals[m.version];
    if (need && !approve.includes(m.version)) throw new Error(`${m.file} contains approved destructive statements; re-run with --approve=${m.version} after the owner's approval:\n  ${need.join('\n  ')}`);
    if (dryRun) { log(`would apply ${m.file} (sha256 ${sha256(m.text).slice(0, 12)})`); applied.push(m.version); continue; }
    // one transaction: advisory lock + file + ledger row. Any error rolls back all of it.
    const script = `begin;\nselect pg_advisory_xact_lock(hashtext('adiak.migrate'));\n` +
      `do $g$ begin if exists (select 1 from supabase_migrations.schema_migrations where version = ${lit(m.version)}) then raise exception 'already applied by a concurrent run: ${m.version}'; end if; end $g$;\n` +
      `${m.text}\n;\ninsert into supabase_migrations.schema_migrations (version, name, statements) values (${lit(m.version)}, ${lit(m.name)}, array[${lit(m.text)}]);\ncommit;\n`;
    const r = psql(db, script);
    if (!r.ok) throw new Error(`${m.file} failed and was rolled back completely (nothing recorded):\n${r.err.split('\n').slice(0, 6).join('\n')}`);
    log(`applied ${m.file}`); applied.push(m.version);
  }
  return { applied, skipped };
}

// ---------- production drift (read-only) ----------
export const DRIFT_SQL = `select version, name, coalesce(array_length(statements,1),0) as n, md5(coalesce(array_to_string(statements, E'\\n'),'')) as md5 from supabase_migrations.schema_migrations order by version;`;

export function drift(ledgerRows, migs = loadMigrations()) {
  const out = { ok: [], unauditable: [], drift: [], missingFile: [], notApplied: [] };
  const byV = new Map(migs.filter((m) => m.valid).map((m) => [m.version, m]));
  for (const r of ledgerRows) {
    const m = byV.get(r.version);
    if (!m) { out.missingFile.push(`${r.version}_${r.name}`); continue; }
    if (m.marker) { out.ok.push(r.version); continue; }
    if (!r.n) { out.unauditable.push(m.file); continue; }
    if (r.md5 === md5(m.text)) out.ok.push(r.version); else out.drift.push(m.file);
  }
  for (const m of migs) if (m.valid && !ledgerRows.some((r) => r.version === m.version)) out.notApplied.push(m.file);
  return out;
}

// ---------- CLI ----------
if (import.meta.url === `file://${process.argv[1]}`) {
  const [cmd, ...rest] = process.argv.slice(2);
  const arg = (k) => { const a = rest.find((x) => x.startsWith(`--${k}=`)); if (a) return a.split('=').slice(1).join('='); const i = rest.indexOf(`--${k}`); return i >= 0 ? rest[i + 1] : undefined; };
  try {
    if (cmd === 'check') {
      const r = check();
      r.superseded.forEach((w) => console.log('superseded: ' + w));
      r.warnings.forEach((w) => console.log('warning: ' + w));
      for (const [v, a] of Object.entries(r.approvals)) console.log(`approval needed for ${v}:\n  ${a.join('\n  ')}`);
      r.errors.forEach((e) => console.log('error: ' + e));
      console.log(`migrations: ${r.migrations.length} files, ${r.errors.length} error(s), ${r.warnings.length} warning(s)`);
      process.exit(r.errors.length ? 1 : 0);
    } else if (cmd === 'apply') {
      const r = apply({ db: arg('db') || process.env.LOCAL_DB_URL, approve: (arg('approve') || '').split(',').filter(Boolean), dryRun: rest.includes('--dry-run') });
      console.log(`applied ${r.applied.length}, already recorded ${r.skipped.length}`);
    } else if (cmd === 'drift-sql') {
      console.log(DRIFT_SQL);
    } else if (cmd === 'drift') {
      const rows = JSON.parse(readFileSync(arg('ledger'), 'utf8'));
      const d = drift(rows);
      console.log(JSON.stringify({ ...d, ok: d.ok.length }, null, 1));
      process.exit(d.drift.length || d.missingFile.length ? 1 : 0);
    } else {
      console.error('usage: db-migrate.mjs check | apply --db <local url> [--approve=v1,v2] [--dry-run] | drift-sql | drift --ledger <file.json>');
      process.exit(2);
    }
  } catch (e) { console.error(String(e.message || e)); process.exit(1); }
}
