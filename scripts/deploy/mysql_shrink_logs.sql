-- Shrinks the logs before the data directory is copied; the redo log regains its configured capacity at the next start
SET GLOBAL innodb_redo_log_capacity = 8388608;
RESET BINARY LOGS AND GTIDS;
