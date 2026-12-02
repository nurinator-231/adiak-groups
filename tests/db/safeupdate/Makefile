# LOCAL TEST ONLY: builds the pg_safeupdate stand-in used by tests/db/run.sh.
# make with_llvm=no && sudo make install with_llvm=no   (needs postgresql-server-dev-<major>; no clang needed)
MODULES = adiak_safeupdate
PG_CONFIG ?= pg_config
PGXS := $(shell $(PG_CONFIG) --pgxs)
include $(PGXS)
