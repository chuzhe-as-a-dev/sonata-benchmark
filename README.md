# Sonata Server

[English](README-en.md)

本文档主要面向 Ubuntu。

## 准备工作

### Java 25

Sonata Server 和 Seata 2.6.0 均使用 JDK 25。

```shell
apt install -y openjdk-25-jdk-headless
```

安装 jenv：

```shell
git clone https://github.com/jenv/jenv.git ~/.jenv
echo 'export PATH="$HOME/.jenv/bin:$PATH"' >> ~/.bashrc
echo 'eval "$(jenv init -)"' >> ~/.bashrc
source ~/.bashrc
jenv enable-plugin export
```

重新登录服务器，然后注册 JDK：

```shell
jenv add /usr/lib/jvm/java-25-openjdk-amd64
```

仓库中的 `.java-version` 会让 jenv 自动选择 Java 25。

### Seata 2.6.0

Sonata 使用 `dependency/seata` 子模块中的 `2.6.0-SONATA-SNAPSHOT` 客户端和服务端（Seata TC），其中包含 XA 超时和回滚问题的修复。
初始化子模块，并通过统一脚本增量编译、安装到本地 Maven 仓库，同时构建 Seata 发行包：

```shell
git submodule update --init dependency/seata
./scripts/build-seata.sh
```

在 Sonata 仓库根目录执行以下命令，将发行包解压到 `runtime/seata`：

```shell
SEATA_RUNTIME_DIR="$PWD/runtime/seata"
SEATA_DIR="$SEATA_RUNTIME_DIR/apache-seata-2.6.0-SONATA-SNAPSHOT-incubating-bin"
mkdir -p "$SEATA_RUNTIME_DIR/sessionStore"
rm -rf "$SEATA_DIR"
tar -xzf dependency/seata/distribution/target/apache-seata-2.6.0-SONATA-SNAPSHOT-incubating-bin.tar.gz -C "$SEATA_RUNTIME_DIR"
```

### MySQL

Ubuntu：

```shell
apt install -y mysql-server mysql-client
mysql_secure_installation
```

macOS：

```shell
brew install mysql@8.0
brew services start mysql@8.0
```

在 `/etc/mysql/mysql.conf.d/mysqld.cnf` 中将 `bind-address` 改为 `*`，然后登录 MySQL 并执行：

```sql
CREATE DATABASE sonata;
CREATE USER 'sonata'@'%' IDENTIFIED BY '<password>';
GRANT ALL ON sonata.* TO 'sonata'@'%';
GRANT ALL ON micro_scalar.* TO 'sonata'@'%';
GRANT ALL ON tpcc_scalar.* TO 'sonata'@'%';
GRANT ALL ON scalardb.* TO 'sonata'@'%';
GRANT ALL ON coordinator.* TO 'sonata'@'%';
GRANT BINLOG_ADMIN ON *.* TO 'sonata'@'%'; -- 用于 TPC-C loader 清理 binary log
GRANT XA_RECOVER_ADMIN ON *.* TO 'sonata'@'%'; -- 用于 XA recovery
```

以下权限仅用于排障，可为方便开发和调试一同授予 `sonata` 用户：

```sql
GRANT SYSTEM_VARIABLES_ADMIN ON *.* TO 'sonata'@'%';
GRANT SELECT ON mysql.general_log TO 'sonata'@'%';
```

### PostgreSQL

Ubuntu：

```shell
apt install -y postgresql
```

macOS：

```shell
brew install postgresql@16
brew services start postgresql@16
```

切换到 `postgres` 用户并进入 `psql`：

```shell
su postgres
psql
```

执行：

```sql
ALTER SYSTEM SET listen_addresses = '*';
ALTER SYSTEM SET max_prepared_transactions = 1000;
CREATE USER sonata PASSWORD '<password>';
CREATE DATABASE sonata OWNER sonata;
```

在 `/etc/postgresql/<version>/main/pg_hba.conf` 中增加：

```text
host    sonata    sonata    0.0.0.0/0    scram-sha-256
```

### 创建辅助表

初始化 Sonata 算法使用的辅助表（Ticket 表由应用按 partition 自动创建）：

```shell
mysql < ~/sonata-server/scripts/mysql_init.sql
psql --host localhost --user sonata --dbname sonata --file ~/sonata-server/scripts/pg_init.sql
```

### 科学冲浪

如果服务器位于中国大陆，可在 `~/.m2/settings.xml` 配置合适的 Maven 镜像加速依赖下载。

## 系统配置

为获得可靠的性能数据，需要根据硬件资源和实验负载配置操作系统、数据库及应用，避免默认资源限制成为性能瓶颈。

### MySQL

```sql
SET PERSIST max_connections = 1000;
```

在 MySQL 的 systemd unit 的 `[Service]` 段中设置：

```ini
LimitNOFILE=65535
```

#### native AIO 问题

如果 MySQL 在虚拟机或容器中初始化失败，并报告 `io_setup()`、`EAGAIN` 或 native AIO 不可用，可在 `/etc/mysql/mysql.conf.d/mysqld.cnf` 的 `[mysqld]` 下临时加入：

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

### Sonata Server 配置

将示例配置文件复制为实际配置文件，并根据部署情况填写数据库连接和 Seata TC 地址等信息：

```shell
cd ~/sonata-server
cp src/main/resources/application-example.yml \
  src/main/resources/application.yml
cp src/main/resources/scalar-mysql-example.properties \
  src/main/resources/scalar-mysql.properties
cp src/main/resources/scalar-pg-example.properties \
  src/main/resources/scalar-pg.properties
```

#### Sonata 角色配置

`sonata.roles` 决定当前进程承担的角色。
部署时，为每台主机上的 Sonata Server 进程配置其承担的角色，也可以在同一进程中配置多个角色实现合并部署；单机运行时需同时承担全部三个角色。

| Role | 作用 | 数据库连接 | 与 Seata TC 通信 |
| --- | --- | --- | --- |
| `LOAD_GENERATOR` | 接收 benchmark 请求、生成负载和事务访问参数，并将事务请求发往数据库服务 | 无 | 是 |
| `MYSQL_SERVICE` | 提供 MySQL branch endpoint，可作为事务 coordinator | 仅 MySQL | 是 |
| `PG_SERVICE` | 提供 PostgreSQL branch endpoint，可作为事务 coordinator | 仅 PostgreSQL | 是 |

#### 连接池配置

Sonata 的主要 JDBC 连接使用 Hikari 连接池。
每个数据库有两个池：`hikari` 供不走 Seata XA 的 baseline 使用，`xa-hikari` 供 Seata XA 分支使用。
ScalarDB 另外创建 main、metadata 和 admin 三组 JDBC 连接池，分别用于事务、表结构元数据和 schema 管理。

示例配置使用适合单机功能测试的小连接池。
正式性能实验应根据并发度调整连接池大小，并确保数据库的 `max_connections` 能容纳所有连接到该数据库的服务的连接总数。

#### 其他

Sonata 由 `seata.sonata.enable-global-serializability` 控制是否启用，示例配置默认启用。
PostgreSQL 上每 `seata.sonata.ssi-helper-batch-size` 个分支共用一个 helper 事务，默认 50。
Sonata 的 helper 清理在启动时记录数据库中已 prepared 的 Seata 分支，等 TC 全部完成它们后，再回滚上一次运行残留的 helper 事务。

### 数据库调优

#### MySQL

可使用 MySQLTuner 复核 MySQL 配置。
旧环境使用过以下配置：

```sql
SET PERSIST innodb_buffer_pool_size = 8*1024*1024*1024;
SET PERSIST_ONLY innodb_buffer_pool_instances = 8;
SET PERSIST_ONLY innodb_log_file_size = 1*1024*1024*1024;
```

#### PostgreSQL

可使用 pgtune 和 postgresqltuner 复核 PostgreSQL 配置。
旧环境使用过以下配置：

```sql
ALTER SYSTEM SET shared_buffers = '2GB';
ALTER SYSTEM SET maintenance_work_mem = '512MB';
ALTER SYSTEM SET random_page_cost = '1.1';
ALTER SYSTEM SET effective_io_concurrency = '200';
```

## 启动与停止

### 启动

启动 Seata：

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

Seata TC 的 session store、日志和 `nohup.out` 都保存在 `$SEATA_RUNTIME_DIR`。

启动 Sonata Server：

```shell
cd ~/sonata-server
MAVEN_OPTS=-Xmx8096m ./mvnw clean spring-boot:run
```

### 停止

使用 `Ctrl+C` 停止 Sonata Server。

停止 Seata：

```shell
"$SEATA_DIR/seata-server/bin/seata-server.sh" stop
```

## 性能测试

Benchmark 的准备、参数和执行方式见 [`scripts/eval/README.md`](scripts/eval/README.md)。

在无 `sudo` 权限但可使用 rootful Docker 的环境中，多机集群部署方式见 [`scripts/deploy/README.md`](scripts/deploy/README.md)。

## TODOs

子模块中的 Seata 还有以下待处理项，暂不修改；若以后观察到对应故障，再据此定位：

- MySQL 连接关闭判断目前接受 SQLState `08003` 和 `S1009`，但 `S1009` 也可能表示其他参数错误。
  若出现 XA 回滚错误被误判为连接已关闭的情况，应根据实际异常结构收窄判断范围，不能直接忽略所有 `S1009` 错误。
- XA 分支在 `end(TMSUCCESS)` 前读取当前时间，并在 `end` 返回后用该时间检查是否超时。
  如果以后发现 `end` 执行期间分支已超时却仍继续 prepare，应改为在 `end` 成功返回后重新获取时间；目前尚未观察到该问题，暂不改变 Seata 行为。
