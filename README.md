# DDD 电商平台后台服务（教学案例）

> 一个以**领域驱动设计（DDD）**为核心、严格遵循**四层架构**的电商后台服务，用最小的代码量把 DDD 的战略设计与战术设计"每一项"都落到可运行的代码上。
>
> 技术栈：Java 17 · Spring Boot 3.5.16 · Spring AI 1.1.8 · Spring Data JPA / Hibernate 6.6 · H2 · PostgreSQL ·
> Redis · Kafka · Flyway · Resilience4j · Caffeine · Lombok · JUnit 5（精确版本见 2.1 节）
>
> **开箱即用**：无需安装数据库，`mvn spring-boot:run` 即可跑通"加购 → 下单 → 锁库存 → 支付 → 扣库存 → 取消 → 释放库存/退款"全流程。

---

## 目录

1. [项目定位与学习目标](#1-项目定位与学习目标)
2. [快速开始](#2-快速开始)
3. [四层架构与模块设计](#3-四层架构与模块设计)
4. [战略设计：子域、限界上下文、上下文映射](#4-战略设计)
5. [战术设计：13 个模式与代码映射](#5-战术设计模式映射表)
6. [核心流程解析（4 个主流程 + 14 个实验场景）](#6-核心流程解析)
7. [关键设计决策逐条剖析](#7-关键设计决策)
8. [测试策略与质量门禁](#8-测试策略与质量门禁)
9. [代码导航（目录树注释版）](#9-代码导航)
10. [常见误区对照表](#10-常见误区对照表)
11. [进阶练习建议](#11-进阶练习建议)
12. [AI 接入：Spring AI 场景](#12-ai-接入spring-ai-场景)
13. [附录：本案例验证记录](#附本案例验证记录)

---

## 1. 项目定位与学习目标

| 学习目标 | 对应内容 |
|---|---|
| 理解四层架构的职责与依赖方向 | 电商主应用 5 个 Maven 模块，领域层零框架依赖，另有独立支付渠道实验模块 |
| 掌握战略设计 | 子域划分、限界上下文、通用语言、上下文映射（含防腐层） |
| 掌握战术设计全套路语言 | 聚合根、实体、值对象、领域服务、领域事件、仓储、工厂、规约 |
| 学会"充血模型"而非事务脚本 | 所有业务规则内聚在聚合上，应用层只做编排 |
| 理解 CQRS 命令查询分离 | 命令侧（应用服务+聚合）与查询侧（QueryService+DTO）分离 |
| 理解"聚合=事务边界"与跨聚合最终一致性 | 领域事件驱动库存锁定/扣减/释放与退款补偿 |
| 理解持久化模型 ≠ 领域模型 | PO 与聚合分离，Converter 收敛互转 |
| 学会防腐层与依赖倒置 | 领域层定义端口（Port），基础设施层实现适配器（Adapter） |

**业务范围**（刻意精简，突出 DDD 而非业务复杂度）：

- **商品目录**：商品/SKU、上下架、改价
- **购物车**：加入、合并数量、改量、移除、清空
- **订单交易**：下单（取商品快照）、支付、发货、确认收货、取消、状态机
- **库存**：锁定（下单）→ 扣减（支付）→ 释放/回补（取消），幂等设计
- **支付**：支付单、模拟支付网关（防腐层）、退款补偿

未实现的上下文（会员、营销、物流、评价）留作进阶练习，见第 11 节。

---

## 2. 快速开始

### 2.1 环境要求

- **JDK 17+**——编译目标是 17；本案例实际在 **JDK 25.0.1** 上构建与跑通全部测试
- Maven 3.8+（或使用 IDE 内置 Maven）
- 容器运行时使用 **Temurin 17.0.21**（见 `Dockerfile`），与编译目标一致

#### 组件版本清单

**以 pom 为准，本表只是镜像**——改 pom 时请同步更新这里，避免文档漂移。

| 组件 | 版本 | 由谁管理 |
|---|---|---|
| Java 编译目标 | 17 | 父 pom `java.version` |
| 构建 / 测试 JDK | 25.0.1（Oracle） | 本机环境 |
| 运行时 JDK（容器） | Temurin 17.0.21.1 | `Dockerfile` |
| Spring Boot | 3.5.16 | `spring-boot-starter-parent` |
| Spring AI | 1.1.8 | 父 pom `${spring-ai.version}` + `spring-ai-bom` |
| Hibernate ORM | 6.6.53.Final | Spring Boot BOM |
| H2 | 2.3.232 | Spring Boot BOM |
| PostgreSQL JDBC | 42.7.11 | Spring Boot BOM |
| Flyway | 11.7.2 | Spring Boot BOM |
| Kafka Clients | 3.9.2 | Spring Boot BOM |
| Caffeine | 3.2.4 | Spring Boot BOM |
| Lombok | 1.18.46 | Spring Boot BOM |
| JUnit Jupiter | 5.12.2 | Spring Boot BOM |
| Resilience4j | 2.2.0 | **显式声明**（Spring Boot BOM 不管理） |
| ArchUnit | 1.3.0 | **显式声明**（仅测试作用域） |
| JaCoCo | 0.8.16 | 父 pom `${jacoco.version}` |
| SpotBugs（插件） | 4.10.5.0 | 父 pom `${spotbugs.plugin.version}` |

> 只有 Resilience4j、ArchUnit、JaCoCo、SpotBugs 四处写了显式版本号，其余全部由 BOM 统一收口。
> 这是有意为之：BOM 能管理的就不要硬编码，否则升级 Spring Boot 时会出现版本打架。

### 2.2 构建与运行

```bash
# 编译 + 单元测试
mvn clean test

# 打包并启动（H2 内存库，无需任何外部依赖）
mvn -DskipTests package
java -jar ddd-ecommerce-bootstrap/target/ddd-ecommerce-bootstrap-1.0.0.jar

# 或一步到位
mvn spring-boot:run -pl ddd-ecommerce-bootstrap
```

服务启动后访问：

- 接口地址：`http://localhost:8080`
- H2 控制台：`http://localhost:8080/h2-console`（JDBC URL: `jdbc:h2:mem:ecommerce`，用户名 `sa`，密码留空——可以直接查看聚合对应的表数据）

启动时自动初始化演示数据（3 个商品）：

| 商品 ID | 商品 | SKU | 价格 | 初始库存 |
|---|---|---|---|---|
| P1 | iPhone 15 | S1 黑色/256GB | ¥5999.00 | 50 |
| P1 | iPhone 15 | S2 白色/512GB | ¥6999.00 | 50 |
| P2 | 索尼 WH-1000XM5 | S3 黑色 | ¥2299.00 | 100 |
| P3 | 米家保温杯 | S4 标准版 | ¥99.00 | 500 |

### 2.3 Docker 化运行（可选）

本地已有共享中间件栈时，整套服务可以容器化启动。**本项目不自带中间件**——
Redis / MySQL / Neo4j / Kafka 复用 `~/Projects/active/scripts/docker-db-stack`，
PostgreSQL 也在其中。

```bash
# 1) 先构建 fat jar（镜像只负责打包，不在容器里跑 Maven）
mvn -DskipTests package

# 2) 生成凭据（从 Keychain / db-stack 的 .env 取值，写入被 gitignore 的 .env）
bash docs/labs/docker/init-env.sh

# 3) 启动
docker compose up -d app                    # 应用 + 连共享 PG/Redis
docker compose --profile provider up -d     # 模拟支付渠道（8091）
docker compose --profile view up -d         # 查询投影服务（8092，需 Kafka）
```

| 服务 | 宿主机端口 | 说明 |
|---|---|---|
| app | 8080 | 主应用 |
| payment-provider | 8091 | profile `provider` |
| order-view | 8092 | profile `view` |

容器镜像内置了堆转储与滚动 GC 日志（落在 `dumps` 卷），并带两套资源实验：

```bash
docker compose -f compose.lab.yaml run --rm oom-heap      # JVM 抛 OOME + 堆转储
docker compose -f compose.lab.yaml up --abort-on-container-exit oom-cgroup   # 内核 OOMKilled(137)
docker compose -f compose.lab.yaml up -d cpu-throttle    # CPU 配额与 throttling
```

完整说明（含三个实测坑、Arthas 接入、macOS 注意事项）见
[`docs/labs/docker/README.md`](docs/labs/docker/README.md)。

### 2.4 全流程 API 演示（可直接复制执行）

```bash
# ① 查看在售商品
curl http://localhost:8080/api/products

# ② 查询 S1 初始库存
curl http://localhost:8080/api/inventory/S1
# => {"skuId":"S1","available":50,"locked":0}

# ③ 加入购物车
curl -X POST http://localhost:8080/api/carts/items \
  -H 'Content-Type: application/json' \
  -d '{"customerId":"u001","productId":"P1","skuId":"S1","quantity":1}'

# ④ 查看购物车（注意：条目保存的是"商品快照"）
curl http://localhost:8080/api/carts/u001

# ⑤ 下单（价格由服务端经防腐层从商品上下文获取，客户端传不了价格）
ORDER=$(curl -s -X POST http://localhost:8080/api/orders \
  -H 'Content-Type: application/json' \
  -d '{"customerId":"u001","province":"广东省","city":"深圳市","district":"南山区","detail":"科技园路1号","items":[{"productId":"P1","skuId":"S1","quantity":1}]}' \
  | sed 's/.*"data":"\([^"]*\)".*/\1/')
echo $ORDER    # 例如 ORD-A8E86F8F

# ⑥ 下单后库存：OrderCreatedEvent 触发锁定
curl http://localhost:8080/api/inventory/S1
# => {"skuId":"S1","available":49,"locked":1}

# ⑦ 支付（模拟渠道）
curl -X POST http://localhost:8080/api/payments \
  -H 'Content-Type: application/json' \
  -d "{\"orderId\":\"$ORDER\",\"channel\":\"ALIPAY\"}"

# ⑧ 支付后：PaymentSucceededEvent → 订单PAID → OrderPaidEvent → 库存终扣
curl http://localhost:8080/api/orders/$ORDER      # status=PAID
curl http://localhost:8080/api/inventory/S1       # available=49, locked=0

# ⑨ 逆向流程：再下一单并取消（未支付 → 释放库存）
curl -X POST http://localhost:8080/api/orders/$ORDER/cancel \
  -H 'Content-Type: application/json' -d '{"reason":"拍错了"}'

# ⑩ 异常场景：库存不足 / 非法状态流转（观察 400 响应里的领域语义）
curl -X POST http://localhost:8080/api/orders \
  -H 'Content-Type: application/json' \
  -d '{"customerId":"u001","province":"广东省","city":"深圳市","district":"南山区","detail":"x","items":[{"productId":"P1","skuId":"S1","quantity":999}]}'
# => {"code":-1,"message":"SKU[S1]库存不足：可用49，需要999","data":null}
```

---

## 3. 四层架构与模块设计

### 3.1 模块划分

| Maven 模块 | 架构层 | 职责 | 依赖 |
|---|---|---|---|
| `ddd-ecommerce-domain` | **领域层** | 聚合根、实体、值对象、领域服务、领域事件、仓储接口、工厂、规约 | **无框架依赖**（仅 Lombok 代码生成） |
| `ddd-ecommerce-application` | **应用层** | 应用服务（用例编排）、Command/Query（CQRS）、DTO、事件监听 | domain + 轻量 spring-context/tx |
| `ddd-ecommerce-infrastructure` | **基础设施层** | 仓储实现（JPA）、PO 与 Converter、防腐层适配器、事件发布器、领域对象装配 | domain + spring-data-jpa |
| `ddd-ecommerce-interfaces` | **用户接口层** | REST Controller、统一响应、全局异常处理 | application |
| `ddd-ecommerce-bootstrap` | 启动器 | Spring Boot 启动类、application.yml、演示数据 | 主应用其他四个模块 |
| `ddd-ecommerce-payment-provider` | 独立进程 | 模拟 HTTP 扣款、查询和退款，使用独立账本 | Spring Web、JDBC、H2 |
| `ddd-ecommerce-order-view` | 独立进程 | 消费已支付事件并维护查询投影 | Spring Web、JDBC、Kafka、H2 |
| `ddd-ecommerce-tcc-lab` | 三个独立进程 | 协调库存与余额的 Try/Confirm/Cancel | Spring Web、JDBC、H2 |
| `ddd-ecommerce-coverage` | 构建基础设施 | **无生产代码**，只是 `jacoco:report-aggregate` 的挂载点 | 上述全部模块（仅为了聚合覆盖率） |

### 3.2 依赖方向（编译期强制）

```mermaid
flowchart TD
    BOOT["bootstrap<br/>启动模块"]
    IF["interfaces<br/>用户接口层"]
    APP["application<br/>应用层"]
    INF["infrastructure<br/>基础设施层"]
    DOM["domain 领域层<br/>零框架依赖"]

    BOOT --> IF
    BOOT --> INF
    IF --> APP
    APP --> DOM
    INF --> DOM
    IF -. "只依赖应用服务返回的 DTO" .-> DOM

    classDef domain fill:#fff4e6,stroke:#d48806,stroke-width:2.5px,color:#7a4f00
    classDef app    fill:#e8f3ff,stroke:#1677ff,stroke-width:1.5px,color:#0b3d91
    classDef infra  fill:#eaf7e6,stroke:#389e0d,stroke-width:1.5px,color:#1f5c07
    classDef iface  fill:#f4ecff,stroke:#722ed1,stroke-width:1.5px,color:#4b1d8f
    classDef boot   fill:#ffeceb,stroke:#cf1322,stroke-width:1.5px,color:#8a0b0b

    class DOM domain
    class APP app
    class INF infra
    class IF iface
    class BOOT boot
```

> 配色：橙=领域层（稳定核心），蓝=应用层，绿=基础设施，紫=接口层，红=启动装配。
> 虚线表示"只为拿到查询 DTO 而依赖"，不参与业务规则。

**两条铁律**：

1. **领域层不依赖任何模块**——它是整个系统的稳定核心。领域层甚至没有 `@Service` 注解，领域服务/工厂由基础设施层的 `DomainModelConfiguration` 装配进 Spring（见 `infrastructure/config/`），保证领域模型可以**脱离容器做纯单元测试**。
2. **依赖指向领域**（依赖倒置 DIP）——仓储接口、事件发布接口、支付网关接口全部定义在领域层，实现在基础设施层。

### 3.3 每层"该做什么、不该做什么"

| 层 | 该做 | 不该做 |
|---|---|---|
| 接口层 | 协议适配、参数绑定、调应用服务、异常→HTTP 语义翻译 | 写业务规则、直接操作聚合 |
| 应用层 | 用例编排、事务边界、发布事件、命令/查询分离、DTO 组装 | 写业务规则（那是领域层的事） |
| 领域层 | 表达业务规则：聚合行为、状态机、不变量、领域事件 | 依赖 Spring/JPA/HTTP，关心存储细节 |
| 基础设施层 | 仓储实现、PO 转换、防腐层适配、外部系统对接 | 包含业务规则 |

---

## 4. 战略设计

### 4.1 子域划分

| 子域类型 | 上下文 | 理由 |
|---|---|---|
| **核心域**（决定竞争力的业务） | 订单交易（下单/支付/履约/取消） | 电商的心脏，投入最好的建模精力 |
| **支撑域**（必要但非差异化） | 商品目录、库存、购物车 | 围绕核心域运转，模型相对简单 |
| **通用域**（可以采购/外包） | 支付渠道对接 | 业界通用能力，实际项目可对接支付宝/微信/Stripe |

> 学习要点：**建模精力应按子域重要性分配**。本案例中订单上下文的模型最丰富（状态机、规约、5 个领域事件），通用域（支付）只保留最小模型。

### 4.2 限界上下文与通用语言

每个上下文拥有**自己的模型与术语**，即使指同一现实事物：

| 通用语言（中文） | 订单上下文 | 商品上下文 | 库存上下文 | 支付上下文 |
|---|---|---|---|---|
| 商品标识 | `productId`（快照字段） | `ProductId` 值对象 | — | — |
| SKU | `skuId`（快照字段） | `SkuId` / `Sku` 实体 | 聚合标识（String） | — |
| 价格 | `unitPrice` 成交价快照 | `price` 售卖价 | — | `amount` 支付金额 |
| 数量 | `Quantity` | — | available / locked | — |
| 订单 | `Order` 聚合根 | — | 只见 `orderId` 字符串 | 只见 `orderId` 字符串 |

> 学习要点：**上下文之间只传递"原始标识 + 快照"，绝不共享领域类型**。库存上下文定义了自己的 `SkuQuantity`，而不是复用订单的 `OrderItemData`——这就是"限界"的含义。

### 4.3 上下文映射图（Context Map）

```mermaid
flowchart LR
    CART["购物车上下文"]
    CATALOG["商品上下文"]
    ORDER["订单上下文<br/>核心域"]
    INV["库存上下文"]
    PAY["支付上下文"]
    GATEWAY{{"外部支付渠道<br/>支付宝 / 微信"}}

    CART -->|"Customer/Supplier<br/>应用层直连仓储"| CATALOG
    ORDER -->|"防腐层 ACL<br/>ProductCatalogPort"| CATALOG
    ORDER -->|"OrderCreated / Paid / Cancelled"| INV
    PAY -->|"PaymentSucceeded"| ORDER
    ORDER -->|"OrderCancelled"| PAY
    ORDER -.->|"共享内核<br/>Money / Address / 事件基类"| PAY
    PAY -->|"防腐层 ACL<br/>PaymentGateway"| GATEWAY

    classDef core     fill:#fff4e6,stroke:#d48806,stroke-width:2.5px,color:#7a4f00
    classDef support  fill:#e8f3ff,stroke:#1677ff,stroke-width:1.5px,color:#0b3d91
    classDef generic  fill:#f5f5f5,stroke:#8c8c8c,stroke-width:1.5px,color:#434343
    classDef external fill:#fff0f6,stroke:#c41d7f,stroke-width:1.5px,stroke-dasharray:5 4,color:#8c1049

    class ORDER core
    class CART,CATALOG,INV support
    class PAY generic
    class GATEWAY external
```

> 配色对应 4.1 节的子域划分：橙=核心域，蓝=支撑域，灰=通用域，粉虚线=外部系统。
> 箭头文字标注的是上下文映射模式（防腐层 / 事件 / 共享内核 / Customer-Supplier）。

**映射关系说明**：

| 关系 | 模式 | 代码证据 |
|---|---|---|
| 订单 → 商品 | **防腐层（ACL）** | 领域层接口 `order/ProductCatalogPort` + 基础设施适配器 `ProductCatalogAdapter`：把商品聚合翻译成订单自己的 `ProductSnapshot`，商品模型变化被隔离在这层 |
| 支付 → 外部渠道 | **防腐层（ACL）** | 领域层接口 `payment/gateway/PaymentGateway` + `MockPaymentGateway`：第三方报文/SDK 细节永不进入领域层 |
| 订单 ↔ 库存 / 支付 ↔ 订单 | **事件驱动的发布-订阅** | 聚合收集事件 → 应用层发布 → 对方上下文的应用层监听（微服务化时换成 MQ 即可） |
| 多上下文共用 Money/Address/事件基类 | **共享内核（Shared Kernel）** | `domain/shared/`，改动需多方协调，所以刻意保持极小 |
| 购物车 → 商品 | **客户-供应商（务实直连）** | `CartApplicationService` 直接读 `ProductRepository`；注释中说明了微服务化后的 ACL 改造路径 |

> 学习要点：**上下文间解耦要"分级"**——读模型直连（单体可接受）< 事件订阅 < 防腐层（最严格）。写路径与领域规则一律走防腐层。

---

## 5. 战术设计模式映射表

| 模式 | 概念一句话 | 代码位置 | 本案例的示范点 |
|---|---|---|---|
| **聚合（Aggregate）** | 一致性边界的对象簇，整存整取 | `order/Order`、`inventory/Inventory`、`cart/Cart`、`payment/Payment`、`catalog/Product` | 库存聚合内含占用记录，保证锁定/扣减/释放的原子性与幂等 |
| **聚合根（Aggregate Root）** | 聚合唯一入口，保护不变量 | `shared/AggregateRoot` 基类 | 基类统一实现"领域事件收集"（pull 模式） |
| **实体（Entity）** | 有标识、有生命周期、按 ID 判等 | `order/OrderItem`、`catalog/Sku`、`inventory/InventoryReservation`、`cart/CartItem` | 基类 `shared/Entity` 用【类型+ID】实现 equals/hashCode |
| **值对象（Value Object）** | 无标识、不可变、按属性判等 | `shared/model/Money`、`Address`、`Quantity`；各上下文的 `OrderId/ProductId/SkuId/ProductSnapshot` | Money 用 record + 紧凑构造器规范化精度，`"10.00" == "10.0"` |
| **领域服务（Domain Service）** | 承载不属于单个聚合的领域逻辑 | `order/OrderDomainService`、`inventory/InventoryDomainService` | 按固定 SKU 顺序预占，多 SKU 在同一事务内提交 |
| **领域事件（Domain Event）** | 已发生事实的命名（过去式） | `order/event/`、`payment/event/`、`catalog/event/` 共 9 个事件 | 聚合内收集 → 应用层保存后发布（pull 模式），防止未落库先广播 |
| **仓储（Repository）** | 以聚合为单位的持久化抽象 | `order/OrderRepository` 等 5 个接口 + `infrastructure/repository/` 实现 | 购物车是内存实现、其余是 JPA 实现——**接口不变，实现可换** |
| **工厂（Factory）** | 封装复杂聚合的创建 | `order/OrderFactory`、`catalog/ProductFactory`、`payment/PaymentFactory` | 创建事件由工厂触发注册；仓储走 `reconstitute()` 重建路径，**不触发事件** |
| **规约（Specification）** | 把业务规则封装为可组合的谓词 | `shared/Specification` + `order/OrderCancellationPolicy` | "已支付 24h 内且未发货可取消"，注入 Clock 保证可测试 |
| **防腐层（ACL）** | 隔离外部模型，防其"腐蚀"领域模型 | `infrastructure/acl/ProductCatalogAdapter`、`MockPaymentGateway` | 外部模型→领域模型的翻译收敛在适配器内 |
| **模块（Module）** | 用 Maven 模块强制边界 | 五模块 + 每个上下文一个包 | 编译器强制依赖方向，比口头约定可靠 |
| **CQRS（命令查询职责分离）** | 写走聚合、读走 DTO | `application/*/XxxApplicationService`（命令）与 `XxxQueryService`（查询） | 查询侧直接读仓储组装 DTO，注释给出读库/ES 的演进路径 |
| **依赖倒置（DIP）** | 高层定义接口，低层实现 | `DomainEventPublisher`、各 Repository、`PaymentGateway` | 领域层声明"要什么"，基础设施层回答"怎么做" |

---

## 6. 核心流程解析

### 6.1 下单（含防腐层取快照 + 事件锁库存）

```mermaid
sequenceDiagram
    autonumber
    participant C as 客户端
    box rgba(244,236,255,0.6) 接口层
        participant OC as OrderController
    end
    box rgba(232,243,255,0.6) 应用层
        participant OAS as OrderCheckout
    end
    box rgba(255,244,230,0.6) 订单上下文 · 核心域
        participant F as OrderFactory
        participant R as OrderRepository
    end
    box rgba(234,247,230,0.6) 防腐层 / 商品上下文
        participant ACL as ProductCatalogAdapter
        participant P as Product 聚合
    end
    box rgba(255,236,235,0.6) 库存上下文
        participant IEH as InventoryEventHandler
        participant IDS as InventoryDomainService
    end

    C->>OC: POST /api/orders
    OC->>OAS: placeOrder(命令, Idempotency-Key)
    OAS->>OAS: 锁定买家记录 + 检查幂等回执
    OAS->>ACL: getSnapshot(productId, skuId)
    ACL->>P: 读商品聚合 + assertOnSale()
    P-->>ACL: ProductSnapshot（名称 / 价格快照）
    OAS->>F: create(买家, 地址, 快照 + 数量)
    F-->>OAS: Order 聚合（含 OrderCreatedEvent）
    OAS->>R: save(order)
    OAS->>OAS: publishAll(领域事件)
    OAS->>IEH: OrderCreatedEvent（同步 · 同事务）
    IEH->>IDS: lockForOrder(orderId, SKU + 数量)
    IDS->>IDS: 按 SKU 排序执行条件更新 + 新增预占
    Note over IDS: 库存不足 → 异常 → 整单回滚（强一致）
    OAS-->>OC: orderId
    OC-->>C: ApiResponse.ok(orderId)
```

### 6.2 支付（先取得支付资格，再调用渠道）

```mermaid
sequenceDiagram
    autonumber
    participant C as 客户端
    box rgba(232,243,255,0.6) 应用层
        participant PAS as PaymentApplicationService
    end
    box rgba(234,247,230,0.6) 短事务边界
        participant PT as PaymentTransactions
    end
    box rgba(255,240,246,0.6) 防腐层 · 外部渠道
        participant GW as MockPaymentGateway
    end
    box rgba(255,244,230,0.6) 事件订阅方
        participant OEH as OrderEventHandler
        participant IEH as InventoryEventHandler
    end

    C->>PAS: POST /api/payments (orderId, channel)
    PAS->>PT: prepare：按订单取数据库行锁
    PT-->>PAS: 提交支付号 + 订单进入 PAYMENT_PENDING
    Note over PAS,PT: ① 资格事务提交，订单行锁释放
    PAS->>GW: pay(paymentNo)（事务外 · 慢调用）
    GW-->>PAS: 成功 + 渠道流水号
    PAS->>PT: complete：重新锁订单并保存结果
    Note over PAS,PT: ② 确认事务提交
    PT->>OEH: PaymentSucceededEvent
    OEH->>IEH: 订单变 PAID，发布 OrderPaidEvent
    IEH->>IEH: 预占转为扣减
    PT-->>PAS: 提交支付单、订单与库存
    PAS-->>C: 返回支付结果
```

- 重复提交相同渠道的支付请求复用原支付号。待确认时先查询原渠道结果。查不到终态且派发租约到期时，重试会沿用原支付号。状态明确为失败后可以发起新支付。
- 支付资格事务同时保存 30 秒派发租约。定时任务每隔 5 秒扫描一批待恢复支付，按订单行锁重新取得资格后先查询再派发，收敛渠道尚未调用或结果未写回的情况。
- 订单处于 `PAYMENT_PENDING` 时拒绝取消，先确认支付结果。模拟渠道在当前 JVM 内保存结果。真实渠道适配器必须支持同一 `paymentNo` 跨进程幂等。

### 6.3 取消订单（补偿/逆向流程，多订阅者）

```mermaid
sequenceDiagram
    autonumber
    participant OAS as OrderApplicationService
    box rgba(232,243,255,0.6) 同步事务内（强一致）
        participant POL as OrderCancellationPolicy
        participant IEH as InventoryEventHandler
        participant PEH as PaymentEventHandler
    end
    box rgba(234,247,230,0.6) 事务外补偿（最终一致）
        participant JOB as PaymentRecoveryJob
        participant GW as PaymentGateway
    end

    OAS->>POL: assertCancellable(order)<br/>待支付随时 / 已支付 24h 内
    OAS->>OAS: cancel(reason) → 注册 OrderCancelledEvent
    OAS->>IEH: 释放预占，或回补已扣库存
    OAS->>PEH: 成功支付标记为 REFUND_PENDING
    Note over OAS,PEH: 取消 + 库存 + 退款意图 同一事务提交
    JOB->>JOB: 短事务领取退款派发租约
    JOB->>GW: 事务外按原支付号退款
    GW-->>JOB: 返回幂等退款流水
    JOB->>JOB: 短事务确认 REFUNDED
```

> 学习要点：取消订单是**流程发起方**，库存释放与退款是两个**独立订阅方**——新增订阅方（如发短信、记积分）无需改动订单代码。

### 6.4 订单状态机

```mermaid
stateDiagram-v2
    [*] --> CREATED: 下单（工厂创建）
    CREATED --> PAYMENT_PENDING: 取得支付资格
    PAYMENT_PENDING --> PAID: 渠道确认成功
    PAYMENT_PENDING --> CREATED: 渠道确认失败
    CREATED --> CANCELLED: 取消（随时）
    PAID --> SHIPPED: 商家发货
    PAID --> CANCELLED: 取消（24h 内，触发退款）
    SHIPPED --> COMPLETED: 确认收货
    COMPLETED --> [*]
    CANCELLED --> [*]


    classDef pending  fill:#fff4e6,stroke:#d48806,stroke-width:2px,color:#7a4f00
    classDef active   fill:#e8f3ff,stroke:#1677ff,stroke-width:1.5px,color:#0b3d91
    classDef terminal fill:#f5f5f5,stroke:#8c8c8c,stroke-width:1.5px,color:#434343

    class CREATED,PAYMENT_PENDING pending
    class PAID,SHIPPED active
    class COMPLETED,CANCELLED terminal
```

状态流转规则内置于 `OrderStatus` 枚举（`canTransitionTo`），所有变更必须过 `Order.assertCanTransitionTo` 守卫。

---

### 6.5 独立支付渠道与慢调用实验

`ddd-ecommerce-payment-provider` 是独立运行的模拟支付渠道。电商继续拥有订单、库存和支付状态。渠道只接收支付号、金额及渠道类型，使用独立的 H2 文件账本。重复扣款以支付号为键复用流水，重复退款也复用原退款流水。渠道默认监听本机 `127.0.0.1:8091`。

在项目根目录打包后，分别启动两个进程。

```bash
mvn -DskipTests package

# 终端 1。扣款入账前等 4 秒，退款入账后等 3 秒再响应。
java -jar ddd-ecommerce-payment-provider/target/ddd-ecommerce-payment-provider-1.0.0.jar \
  --app.provider.charge-delay-ms=4000 --app.provider.refund-response-delay-ms=3000

# 终端 2。启用 HTTP 渠道，默认仍可用内置模拟渠道直接启动。
java -jar ddd-ecommerce-bootstrap/target/ddd-ecommerce-bootstrap-1.0.0.jar \
  --app.payment.gateway=http --app.payment.http.read-timeout-ms=6000
```

电商的 `POST /api/payments` 与第 2 节示例保持一致。渠道对外提供三个接口，电商通过 `HttpPaymentGateway` 翻译请求和结果。

| 渠道接口 | 用途 |
|---|---|
| `POST /internal/payments/{paymentNo}` | 提交扣款，JSON 传 `amount` 和 `channel` |
| `GET /internal/payments/{paymentNo}` | 查询原渠道流水，尚未入账返回 404 |
| `POST /internal/payments/{paymentNo}/refund` | 按原支付号退款，JSON 传原金额和渠道 |

```mermaid
sequenceDiagram
    autonumber
    participant U as 客户端
    participant E as 电商服务
    box rgba(234,247,230,0.6) 数据层
        participant D as 电商数据库
    end
    box rgba(255,240,246,0.6) 外部渠道
        participant P as 支付渠道
    end

    U->>E: 发起支付
    E->>D: 短事务① 保存支付资格与支付号
    D-->>E: 提交，释放订单行锁
    E->>P: 按支付号扣款（模拟慢调用）
    U->>E: 同一订单重试
    E->>D: 读取已提交的支付资格
    E->>P: 查询原支付号
    E-->>U: 未入账 → 返回处理中
    P-->>E: 原请求返回交易流水
    E->>D: 短事务② 确认支付、订单与库存
```

三个观察点：

1. **慢扣款放在事务外。** 第一次调用等待渠道时，从另一个终端重发同一笔支付。它会很快返回同一个支付号。渠道还没入账时，支付单为 `CREATED`，订单为 `PAYMENT_PENDING`。
2. **渠道已入账，响应超时。** 把渠道改成 `--app.provider.charge-delay-ms=0 --app.provider.response-delay-ms=3000`，电商的读取超时设为 `900` 毫秒。第一次回到处理中，第二次查询原渠道流水完成支付。
3. **异步退款。** 取消已支付订单后，接口先返回，支付状态随后从 `REFUND_PENDING` 变为 `REFUNDED`。可给电商加 `--app.payment.recovery.delay-ms=250` 缩短扫描间隔。使用独立 PostgreSQL 测试库，在渠道等待返回期间执行 `SELECT status FROM t_order WHERE order_id = '实际订单号' FOR UPDATE NOWAIT`，可以立即取得订单锁并读到 `CANCELLED`。如果渠道已经退款但响应丢失，下次扫描会在派发租约到期后按同一个支付号重试。

试验可为渠道指定独立的 `PAYMENT_PROVIDER_DB_URL`，例如 `jdbc:h2:mem:provider-test`。默认持久化文件在进程工作目录下的 `.payment-provider-dev/`，电商和渠道各自管理数据。

---

### 6.6 Redis 商品详情与 Kafka 订单查询

Redis 和 Kafka 均显式启用。若使用本机常驻 Redis，默认键前缀为 `ddd-ecommerce:dev:catalog`。测试实例应配置独立 Redis 端口或唯一的 `CATALOG_CACHE_NAMESPACE`。本项目只使用 Redis 缓存商品详情。下单取价与库存门禁仍读取权威数据库。

改价接口为 `PATCH /api/products/{productId}/skus/{skuId}/price`，请求体为 `{"price":"1111.00"}`。数据库提交后，监听器用 Lua 更新缓存代次并删除旧值。并发读回填时检查代次，避免旧请求覆盖新缓存。正缓存 TTL 在 45–75 秒内抖动，查无商品缓存 5 秒，同一实例合并并发回源。Redis 失败时直接读数据库，失效通知失败时由 TTL 收敛。

Kafka 使用项目专用 topic 和消费组。先设置第 8 节的 PostgreSQL 凭据，再从仓库根目录运行。

```bash
# Kafka 由共享中间件栈提供（不再为电商单独起一套容器）
docker compose -f ~/Projects/active/scripts/docker-db-stack/docker-compose.yml \
  --profile kafka up -d kafka

# 方式 A：整套 Docker 化（app + order-view），Kafka 走 INTERNAL 监听器 kafka:9094
cd ddd-ecommerce
docker compose --profile view up -d
curl -s "http://localhost:8092/api/paid-orders/<orderId>"

# 方式 B：本地直接跑，Kafka 走 EXTERNAL 监听器 127.0.0.1:9092
java -jar ddd-ecommerce-bootstrap/target/ddd-ecommerce-bootstrap-1.0.0.jar \
  --spring.profiles.active=postgres,redis,kafka

# 另开终端启动查询服务
java -jar ddd-ecommerce-order-view/target/ddd-ecommerce-order-view-1.0.0.jar
```

> Kafka 已配置**双监听器**：宿主机客户端用 `127.0.0.1:9092`（EXTERNAL），
> 同网络容器用 `kafka:9094`（INTERNAL）。容器里误用 `9092` 会命中 EXTERNAL，
> broker 返回 `127.0.0.1:9092`，客户端于是去连自己的 localhost 而失败。


支付事务在写入支付、订单和库存状态的同时持久化 Outbox。转发任务用 `FOR UPDATE SKIP LOCKED` 竞争短租约，提交后才调用 Kafka，收到确认后再标记已发送。Kafka 停机时已支付订单仍保存在数据库，租约到期即可重发。消费端把 `eventId` 去重与查询投影写入同一个事务，提交后才确认消费。投影使用独立的 `.order-view-dev/` 文件库，查询 `GET http://127.0.0.1:8092/api/paid-orders/{orderId}`。这是已支付事件记录，后续取消不会移除该记录。

并行环境分别设置 `ORDER_PAID_TOPIC`、`ORDER_VIEW_GROUP`、`ORDER_VIEW_DB_URL` 和缓存命名空间。Compose 配置使用本地单 Broker。持续失败的投影事件进入对应死信主题，处置流程见第 6.14 节。

### 6.7 CAP 断链练习

打包后运行 `python3 docs/labs/cap_partition.py`。实验启动独立电商进程、使用随机端口和 H2 内存库，并模拟东区到权威节点的链路中断。订单使用真实下单接口，两区商品快照由实验脚本维护。Redis 缓存和 PostgreSQL 集群均不参与这个练习。

| 行为 | 断链时的业务取舍 | 链路恢复后 |
|---|---|---|
| 商品展示（AP 取舍） | 东区可展示旧价格，西区可展示改价后的价格 | 东区刷新为新价 |
| 库存预占（CP 取舍） | 东区无法确认预占并返回 503，西区可向权威节点申请剩余库存 | 东区重新下单，由库存条件更新决定是否成功 |

实际结算重新计算价格，以权威库存和支付状态确认结果。该练习模拟业务决策，数据库选举与副本一致性需要另外搭建集群实验。

### 6.8 Redis 租约与超时关单

启用 `postgres,redis,order-expiry` profile 后，订单支付窗口默认是 30 分钟。`ORDER_PAYMENT_WINDOW` 接受 ISO 8601 时长，例如 `PT30M`。同一项目、环境下的实例配置相同的 `ORDER_EXPIRY_LOCK_KEY`，每次用 Redis `SET NX` 和 20 秒租约选出扫描者。释放时用 Lua 检查令牌，过期持有者无法删除新持有者的租约。Redis 失联时跳过本轮扫描，恢复后继续处理过期订单。

扫描首先从 `t_order` 的 V6 索引取出一批符合期限的 `CREATED` 订单。每笔关单再开一个短事务，用 `SELECT … FOR UPDATE` 重查状态和期限，随后一次性提交取消与库存释放。支付也竞争同一订单行锁。已经取得资格的 `PAYMENT_PENDING` 保留到对账完成，超过期限的 `CREATED` 也无法新发起扣款。租约过期时多个扫描者可能交叠，数据库门禁保证只关一次。

在隔离库练习时，可以先下两单，其中一单立即支付。也可以把支付窗口设为 `PT5S`，观察未付单经扫描变为 `CANCELLED`、可用库存恢复，以及 `/actuator/metrics/commerce.order.expired` 增长。Redis 测试通过故意缩短旧租约验证迟到的解锁行为。

### 6.9 布隆过滤器与负缓存准入

启用 `redis,redis-bloom` 后，商品详情回源确认不存在时，更新 Redis 中 60 秒过期的布隆位图。第一次遇到的无效 ID 只记位，重复见过的 ID 才写入 5 秒的负缓存。位图最多约 128 KiB，每次记录使用 4 个哈希位置。误判只会让某个**已由数据库确认不存在**的 ID 提前进入负缓存。商品创建仍在提交后失效对应键。

这适合大量随机无效 ID 挤占 Redis 键空间的场景。第一次和第二次请求仍可能访问数据库。如果目标是限制回源 QPS，还需要限流或在入口拦截无效请求。

### 6.10 TCC 库存与余额分支实验

独立实验用同一 JAR 分别启动协调器、库存和钱包三个进程。各进程拥有自己的文件账本。现有下单、支付服务使用第 6.1–6.6 节的事务与补偿流程。

```bash
mvn -DskipTests package
python3 docs/labs/tcc_recovery.py
```

脚本使用随机端口和临时目录，演示三种情况。协调器持久化 `CONFIRMING` 后崩溃，重启继续确认，已确认分支安全接受重放。钱包余额不足时库存解冻，钱包记录空回滚并拒绝后到的 Try。最后丢弃钱包的 Try 响应，等待协调器超过期限并撤销两边已经冻结的资源。

手动调试时，在三个终端分别用 `--spring.profiles.active=coordinator`、`inventory` 和 `wallet` 启动 `ddd-ecommerce-tcc-lab` 的 JAR，默认端口分别为 8093、8094、8095。协调器接受 `PUT /api/tcc/transactions/{UUID}`，请求体为 `{"stock":2,"walletCents":250}`。在同一地址发送 GET 查看全局状态。对分支服务调用 `GET /internal/tcc/resource` 查看可用、冻结和已核销数量。初始化账户余量可由 `TCC_INVENTORY_CAPACITY` 和 `TCC_WALLET_CAPACITY` 设置，已经建好的账本会保留现值。

| 阶段 | 门禁及事务边界 |
|---|---|
| Try | 每个分支在本地事务中检查可用量，更新冻结量并保存事务号。同一事务号和金额重试复用已有结果。 |
| Confirm | 协调器先持久化确认决定，再调用两个分支。分支将冻结量转为核销量。单侧失败时持续重试原决定。 |
| Cancel | 协调器遇到明确拒绝或 Try 到期时持久化撤销决定。分支释放已冻结量，无预留的分支创建空回滚记录，拦住迟到的 Try。 |

```mermaid
sequenceDiagram
    autonumber
    participant U as 请求方
    box rgba(232,243,255,0.6) 协调器
        participant C as TccCoordinator
        participant D as 协调器账本
    end
    box rgba(234,247,230,0.6) 业务分支（各自独立账本）
        participant I as 库存分支
        participant W as 钱包分支
    end

    U->>C: 提交事务号、库存数量、金额
    C->>D: 持久化 TRYING
    C-->>U: 返回事务号与当前状态
    C->>I: Try 预留库存
    C->>W: Try 冻结余额
    alt 两分支在期限内接受
        C->>D: 持久化 CONFIRMING
        C->>I: Confirm 核销库存
        C->>W: Confirm 核销余额
        C->>D: 双方确认后 CONFIRMED
    else 分支拒绝或超过 Try 期限
        C->>D: 持久化 CANCELLING
        C->>I: Cancel 解冻 / 登记空回滚
        C->>W: Cancel 解冻 / 登记空回滚
        C->>D: 双方确认后 CANCELLED
    end
```

本实验演示业务资源冻结式 TCC。XA 则由资源管理器对各数据库连接执行 Prepare 与 Commit/Rollback，需要独立的 XA 数据源和事务管理器。两种模型都需要处理协调器故障恢复，本模块运行的是 TCC 路径。

### 6.11 接口权限与数据归属

`access-control` profile 启用本地 Bearer 令牌实验。启动时从环境变量读取四个不同的令牌，分别绑定 `buyer-a`、`buyer-b`、`seller-a` 和 `seller-b`。默认 profile 仍用于原有的无鉴权演示。

```bash
export ECOMMERCE_BUYER_A_TOKEN=$(openssl rand -hex 24)
export ECOMMERCE_BUYER_B_TOKEN=$(openssl rand -hex 24)
export ECOMMERCE_SELLER_A_TOKEN=$(openssl rand -hex 24)
export ECOMMERCE_SELLER_B_TOKEN=$(openssl rand -hex 24)

java -jar ddd-ecommerce-bootstrap/target/ddd-ecommerce-bootstrap-1.0.0.jar \
  --spring.profiles.active=access-control --server.address=127.0.0.1

curl http://127.0.0.1:8080/api/orders/customers/buyer-a \
  -H "Authorization: Bearer $ECOMMERCE_BUYER_A_TOKEN"
```

| 入口 | 权限和数据门禁 |
|---|---|
| 商品详情和在售商品 | 公开读取 |
| 购物车、订单查询、支付、取消、确认收货、售后建议 | 买家只能操作自己的数据。下单请求中的买家 ID 必须与令牌身份一致 |
| 商品写入、库存明细和商品文案 | 商家只能操作自己创建的商品。商家 ID 和文案审核人取自令牌身份 |
| 发货 | 下单时保存商家归属。只有该商家可以发货，权限模式下不同商家的商品需要分开下单 |

默认 H2 演示中新建的 `P1`、`P2` 归 `seller-a`，`P3` 归 `seller-b`。历史 PostgreSQL 账套在 V8 迁移后保留原买家和商品号，商家字段为空的商品和订单应由开发库管理员根据实际归属补写。应用拒绝商家操作未归属的旧记录。支付恢复和超时关单仍由各自的后台事务执行。

新建商品与 SKU 使用带类型前缀的紧凑 UUID。固定的 `P1`、`S1` 等编号用于演示数据。创建使用独立插入路径，SKU 由唯一约束保护。改价按已有 SKU 更新同一条记录。

### 6.12 异步链路追踪与压测基线

HTTP 入口从 `traceparent` 提取 `traceId`，写入响应的 `X-Trace-Id` 和日志 MDC。下单、支付、取消各自是 HTTP 入口。客户端可以沿用同一个 `traceparent`，也可以用 `orderId` 关联不同入口。

支付资格事务把首次支付的 `traceId` 随支付单持久化。HTTP 重试和后台支付恢复会复用它。支付成功时，Outbox 和订单、库存同事务提交，转发器把持久化的 ID 写入 Kafka `trace-id` header，查询服务恢复日志上下文。退款使用取消请求自己的 `traceId`，写入退款意图，后台恢复和 HTTP 渠道都沿用它。V9 增加持久化字段，已有记录缺少原始追踪时按当前执行生成新 ID。

本地启动时可加 `--management.endpoints.web.exposure.include=health,metrics`，在对应服务的 `/actuator/metrics/{name}` 查看指标。开了 `access-control` 的主应用会拦截外部指标访问，本节的采样在隔离演示环境运行。

| 指标 | 定义 |
|---|---|
| `commerce.checkout.duration`、`commerce.payment.request.duration` | 应用入口耗时，按有限的结果分类 |
| `commerce.refund.confirmation.duration` | 从退款意图落库到首次确认的时长 |
| `commerce.refund.pending`、`commerce.outbox.pending` | PostgreSQL 中的待处理条数，Outbox 指标随 Kafka 配置启用 |
| `commerce.refund.oldest.seconds`、`commerce.outbox.oldest.seconds` | 对应队列中最老记录的等待时间，默认每 5 秒刷新队列快照 |
| `commerce.order.view.events`、`commerce.order.view.delivery.duration` | 查询端应用或去重的事件计数，以及首次应用时从支付成功到投影提交的时长 |

压测脚本启动独立 PostgreSQL 容器和电商进程，使用内置支付渠道。请求由固定数量的并发客户端闭环发出，日志调整到 WARN。脚本先预热，再分别测四个 SKU 均匀分流和单 SKU 限量竞争。输出包括每秒尝试下单数、每秒成功支付单数、P50/P95/P99，以及订单、支付和库存的对账结果。修改并发数或运行后续版本时保留同一组参数，便于对比。

```bash
mvn -DskipTests package
python3 docs/labs/checkout_load.py --workers 24 --orders 600 --warmup 40
```

### 6.13 交易限流与渠道保护

启用 `trade-protection` 后，下单和支付各有一个由 Redis 原子更新的独立共享固定窗口。多实例应使用相同的 `app.trade.admission.namespace`。超过上限返回 HTTP 429 和 `Retry-After`，Redis 不可用时交易入口返回 503。两种拒绝都发生在进入应用服务和数据库事务之前，查询及后台恢复继续走各自路径。默认窗口是 1 秒，下单和支付各 100 次，可通过 `app.trade.admission.checkout-limit`、`app.trade.admission.payment-limit` 和 `app.trade.admission.window-seconds` 调整。

启用 HTTP 渠道时，扣款、查询和退款复用本实例的熔断器和无等待并发隔离。默认并发上限 8、最近 10 次调用中至少采样 5 次、失败率达到 50% 打开熔断 5 秒，再放行一次半开探测。渠道查询未找到原支付号是正常结果。并发已满或熔断开启时，支付沿用原支付号和待确认状态，交给既有租约和对账流程。Actuator 可查看 `commerce.trade.admission`、`commerce.payment.channel.rejected` 和 `commerce.payment.channel.transitions`。

用相同流量测试保护策略前后的表现。下面每个场景发出 1,500 次请求，平均到达率为每秒 100 次，每次成批释放 12 个请求。脚本区分客户端排队饱和、下单 429、支付 429 和库存不足，并检查支付与库存账。支付被限流后留下的预占由脚本在报告采样后取消释放。

~~~bash
python3 docs/labs/checkout_load.py --workers 24 --orders 1500 --warmup 30 --rps 100 --burst 12
python3 docs/labs/checkout_load.py --workers 24 --orders 1500 --warmup 30 --rps 100 --burst 12 \
  --checkout-limit 60 --payment-limit 35
~~~

### 6.14 Kafka 死信重放与退款查询

查询服务的暂时性失败最多执行三次，间隔 500 毫秒。无法解析的 JSON 直接进入死信主题。死信得到 Kafka 确认后源分区才越过失败事件。死信发送失败时保留恢复机会。默认死信主题为原主题加 `.view-dlt`，使用 `ORDER_VIEW_DLT` 可显式设置环境专用主题。指标 `commerce.order.view.dead.letter` 区分隔离成功和死信写入失败。

修复故障后，重放模式只读取明确指定的死信分区和偏移。命令校验来源主题、事件 ID 和订单键，保留原事件 ID 和链路头。重复运行仍由查询端去重。无法解析的消息留在死信主题供排查。

~~~bash
java -jar ddd-ecommerce-order-view/target/ddd-ecommerce-order-view-1.0.0.jar \
  --spring.profiles.active=replay --app.events.replay.partition=0 --app.events.replay.offset=12 \
  --app.events.replay.event-id=00000000-0000-4000-8000-000000000001
~~~

重放进程与查询服务使用相同的 `KAFKA_BOOTSTRAP_SERVERS`、`ORDER_PAID_TOPIC` 和 `ORDER_VIEW_DLT`。示例中的偏移和 UUID 需要替换成已经核对的记录。

`GET /api/orders/{orderId}/refund` 返回 `NOT_REQUESTED`、`REFUND_PENDING` 或 `REFUNDED`，并携带已有的申请和确认时间。权限模式下允许订单买家查询。

### 6.15 版本号与线程池饱和实验

`OptimisticStockLabTest` 在独立 H2 表上用 JPA `@Version` 生成带版本条件的 SQL，并让两个事务读取同一个初始版本。对照观察冲突不重试、用新事务重读后扣减成功，以及最后一件已经用完时的业务拒绝。主链路继续使用现有库存条件更新。

`BoundedExecutorLab.java` 固定两个工作线程和两个排队位置，通过门闩构造可复现的饱和点。第五个任务在 `AbortPolicy` 下立即拒绝，在 `CallerRunsPolicy` 下由提交线程同步执行。

~~~bash
mvn -pl ddd-ecommerce-bootstrap -am -Dtest=OptimisticStockLabTest -Dsurefire.failIfNoSpecifiedTests=false test
java docs/labs/BoundedExecutorLab.java
~~~

### 6.16 真实网络分区与应用节点切换

`docs/labs/cap_network_partition.py` 启动两个电商 JVM、两份区域 Redis 缓存和一份权威 PostgreSQL，全部使用临时 Docker 网络和容器。断开东区 JVM 到数据库的实际 Docker 网络后，验证东区可从区域缓存读旧价，但下单返回 503 且数据库无订单。西区继续显示和使用新价。恢复东区网络并停止西区 JVM，再由东区使用权威价格预占最后一件库存，检查无超卖和缓存到期后的读视图收敛。此拓扑验证应用节点切换和单权威写入策略。数据库副本选举属于另一个集群拓扑。

~~~bash
python3 docs/labs/cap_network_partition.py
~~~

### 6.17 支付金额、国际币种和退款

| 批次 | 改造与验收 |
|---|---|
| 1. 固化成交金额 | SKU 定价、订单项快照、订单总额、支付单、渠道回执和 Kafka 已付订单事件都携带币种。历史行和缺少币种的旧事件按 CNY 读取。新 SKU 可传 `currency`，改价沿用 SKU 原币种。同一订单和购物车只接受同币种商品。 |
| 2. 核验渠道回执 | 主动请求、恢复查单和已验签回调共用确认门禁。按原支付号核验渠道、金额、币种和流水。同一回执重试只确认一次。出现差异时将期望值和观察值写入 `t_payment_review`，保留待确认状态。恢复任务查到匹配的结果后自动关闭差异。 |
| 3. 控制部分退款额度 | 已发货或已签收订单由归属商家申请。订单行锁内校验 `实收 − 待确认退款 − 已成功退款`，同支付单和请求键复用退款号，在事务外调用渠道。恢复先查原退款号，结果存疑时保留额度，买家只能查询自己的退款。 |

**金额表示**使用 Java `Currency` 和 `BigDecimal`，金额边界遵循币种的最小单位。CNY 的 `12.34`、JPY 的 `1234` 和 KWD 的 `1.234` 都对应整数 `1234` 个各自最小单位。超出币种精度的输入直接拒绝。API 保留原展示字段，支付和订单详情也返回币种及最小单位整数。实验按原交易币种计价和退款，汇率换算、跨币种结算与真实渠道的可交易币种由后续接入提供。

**模拟支付回调**通过 `app.payment.callback.enabled=true`、`app.payment.callback.merchant-id` 和 `app.payment.callback.secret` 开启。POST `/internal/payment-notifications` 使用 Unix 秒时间戳 `X-Payment-Timestamp`，以及 `X-Payment-Signature`。后者是对 ASCII 时间戳、英文句点、原始 JSON 字节依次计算的 HMAC-SHA256 十六进制值。允许五分钟时差。报文包含 `merchantId`、`paymentNo`、`transactionNo`、`channel`、`currency`、`amountMinor`、`status=CAPTURED`。返回 `REVIEW_REQUIRED` 时可通过以下查询检查未解决的差异。已明确失败后渠道仍回报成功的记录留待人工处理。恢复任务按原支付号逐笔查单，独立的日账单核对参见 6.18。

```sql
SELECT payment_no, operation, expected_amount, expected_currency,
       observed_amount, observed_currency, first_seen_at
FROM t_payment_review
WHERE resolved_at IS NULL
ORDER BY first_seen_at;
```

**部分退款**在 `access-control` 下启用。POST `/api/orders/{orderId}/partial-refunds` 使用 `Idempotency-Key` 及 `{"amountMinor":60,"currency":"JPY"}` 格式。GET 同一路径返回买家自己的退款明细。对仍待确认的支付和退款保留本地资金门禁，渠道调用在短事务提交后执行，超时后通过查单逐步收敛。主库由 Flyway V10–V12 迁移。

### 6.18 渠道日账单核对

模拟渠道按渠道和已结束的 UTC 日期导出扣款、整单退款和部分退款。使用 `payment-statements` 非 Web 模式导入已迁移到 V13 的 PostgreSQL。单份文件最多 4 MiB、一万条渠道流水，实验库按单商户隔离。历史模拟流水缺少渠道入账时间时不纳入导出。

账单下载接口（`GET /internal/payments/statements/{channel}/{date}`，在渠道进程 8091 上）默认关闭。启用后需要独立 Bearer 下载令牌，响应使用 Ed25519 私钥签名。导入端固定商户、公钥和密钥编号，在解析原始 JSON 及写入对账表之前完成验签。签名覆盖协议版本、商户、密钥编号、渠道、账单日和原始 JSON 字节。在线模式要求 HTTPS，本机回环实验可用 HTTP，客户端拒绝重定向。在线导入和渠道导出可用同一个 `traceId` 查日志。

```bash
# 以下密钥和令牌只用于本机实验。
ECOMMERCE_BILL_KEYS=$(mktemp -d)
openssl genpkey -algorithm Ed25519 -out "$ECOMMERCE_BILL_KEYS/private.pem"
openssl pkey -in "$ECOMMERCE_BILL_KEYS/private.pem" -pubout -out "$ECOMMERCE_BILL_KEYS/public.pem"
export APP_PROVIDER_STATEMENTS_DOWNLOAD_TOKEN="$(openssl rand -hex 32)"
export APP_RECONCILIATION_DOWNLOAD_TOKEN="$APP_PROVIDER_STATEMENTS_DOWNLOAD_TOKEN"

APP_PROVIDER_STATEMENTS_ENABLED=true \
APP_PROVIDER_STATEMENTS_MERCHANT_ID=lab-merchant \
APP_PROVIDER_STATEMENTS_KEY_ID=lab-key-1 \
APP_PROVIDER_STATEMENTS_PRIVATE_KEY_FILE="$ECOMMERCE_BILL_KEYS/private.pem" \
java -jar ddd-ecommerce-payment-provider/target/ddd-ecommerce-payment-provider-1.0.0.jar &

# 选择模拟渠道已有流水的 UTC 日期，并设置实验库的 POSTGRES_URL、POSTGRES_USER、POSTGRES_PASSWORD。
ECOMMERCE_BILL_DATE=2025-02-04
java -jar ddd-ecommerce-bootstrap/target/ddd-ecommerce-bootstrap-1.0.0.jar \
  --spring.profiles.active=postgres,payment-statements \
  --app.reconciliation.channel=ALIPAY \
  --app.reconciliation.date="$ECOMMERCE_BILL_DATE" \
  --app.reconciliation.merchant-id=lab-merchant \
  --app.reconciliation.key-id=lab-key-1 \
  --app.reconciliation.public-key-file="$ECOMMERCE_BILL_KEYS/public.pem" \
  --app.reconciliation.provider-url=http://127.0.0.1:8091
```

离线导入保留原始账单 JSON，并把响应头 `X-Statement-Signature` 的值原样保存到签名文件。将 `provider-url` 参数换成 `app.reconciliation.file` 和 `app.reconciliation.signature-file`，其余验签参数沿用。离线文件验签覆盖原始字节，保存时需要保留原有空格和换行。本文使用一个预先配置的公钥编号，真实渠道的鉴权方式、签名算法和证书轮换由渠道适配配置。

| 结果 | 判定 |
|---|---|
| `CHANNEL_ONLY` | 渠道有流水，本地没有对应的已确认支付或退款 |
| `LOCAL_ONLY` | 本地在账单日确认，账单里没有该流水。确认跨日时也可能出现，需结合相邻日期和渠道查单判断 |
| `DETAILS_MISMATCH` | 同一业务引用的支付号、渠道流水号、金额或币种有差异 |

账单内先按操作类型和业务引用配对，已存在的本地流水按引用查找，因此渠道 23:59 入账、本地次日确认的同一笔只要字段相符仍能匹配。批次和差异在一个 PostgreSQL 事务内提交。相同渠道、日期和标准化内容的重试复用首份报告，渠道重新签发且只调整行序时也可复用。同日内容变化会失败并保留原报告。导入只保存审计快照，差异处理沿用逐笔查单和现有资金状态门禁。

```sql
SELECT kind, reference_no, issue, local_amount_minor, local_currency,
       channel_amount_minor, channel_currency
FROM t_payment_statement_difference
WHERE batch_id = 'ALIPAY:2025-02-04'
ORDER BY kind, reference_no;
```

## 7. 关键设计决策

### 7.1 订单项保存商品"快照"，而不是引用商品聚合

```java
// OrderItem（订单上下文）
private final String productId;    // 只引用 ID
private final String productName;  // 快照：下单时刻的名称
private final Money unitPrice;     // 快照：下单时刻的成交价
```

**为什么**：① 聚合之间不能持有对象引用，否则一个事务会跨越多个聚合、边界形同虚设；② 商品改价/改名不应影响历史订单（订单是"事实记录"）；③ 查询订单不再依赖商品服务。这是 DDD 最经典的设计决策之一。

### 7.2 聚合 = 事务边界；跨聚合协作 = 领域事件

- 下单事务内：保存 Order → 发布 OrderCreatedEvent → **同事务**内库存锁定（进程内同步事件=强一致，库存不足整单回滚）。
- 支付资格和确认结果分别提交。确认事务里依次保存支付、标记订单已支付和扣减库存。
- **微服务演进路径**：把事务内需要跨服务投递的事件写入 Outbox，由投递器发送到 MQ。消费者持久化去重并校验业务状态。

### 7.3 充血模型 vs 贫血模型（对比）

```java
// ❌ 贫血模型（业务规则散落在 Service 里）
if (order.getStatus() == 1 || order.getStatus() == 2) { ... }
order.setStatus(5);

// ✅ 充血模型（本案例）：规则在聚合上，非法状态无法产生
public void cancel(String reason) {
    assertCanTransitionTo(OrderStatus.CANCELLED); // 状态机守卫
    this.status = OrderStatus.CANCELLED;
    this.cancelledAt = Instant.now();
    this.cancelReason = reason;
    registerEvent(new OrderCancelledEvent(...));  // 事实被记录
}
```

### 7.4 持久化模型 ≠ 领域模型

`OrderPO`（面向表）与 `Order`（面向业务）互转收敛在 `OrderConverter`：

- 聚合不知道自己被存在哪、怎么存；
- PO 不参与业务规则；
- `save()` 区分"新建"与"更新"两条路径，子表（订单项/占用记录/SKU）由 JPA `orphanRemoval` 同步。

### 7.5 仓储重建（reconstitute）与业务创建分离

```java
OrderFactory.create(...)          // 业务路径：校验 + 组装 + 注册 OrderCreatedEvent
Order.reconstitute(...)           // 仓储路径：直接还原状态，不触发任何事件
```

若重建也走工厂，每读一次订单都会"重新下单"一次——这是新手最常见的领域事件事故。

### 7.6 领域层纯净性

- 领域层没有任何 Spring/JPA 注解；领域服务通过 `DomainModelConfiguration` 手工装配；
- 时间用注入的 `Clock`（如取消规约），而不是到处 `Instant.now()`；
- 因此第 8 节的单元测试**毫秒级**完成、不需要容器。

### 7.7 防腐层示例：支付网关

```java
// 领域层只认识这个接口（自己的语言）
public interface PaymentGateway {
    PaymentGatewayResponse pay(PaymentGatewayRequest request);
    PaymentGatewayResponse refund(PaymentGatewayRequest request);
}
// 基础设施层的 MockPaymentGateway：真实项目中对接支付宝 SDK、
// 组装第三方报文、翻译错误码——所有"外部脏活"被隔离在这里
```

### 7.8 CQRS 的务实落法

命令侧（`XxxApplicationService` + 聚合）与查询侧（`XxxQueryService` + DTO record）代码上分离；`PlaceOrderCommand` 不携带价格（价格由服务端经防腐层获取），体现了"命令是对意图的描述，安全数据服务端说了算"。

---

## 8. 测试策略与质量门禁

```bash
mvn test    # 领域单测、应用单测和 H2 并发集成测试
```

| 测试类 | 覆盖内容 |
|---|---|
| `MoneyTest` | 值对象语义：按值判等、不可变、运算 |
| `OrderTest` | 聚合不变量、状态机守卫、事件注册与 pull 清空、取消规约（注入固定 Clock） |
| `InventoryTest` | 锁定、扣减、释放和重复事件语义 |
| `CheckoutConcurrencyTest` | 抢购、库存回滚、下单与支付幂等、支付超时、退款恢复、HTTP 追踪、事务传播 |
| `CommerceAccessIntegrationTest` | 接口角色、买家与商家数据归属、跨商家下单、新商品发号与改价 |
| `HttpPaymentProtectionTest` | HTTP 渠道熔断半开与恢复、并发隔离满载 |
| `OptimisticStockLabTest` | JPA 乐观锁冲突、事务外重试、库存耗尽 |
| `LayerDependencyTest` | **架构约束**（ArchUnit）：领域层零框架依赖、依赖单向、应用层不碰 JPA、接口层不碰基础设施。6 条规则，违反即失败 |
| `QueryStatementCountTest` | **查询条数回归**：商品列表 Hibernate 语句数 = 1（`@EntityGraph` 生效）；订单列表 = 0（走投影，完全不经 JPA）。谁把订单列表改回聚合路径，断言立刻变红 |
| `TransactionSemanticsTest` | **事务四坑**：受检异常默认不回滚、自调用绕过代理、事务不跨线程、RC 与 RR 下可重复读的差异 |
| `InventoryOptimisticLockTest` | **乐观锁**：批量 UPDATE 递增版本后，旧聚合保存会冲突；批量更新必须手动 `version + 1` |
| `CachingProductDetailCacheTest` | **两级缓存 L1**：命中不打 L2、失效后回源、并发读同一 key 只回源一次 |
| `RedisProductDetailCacheTest` | 失效与旧读回填竞争、空结果缓存。用 `-Dddd.test.redis.port` 指定隔离 Redis 端口后运行 |
| `RedisLeaseTest` | Redis 多实例竞争、租约过期后的迟到解锁。使用同一个隔离 Redis 测试端口 |
| `CartTest` | 同 SKU 合并、上限校验、金额汇总 |
| `CopyDraftTest` / `CopyPolicyTest` | AI 文案状态机、置信度不变量、价格/绝对化用语/联系方式合规 |
| `ProductCopyApplicationServiceTest` | 生成编排：违规不落库、低置信度拒绝、审核事件 |
| `CopyPayloadParserTest` / `AfterSalesPayloadParserTest` | 模型输出解析：Markdown 围栏、脏 JSON、越界字段 |
| `AfterSalesPolicyTest` | 售后意图白名单、越权承诺拦截、低置信度转人工 |
| `AfterSalesAssistServiceTest` | 售后分诊编排：拒答与转人工的判定 |
| `RedisTradeAdmissionTest` | Redis 固定窗口限流在**多实例间共享**同一计数 |
| `SignedPaymentStatementsTest` | 渠道账单的 Ed25519 验签（含篡改、错密钥） |
| `PaymentProviderTest` | 模拟渠道：重复扣款/退款复用流水、账单导出 |

### N+1 为什么必须用测试守，而不是靠 code review

本项目三个 PO 的 `@OneToMany` 都是 `FetchType.EAGER`——为了让聚合重建时子集合总是就绪。
代价是**列表查询退化成 N+1**：一条查主表，再给每条主记录查一次子表。

开发库只有几条数据，完全看不出来；数据量一上来就把数据库连接打满。
这种"代码看起来没错、性能却差一个量级"的问题，只能靠断言 SQL 条数来守。

实测（`QueryStatementCountTest`，3 个商品 / 3 个订单，各带 1 个子集合）：

| 查询 | 改造前 | 改造后 | 走的路径 |
|---|---|---|---|
| 商品列表 `findOnSale` | **4 条**（1 + 3） | **1 条**左连接 | 聚合 + `@EntityGraph` |
| 订单列表 `listCustomerOrders` | **4 条**（1 + 3） | **1 条**原生 SQL | 读侧投影，不经 JPA |

两条路径的修法不同，是因为它们该用不同的办法：

- **商品列表**仍然需要聚合（要读 SKU 的价格与规格），所以加
  `@EntityGraph(attributePaths = "skus")`，让 Hibernate 从"follow-on select"
  改为单条 left join。注意 `FetchType` 本身没动——保留 EAGER 是为了不影响
  其它走聚合的路径，只在列表查询这一层做定向优化。
- **订单列表**只为了算一个 `itemCount`，根本不该加载聚合，所以改成读侧投影（见下节）。

> 观察手段：测试属性开 `spring.jpa.properties.hibernate.generate_statistics=true`，
> 断言 `SessionFactory.getStatistics().getPrepareStatementCount()`。
> 生产环境不要开统计（有额外开销）。
>
> **一个反直觉的坑**：这个统计只计 **Hibernate 发出**的 SQL。订单列表改走原生
> `JdbcClient` 后，统计值从 4 直接变成 **0**——一开始会以为查询没执行，其实是
> "完全没经过 JPA"。测试里正是利用这一点：断言 0，就等价于断言"没有加载聚合"。

### 查询侧投影：让 CQRS 真正落地

改造前，`listCustomerOrders` 是这么写的：

```java
// ❌ 为了一个 itemCount，把整单连同全部订单项都加载成领域对象
return orderRepository.findByCustomer(customerId).stream()
        .map(OrderSummaryDTO::from)   // 取 order.getItems().size() 后就把聚合丢掉
        .toList();
```

这正是 README 第 7.8 节说的"查询侧直读"没有做到位的地方——**DTO 的工厂方法
依赖了聚合，于是读路径永远绕不开聚合**。

改造后：

```java
// ✅ 读侧端口 + 投影：一条 SQL 直接产出 DTO
return orderSummaries.listByCustomer(customerId);
```

| 层 | 新增/改动 | 职责 |
|---|---|---|
| application | `OrderSummaries`（新端口） | 只声明"给我订单摘要列表"，不关心怎么查 |
| infrastructure | `JdbcOrderSummaries`（新实现） | 单条 SQL + 相关子查询算 `item_count`，直接装配 DTO |
| application | `OrderSummaryDTO` | **删掉 `from(Order)`**：读模型不再依赖聚合 |
| domain | `OrderRepository.findByCustomer` | **移除**：失去调用方后留着只会误导下一个人 |

`mvn verify` 会守住这个边界：如果有人把实现改回聚合路径，
`QueryStatementCountTest` 里那个"Hibernate 语句数 = 0"的断言会立刻变成 4。

#### 顺带修掉的索引缺口：外键 ≠ 索引

投影 SQL 里按 `order_id` 统计明细条数，于是发现
`t_order_item.order_id` 上**只有外键约束，没有索引**。

```sql
CREATE TABLE t_order_item (
    ...
    order_id varchar(32) REFERENCES t_order (order_id)   -- 只有 FK，没有索引
);
```

**外键不会自动创建索引**：PostgreSQL 只保证引用完整性，不建索引（这正是
"以为有 FK 就有索引"导致慢查询的经典成因）。没有索引时那个子查询就是全表扫描，
订单越多越慢。

已补上 `V14__order_item_lookup_index.sql`。判断要不要建索引的方法：
**凡是出现在 `WHERE` / `JOIN ON` 里的外键列，几乎都需要索引**（写入放大的代价远小于扫描）。

### 质量门禁：覆盖率与静态分析

```bash
mvn test      # 顺带生成各模块覆盖率
mvn verify    # 额外跑 SpotBugs，发现未排除的缺陷会让构建失败
```

**JaCoCo 报告**：`ddd-ecommerce-coverage/target/site/jacoco-aggregate/index.html`

#### 陷阱：单模块覆盖率会骗人

`jacoco:report` 默认只统计**本模块自己的测试**。本项目的集成测试集中在
`ddd-ecommerce-bootstrap`——一个 `@SpringBootTest` 就能跑遍 application 和 infrastructure。
于是在单模块报告里会出现：

> 下表是首次接入 JaCoCo 时的快照（当时 98 个测试）。后面各轮的当前值见本节末的"当前聚合结果"。

| 模块 | 单模块报告（行） | 聚合报告（行） | 差距 |
|---|---|---|---|
| domain | 53.8% | **88.5%** | 被低估 35 |
| application | 7.5% | **76.0%** | **被低估 68，近 10 倍** |
| infrastructure | 14.5% | **52.6%** | 被低估 38 |
| 合计 | 29.7% | **64.2%** | — |

各模块数字相加毫无意义。修法是加一个空的 `ddd-ecommerce-coverage` 模块，
用 `jacoco:report-aggregate` 把 reactor 里所有模块的 `jacoco.exec` 合并后再统计。

当前聚合结果（按层）：

| 层 | 指令 | 分支 | 行 |
|---|---|---|---|
| domain | 86.4% | 58.9% | **88.5%** |
| application | 72.5% | 61.9% | 75.9% |
| interfaces | 70.9% | 44.3% | 63.9% |
| infrastructure | 53.3% | 29.4% | 54.9% |
| 合计 | 62.1% | 44.0% | 64.2% |

> **为什么不把覆盖率设成硬门槛**：任何"必须达到 X%"的规则都会催生"为覆盖率写测试"。
> 覆盖率的正确用法是看**趋势**和**找出从没被执行过的分支**（比如各降级路径），
> 而不是卡一个数字。静态分析则相反——它给的是确定性结论，适合直接当门禁。

#### SpotBugs：45 → 19 修 → 26 排除

首次接入共 45 个发现。处理原则是**先分类，再决定修还是排除**：

| 类别 | 数量 | 处置 |
|---|---|---|
| `DCN_NULLPOINTER_EXCEPTION` | 2 | **修**：`PaymentChannel.of` / `Money.resolve` 原本用 `catch (… \| NullPointerException)` 兜底，改成显式判空 |
| `VA_FORMAT_STRING_USES_NEWLINE` | 2 | **修**：文本块 + `formatted()` 的换行，改成 `String.join("\n", …)` |
| `EI_EXPOSE_REP` / `EI_EXPOSE_REP2`（业务数据） | 15 | **修**：3 个领域事件的 `List.copyOf`；6 个 DTO/命令的紧凑构造器做防御性拷贝 |
| `CT_CONSTRUCTOR_THROW` | 16 | 排除：构造器抛异常是**故意设计**（DDD 不变量守卫），且这些类无 `finalize()`、不开放继承 |
| `UUF_UNUSED_FIELD` | 7 | 排除：Hibernate 通过**字段反射**读写，SpotBugs 看不到；范围限定在 `persistence.po` 包 |
| `EI_EXPOSE_REP2`（注入的协作对象） | 3 | 排除：存的是容器注入的单例（`ObjectMapper` / `TransactionTemplate`），DI 的本质就是共享单例 |

排除规则在 [`config/spotbugs-exclude.xml`](config/spotbugs-exclude.xml)，**每一条都写了理由**。
现在 `mvn verify` 每个模块都是 `BugInstance size is 0`。

> 排除哪一类最需要警惕：`EI_EXPOSE_REP` 如果无脑排除，就会把"聚合内部集合被外部改掉"
> 这类真 bug 一起放过去。所以这里只对**注入的协作对象**开例外，业务数据的 List 一律修。

### 事务语义：四个"代码看起来完全正常"的坑

`TransactionSemanticsTest` 用一张自建的 `tx_lab` 表把这四条钉成断言（不碰业务表、互不干扰）：

| 坑 | 现象 | 为什么会踩 |
|---|---|---|
| 受检异常默认不回滚 | 方法抛 `IOException`，写入**留下来了** | Spring 只对 `RuntimeException` / `Error` 回滚 |
| 自调用绕过代理 | 同类 `this.method()` 调用时 `@Transactional` **完全失效** | 事务是 AOP 代理实现的，自调用不经过代理 |
| 事务不跨线程 | 事务里开新线程写库，外层回滚**撤不掉**它 | 事务状态存在 `TransactionSynchronizationManager` 的 ThreadLocal 里 |
| RC / RR 的可重复读差异 | `READ_COMMITTED` 下同一事务两次读**可能不同** | 这是 RC 的正常语义；以为"一个事务里读到的不变"是常见误解 |

修法分别是：`@Transactional(rollbackFor = Exception.class)`、
把事务方法拆到另一个 Bean（或被调方注入自身代理）、用 `REQUIRES_NEW` 或消息表替代开线程、
按业务需要显式指定 `isolation`。

### 乐观锁：`@Version` 不会自动覆盖批量更新

主链路原本已有「条件更新 + `SELECT … FOR UPDATE`」两层保护，加 `@Version` 补的是第三种情况：
**先读出来、隔一会儿再存回去**的丢失更新（两个事务先后到达，后写的把先写的静默覆盖）。

关键陷阱在批量更新上：

```java
@Modifying
@Query("UPDATE InventoryPO i SET i.available = i.available - :q, ... WHERE i.skuId = :sku")
int reserve(String skuId, int quantity);
```

**Hibernate 的乐观锁检查看不到这条 SQL**——它绕过实体直接改表，不会递增 `version`。
所以必须在这条 SQL 里手动写：

```sql
SET available = available - :quantity,
    locked = locked + :quantity,
    version = version + 1        -- ← 少了这句，乐观锁形同虚设
```

少这一句**不会报错**，只会静默放过丢失更新——这才是最危险的地方。
`InventoryOptimisticLockTest` 用一个"事务 A 读、事务 B 抢先改、事务 A 再存"的场景把它钉死了：
现在 A 的保存会被版本检查拦下并抛冲突，数据保持 B 的结果。

> 配套纪律：冲突后**必须开新事务重读重试**。原事务已被标记 rollback-only，
> 就地重试一定失败——这条在 `OptimisticStockLabTest` 里有对照实验。

### 多级缓存：L1 的 TTL 是一致性窗口，不是性能参数

商品详情是"读极多、写极少"，所以在 Redis 前面加了一层进程内 Caffeine：

```
读 → L1（Caffeine，纳秒）→ L2（Redis，0.5–2ms）→ 数据库
```

三个要点：

1. **L1 顺带做掉了请求合并**。Caffeine 的 `get(key, fn)` 保证同一 key 同时只有一个线程去算，
   其余线程等结果。所以单飞不必自己实现——测试里 16 个线程并发读，L2 只被调用 1 次。
2. **多实例之间 L1 不再一致**。本实例改了价，别的实例的 L1 还留着旧值。
   这里选了三种方案里最保守的一种：把 L1 的 TTL 压到 **5 秒**，用"有界的不一致"换实现简单。
   所以 `ttl-seconds` 是**最长脏读时间**，不是性能旋钮——调大它等于允许更久的价格不一致。
3. **两级失效各管各的**：本进程收到 `ProductDetailChanged` 清自己的 L1；
   跨进程由 Redis 层的「代次 + Lua」处理（见 `RedisProductDetailCache`）。

> 要准实时一致，就得加 Redis Pub/Sub 广播失效，或者把版本号写进 key
> （后者会让每次读都回 Redis，L1 就白加了）。这是明确的取舍，不是遗漏。

### 并发实验和观测

- `POST /api/orders` 支持可选的 `Idempotency-Key`。同一买家用原请求重试会收到原订单号。同一键用于不同请求时返回 HTTP 409。提交后的订单号会与库存预占一起持久化。
- 响应的 `X-Trace-Id` 对应请求日志中的 `traceId`。调高 `com.example.dddecommerce.infrastructure.event` 的日志级别到 DEBUG，可跟踪同步领域事件的类型和 ID。
- 本地演示可加 `--management.endpoints.web.exposure.include=health,metrics`。`commerce.payment.requests` 按每次请求返回的结果计数，`commerce.payment` 按提交的支付终态计数，`commerce.refund` 记录已确认退款。`commerce.checkout` 记录下单结果。

### PostgreSQL 开发与测试隔离

本地电商开发库为 `ddd_ecommerce_dev`，使用项目专用角色。切换 `postgres` profile 时，显式设置 `POSTGRES_URL`、`POSTGRES_USER` 和 `POSTGRES_PASSWORD`，密码从本地凭据管理器读取。该 profile 先执行 Flyway 迁移，再由 Hibernate 校验表结构，商品演示数据默认关闭。新建空的 dev 库后可加 `--app.demo.seed=true` 初始化演示商品。

已有用 Hibernate 建表的电商数据库，先在隔离副本验证迁移并备份原库。首次接入 Flyway 时显式加 `--spring.flyway.baseline-on-migrate=true`，将旧结构登记为 V1，再执行后续迁移。基线登记会检查电商基础表，普通启动保持此开关关闭。V2 更新订单状态与库存预占约束，V3 增加支付派发租约，V4 增加持久化退款意图，V5 增加支付事件 Outbox，V6 增加超时订单扫描索引，V7 增加 SKU ID 唯一约束，V8 增加商品与订单的商家归属，V9 增加支付、退款与 Outbox 的链路字段。V10–V13 依次引入币种、支付差异审查、部分退款与渠道账单；V14 为 `t_order_item.order_id` 补索引（外键不会自动建索引）；V15 给 `t_inventory` 加乐观锁版本列。

默认测试使用独立 H2 内存库。验证 PostgreSQL 时，先启动可丢弃的专用测试库。测试启动时会检查目标库名，只接受 `ddd_ecommerce_test` 或带下划线后缀的同项目测试库。测试会按 `create-drop` 重建该库的应用表。

```bash
mvn test -Dtest=CheckoutConcurrencyTest -Dsurefire.failIfNoSpecifiedTests=false \
    -Dddd.test.jdbc-driver=org.postgresql.Driver \
    -Dddd.test.jdbc-url=jdbc:postgresql://127.0.0.1:5432/ddd_ecommerce_test \
    -Dddd.test.jdbc-user=checkout_test -Dddd.test.jdbc-password="$CHECKOUT_TEST_DB_PASSWORD"
```

迁移已有 PostgreSQL 数据时，若存在重复的 `(order_id, sku_id)`，V2 会失败并回滚。对照订单明细和库存账处理旧数据后再迁移。

---

## 9. 代码导航

```text
ddd-ecommerce/
├── ddd-ecommerce-domain/                      # 领域层（零框架依赖）
│   └── com.example.dddecommerce.domain
│       ├── shared/                            # 共享内核
│       │   ├── AggregateRoot / Entity / Specification
│       │   ├── DomainException / ResourceNotFoundException
│       │   ├── model/    Money / Address / Quantity
│       │   └── event/    DomainEvent / AbstractDomainEvent / DomainEventPublisher(端口)
│       ├── order/                             # 订单上下文（核心域，最丰富）
│       │   ├── Order(聚合根) OrderItem(实体) OrderStatus(状态机)
│       │   ├── OrderFactory / OrderRepository / OrderDomainService
│       │   ├── OrderCancellationPolicy(规约) / OrderId / OrderItemData
│       │   ├── ProductCatalogPort(防腐端口) / ProductSnapshot(快照)
│       │   └── event/    Created/Paid/Shipped/Completed/Cancelled
│       ├── catalog/                           # 商品上下文
│       │   └── Product(聚合根) Sku(实体) ProductFactory ...
│       ├── inventory/                         # 库存上下文
│       │   ├── Inventory(聚合根) InventoryReservation(实体)
│       │   └── InventoryDomainService(按 SKU 顺序预占) / SkuQuantity
│       ├── cart/                              # 购物车上下文
│       │   └── Cart(聚合根) CartItem(实体) CartRepository
│       └── payment/                           # 支付上下文（通用域）
│           ├── Payment(聚合根) PaymentFactory / PaymentChannel
│           ├── gateway/  PaymentGateway(防腐端口) + Request/Response
│           └── event/    PaymentSucceeded / PaymentRefunded
│
├── ddd-ecommerce-application/                 # 应用层
│   └── ...application
│       ├── order/    OrderApplicationService / OrderQueryService / OrderEventHandler
│       │            PlaceOrderCommand / dto.OrderDetailDTO ...
│       │            OrderSummaries(读侧端口：订单列表走投影，不加载聚合)
│       ├── catalog/  ProductApplicationService / ProductQueryService
│       │            ProductDetailCache(缓存端口) / ProductDetailChanged(失效事件)
│       ├── cart/     CartApplicationService / CartQueryService
│       ├── payment/  PaymentApplicationService / PaymentEventHandler
│       ├── protection/ TradeAdmission(限流端口)
│       └── inventory/ InventoryEventHandler / InventoryQueryService
│
├── ddd-ecommerce-infrastructure/              # 基础设施层
│   └── ...infrastructure
│       ├── persistence/
│       │   ├── po/       OrderPO / ProductPO / InventoryPO(含 @Version) / PaymentPO ...(持久化模型)
│       │   ├── jpa/      Spring Data JPA 接口（列表查询用 @EntityGraph 消除 N+1）
│       │   └── converter/ OrderConverter 等（聚合↔PO 互转）
│       ├── repository/   各仓储实现 + InMemoryCartRepository(可替换实现示范)
│       │                 JdbcOrderSummaries(订单列表投影：单条原生 SQL，不经 JPA)
│       ├── catalog/      RedisProductDetailCache(L2) / CachingProductDetailCache(L1, Caffeine)
│       │                 RedisMissBloomFilter(穿透防护)
│       ├── redis/        RedisLease(分布式租约) / RedisTradeAdmission(限流)
│       ├── acl/          ProductCatalogAdapter / MockPaymentGateway / HttpPaymentGateway
│       ├── ai/           Mock*/SpringAi* 适配器 + 输出解析容器
│       ├── event/        SpringDomainEventPublisher(事件发布适配器)
│       └── config/       DomainModelConfiguration(领域对象装配)
│
├── ddd-ecommerce-interfaces/                  # 用户接口层
│   └── ...interfaces.web
│       ├── OrderController / ProductController / CartController
│       ├── PaymentController / InventoryController
│       └── ApiResponse / GlobalExceptionHandler / TradeAdmissionWebConfiguration
│
├── ddd-ecommerce-bootstrap/                   # 启动模块
│   ├── ECommerceApplication / application*.yml
│   ├── bootstrap/        DemoDataInitializer / OrderExpiryJob / PaymentRecoveryJob
│   ├── events/           OrderPaidOutbox / OrderPaidRelay(Outbox 投递)
│   ├── db/migration/     Flyway V1–V15
│   └── src/test/         architecture/(ArchUnit) query/(N+1 条数) tx/(事务语义) inventory/(乐观锁)
│
├── ddd-ecommerce-payment-provider/            # 独立进程：模拟支付渠道
│   ├── PaymentProviderApplication / PaymentProviderController
│   └── ChannelLedger / schema.sql
│
├── ddd-ecommerce-order-view/                  # 独立进程：Kafka 消费 + 查询投影
│   ├── OrderPaidConsumer / PaidOrderProjection / OrderDeadLetterReplay
│   └── OrderViewController
│
├── ddd-ecommerce-tcc-lab/                     # 三个进程：TCC 协调器 + 库存/钱包分支
│   └── TccCoordinator / TccTransactions / ResourceBranch
│
├── ddd-ecommerce-coverage/                    # 空模块：只做覆盖率聚合挂载点
│   └── pom.xml（jacoco:report-aggregate）
│
├── config/spotbugs-exclude.xml                # 静态分析排除规则（每条例外写明理由）
├── Dockerfile / compose.yaml / compose.lab.yaml
└── docs/
    ├── ai/         AI 场景的 需求 → DDD/SDD → TDD 三段式
    └── labs/       docker/(容器与资源实验) + 压测/CAP/TCC 脚本
```

---

## 10. 常见误区对照表

| ❌ 常见错误写法 | ✅ 本案例的做法 | 位置 |
|---|---|---|
| 一个 Service 里写满 if-else 业务规则（事务脚本） | 规则内聚在聚合方法，应用层只编排 | `Order.cancel` 等 |
| 订单项直接引用 Product 聚合对象 | 只存 ID + 快照 | `OrderItem` |
| 一个事务里改两个聚合后互相调用 | 聚合改自身 + 发事件，对方订阅 | `OrderEventHandler` 等 |
| 仓储直接返回 PO 给前端 | PO→聚合→DTO 三层模型各司其职 | `OrderConverter` + DTO |
| 领域层 `@Autowired` 数据库组件 | 仓储接口在领域层，实现在基础设施 | `OrderRepository(Impl)` |
| 聚合重建时误发领域事件 | 独立的 `reconstitute` 路径 | 各聚合 |
| 到处 `new SimpleDateFormat` 式的裸类型（金额用 double、数量用 int 裸传） | `Money` / `Quantity` 值对象 | `shared/model` |
| Controller 里拼业务校验 | Controller 只做协议适配 | `interfaces/web` |
| 在订单里维护一个 stock 字段 | 库存独立上下文 + 两阶段占用模型 | `Inventory` |
| 查询也走聚合业务方法 | CQRS：QueryService 直读仓储 | `OrderQueryService` |

上表是**建模层面**的取舍。下面这张是**工程与运行时**的坑——它们共同的特点是
"代码看起来完全正确、测试也能过"，只在数据量或并发上来后才暴露。详细说明见 8 节。

| ❌ 常见错误写法 | ✅ 本案例的做法 | 位置 |
|---|---|---|
| 依赖 EAGER 集合顺手做列表查询，不去看 SQL 条数 | 查询方法加 `@EntityGraph`，并用 `getPrepareStatementCount()` 断言条数 | `ProductJpaRepository` / `QueryStatementCountTest` |
| 为了一个 `itemCount` 把整单聚合加载出来再丢掉 | 读侧投影端口 + 单条 SQL 直接产 DTO | `OrderSummaries` / `JdbcOrderSummaries` |
| 以为外键会自动建索引 | 显式建索引（外键只保证引用完整性） | `V14__order_item_lookup_index.sql` |
| 加了 `@Version` 就以为万事大吉，批量 UPDATE 却不递增版本 | 批量 SQL 里手动 `version = version + 1` | `InventoryJpaRepository.reserve` |
| 抛受检异常以为会回滚 | 显式 `@Transactional(rollbackFor = Exception.class)` | 见 `TransactionSemanticsTest` |
| 同类 `this.xxx()` 调用，以为 `@Transactional` 生效 | 拆到另一个 Bean，或注入自身代理 | 见 `TransactionSemanticsTest` |
| 事务方法里开新线程写库，以为能一起回滚 | 用消息表 / `REQUIRES_NEW` 明确边界；事务不跨线程 | 见 `TransactionSemanticsTest` |
| 把多级缓存 L1 的 TTL 当性能参数来调大 | 它是**一致性窗口**（最长脏读时间），默认 5 秒 | `CachingProductDetailCache` |

---

## 11. 进阶练习建议

按难度递增，每一条都建立在本案例代码之上：

1. **会员上下文**：新建 `Member` 聚合（收货地址簿），下单时从地址簿选择地址（练习新上下文接入 + 防腐层）。
2. **优惠券/营销上下文**：下单命令接入优惠券，订单总价 = 商品小计 - 优惠（练习领域服务 + 快照）。
3. **超时关单**：用 Spring `@Scheduled` 扫描超时待支付订单并自动取消（练习定时任务复用领域事件链）。
4. **购物车 Redis 化**：给 `CartRepository` 写一个 Redis 实现（练习"接口不变、实现替换"）。
5. **事件异步化**：对照同步监听、提交后监听和 Outbox，模拟提交成功但消息发送前进程退出。
6. **接入真实支付渠道**：为 `PaymentGateway` 写一个沙箱环境的支付宝适配器（练习防腐层真实落地）。
7. **乐观锁**：在独立实验中用 `InventoryPO.@Version` 对照当前条件更新，比较热点下的冲突重试。
8. **查询侧独立化**：为订单列表建一张读表/ES 索引，由领域事件驱动同步（练习 CQRS 读写分离）。
9. **事件溯源（Event Sourcing）**：尝试用"事件流重建聚合"替代 `reconstitute`（进阶，理解为什么订单天然适合事件溯源）。
10. **拆微服务**：把 inventory、payment 拆成独立 Spring Boot 应用，事件改 RocketMQ/Kafka 传输（练习上下文物理隔离 + Saga 补偿）。

---

## 12. AI 接入：Spring AI 场景

本项目新增两个 AI 场景，完整走通"需求分析 → DDD → SDD → TDD"，文档见 [`docs/ai/`](docs/ai/README.md)。

| 场景 | 类型 | AI 做什么 | 人做什么 | 关键护栏 |
|---|---|---|---|---|
| 商品文案草稿 | 写路径 | 生成标题/描述/卖点 | 审核通过或驳回 | 价格/绝对化用语/联系方式拦截、置信度阈值、状态机 |
| 售后工单分诊 | 读路径 | 意图分类 + 建议回复 | 确认后发送 | 意图白名单、低置信度转人工、越权承诺拦截 |

**架构**：AI 能力是应用层端口，Spring AI 只是适配器；领域层不依赖任何模型 SDK。

```mermaid
flowchart LR
    C["Controller"]
    S["ApplicationService"]
    P{{"Port<br/>（应用层声明）"}}
    A1["Spring AI 适配器"]
    A2["Mock 适配器"]
    D["Domain<br/>聚合 / 规约"]

    C --> S
    S --> P
    P --> A1
    P --> A2
    S --> D

    classDef port    fill:#fff4e6,stroke:#d48806,stroke-width:2.5px,color:#7a4f00
    classDef adapter fill:#eaf7e6,stroke:#389e0d,stroke-width:1.5px,color:#1f5c07
    classDef layer   fill:#e8f3ff,stroke:#1677ff,stroke-width:1.5px,color:#0b3d91

    class P port
    class A1,A2 adapter
    class C,S layer
    class D layer
```

**默认 Mock，零配置体验**（无需 API Key）：

```bash
mvn spring-boot:run
curl -X POST localhost:8080/api/ai/products/P1/copy-drafts
curl -X POST localhost:8080/api/ai/after-sales/suggestions \
  -H 'Content-Type: application/json' -d '{"orderId":"O1","message":"快递到哪了"}'
```

生成后进入**审核闭环**（草稿是不可变聚合，必须人工过一道）：

```bash
# 查询草稿
curl -s localhost:8080/api/ai/copy-drafts/<draftId>
# 审核通过
curl -X POST localhost:8080/api/ai/copy-drafts/<draftId>/approve \
  -H 'Content-Type: application/json' -d '{"reviewer":"seller-a"}'
# 驳回（必须给理由）
curl -X POST localhost:8080/api/ai/copy-drafts/<draftId>/reject \
  -H 'Content-Type: application/json' -d '{"reviewer":"seller-a","reason":"含绝对化用语"}'
```

> 在 `access-control` profile 下，审核人身份取自 Bearer 令牌，请求体里的 `reviewer` 不生效。

**切换真实模型**：设置 `SPRING_AI_OPENAI_API_KEY`，并把 `app.ai.provider` 改为 `spring-ai`。
兼容 OpenAI 协议的国产模型（DeepSeek/通义）通过 `spring.ai.openai.base-url` 指向即可；未配置 Key 时启动即失败并提示原因（fail fast）。

**面试可讲**：为什么 AI 不进领域层、为什么草稿要建聚合、为什么提示词不能替代领域校验、503/422/400 如何分级。
**本地真实验证**：已用本机 Ollama（qwen2.5:0.5b）与 Docker PostgreSQL 跑通真实链路，
记录见 [docs/ai/04-local-verification.md](docs/ai/04-local-verification.md)。
PostgreSQL 为可选 profile。启用时按上面的开发与测试隔离说明指定连接参数。


---

## 附：本案例验证记录

**测试**（`mvn clean test`）：**120 个**，0 失败，5 跳过（Redis 相关测试需 `-Dddd.test.redis.port` 指定隔离实例）。

| 模块 | 测试数 | 跳过 |
|---|---|---|
| domain | 38 | 0 |
| application | 10 | 0 |
| infrastructure | 23 | 4 |
| bootstrap | 45 | 1 |
| payment-provider | 4 | 0 |

**质量门禁**（`mvn clean verify`）：9 个子模块中 8 个跑 SpotBugs，全部 `BugInstance size is 0`（`ddd-ecommerce-coverage` 无生产代码，已 `skip`）；聚合覆盖率行 64.2%（domain 88.5%）。

**构建与运行**：9 个子模块（含覆盖率聚合模块）构建成功；可执行 Jar 启动约 7 秒。

**端到端冒烟**：加购 → 下单（库存锁定 50→49 / locked 1）→ 支付（订单 PAID、库存终扣 locked 0）→ 未支付取消（库存回补 50）→ 支付后取消（库存回补 + 退款）→ 库存不足拦截 → 非法状态流转拦截。

**容器化**（`docker compose up -d app`）：连接共享 PostgreSQL，Flyway 自动迁移至 V15；`/actuator/health` 为 UP；商品详情两层缓存生效（首次 157ms → 命中 8ms）；Outbox → Kafka → order-view 投影链路打通。
