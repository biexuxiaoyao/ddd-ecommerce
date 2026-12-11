# Docker 化运行与资源实验

给 JVM 加上**可观测的资源边界**。目的不是"上生产"，而是让 OOM 与性能这两个域从"看理论"变成"能复现"。

- 容器内存上限 → 区分 `OOMKilled(137)` 与 `OutOfMemoryError`
- CPU 配额 → 观察 `nr_throttled` 与 P99 尖刺

所有实验都在 `deploy.resources.limits` 内运行，**超限只会杀容器，不会拖垮宿主机**。

---

## 0. 架构：中间件全部复用共享栈

本项目**不自带任何中间件**。只有应用进程由 `compose.yaml` 管理。

| 依赖 | 由谁提供 | 本项目如何连接 |
|---|---|---|
| PostgreSQL 16 | 宿主机长期运行的 `postgres` 容器（`127.0.0.1:5432`，非 db-stack） | `host.docker.internal:5432/ddd_ecommerce_dev` |
| Redis 7.4 | **db-stack** | 加入 `db-stack_default` 网络，用服务名 `redis:6379` + 密码 |
| Kafka 3.9 | **db-stack**（`--profile kafka`） | 同网络 `kafka:9094`（INTERNAL）；宿主机侧 `127.0.0.1:9092`（EXTERNAL） |
| MySQL / Neo4j / RocketMQ | db-stack | 本项目不用 |

db-stack 位置：`~/Projects/active/scripts/docker-db-stack/docker-compose.yml`

拓扑长这样——注意**两个不同的网络**，这是最容易配错的地方：

```mermaid
flowchart LR
    subgraph project["本项目 · ddd-ecommerce_default"]
        APP["app<br/>:8080"]
        VIEW["order-view<br/>:8092"]
        PROV["payment-provider<br/>:8091"]
    end

    PGC[("postgres<br/>发布到宿主机 127.0.0.1:5432")]

    subgraph stack["共享栈 · db-stack_default（external）"]
        REDIS[("redis:6379")]
        KAFKA{{"kafka<br/>INTERNAL 9094"}}
    end

    APP -->|"host.docker.internal:5432"| PGC
    APP -->|"redis:6379 + 密码"| REDIS
    APP -->|"kafka:9094"| KAFKA
    VIEW -->|"kafka:9094"| KAFKA

    classDef appbox fill:#e8f3ff,stroke:#1677ff,stroke-width:2px,color:#0b3d91
    classDef ownpg  fill:#fff4e6,stroke:#d48806,stroke-width:2px,color:#7a4f00
    classDef mw     fill:#eaf7e6,stroke:#389e0d,stroke-width:1.5px,color:#1f5c07

    class APP,VIEW,PROV appbox
    class PGC ownpg
    class REDIS,KAFKA mw
```

> 配色：蓝=本项目进程，橙=直连的 PostgreSQL，绿=用到的共享中间件。
> db-stack 里还有 mysql / neo4j / rocketmq，本项目不接（见上表）。

两条连接规则：

- **PostgreSQL** 落在宿主网络，容器要经 `host.docker.internal` 访问（`pg_hba` 对非本地网段要求密码）；
- **Redis / Kafka** 在 `db-stack_default` 里，用**服务名**访问，不要走 `host.docker.internal`。

```bash
# 确保共享中间件在跑
docker compose -f ~/Projects/active/scripts/docker-db-stack/docker-compose.yml up -d
docker ps --format '{{.Names}}\t{{.Status}}' | grep -E 'postgres|redis'
```

> 共享 PostgreSQL 里已经有 `ddd_ecommerce_dev`（还有 `ddd_credit` / `ddd_erp`），
> 属于 ddd-* 系列共用的开发库。不要为单个项目再起一套。

---

## 1. 前置：生成凭据

密码不写进任何进版本库的文件。用脚本从本地凭据生成 `.env`（已加入 `.gitignore`，600 权限）：

```bash
cd ddd-ecommerce
mvn -DskipTests package          # 构建四个 fat jar（镜像只负责打包）
bash docs/labs/docker/init-env.sh
```

`init-env.sh` 的取值优先级：

| 变量 | 来源 |
|---|---|
| `POSTGRES_USER` | 固定 `world_engine`（共享 PG 的超级用户） |
| `POSTGRES_PASSWORD` | macOS Keychain `db-postgresql` |
| `REDIS_PASSWORD` | **db-stack 的 `.env`（真相来源）**，读不到才退到 Keychain `db-redis` |

### 坑 0：Keychain 里的 Redis 密码可能是过期的

2026-12-09 实测：Keychain `db-redis` 长度 14，而 db-stack 容器实际使用的 `REDIS_PASSWORD` 长度 11。
照 Keychain 配置的症状很有迷惑性：

- TCP 层**能连通**（`/dev/tcp/redis/6379` 成功）
- 但 `/actuator/health` 是 **DOWN**
- 缓存**永远写不进去**，且日志里只有 DEBUG 级提示

**结论：容器用哪个密码，就以哪个文件为准。** 顺带建议把 `~/.config/shared-memory/SYSTEM.md`
里的 `keychain://db-redis` 一并修正。

---

## 2. 起停

```bash
docker compose up -d app                   # 应用 + 连共享 PG/Redis
docker compose --profile provider up -d    # 模拟支付渠道（8091）
docker compose --profile view up -d        # 查询投影（8092，需 kafka）
docker compose down                        # 只停应用，共享中间件不受影响
```

宿主机端口（中间件端口由 db-stack / postgres 各自独占，本项目不发布）：

| 服务 | 宿主机 |
|---|---|
| app | 8080 |
| payment-provider（profile） | 8091 |
| order-view（profile） | 8092 |

验证：

```bash
curl -s localhost:8080/api/products | head -c 200
curl -s localhost:8080/actuator/health      # 期望 {"status":"UP"}
```

---

## 3. 三个必须知道的坑（均为本机实测）

### 坑 1：`OOMKilled` ≠ `OutOfMemoryError`

| | 容器内存超限 | 堆耗尽 |
|---|---|---|
| 谁动手 | **Linux 内核（cgroup）** | JVM |
| 退出码 | **137**（SIGKILL） | 1 或正常退出 |
| 有无 Java 异常 | **没有任何堆栈** | `java.lang.OutOfMemoryError: Java heap space` |
| 能否留堆转储 | 不能 | 能（若开了 `HeapDumpOnOutOfMemoryError`） |
| 排查入口 | `docker inspect` 的 `OOMKilled=true` | hprof + MAT |

### 坑 2：堆大小 ≠ 容器内存（本机实测）

容器**不写 `-Xmx`**、`MaxRAMPercentage` 保持默认 25% 时：

| 容器 `--memory` | 实际 `MaxHeapSize` | 符合"25%" |
|---|---|---|
| 256m | **126 MB** | ❌（应为 64） |
| 320m | **126 MB** | ❌ |
| 384m | **126 MB** | ❌ |
| 448m | **126 MB** | ❌ |
| 512m | 128 MB | ✅ |
| 1g | 256 MB | ✅ |
| 2g | 512 MB | ✅ |

256m 下加 `-XX:MaxRAMPercentage=10` 或 `-XX:MaxRAM=256m` **都无效**，堆仍是 126 MB；只有 `-Xmx64m` 生效。

> 环境：Docker Desktop(macOS) + Temurin 17.0.21.1，cgroup v2 已正确识别
> （`-XshowSettings:system` 显示 `Memory Limit: 256.00M`）。根因未完全定位，但结论可靠。

**永远显式写 `-Xmx`，或先实测：**

```bash
docker run --rm --memory=256m eclipse-temurin:17-jdk \
  java -XX:+PrintFlagsFinal -version | grep MaxHeapSize
```

### 坑 3：`server.address` 写死成 `127.0.0.1`

`order-view` 与 `payment-provider` 的 `application.yml` 都把监听地址绑在 `127.0.0.1`，
容器里只有回环可达，**Docker 端口映射会失效**。`compose.yaml` 已用 `APP_ARGS` 覆盖为 `0.0.0.0`。

---

## 4. 实验一：JVM 自己抛 OOME（可分析）

```bash
docker compose -f compose.lab.yaml run --rm oom-heap
```

实测输出：

```
maxHeap(-Xmx)  = 96 MB
chunkMb        = 8 MB
---- 开始分配 ----
持有   80 MB / 上限   96 MB (已用   83 MB)
java.lang.OutOfMemoryError: Java heap space
Dumping heap to /dumps/java_pid1.hprof ...
Heap dump file created [128414642 bytes in 0.279 secs]
```

要点：**进程没被内核杀**，异常栈完整，留下 122 MB 的 hprof。

```bash
docker run --rm -v ddd-ecommerce_dumps:/dumps alpine ls -lh /dumps
docker run --rm -v ddd-ecommerce_dumps:/dumps -v "$PWD":/out alpine cp /dumps/java_pid1.hprof /out/
```

---

## 5. 实验二：堆大小与容器内存的错配

```bash
docker compose -f compose.lab.yaml run --rm oom-default-percent
```

实测 `maxHeap = 121~126 MB`，而不是直觉上的 64 MB。看到这个数字，坑 2 就记住了。

---

## 6. 实验三 / 四：内核杀进程、CPU 节流

```bash
# 内核 SIGKILL
docker compose -f compose.lab.yaml up --abort-on-container-exit oom-cgroup
docker inspect ddd-ecommerce-oom-cgroup-1 --format 'ExitCode={{.State.ExitCode}} OOMKilled={{.State.OOMKilled}}'
```

实测：

```
maxHeap(-Xmx)  = 989 MB        ← JVM 以为自己有 1GB
持有  400 MB / 上限 989 MB
exited with code 137
ExitCode=137 OOMKilled=true
```

容器 256m、堆 989MB，中间 700 多 MB 的缺口要装 metaspace + 线程栈 + 直接内存 + GC 结构。
**这就是"容器 512m 却写 `-Xmx512m` 必死"的机制。**

```bash
# CPU 配额
docker compose -f compose.lab.yaml up -d cpu-throttle
sleep 12
docker stats --no-stream ddd-ecommerce-cpu-throttle-1
docker exec ddd-ecommerce-cpu-throttle-1 cat /sys/fs/cgroup/cpu.stat
```

实测：

```
CPU %          = 49.16%
cpu.max        = 50000 100000    ← 每 100ms 只给 50ms
nr_periods     = 142
nr_throttled   = 140             ← 98% 的周期被节流
throttled_usec = 49612134        ← 累计强制等待 49.6 秒
```

4 线程抢 4 核、实际给 0.5 核 → 几乎每周期都被节流，每次挂起最长 100ms。
**这就是"同样代码，容器里 P99 比物理机差"的根因。**

---

## 7. Kafka：双监听器（已配置）

db-stack 的 kafka 现已配置**双监听器**，宿主机和容器都能连：

| 客户端位置 | 地址 | 监听器 |
|---|---|---|
| 宿主机（`java -jar` / 本机脚本） | `127.0.0.1:9092` | EXTERNAL |
| 同网络容器（compose 里的应用） | `kafka:9094` | INTERNAL |

```yaml
KAFKA_LISTENERS: CONTROLLER://:9093,INTERNAL://:9094,EXTERNAL://:9092
KAFKA_ADVERTISED_LISTENERS: INTERNAL://kafka:9094,EXTERNAL://127.0.0.1:9092
KAFKA_LISTENER_SECURITY_PROTOCOL_MAP: CONTROLLER:PLAINTEXT,INTERNAL:PLAINTEXT,EXTERNAL:PLAINTEXT
KAFKA_INTER_BROKER_LISTENER_NAME: INTERNAL
KAFKA_CONTROLLER_QUORUM_VOTERS: 1@127.0.0.1:9093
```

### 坑 4：容器里误用 9092 会"连上又断开"

EXTERNAL 监听器绑在所有网卡上（`EXTERNAL://:9092`），所以容器连 `kafka:9092`
**握手是成功的**；但 broker 随后把 `127.0.0.1:9092` 通告给客户端，
客户端于是去连自己的 localhost → 失败。

日志特征：

```
Connection to node 1 (/127.0.0.1:9092) could not be established.
```

看到这个就说明用错了监听器——容器内必须用 `kafka:9094`。

### 验证

```bash
# 通道 A：容器内（INTERNAL）
docker run --rm --network db-stack_default apache/kafka:3.9.1 \
  /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:9094 --list

# 通道 B：宿主机侧（EXTERNAL）
docker exec kafka /opt/kafka/bin/kafka-broker-api-versions.sh \
  --bootstrap-server 127.0.0.1:9092
```

### 端到端

```bash
docker compose -f ~/Projects/active/scripts/docker-db-stack/docker-compose.yml \
  --profile kafka up -d kafka
APP_PROFILES=postgres,redis,kafka docker compose up -d app
docker compose --profile view up -d order-view

# 下单 → 支付 → Outbox 投递 → Kafka → order-view 投影
```

实测通过：`t_order_paid_outbox` 状态变为"已投递"，
`GET http://127.0.0.1:8092/api/paid-orders/{orderId}` 返回投影记录，
且 `OrderPaidRelay` 的日志里带完整 `traceId`。

---

## 8. 和 Arthas 衔接

```bash
# 把 arthas 拷进容器
docker cp arthas-boot.jar ddd-ecommerce-app-1:/tmp/
docker exec -it ddd-ecommerce-app-1 sh -c 'cd /tmp && java -jar arthas-boot.jar 1'
```

容器内 `profiler`（火焰图）注意事项：

- async-profiler 需要 perf 事件。默认 seccomp 下通常可用；若报错，加 `--cap-add=SYS_ADMIN`
  或 `--security-opt seccomp=unconfined`（仅实验环境）。
- 取火焰图：`docker cp ddd-ecommerce-app-1:/tmp/arthas-output ./arthas-output`

```bash
# 容器内
profiler start
# 另一边压测
python3 docs/labs/checkout_load.py --workers 24 --orders 600 --warmup 40
profiler stop --format html
```

GC 日志已默认开启（见 `Dockerfile` 的 `JAVA_OPTS`），落在 `dumps` 卷：

```bash
docker run --rm -v ddd-ecommerce_dumps:/dumps alpine head -40 /dumps/gc.log
```

---

## 9. macOS 的额外说明

- Docker Desktop 跑在 LinuxKit **虚拟机**里，本机分配是 **10 CPU / 8 GB**。
  `--memory` / `--cpus` 在这个 VM 内部生效；容器超限只杀容器，VM 不会崩。
- 但若同时开 Kafka（~1GB）+ 多个压力容器，**VM 本身会吃紧**，表现为整体变慢而不是容器被杀。
  做资源实验前先 `docker stop kafka`。
- macOS 的 `--cpus` 精度不如 Linux 原生 cgroup，看 `nr_throttled` 趋势即可，不要苛求 1%。

---

## 10. 清理

```bash
docker compose -f compose.lab.yaml down    # 停实验容器
docker compose down                        # 停应用（共享中间件不受影响）
docker compose down -v                     # 连 H2 数据卷一起删
docker volume rm ddd-ecommerce_dumps       # 删堆转储
```

**不要**去动 `db-stack` 的容器和卷——那是所有项目共用的。
