/*
 * LOCAL TEST ONLY. Mirrors pg_safeupdate (https://github.com/eradman/pg-safeupdate), which Supabase preloads
 * for the PostgREST role in production:  authenticator.session_preload_libraries = 'supautils, safeupdate'.
 * Every DELETE/UPDATE parsed in such a session - including statements inside PL/pgSQL function bodies and
 * data-modifying CTEs - must carry a WHERE clause, otherwise:
 *   ERROR 21000: DELETE requires a WHERE clause / UPDATE requires a WHERE clause
 * Loaded by tests/db/run.sh so local tests fail exactly where production fails. Never install on production.
 */
#include "postgres.h"
#include "fmgr.h"
#include "nodes/nodes.h"
#include "nodes/parsenodes.h"
#include "parser/analyze.h"
#include "utils/guc.h"

PG_MODULE_MAGIC;

void _PG_init(void);

static bool enabled = true;
static post_parse_analyze_hook_type prev_hook = NULL;

static void
check_query(Query *q)
{
	ListCell *l;

	if (q->hasModifyingCTE)
		foreach(l, q->cteList)
		{
			CommonTableExpr *cte = (CommonTableExpr *) lfirst(l);

			if (IsA(cte->ctequery, Query))
				check_query((Query *) cte->ctequery);
		}

	if (q->commandType == CMD_DELETE && q->jointree != NULL && q->jointree->quals == NULL)
		ereport(ERROR, (errcode(ERRCODE_CARDINALITY_VIOLATION), errmsg("DELETE requires a WHERE clause")));
	if (q->commandType == CMD_UPDATE && q->jointree != NULL && q->jointree->quals == NULL)
		ereport(ERROR, (errcode(ERRCODE_CARDINALITY_VIOLATION), errmsg("UPDATE requires a WHERE clause")));
}

static void
hook(ParseState *pstate, Query *query, JumbleState *jstate)
{
	if (prev_hook)
		prev_hook(pstate, query, jstate);
	if (enabled)
		check_query(query);
}

void
_PG_init(void)
{
	DefineCustomBoolVariable("safeupdate.enabled", "Require WHERE on DELETE/UPDATE", NULL,
							 &enabled, true, PGC_USERSET, 0, NULL, NULL, NULL);
	prev_hook = post_parse_analyze_hook;
	post_parse_analyze_hook = hook;
}
