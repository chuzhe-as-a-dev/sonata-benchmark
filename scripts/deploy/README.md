# Docker + Ansible 多机部署

本流程面向可通过 SSH 访问、且用户无需 `sudo` 即可使用 rootful Docker 的实验集群。
Ansible 分发镜像和配置，Docker Compose 管理各节点的容器。

## 前置条件

- 控制机安装 SSH、Python 3、Ansible、Docker，以及构建 Seata 和 Sonata Server 所需的 [Java 25 环境](../../README.md#java-25)。
- 目标机安装 Python 3 和 Docker，目标用户可直接执行 `docker info`。
  无需预装 Compose 插件，部署脚本会自动将其安装到用户目录。
- 各节点需挂载本地数据盘（默认 `/scratch`），SSH 用户需能在其下创建自己的目录。
- 节点间允许访问 TCP `4778`、`3306`、`5432`、和 `8091`。

## 1. 构建镜像

在仓库根目录执行：

```shell
git submodule update --init dependency/seata
./scripts/deploy/build-image.sh
```

脚本先通过 `scripts/build-seata.sh` 增量构建当前 Seata 子模块，在本机打包 Sonata Server，再使用本机 Docker 构建 `sonata-server:cluster` 和 Seata TC 镜像 `sonata-seata:cluster`。
两个镜像的归档都保存在 `scripts/deploy/.artifacts/`。
构建完成后，若镜像未变化，则跳过导出和压缩，保留现有归档。

## 2. 配置节点和资源

```shell
cd scripts/deploy/ansible
cp inventories/inventory.example.yml inventories/inventory.yml
cp inventories/group_vars/all.example.yml inventories/group_vars/all.yml
```

### 节点与组件

一个节点可部署多个组件：

| Component | 服务 |
| --- | --- |
| `mysql-db` | MySQL |
| `postgres-db` | PostgreSQL |
| `seata` | Seata TC |
| `mysql-service` | Sonata `MYSQL_SERVICE` |
| `postgres-service` | Sonata `PG_SERVICE` |
| `load-generator` | Sonata `LOAD_GENERATOR` |

在 `inventory.yml` 中设置 SSH 用户（`ansible_user`）、节点名、各节点要部署的组件（`components`）及数据库、Sonata 服务和 Seata TC 的地址。
若节点名无法直接用于 SSH 连接，可在该节点下添加 `ansible_host`，指定实际的 IP 地址或域名。

Sonata 组件都监听 `4778` 端口，同一节点只能部署一个。

### 各组件配置

各组件的镜像、端口和资源参数等运行时配置统一设置在 `inventories/group_vars/all.yml` 中。
示例配置面向并发度 1000、约 252 GiB 内存的实验环境，其他环境需按实际情况调整。

#### 内存相关配置

| 配置项 | 示例值 | 含义 |
| --- | --- | --- |
| `sonata_java_tool_options` | `-Xms8g -Xmx8g` | 固定 Sonata heap 为 8 GiB。 |
| `seata_jvm_xms`、`seata_jvm_xmx` | `8g` | 固定 Seata heap 为 8 GiB。 |
| `mysql_innodb_buffer_pool_size` | `32G` | MySQL InnoDB buffer pool 大小。 |
| `postgres_shared_buffers` | `32GB` | PostgreSQL 共享数据缓存大小。 |
| `postgres_shm_size` | `36g` | PostgreSQL 容器的共享内存大小。 |
| `postgres_effective_cache_size` | `128GB` | 供 PostgreSQL 查询规划器使用的可用缓存容量估计值，不会据此分配内存。 |
| `postgres_wal_buffers` | `64MB` | PostgreSQL WAL 缓冲区大小。 |

#### 并发容量配置

| 配置项 | 示例值 | 含义 |
| --- | --- | --- |
| `sonata_tomcat_max_connections` | 3000 | Tomcat 入站连接数上限。 |
| `sonata_http_max_connections` | 1500 | 每个 Sonata 进程到每个目标服务的出站 HTTP 连接数上限。 |
| `sonata_hikari_pool_size`、`sonata_hikari_min_idle` | 1500 | 固定每个 Hikari 数据库连接池的连接数（每个数据库有 XA 分支和不走 XA 的 baseline 两个池）。 |
| `scalar_main_pool_size`、`scalar_main_pool_min_idle`、`scalar_main_pool_max_idle` | 1500 | 固定 ScalarDB 的 main 连接池容量。 |
| `mysql_max_connections`、`postgres_max_connections` | 6000 | MySQL、PostgreSQL 实例各自允许的最大连接数。 |
| `postgres_max_prepared_transactions` | 1500 | PostgreSQL 实例可同时保留的 prepared transaction 数量上限。 |

Sonata 的 HTTP 请求、Seata TC 的 RPC 请求和 RM 的二阶段回调都由 virtual thread 处理，线程数无需随并发度配置。

记 benchmark 并发 worker 数为 `C`，按上述三进程部署和普通 XA 保守估算，容量配置需满足以下关系，并留出余量：

- 各目标服务的 HTTP 出站连接池容量均应大于 `C`。
- Tomcat 入站连接数上限至少为三个来源进程面向该服务的出站连接池容量之和，保守估计为 `3C`。
- Hikari 数据库连接池容量大于 `2C`；仅运行 Micro 时可按大于 `C` 配置。
- 数据库连接上限至少为 Hikari 池容量加运维预留连接数。
- PostgreSQL prepared transaction 上限应容纳该实例上所有并发事务同时保留的 XA prepared 分支。

具体估算方法见[并发容量与超时配置推导](capacity-and-timeouts.md)。
大幅增加连接池容量时，还需确认数据库和操作系统的连接相关限制不会成为瓶颈。

#### 超时相关配置

| 配置项 | 示例值 | 含义 |
| --- | --- | --- |
| `db_lock_wait_timeout_s` | `60` | 单次锁等待超时秒数：MySQL 的 InnoDB 行锁和元数据锁，PostgreSQL 的 `lock_timeout`。 |
| `postgres_deadlock_timeout` | `1s` | PostgreSQL 开始检查死锁前的锁等待时长。 |
| `seata_global_transaction_timeout_ms` | `300000` | Seata 全局事务超时毫秒数，`GLOBAL_TXN` 等使用 Seata 的模式共用。 |
| `timeout_margin` | `0.1` | 派生超时比其依据的超时多出的比例。 |
| `sonata_retry_delay` | `1s` | load generator 的请求发不到入口服务或收不到回复时，重跑该工作流前的等待。 |

其余超时由服务端按 `timeout_margin` 派生：服务间工作流请求的读超时和 run 结束后等待在途事务的时长都是全局事务超时的 1 + margin 倍。

## 3. 部署与检查

以下 Ansible 命令均在 `scripts/deploy/ansible` 下执行。

```shell
ansible-playbook playbooks/deploy.yml
ansible-playbook playbooks/status.yml
```

部署会重新生成配置，并将本地构建的 Sonata 和 Seata TC 镜像归档分发、加载到需要它们的节点，无需镜像仓库。
配置默认保存在目标用户的 `~/sonata-cluster/<inventory_hostname>`，避免节点通过 NFS 共享 home 时配置互相覆盖。

传输的镜像归档暂存于节点本地 `/tmp`。
目标节点已有相同镜像时，跳过传输和加载。
数据库镜像由目标节点拉取。
每次部署都会重建 Sonata 容器；数据库和 Seata TC 容器仅在镜像或服务定义变化时重建。
数据库容器首次初始化数据目录时会创建 `sonata` 用户；每次部署都会重新执行 `scripts/mysql_init.sql` 和 `scripts/pg_init.sql`，使已有数据库的表保持最新。
这两个脚本只创建缺失的表，已有表的列变化需要清空对应数据目录后重新部署。

容器的数据目录都是 `all.yml` 中 `sonata_volume_root` 下的子目录，默认为 `/scratch/<远端用户名>/sonata/volumes/`。
`sonata_volume_root` 必须是节点本地磁盘，不要指向共享 home/NFS。

每次 `ansible-playbook` 调用有一个总期限，由 `all.yml` 中的 `run_timeout` 设定，默认 300 秒。
正常的调用应远早于期限结束；预期耗时确实更长时，用 `-e run_timeout=<秒数>` 放宽。

## 4. 更新与停止

修改配置后重新运行 `deploy.yml`。
修改代码后先重新构建镜像，再运行 `deploy.yml`。
部署会停止并删除节点上不再属于 `components` 的组件容器。

停止容器并保留数据：

```shell
ansible-playbook playbooks/stop.yml
```

## 排障

在目标节点进入部署目录，查看容器状态和日志；将 `<inventory_hostname>` 替换为 inventory 中的节点名：

```shell
cd ~/sonata-cluster/"<inventory_hostname>"
docker compose ps
docker compose logs --tail=200 mysql-service
docker compose logs --tail=200 postgres-service
docker compose logs --tail=200 seata
```
