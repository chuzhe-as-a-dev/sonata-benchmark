-- Shrinks the WAL before the data directory is copied: with recycling off, a checkpoint removes every segment passed
ALTER SYSTEM SET wal_recycle = off;
SELECT pg_reload_conf();
-- The checkpointer picks the reloaded setting up asynchronously
SELECT pg_sleep(1);
SELECT count(pg_switch_wal()) FROM (SELECT pg_logical_emit_message(false, '', '') FROM pg_ls_waldir()) AS written;
CHECKPOINT;
ALTER SYSTEM RESET wal_recycle;
SELECT pg_reload_conf();
