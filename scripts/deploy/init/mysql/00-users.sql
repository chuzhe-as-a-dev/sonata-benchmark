CREATE USER IF NOT EXISTS 'sonata'@'%' IDENTIFIED BY '';
GRANT ALL ON sonata.* TO 'sonata'@'%';
GRANT ALL ON micro_scalar.* TO 'sonata'@'%';
GRANT ALL ON tpcc_scalar.* TO 'sonata'@'%';
GRANT ALL ON scalardb.* TO 'sonata'@'%';
GRANT ALL ON coordinator.* TO 'sonata'@'%';
GRANT BINLOG_ADMIN ON *.* TO 'sonata'@'%';
GRANT XA_RECOVER_ADMIN ON *.* TO 'sonata'@'%';
