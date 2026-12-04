# Sonata Server

[中文版](README.md)

This document mainly targets Ubuntu.

## Prerequisites

### Java 25

Sonata Server and Seata 2.6.0 both use JDK 25.

```shell
apt install -y openjdk-25-jdk-headless
```

Install jenv:

```shell
git clone https://github.com/jenv/jenv.git ~/.jenv
echo 'export PATH="$HOME/.jenv/bin:$PATH"' >> ~/.bashrc
echo 'eval "$(jenv init -)"' >> ~/.bashrc
source ~/.bashrc
jenv enable-plugin export
```

Log in to the server again, then register the JDK:

```shell
jenv add /usr/lib/jvm/java-25-openjdk-amd64
```

The repository's `.java-version` makes jenv select Java 25 automatically.

### Seata 2.6.0

Sonata uses the `2.6.0-SONATA-SNAPSHOT` client and server (Seata TC) from the `dependency/seata` submodule, which include fixes for XA timeout and rollback issues.
Initialize the submodule, then use the shared script to build incrementally and install into the local Maven repository, while also building the Seata distribution:

```shell
git submodule update --init dependency/seata
./scripts/build-seata.sh
```

Run the following commands in the Sonata repository root to extract the distribution into `runtime/seata`:

```shell
SEATA_RUNTIME_DIR="$PWD/runtime/seata"
SEATA_DIR="$SEATA_RUNTIME_DIR/apache-seata-2.6.0-SONATA-SNAPSHOT-incubating-bin"
mkdir -p "$SEATA_RUNTIME_DIR/sessionStore"
rm -rf "$SEATA_DIR"
tar -xzf dependency/seata/distribution/target/apache-seata-2.6.0-SONATA-SNAPSHOT-incubating-bin.tar.gz -C "$SEATA_RUNTIME_DIR"
```

### MySQL

Ubuntu:

```shell
apt install -y mysql-server mysql-client
mysql_secure_installation
```

macOS:

```shell
brew install mysql@8.0
brew services start mysql@8.0
```

In `/etc/mysql/mysql.conf.d/mysqld.cnf`, change `bind-address` to `*`, then log in to MySQL and run:

```sql
CREATE DATABASE sonata;
CREATE USER 'sonata'@'%' IDENTIFIED BY '<password>';
GRANT ALL ON sonata.* TO 'sonata'@'%';
GRANT ALL ON micro_scalar.* TO 'sonata'@'%';
GRANT ALL ON tpcc_scalar.* TO 'sonata'@'%';
GRANT ALL ON scalardb.* TO 'sonata'@'%';
GRANT ALL ON coordinator.* TO 'sonata'@'%';
GRANT BINLOG_ADMIN ON *.* TO 'sonata'@'%'; -- lets the TPC-C loader purge binary logs
GRANT XA_RECOVER_ADMIN ON *.* TO 'sonata'@'%'; -- for XA recovery
```

The following privileges are only for troubleshooting; for convenient development and debugging, they can also be granted to the `sonata` user:

```sql
GRANT SYSTEM_VARIABLES_ADMIN ON *.* TO 'sonata'@'%';
GRANT SELECT ON mysql.general_log TO 'sonata'@'%';
```

### PostgreSQL

Ubuntu:

```shell
apt install -y postgresql
```

macOS:

```shell
brew install postgresql@16
brew services start postgresql@16
```

Switch to the `postgres` user and enter `psql`:

```shell
su postgres
psql
```

Run:

```sql
ALTER SYSTEM SET listen_addresses = '*';
ALTER SYSTEM SET max_prepared_transactions = 1000;
CREATE USER sonata PASSWORD '<password>';
CREATE DATABASE sonata OWNER sonata;
```

Add to `/etc/postgresql/<version>/main/pg_hba.conf`:

```text
host    sonata    sonata    0.0.0.0/0    scram-sha-256
```

### Create Auxiliary Tables

Initialize the auxiliary tables used by the Sonata algorithm (the application creates the Ticket tables per partition automatically):

```shell
mysql < ~/sonata-server/scripts/mysql_init.sql
psql --host localhost --user sonata --dbname sonata --file ~/sonata-server/scripts/pg_init.sql
```

### Network Access

If the server is in mainland China, configure a suitable Maven mirror in `~/.m2/settings.xml` to speed up dependency downloads.

## System Configuration

For reliable performance data, configure the operating system, databases, and application according to the hardware resources and experiment workload, so that default resource limits do not become performance bottlenecks.

### MySQL

```sql
SET PERSIST max_connections = 1000;
SET PERSIST innodb_lock_wait_timeout = 5;
```

Set the following in the `[Service]` section of MySQL's systemd unit:

```ini
LimitNOFILE=65535
```

#### Native AIO Issue

If MySQL fails to initialize in a virtual machine or container and reports `io_setup()`, `EAGAIN`, or unavailable native AIO, temporarily add the following under `[mysqld]` in `/etc/mysql/mysql.conf.d/mysqld.cnf`:

```ini
innodb_use_native_aio=OFF
```

### PostgreSQL

```sql
ALTER SYSTEM SET max_connections = 1000;
ALTER SYSTEM SET max_locks_per_transaction = 256;
ALTER SYSTEM SET max_pred_locks_per_transaction = 512;
ALTER SYSTEM SET log_filename = 'server_log.%H%M';
ALTER SYSTEM SET log_truncate_on_rotation = on;
ALTER SYSTEM SET log_rotation_age = 60;
ALTER SYSTEM SET log_rotation_size = 1000000;
```

### Sonata Server Configuration

Copy the example configuration files to the actual configuration files, and fill in the database connections, Seata TC address, and other details for your deployment:

```shell
cd ~/sonata-server
cp src/main/resources/application-example.yml \
  src/main/resources/application.yml
cp src/main/resources/scalar-mysql-example.properties \
  src/main/resources/scalar-mysql.properties
cp src/main/resources/scalar-pg-example.properties \
  src/main/resources/scalar-pg.properties
```

#### Sonata Role Configuration

`sonata.roles` determines the roles of the current process.
When deploying, configure the roles of the Sonata Server process on each host; you can also configure multiple roles in one process to colocate them, and a single-machine run must take all three roles.

| Role | Purpose | Database connections | Communicates with Seata TC |
| --- | --- | --- | --- |
| `LOAD_GENERATOR` | Receives benchmark requests, generates load and transaction access parameters, and sends transaction requests to the database services | None | Yes |
| `MYSQL_SERVICE` | Provides MySQL branch endpoints and can act as a transaction coordinator | MySQL only | Yes |
| `PG_SERVICE` | Provides PostgreSQL branch endpoints and can act as a transaction coordinator | PostgreSQL only | Yes |

#### Connection Pool Configuration

Sonata's main JDBC connections use Hikari connection pools.
Each database has two pools: `hikari` for the baselines that do not use Seata XA, and `xa-hikari` for Seata XA branches.
ScalarDB additionally creates three JDBC connection pools, main, metadata, and admin, for transactions, table metadata, and schema management, respectively.

The example configuration uses small connection pools suitable for single-machine functional testing.
For actual performance experiments, size the connection pools according to concurrency, and ensure that each database's `max_connections` can accommodate the total connections of all services connected to it.

#### Other

Sonata is enabled by `seata.sonata.enable-global-serializability`, which the example configurations turn on.
On PostgreSQL, every `seata.sonata.ssi-helper-batch-size` branches share one helper transaction, 50 by default.
At startup, Sonata's helper cleanup records the Seata branches already prepared in the database, and once the TC finishes them all, rolls back the helper transactions left by the previous run.

### Database Tuning

#### MySQL

You can use MySQLTuner to review the MySQL configuration.
The previous environment used the following configuration:

```sql
SET PERSIST innodb_buffer_pool_size = 8*1024*1024*1024;
SET PERSIST_ONLY innodb_buffer_pool_instances = 8;
SET PERSIST_ONLY innodb_log_file_size = 1*1024*1024*1024;
```

#### PostgreSQL

You can use pgtune and postgresqltuner to review the PostgreSQL configuration.
The previous environment used the following configuration:

```sql
ALTER SYSTEM SET shared_buffers = '2GB';
ALTER SYSTEM SET maintenance_work_mem = '512MB';
ALTER SYSTEM SET random_page_cost = '1.1';
ALTER SYSTEM SET effective_io_concurrency = '200';
```

## Start and Stop

### Start

Start Seata:

```shell
(
  cd "$SEATA_RUNTIME_DIR"
  LOG_HOME="$SEATA_RUNTIME_DIR/logs" \
  JAVA_OPT="${JAVA_OPT:-} \
    -Dseata.store.file.dir=$SEATA_RUNTIME_DIR/sessionStore" \
    jenv exec "$SEATA_DIR/seata-server/bin/seata-server.sh" \
    start -h 127.0.0.1 -p 8091 -m file
)
```

The Seata TC's session store, logs, and `nohup.out` are all kept in `$SEATA_RUNTIME_DIR`.

Start Sonata Server:

```shell
cd ~/sonata-server
MAVEN_OPTS=-Xmx8096m ./mvnw clean spring-boot:run
```

### Stop

Press `Ctrl+C` to stop Sonata Server.

Stop Seata:

```shell
"$SEATA_DIR/seata-server/bin/seata-server.sh" stop
```

## Benchmarking

See [`scripts/eval/README.md`](scripts/eval/README.md) for benchmark preparation, parameters, and execution.

For multi-machine cluster deployment in environments without `sudo` but with rootful Docker, see [`scripts/deploy/README.md`](scripts/deploy/README.md).

## TODOs

The Seata of the submodule has the following open items, which are not being changed for now; if the corresponding failures are observed later, use these notes to locate them:

- MySQL closed-connection detection currently accepts SQLState `08003` and `S1009`, but `S1009` can also indicate other argument errors.
  If an XA rollback error is misclassified as a closed connection, narrow the check based on the actual exception structure instead of ignoring all `S1009` errors.
- An XA branch reads the current time before `end(TMSUCCESS)` and uses that time to check for a timeout after `end` returns.
  If it is later found that a branch timed out during `end` yet still proceeded to prepare, read the time again after `end` returns successfully; this issue has not been observed yet, so Seata's behavior remains unchanged.
