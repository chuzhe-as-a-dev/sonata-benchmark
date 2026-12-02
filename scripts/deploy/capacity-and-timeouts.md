# 并发容量与超时配置推导

## 并发容量

假设部署三个独立的 Sonata JVM 进程，分别运行 `LOAD_GENERATOR`、`MYSQL_SERVICE` 和 `PG_SERVICE`。
记 load generator 的并发 worker 总数为 `C`。
涉及 XA 时，假设 branch 结束后归还连接，不计后台恢复。

### HTTP 连接

Micro 的 entry 通过 HTTP 串行调用 branch，TPC-C 则在访问其他 partition 时发起 HTTP branch 请求。
每个请求由一个 virtual thread 处理，因此 Tomcat 只需限制入站连接数。

每个 Sonata 进程向同一目标服务同时发出的请求不超过 `C`。
每个请求需要一条出站连接，因此每个目标的出站连接池上限在 `C` 的基础上增加 50% 余量，设为 `1.5C`。

每个 Sonata 数据库服务都可能接收三个 Sonata 进程的连接，包括自身发起的 branch 请求所用的连接。
按三个来源的出站池全部建满计算，入站连接上限设为 `3 × 1.5C = 4.5C`，其中已包含池中保留的空闲 keep-alive 连接。

| 配置项 | 保守配置值 |
| --- | --- |
| `sonata_http_max_connections` | `1.5C` |
| `sonata_tomcat_max_connections` | `4.5C` |

### XA 连接

Micro 的 entry 只做串行调度，每个 worker 同时最多占用一条 branch 数据库连接，业务连接数上界为 `C`。
TPC-C 的 entry 等待 branch 时仍持有数据库连接，两者可落在同一服务，因此业务连接数上界为 `2C`。

每个 worker 的 begin、分支注册和 commit/rollback 依次同步完成，因此等待 TC 处理或正由 TC 处理的请求总数不超过 `C`。
二阶段中，TC 默认串行回调同一事务的分支，每次回调借用一条数据库连接，结束后归还连接，因此二阶段数据库连接数的上界为 `C`。
TC 的请求和 RM 的回调都由 virtual thread 处理，无需配置线程数。

同一 worker 的业务连接在二阶段前已归还，因此连接池容量按两阶段连接数上界中的较大者计算。
增加 50% 余量后，Micro 和 TPC-C 的 Hikari 池容量分别设为 `1.5C`、`3C`。

| 配置项 | Micro | TPC-C |
| --- | --- | --- |
| `sonata_hikari_pool_size`、`sonata_hikari_min_idle` | `1.5C` | `3C` |

### 数据库连接上限与 prepared 容量

每个数据库对应两个 Hikari 池，XA 分支和不走 XA 的 baseline 各一个，容量相同；最小空闲连接数与池上限相等时，池会建满连接，空闲连接也占用数据库连接名额。
因此，另为运维预留 `R` 条连接，数据库连接上限至少为 Micro 的 `3C + R` 或 TPC-C 的 `6C + R`。

XA 分支完成一阶段后进入 prepared 状态，归还连接后仍占用 prepared 名额。
Micro 每个事务有 `B` 个分支，按全部落在同一 PostgreSQL 实例估算，`C` 个并发事务最多保留 `C × B` 个 prepared 分支，加 50% 余量得到 `1.5 × C × B`。

TPC-C 按远程 warehouse 都位于其他 partition 估算。
New-Order 平均有 10 条 order line，默认 remote item 概率为 1%，远程分支数的期望不超过 `10 × 1% = 0.1`，加上本地分支后不超过 `1.1`。
Payment 访问远程 warehouse 的概率为 15%，分支数的期望为 `1.15`；其余三类事务不产生 XA prepared 分支，因此任意事务配比均按每个事务 `1.15` 个 XA 分支估算。
按这些分支全部处于 prepared 状态且落在同一 PostgreSQL 实例估算，加 50% 余量得到 `1.5 × 1.15C = 1.725C`。

| 配置项 | Micro | TPC-C |
| --- | --- | --- |
| `mysql_max_connections`、`postgres_max_connections` | `3C + R` | `6C + R` |
| `postgres_max_prepared_transactions` | `1.5 × C × B` | `1.725C` |

## 超时预算

记数据库单次锁等待超时为 `T_db`。
`T_db` 应大于正常 SQL 执行耗时，用于打破跨数据库死锁。

全局事务超时 `T_g` 是独立设置的实验变量；为让数据库锁等待超时优先触发，应满足 `T_g ≥ (1 + m) T_db`，`m` 为 `timeout_margin`。
凡是等待一个全局事务结束的时长，都取 `(1 + m) T_g`。

| 配置项 | 含义 | 配置值 |
| --- | --- | --- |
| `db_lock_wait_timeout_s` | 数据库单次锁等待超时。 | `T_db` |
| `seata_global_transaction_timeout_ms` | Seata 全局事务超时。 | `T_g ≥ (1 + m) T_db` |
| `timeout_margin` | 派生超时的裕量比例。 | `m` |

### 其他参数

以下参数无法直接由上述基准推导，需根据实际经验和测试结果确定。

**开始检查死锁前的等待时间**（`postgres_deadlock_timeout`）

不能设为 0，最小为 1 ms，PostgreSQL 默认值为 1 s，可通过部署配置调整。

**自动 checkpoint 的最大时间间隔**

PostgreSQL 16 默认为 5 min，目前不可配置，后续有需要可调整部署脚本来支持。

**TC 等待一次 RM 回调的超时**

Seata 默认为 15 秒，目前不可配置，后续有需要可调整部署脚本来支持。

**TM 等待一次 TC 请求的超时**

Seata 默认为 30 秒，目前不可配置，后续有需要可调整部署脚本来支持。

**RM 等待一次 TC 请求的超时**

Seata 默认为 15 秒，目前不可配置，后续有需要可调整部署脚本来支持。

