#!/usr/bin/env node
// sqlsafe: static safety check for ADIAK SQL migrations (dev tool, not deployed).
//
// Why: production preloads pg_safeupdate for every PostgREST session
// (authenticator.session_preload_libraries = 'supautils, safeupdate'). Any DELETE/UPDATE without a WHERE clause that
// runs on that path - including inside an RPC's PL/pgSQL body or a data-modifying CTE - fails with
// "DELETE requires a WHERE clause" (SQLSTATE 21000). Migrations themselves run as `postgres` without safeupdate, so
// the failure only appears later, when a user calls the function (close_day, 2026-12-02).
//
// What it checks (on real tokens, never on raw text: comments, '...', E'...', $tag$...$tag$ and "quoted idents"
// are recognised, so keywords inside them are not mistaken for statements):
//   unqualified-dml-runtime  DELETE/UPDATE without WHERE inside a function/procedure body  -> error, always
//   unqualified-dml          DELETE/UPDATE without WHERE at migration level or in a DO block -> needs approval
//   destructive              TRUNCATE, DROP TABLE/SCHEMA/DATABASE/COLUMN/TYPE/VIEW/MATERIALIZED VIEW/SEQUENCE
//                                                                                          -> needs approval
//   non-transactional        CREATE/DROP INDEX CONCURRENTLY, VACUUM, ALTER SYSTEM, CREATE DATABASE
//                            (the runner applies each file in one transaction)            -> error
//   dynamic-sql              EXECUTE of a built string (cannot be verified statically)    -> warning
//
// Approval: a statement that needs approval must be preceded (in its own leading comments) by
//   -- sqlsafe: approve <rule> <reason, at least 10 characters>
// and the runner (scripts/db-migrate.mjs) additionally requires --approve=<version> on the command line,
// so the owner approves it explicitly at apply time. "WHERE true" is not accepted as a qualification.
//
// Usage: node scripts/sqlsafe.mjs [--json] <file.sql>...     exit 1 on errors

import { readFileSync } from 'node:fs';

// ---------- lexer ----------
const isIdStart = (c) => /[A-Za-z_\u0080-￿]/.test(c);
const isId = (c) => /[A-Za-z0-9_$\u0080-￿]/.test(c);

export function tokenize(src, baseLine = 1) {
  const toks = [];
  let i = 0, line = baseLine;
  const n = src.length;
  const push = (t, v, start, extra) => toks.push({ t, v, pos: start, line: lineAt(start), ...extra });
  // line lookup: count newlines up to pos (incremental)
  let lastPos = 0, lastLine = baseLine;
  function lineAt(p) {
    if (p < lastPos) { lastPos = 0; lastLine = baseLine; }
    for (let k = lastPos; k < p; k++) if (src.charCodeAt(k) === 10) lastLine++;
    lastPos = p; return lastLine;
  }
  while (i < n) {
    const c = src[i], d = src[i + 1];
    if (c === '\n' || c === ' ' || c === '\t' || c === '\r' || c === '\f') { i++; continue; }
    if (c === '-' && d === '-') { const s = i; while (i < n && src[i] !== '\n') i++; push('comment', src.slice(s, i), s); continue; }
    if (c === '/' && d === '*') {
      const s = i; let depth = 0;
      while (i < n) {
        if (src[i] === '/' && src[i + 1] === '*') { depth++; i += 2; continue; }
        if (src[i] === '*' && src[i + 1] === '/') { depth--; i += 2; if (depth === 0) break; continue; }
        i++;
      }
      if (depth !== 0) throw lexError('unterminated /* comment', s);
      push('comment', src.slice(s, i), s); continue;
    }
    // E'...' (backslash escapes), also U&'..', B'..', X'..', N'..' (plain quoting rules)
    if ((c === 'E' || c === 'e') && d === "'") { const s = i; i = readString(i + 1, true); push('str', src.slice(s + 2, i - 1), s); continue; }
    if (c === "'") { const s = i; i = readString(i, false); push('str', src.slice(s + 1, i - 1).replace(/''/g, "'"), s); continue; }
    if (c === '"') {
      const s = i; i++;
      while (true) {
        if (i >= n) throw lexError('unterminated quoted identifier', s);
        if (src[i] === '"') { if (src[i + 1] === '"') { i += 2; continue; } i++; break; }
        i++;
      }
      push('qident', src.slice(s + 1, i - 1).replace(/""/g, '"'), s); continue;
    }
    if (c === '$') {
      if (/[0-9]/.test(d || '')) { const s = i; i++; while (i < n && /[0-9]/.test(src[i])) i++; push('param', src.slice(s, i), s); continue; }
      const m = /^\$([A-Za-z_\u0080-￿][A-Za-z0-9_\u0080-￿]*)?\$/.exec(src.slice(i, i + 64));
      if (m) {
        const tag = m[0], s = i, bodyStart = i + tag.length;
        const end = src.indexOf(tag, bodyStart);
        if (end < 0) throw lexError(`unterminated dollar quote ${tag}`, s);
        push('dollar', src.slice(bodyStart, end), s, { tag, bodyLine: lineAt(bodyStart) });
        i = end + tag.length; continue;
      }
    }
    if (isIdStart(c)) { const s = i; while (i < n && isId(src[i])) i++; const v = src.slice(s, i); push('word', v.toLowerCase(), s, { raw: v }); continue; }
    if (/[0-9]/.test(c) || (c === '.' && /[0-9]/.test(d || ''))) { const s = i; while (i < n && /[0-9.eE_]/.test(src[i])) i++; push('num', src.slice(s, i), s); continue; }
    if (c === ';') { push('semi', c, i); i++; continue; }
    if (c === '(' || c === '[') { push('lp', c, i); i++; continue; }
    if (c === ')' || c === ']') { push('rp', c, i); i++; continue; }
    if (c === ',') { push('comma', c, i); i++; continue; }
    if (c === '.') { push('dot', c, i); i++; continue; }
    // operator run
    const s = i; while (i < n && /[+\-*/<>=~!@#%^&|`?:]/.test(src[i])) { if (src[i] === '-' && src[i + 1] === '-') break; if (src[i] === '/' && src[i + 1] === '*') break; i++; }
    if (i === s) i++;
    push('op', src.slice(s, i), s);
  }
  return toks;

  function readString(q, backslash) {
    let k = q + 1;
    while (true) {
      if (k >= n) throw lexError('unterminated string literal', q);
      const ch = src[k];
      if (backslash && ch === '\\') { k += 2; continue; }
      if (ch === "'") { if (src[k + 1] === "'") { k += 2; continue; } return k + 1; }
      k++;
    }
  }
  function lexError(msg, p) { const e = new Error(`${msg} at line ${lineAt(p)}`); e.line = lineAt(p); return e; }
}

// ---------- statement split ----------
// Splits on ';' at paren depth 0. Leading comments stay attached to the statement that follows them.
export function splitStatements(toks) {
  const out = []; let cur = []; let depth = 0;
  for (const t of toks) {
    if (t.t === 'lp') depth++;
    else if (t.t === 'rp') depth = Math.max(0, depth - 1);
    if (t.t === 'semi' && depth === 0) { if (cur.some((x) => x.t !== 'comment')) out.push(cur); else if (cur.length) out.push(cur); cur = []; continue; }
    cur.push(t);
  }
  if (cur.length) out.push(cur);
  return out.filter((s) => s.some((x) => x.t !== 'comment'));
}

const code = (stmt) => stmt.filter((t) => t.t !== 'comment');
const W = (t, ...ws) => t && t.t === 'word' && ws.includes(t.v);

// ---------- DML detection ----------
// Returns [{kind:'DELETE'|'UPDATE', line, qualified, table}] for every DELETE/UPDATE in the token list,
// including those nested in CTEs and sub-selects. A statement is qualified when a WHERE belongs to it directly
// (same paren level, before the statement / enclosing parenthesis ends). WHERE in a subquery does not count.
export function findDml(ts) {
  const res = [];
  for (let i = 0; i < ts.length; i++) {
    const t = ts[i];
    let kind = null, j = i + 1;
    if (W(t, 'delete') && W(ts[i + 1], 'from')) { kind = 'DELETE'; j = i + 2; }
    else if (W(t, 'update') && !W(ts[i - 1], 'do', 'for', 'key', 'grant', 'revoke', 'before', 'after', 'of', 'or', 'on', 'instead')) {
      // UPDATE [ONLY] name[.name] [*] [[AS] alias] SET
      let k = i + 1;
      if (W(ts[k], 'only')) k++;
      if (!ts[k] || !(ts[k].t === 'word' || ts[k].t === 'qident')) continue;
      k++;
      while (ts[k] && ts[k].t === 'dot' && ts[k + 1] && (ts[k + 1].t === 'word' || ts[k + 1].t === 'qident')) k += 2;
      if (ts[k] && ts[k].t === 'op' && ts[k].v === '*') k++;
      if (W(ts[k], 'as')) k++;
      if (ts[k] && (ts[k].t === 'word' || ts[k].t === 'qident') && !W(ts[k], 'set')) k++;
      if (!W(ts[k], 'set')) continue;
      kind = 'UPDATE'; j = i + 1;
    }
    if (!kind) continue;
    if (W(ts[j], 'only')) j++;
    const table = ts[j] ? (ts[j].raw || ts[j].v) + (ts[j + 1] && ts[j + 1].t === 'dot' && ts[j + 2] ? '.' + (ts[j + 2].raw || ts[j + 2].v) : '') : '?';
    // scan this statement's own level
    let depth = 0, qualified = false;
    for (let k = i + 1; k < ts.length; k++) {
      const x = ts[k];
      if (x.t === 'lp') { depth++; continue; }
      if (x.t === 'rp') { if (depth === 0) break; depth--; continue; }
      if (x.t === 'semi' && depth === 0) break;
      if (depth === 0 && W(x, 'where')) { qualified = true; break; }
      // PL/pgSQL control words end a statement that lost its ';' (defensive; valid code always has ';')
      if (depth === 0 && W(x, 'returning')) break;
    }
    res.push({ kind, line: t.line, qualified, table });
  }
  return res;
}

// ---------- analysis ----------
const DESTRUCTIVE_DROP = ['table', 'schema', 'database', 'type', 'view', 'sequence', 'domain'];

function approvals(stmt) {
  const set = new Map();
  for (const t of stmt) {
    if (t.t !== 'comment') continue;
    const m = /sqlsafe:\s*approve\s+([a-z-]+)\s+(.+)$/i.exec(t.v);
    if (m) set.set(m[1].toLowerCase(), m[2].trim());
  }
  return set;
}

// Does this token list contain a function/procedure definition whose body is the given dollar token?
function isRoutineBody(stmtCode, idx) {
  const head = stmtCode.slice(0, idx).map((t) => t.v);
  const s = head.join(' ');
  return /\bcreate( or replace)? (function|procedure)\b/.test(s);
}

export function analyze(src, { file = '<sql>' } = {}) {
  const findings = [];
  const add = (f) => findings.push({ file, ...f });
  let toks;
  try { toks = tokenize(src); } catch (e) { add({ rule: 'parse', level: 'error', line: e.line || 0, msg: e.message }); return findings; }
  walk(toks, 'migration', 0, null);
  return findings.sort((a, b) => a.line - b.line);

  function walk(tokens, context, nest, routineName) {
    for (const stmt of splitStatements(tokens)) {
      const c = code(stmt);
      const ok = approvals(stmt);
      const first = c[0];
      const kw = c.slice(0, 4).map((t) => t.v).join(' ');
      // nested bodies
      c.forEach((t, idx) => {
        if (t.t !== 'dollar') return;
        const routine = isRoutineBody(c, idx);
        const isDo = W(first, 'do');
        if (!routine && !isDo) return;  // a dollar-quoted constant, not code
        const lang = langOf(c);
        if (lang && !['plpgsql', 'sql'].includes(lang)) return;
        let inner;
        try { inner = tokenize(t.v, t.bodyLine); } catch (e) { add({ rule: 'parse', level: 'error', line: e.line || t.line, msg: e.message }); return; }
        walk(inner, routine ? 'runtime' : context, nest + 1, routine ? routineOf(c) : routineName);
      });
      // DML (skip nested dollar contents - handled above)
      for (const d of findDml(c)) {
        if (d.qualified) {
          continue;
        }
        if (context === 'runtime') {
          add({ rule: 'unqualified-dml-runtime', level: 'error', line: d.line, routine: routineName,
            msg: `${d.kind} on ${d.table} has no WHERE clause inside a function body: it fails under pg_safeupdate ("${d.kind} requires a WHERE clause") when called through the API. Restrict it to the rows it is meant to change.` });
        } else if (!ok.has('unqualified-dml')) {
          add({ rule: 'unqualified-dml', level: 'error', line: d.line,
            msg: `${d.kind} on ${d.table} affects every row (no WHERE). If that is intended, mark it "-- sqlsafe: approve unqualified-dml <reason>" and apply with --approve.` });
        } else add({ rule: 'unqualified-dml', level: 'approved', line: d.line, msg: `${d.kind} on ${d.table} approved: ${ok.get('unqualified-dml')}` });
      }
      if (!first) continue;
      // WHERE true / WHERE 1=1 used as a fake qualification
      for (let k = 0; k < c.length - 1; k++) {
        if (W(c[k], 'where') && (W(c[k + 1], 'true') || (c[k + 1].t === 'num' && c[k + 1].v === '1' && c[k + 2]?.v === '=' && c[k + 3]?.v === '1'))) {
          add({ rule: 'fake-where', level: 'error', line: c[k].line, msg: 'WHERE true / WHERE 1=1 only silences the guard. State the rows the statement is meant to touch.' });
        }
      }
      // destructive DDL
      let destructive = null;
      if (W(first, 'truncate')) destructive = 'TRUNCATE';
      if (W(first, 'drop')) {
        const what = W(c[1], 'materialized') ? 'materialized view' : c[1]?.v;
        if (DESTRUCTIVE_DROP.includes(c[1]?.v) || what === 'materialized view') destructive = 'DROP ' + what.toUpperCase();
      }
      if (W(first, 'alter') && W(c[1], 'table')) {
        for (let k = 2; k < c.length - 1; k++) if (W(c[k], 'drop') && (W(c[k + 1], 'column') || (c[k + 1].t !== 'word' || !['constraint', 'default', 'not', 'policy', 'trigger', 'identity', 'expression'].includes(c[k + 1].v)))) { destructive = 'ALTER TABLE … DROP COLUMN'; break; }
      }
      if (destructive && context !== 'runtime') {
        if (ok.has('destructive')) add({ rule: 'destructive', level: 'approved', line: first.line, msg: `${destructive} approved: ${ok.get('destructive')}` });
        else add({ rule: 'destructive', level: 'error', line: first.line, msg: `${destructive} destroys data. Mark it "-- sqlsafe: approve destructive <reason>" and apply with --approve.` });
      } else if (destructive) {
        add({ rule: 'destructive', level: 'error', line: first.line, msg: `${destructive} inside a function body` });
      }
      // non-transactional
      if ((W(first, 'create') || W(first, 'drop')) && c.some((t, k) => W(t, 'index') && W(c[k + 1], 'concurrently'))) add({ rule: 'non-transactional', level: 'error', line: first.line, msg: 'INDEX CONCURRENTLY cannot run inside the migration transaction' });
      if (W(first, 'vacuum') || (W(first, 'alter') && W(c[1], 'system')) || (W(first, 'create') && W(c[1], 'database'))) add({ rule: 'non-transactional', level: 'error', line: first.line, msg: `${kw.toUpperCase()} cannot run inside the migration transaction` });
      // dynamic SQL
      if (context === 'runtime') {
        c.forEach((t, k) => {
          if (W(t, 'execute') && c[k + 1] && !(c[k + 1].t === 'word' && ['function', 'procedure', 'on'].includes(c[k + 1].v))) {
            const lit = c[k + 1].t === 'str' ? c[k + 1].v : null;
            if (lit) {  // a constant string: check it like code
              for (const d of findDml(tokenize(lit, t.line))) if (!d.qualified) add({ rule: 'unqualified-dml-runtime', level: 'error', line: t.line, msg: `EXECUTE '${d.kind} …' on ${d.table} has no WHERE clause` });
            } else add({ rule: 'dynamic-sql', level: 'warning', line: t.line, msg: 'EXECUTE of a built string: make sure any DELETE/UPDATE it builds has a WHERE clause' });
          }
        });
      }
    }
  }
}

// schema-qualified, lower-case name of the routine a CREATE FUNCTION/PROCEDURE statement defines
export function routineOf(c) {
  for (let k = 0; k < c.length; k++) {
    if (W(c[k], 'function', 'procedure') && c[k + 1]) {
      let name = c[k + 1].v; let j = k + 2;
      if (c[j] && c[j].t === 'dot' && c[j + 1]) { name = name + '.' + c[j + 1].v; j += 2; }
      return name.includes('.') ? name : 'public.' + name;
    }
  }
  return null;
}

// every routine (re)defined in a script
export function definedRoutines(src) {
  const out = new Set();
  for (const st of splitStatements(tokenize(src))) {
    const c = code(st);
    if (W(c[0], 'create') && c.slice(0, 5).some((t) => W(t, 'function', 'procedure'))) { const r = routineOf(c); if (r) out.add(r); }
  }
  return out;
}

function langOf(c) {
  for (let k = 0; k < c.length - 1; k++) if (W(c[k], 'language')) return (c[k + 1].v || '').toLowerCase().replace(/'/g, '');
  return null;
}

// ---------- CLI ----------
if (import.meta.url === `file://${process.argv[1]}`) {
  const args = process.argv.slice(2);
  const json = args.includes('--json');
  const files = args.filter((a) => !a.startsWith('--'));
  if (!files.length) { console.error('usage: node scripts/sqlsafe.mjs [--json] <file.sql>...'); process.exit(2); }
  const all = files.flatMap((f) => analyze(readFileSync(f, 'utf8'), { file: f }));
  if (json) console.log(JSON.stringify(all, null, 1));
  else for (const f of all) if (f.level !== 'approved') console.log(`${f.file}:${f.line}: ${f.level} [${f.rule}] ${f.msg}`);
  const errors = all.filter((f) => f.level === 'error').length;
  if (!json) console.log(`sqlsafe: ${files.length} file(s), ${errors} error(s), ${all.filter((f) => f.level === 'warning').length} warning(s)`);
  process.exit(errors ? 1 : 0);
}
