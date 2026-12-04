# Evaluation scripts

本目录包含 Micro 和 TPC-C 的运行与数据准备工具。

## 目录与环境

- `py/micro/`：Micro benchmark 的运行与数据准备。
- `py/tpcc/`：TPC-C benchmark 的运行与数据准备。
- `results/`：按日期和实验保存结构化结果；内容被 Git 忽略，仅保留 `.gitkeep`。

以下命令均在本目录执行。

先同步 uv 环境：

```shell
uv sync
```

## 通用规则

Micro 和 TPC-C 的测试入口分别是：

```shell
uv run python -m py.micro.run
uv run python -m py.tpcc.run
```

测试入口不管理数据库状态：每个 run 直接使用数据库中现有的数据。
数据集由各 workload 的 `prep` 入口准备，需在运行测试前单独执行：

```shell
uv run python -m py.micro.prep
uv run python -m py.tpcc.prep
```

支持快照的数据集有 dump 时从 dump 恢复，否则重新加载并 dump；不支持快照的数据集删表后重新加载。

运行参数如下：

| 参数 | 含义 |
| --- | --- |
| `--execute` | 执行实验。不带此参数时只打印运行参数计划，不发送 HTTP 请求。 |
| `--base-url` | load generator 地址，默认 `http://localhost:4778`。 |
| `--mode` | 执行模式：`NO_TXN`、`LOCAL_TXN`、`GLOBAL_TXN`、`TICKET`、`EPOXY` 或 `SCALAR`。 |
| `--warm-up`、`--measure` | 预热和测量阶段的秒数。 |
| `--interval` | 吞吐时间线的统计间隔秒数；可为小数。 |
| `--sweep PARAM=V1,V2` | 将 benchmark 请求参数设为 sweep 维度，可重复指定多个维度，每个参数组合对应一个 run。`PARAM` 是请求参数名（如 `concurrency`、`tableSize`），任何请求参数都可 sweep，同一参数不能既给 flag 又 sweep。 |
| `--offered-load N` | 以 open loop 运行，每秒到达 N 个 workflow。 |
| `--exp-name` | 设置实验目录名称。 |
| `--results-root` | 设置结果根目录。 |

### 结果目录

每次带 `--execute` 的脚本调用都会创建一个实验目录：

```text
results/YYYY-MM-DD/HHMMSS_<name>/
├── command.txt
├── runs.jsonl
├── summary.csv
├── timeline.csv
└── console.log
```

`runs.jsonl` 每行保存一次 run 的 benchmark 请求、HTTP 状态和原始 JSON 响应，作为原始结果记录；失败的 run 也会写入。
`summary.csv` 每个 run 一行，保存请求参数及吞吐率、延迟等汇总指标。
`timeline.csv` 保存各 run 的吞吐时间线，每个 interval 一行，通过 `run_index` 区分 run。
`console.log` 保存本次脚本调用的终端输出。
`command.txt` 保存复现命令和 Git commit。

### ScalarDB 注意事项

ScalarDB 3.14 的 JDBC 连接池不会仅根据 `min_idle` 在应用启动时预建连接，而是随请求按需增长；`max_idle` 控制已创建的空闲连接可保留的数量。
因此 SCALAR 模式可能需要更长的预热时间。

## Micro

Micro 的专用参数如下：

| 参数 | 含义 |
| --- | --- |
| `--table-size` | 每张表的记录数，默认 1000。 |
| `--branches-per-txn` | 每个事务的 branch 数，默认 1。第 `i` 个 branch 访问第 `i` 张表，因此表数量（见下文）需大于或等于 `--branches-per-txn`。 |
| `--reads-per-branch` | 每个 branch 的读取记录数，默认 5。 |
| `--writes-per-branch` | 每个 branch 的写入记录数，默认 5。 |
| `--concurrency N` | 以 closed loop 运行，并发度为 N。 |
| `--pg-percentage` | branch 分配到 PostgreSQL 的概率（百分比），默认 50。 |
| `--skewness` | 数据访问倾斜参数，默认 0.5。 |

`--offered-load` 和 `--concurrency` 必须且只能设置一个，通过 flag 或 `--sweep` 均可。

### 数据准备

`py.micro.prep` 的参数为 `--mode`、`--table-count`（默认 1）和 `--table-size`（默认 1000）。
只要现有表的记录数和表数量大于或等于运行要求，即可直接复用，不影响测试结果。

ScalarDB 的数据加载较慢，因此只有 `SCALAR` 支持快照；其他 mode 每次都删表后重新加载。

## TPC-C

TPC-C 的专用参数如下；通用参数见前表。

| 参数 | 含义 |
| --- | --- |
| `--terminals N` | terminal 数 N。Closed loop 下每个 terminal 对应一个 worker thread，此参数同时控制并发数；open loop 仅用于将产生的事务请求轮流分配给各 terminal。 |
| `--warehouse-count` | warehouse 数，默认 10。 |
| `--partition-count` | partition 数，默认 10；设为 0 时使用 warehouse 数。 |
| `--pg-percentage` | PostgreSQL 分区比例（百分比），默认 50。 |
| `--remote-item-chance` | New-Order 中每个 item 从远程 warehouse 取货的概率（百分比），默认 1。 |
| `--new-order-percentage` | New-Order 事务占比（百分比），默认 45。 |
| `--payment-percentage` | Payment 事务占比（百分比），默认 43。 |
| `--order-status-percentage` | Order-Status 事务占比（百分比），默认 4。 |
| `--delivery-percentage` | Delivery 事务占比（百分比），默认 4。 |
| `--stock-level-percentage` | Stock-Level 事务占比（百分比），默认 4。 |

注意事项：

- 五类事务占比参数之和必须为 100。
- 若要同时使用 MySQL 和 PostgreSQL，至少需要 2 个 warehouse，且分区配置须使两端均分配到数据。

### 数据准备

`py.tpcc.prep` 的参数为 `--mode` 和 `--warehouse-count`（默认 10）。
不同 mode 使用和生成的数据库快照分为以下三类：

| 类别 | mode | dump 内容 |
| --- | --- | --- |
| JDBC | `NO_TXN`、`LOCAL_TXN`、`GLOBAL_TXN`、`TICKET` | MySQL JDBC 和 PostgreSQL JDBC |
| EPOXY | `EPOXY` | MySQL EPOXY、PostgreSQL EPOXY，以及额外使用的 PostgreSQL JDBC |
| ScalarDB | `SCALAR` | MySQL ScalarDB 和 PostgreSQL ScalarDB |

正常 run 会修改数据，且订单类表会持续增长。
不过，一般情况下只要 warehouse 数和数据集类别不变，后续运行通常可以复用现有数据状态，性能受表增长影响较小。

## 使用数据库目录快照进行测试状态恢复

`scripts/deploy/ansible` 下的 `snapshot-utils.yml` 以文件拷贝的方式保存和恢复 MySQL、PostgreSQL 和 Seata TC 的数据目录，比重新加载数据集快得多：

```shell
ansible-playbook playbooks/snapshot-utils.yml --tags save -e snapshot=<NAME>
ansible-playbook playbooks/snapshot-utils.yml --tags restore -e snapshot=<NAME>
```

其中，保存和恢复只拷贝目录，不管理容器。
不同 NAME 的快照会放在不同目录，随后可以根据测试需求恢复。
执行前必须先用 `stop.yml` 停止集群，执行后再用 `deploy.yml` 启动。
为了避免不必要的磁盘占用，停止集群前可在 MySQL 和 PostgreSQL 上分别执行 `scripts/deploy/mysql_shrink_logs.sql` 和 `scripts/deploy/pg_shrink_logs.sql`，去掉快照里与数据无关的几 GB 日志；`snapshot-utils.yml --tags shrink-logs` 会在集群上执行这两个脚本。

除了 `save` 和 `restore`，它还支持 `list`、`clear-data` 和 `shrink-logs` 三个 tag，目前用于 `py.tpcc.prepare_snapshots` 脚本。

`py.tpcc.run` 和 `py.micro.run` 的 `--snapshot NAME` 在每个 run 之前依次停止集群、恢复快照并重新部署，使每个 run 都从同一个快照开始。
注意，一次调用只能指定一个快照，因此跨数据集类别的 sweep（例如同时扫 `GLOBAL_TXN` 和 `EPOXY`）需按类别分开调用，或使用同时包含各类别数据集的快照。

### TPC-C 的快照

`py.tpcc.prepare_snapshots` 脚本为每个数据集类别和 warehouse 数准备一个名为 `tpcc-<jdbc|epoxy|scalar>-<warehouse 数>` 的快照，已存在的快照会跳过。
它会删除集群现有的数据，结束后集群处于停止状态：

```shell
uv run python -m py.tpcc.prepare_snapshots --execute --categories jdbc epoxy scalar --warehouse-counts 2 4 10 40
```

### Micro 的快照

Micro 的快照要手动准备，因为刚加载完的表不能直接作为起点。
PostgreSQL 上刚加载的表每页都是满的，更新做不成 HOT，会在主键索引页上产生大量 serializable 冲突，开 Sonata 时尤其明显。
表要在负载下膨胀并被 autovacuum 处理过几轮才会稳定，在此之前 run 的结果波动很大、不稳定。

准备步骤如下，快照按 `micro-<类别>-<表大小>-<表数>` 命名，表数取要测的最大 branch 数：

1. 用 `stop.yml`、`snapshot-utils.yml --tags clear-data` 和 `deploy.yml` 从空数据启动集群，部署时开启 Sonata，使 dummy 表一起进入稳态。
2. 用 `py.micro.prep` 加载数据。
3. 以 `GLOBAL_TXN` (sonata enabled) 和等于表数的 branch 数连续运行 `py.micro.run`，期间不要再执行 `py.micro.prep`。
   一直跑到 PostgreSQL 上各表的页数不再增长、更新几乎全部是 HOT 更新为止。
4. 在各节点上用 `docker compose stop` 停掉 Sonata 服务，确认 `pg_prepared_xacts` 和 MySQL 的 `xa recover` 都为空，再在 PostgreSQL 上执行一次 `VACUUM`。
5. 依次执行 `snapshot-utils.yml --tags shrink-logs`、`stop.yml` 和 `snapshot-utils.yml --tags save -e snapshot=<NAME>`。

以 8 张 100 万行的表为例，并发 100 下约需 2 小时，稳定时各表约为刚加载时的 1.7 倍。
