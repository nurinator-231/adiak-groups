# LOCAL TEST ONLY: builds the pg_safeupdate stand-in used by tests/db/run.sh.
# make && sudo make install   (needs postgresql-server-dev-<major>)
MODULES = adiak_safeupdate
PG_CONFIG ?= pg_config
PGXS := $(shell $(PG_CONFIG) --pgxs)
include $(PGXS)
