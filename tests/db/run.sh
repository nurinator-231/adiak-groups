#!/usr/bin/env bash
# Runs tests/db/[0-9]*.sql against a fresh LOCAL database (baseline + all new migrations + fixtures).
# Each test file runs inside one transaction that is rolled back, so files are independent.
# Usage: LOCAL_PG_URL=postgresql://postgres@127.0.0.1:54329 tests/db/run.sh [pattern]
set -uo pipefail
cd "$(dirname "$0")/../.."
BASE="${LOCAL_PG_URL:?set LOCAL_PG_URL to a LOCAL postgres}"
DB=adiak_dbtest
tests/db/setup.sh "$DB" --with-migrations >/dev/null || { echo "setup failed"; exit 1; }
psql "$BASE/$DB" -v ON_ERROR_STOP=1 -q -f tests/db/_lib.sql >/dev/null 2>&1 || { psql "$BASE/$DB" -v ON_ERROR_STOP=1 -q -f tests/db/_lib.sql; exit 1; }
# Production preloads pg_safeupdate for every PostgREST session (authenticator.session_preload_libraries =
# 'supautils, safeupdate'), so an unqualified DELETE/UPDATE inside an RPC fails there with "DELETE requires a WHERE clause".
# Test sessions load the same check (tests/db/safeupdate, built locally) so such code fails here first.
# SAFEUPDATE=off skips it (only for comparing with the old behaviour); a missing library is a hard error.
SU_OPT=""
if [ "${SAFEUPDATE:-on}" != off ]; then
  psql "$BASE/$DB" -Xqc "load 'adiak_safeupdate'" >/dev/null 2>&1 || {
    echo "adiak_safeupdate is not installed: (cd tests/db/safeupdate && make && sudo make install), or SAFEUPDATE=off"; exit 1; }
  SU_OPT="-c session_preload_libraries=adiak_safeupdate"
fi
mkdir -p tests/out; : > tests/out/db-report.txt
tp=0; tf=0
for f in tests/db/${1:-[0-9]}*.sql; do
  out=$( { echo "begin;"; cat "$f"; echo; echo "rollback;"; } | PGOPTIONS="$SU_OPT" psql "$BASE/$DB" -X -q -v ON_ERROR_STOP=1 2>&1 )
  rc=$?
  p=$(echo "$out" | grep -c 'TAP ok - ' || true); n=$(echo "$out" | grep -c 'TAP not ok - ' || true)
  if [ $rc -ne 0 ]; then n=$((n+1)); echo "$out" | grep -E 'ERROR|psql:' | head -3 | sed "s|^|  $f: |"; fi
  printf '%-36s %3d passed %3d failed\n' "$(basename "$f")" "$p" "$n" | tee -a tests/out/db-report.txt
  echo "$out" | grep 'TAP not ok - ' | sed 's/.*TAP /    /' | tee -a tests/out/db-report.txt
  tp=$((tp+p)); tf=$((tf+n))
done
echo "DB TESTS: $tp passed, $tf failed" | tee -a tests/out/db-report.txt
[ "$tf" = 0 ]
