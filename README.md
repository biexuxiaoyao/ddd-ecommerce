# DDD 电商平台后台服务（教学案例）

> 一个以**领域驱动设计（DDD）**为核心、严格遵循**四层架构**的电商后台服务，用最小的代码量把 DDD 的战略设计与战术设计"每一项"都落到可运行的代码上。
>
> 技术栈：Java 17 · Spring Boot 3.5 · Spring AI 1.1 · Spring Data JPA · H2 内存数据库 · Lombok · JUnit 5
>
> **开箱即用**：无需安装数据库，`mvn spring-boot:run` 即可跑通"加购 → 下单 → 锁库存 → 支付 → 扣库存 → 取消 → 释放库存/退款"全流程。

---

## 目录

1. [项目定位与学习目标](#1-项目定位与学习目标)
2. [快速开始](#2-快速开始)
3. [四层架构与模块设计](#3-四层架构与模块设计)
4. [战略设计：子域、限界上下文、上下文映射](#4-战略设计)
5. [战术设计：九大模式与代码映射表](#5-战术设计模式映射表)
6. [三大核心流程解析（含时序图）](#6-核心流程解析)
7. [关键设计决策逐条剖析](#7-关键设计决策)
8. [测试策略](#8-测试策略)
9. [代码导航（目录树注释版）](#9-代码导航)
10. [常见误区对照表](#10-常见误区对照表)
11. [进阶练习建议](#11-进阶练习建议)
12. [AI 接入：Spring AI 场景](#12-ai-接入spring-ai-场景)

---

## 1. 项目定位与学习目标

| 学习目标 | 对应内容 |
|---|---|
| 理解四层架构的职责与依赖方向 | 5 个 Maven 模块，领域层零框架依赖 |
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

- JDK 17+（本案例在 JDK 21 上验证通过）
- Maven 3.8+（或使用 IDE 内置 Maven）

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

### 2.3 全流程 API 演示（可直接复制执行）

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
| `ddd-ecommerce-bootstrap` | 启动器 | Spring Boot 启动类、application.yml、演示数据 | 全部 |

### 3.2 依赖方向（编译期强制）

```mermaid
graph TD
    BOOT[bootstrap 启动模块] --> IF[interfaces 用户接口层]
    BOOT --> INF[infrastructure 基础设施层]
    IF --> APP[application 应用层]
    INF --> DOM[domain 领域层]
    APP --> DOM
    IF -.-> DOM

    style DOM fill:#ffe9c7,stroke:#d48806,stroke-width:2px
    style APP fill:#e6f4ff,stroke:#1677ff
    style INF fill:#f6ffed,stroke:#52c41a
    style IF fill:#f9f0ff,stroke:#722ed1
    style BOOT fill:#fff1f0,stroke:#cf1322
```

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
graph LR
    CART[购物车上下文] -->|Customer/Supplier<br/>应用层直连商品仓储| CATALOG[商品上下文]
    ORDER[订单上下文<br/>核心域] -->|防腐层 ACL<br/>ProductCatalogPort| CATALOG
    ORDER -->|发布事件<br/>OrderCreated/Paid/Cancelled| INV[库存上下文]
    PAY[支付上下文] -->|发布事件<br/>PaymentSucceeded| ORDER
    ORDER -->|发布事件<br/>OrderCancelled| PAY
    ORDER -.->|共享内核 Shared Kernel<br/>Money / Address / 领域事件基类| PAY
    PAY -->|防腐层 ACL<br/>PaymentGateway| GATEWAY{{外部支付渠道<br/>支付宝/微信}}

    style ORDER fill:#ffe9c7,stroke:#d48806,stroke-width:2px
    style GATEWAY fill:#fff0f6,stroke:#c41d7f,stroke-dasharray: 5 5
```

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
    participant C as 客户端
    participant OC as OrderController<br/>(接口层)
    participant OAS as OrderCheckout<br/>(应用层)
    participant ACL as ProductCatalogAdapter<br/>(防腐层)
    participant P as Product 聚合<br/>(商品上下文)
    participant F as OrderFactory<br/>(工厂)
    participant R as OrderRepository<br/>(仓储)
    participant IEH as InventoryEventHandler<br/>(库存事件监听)
    participant IDS as InventoryDomainService<br/>(领域服务)

    C->>OC: POST /api/orders
    OC->>OAS: placeOrder(命令, 可选 Idempotency-Key)
    OAS->>OAS: 锁定买家记录，检查幂等回执
    OAS->>ACL: getSnapshot(productId, skuId)
    ACL->>P: 读商品聚合 + assertOnSale()
    P-->>ACL: ProductSnapshot(名称/价格快照)
    OAS->>OAS: OrderDomainService<br/>校验待支付订单上限
    OAS->>F: create(买家, 地址, 快照+数量)
    F-->>OAS: Order 聚合(含 OrderCreatedEvent)
    OAS->>R: save(order) 整存整取
    OAS->>OAS: publishAll(order.pullDomainEvents())
    OAS->>IEH: OrderCreatedEvent(进程内同步, 同事务)
    IEH->>IDS: lockForOrder(orderId, SKU+数量)
    IDS->>IDS: 按 SKU 排序执行库存条件更新与新增预占
    Note over IDS: 库存不足→异常→整单回滚(强一致)
    OAS-->>OC: orderId
    OC-->>C: ApiResponse.ok(orderId)
```

### 6.2 支付（先取得支付资格，再调用渠道）

```mermaid
sequenceDiagram
    participant C as 客户端
    participant PAS as PaymentApplicationService
    participant PT as PaymentTransactions
    participant GW as MockPaymentGateway
    participant OEH as OrderEventHandler
    participant IEH as InventoryEventHandler

    C->>PAS: POST /api/payments (orderId, channel)
    PAS->>PT: prepare，按订单取得数据库行锁
    PT-->>PAS: 提交支付号和 PAYMENT_PENDING
    PAS->>GW: pay(paymentNo)，无数据库事务
    GW-->>PAS: 成功与渠道流水号
    PAS->>PT: complete，重新锁订单并保存支付结果
    PT->>OEH: PaymentSucceededEvent
    OEH->>IEH: 订单变为 PAID，发布 OrderPaidEvent
    IEH->>IEH: 预占转为扣减
    PT-->>PAS: 提交支付单、订单和库存
    PAS-->>C: 返回支付结果
```

- 重复提交相同渠道的支付请求复用原支付号。待确认时先查询原渠道结果。查不到终态且派发租约到期时，重试会沿用原支付号。状态明确为失败后可以发起新支付。
- 支付资格事务同时保存 30 秒派发租约。定时任务每隔 5 秒扫描一批待恢复支付，按订单行锁重新取得资格后先查询再派发，收敛渠道尚未调用或结果未写回的情况。
- 订单处于 `PAYMENT_PENDING` 时拒绝取消，先确认支付结果。模拟渠道在当前 JVM 内保存结果。真实渠道适配器必须支持同一 `paymentNo` 跨进程幂等。

### 6.3 取消订单（补偿/逆向流程，多订阅者）

```mermaid
sequenceDiagram
    participant OAS as OrderApplicationService
    participant POL as OrderCancellationPolicy<br/>(规约)
    participant IEH as InventoryEventHandler
    participant PEH as PaymentEventHandler
    participant GW as PaymentGateway(防腐层)

    OAS->>POL: assertCancellable(order)<br/>待支付随时取消 / 已支付24h内
    OAS->>OAS: order.cancel(reason) → 注册 OrderCancelledEvent
    OAS->>OAS: save + 发布事件
    par 库存上下文响应
        IEH->>IEH: release(orderId)<br/>未支付→还库存 / 已扣减→回补(幂等)
    and 支付上下文响应
        PEH->>GW: refund(...)
        PEH->>PEH: payment.markRefunded()
    end
```

> 学习要点：取消订单是**流程发起方**，库存释放与退款是两个**独立订阅方**——新增订阅方（如发短信、记积分）无需改动订单代码。

### 6.4 订单状态机

```mermaid
stateDiagram-v2
    [*] --> CREATED: 下单(工厂创建)
    CREATED --> PAID: 支付成功(事件)
    CREATED --> CANCELLED: 取消(随时)
    PAID --> SHIPPED: 商家发货
    PAID --> CANCELLED: 取消(24小时内,触发退款)
    SHIPPED --> COMPLETED: 确认收货
    COMPLETED --> [*]
    CANCELLED --> [*]
```

状态流转规则内置于 `OrderStatus` 枚举（`canTransitionTo`），所有变更必须过 `Order.assertCanTransitionTo` 守卫。

---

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

## 8. 测试策略

```bash
mvn test    # 领域单测、应用单测和 H2 并发集成测试
```

| 测试类 | 覆盖内容 |
|---|---|
| `MoneyTest` | 值对象语义：按值判等、不可变、运算 |
| `OrderTest` | 聚合不变量、状态机守卫、事件注册与 pull 清空、取消规约（注入固定 Clock） |
| `InventoryTest` | 锁定、扣减、释放和重复事件语义 |
| `CheckoutConcurrencyTest` | 抢购、库存回滚、下单与支付幂等、支付超时、HTTP 追踪、事务传播 |
| `CartTest` | 同 SKU 合并、上限校验、金额汇总 |
| `CopyDraftTest` / `CopyPolicyTest` | AI 文案状态机、置信度不变量、价格/绝对化用语/联系方式合规 |
| `ProductCopyApplicationServiceTest` | 生成编排：违规不落库、低置信度拒绝、审核事件 |
| `CopyPayloadParserTest` 等 | 模型输出解析：Markdown 围栏、脏 JSON、越界字段 |

### 并发实验和观测

- `POST /api/orders` 支持可选的 `Idempotency-Key`。同一买家用原请求重试会收到原订单号。同一键用于不同请求时返回 HTTP 409。提交后的订单号会与库存预占一起持久化。
- 响应的 `X-Trace-Id` 对应请求日志中的 `traceId`。调高 `com.example.dddecommerce.infrastructure.event` 的日志级别到 DEBUG，可跟踪同步领域事件的类型和 ID。
- 本地演示可加 `--management.endpoints.web.exposure.include=health,metrics` 启动，然后查看 `/actuator/metrics/commerce.checkout` 和 `/actuator/metrics/commerce.payment`。指标按有限的 outcome 分类。下单创建和支付成功在各自事务提交后计数。

### PostgreSQL 开发与测试隔离

本地电商开发库为 `ddd_ecommerce_dev`，使用项目专用角色。切换 `postgres` profile 时，显式设置 `POSTGRES_URL`、`POSTGRES_USER` 和 `POSTGRES_PASSWORD`，密码从本地凭据管理器读取。该 profile 先执行 Flyway 迁移，再由 Hibernate 校验表结构，商品演示数据默认关闭。新建空的 dev 库后可加 `--app.demo.seed=true` 初始化演示商品。

已有用 Hibernate 建表的电商数据库，先在隔离副本验证迁移并备份原库。首次接入 Flyway 时显式加 `--spring.flyway.baseline-on-migrate=true`，将旧结构登记为 V1，再执行 V2 和 V3。基线登记会检查电商基础表，普通启动保持此开关关闭。V2 更新订单状态约束及库存预占唯一约束，V3 增加支付派发租约。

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
│       ├── catalog/  ProductApplicationService / ProductQueryService
│       ├── cart/     CartApplicationService / CartQueryService
│       ├── payment/  PaymentApplicationService / PaymentEventHandler
│       └── inventory/ InventoryEventHandler / InventoryQueryService
│
├── ddd-ecommerce-infrastructure/              # 基础设施层
│   └── ...infrastructure
│       ├── persistence/
│       │   ├── po/       OrderPO / ProductPO / InventoryPO / PaymentPO ...(持久化模型)
│       │   ├── jpa/      Spring Data JPA 接口
│       │   └── converter/ OrderConverter 等（聚合↔PO 互转）
│       ├── repository/   各仓储实现 + InMemoryCartRepository(可替换实现示范)
│       ├── acl/          ProductCatalogAdapter / MockPaymentGateway(防腐层)
│       ├── event/        SpringDomainEventPublisher(事件发布适配器)
│       └── config/       DomainModelConfiguration(领域对象装配)
│
├── ddd-ecommerce-interfaces/                  # 用户接口层
│   └── ...interfaces.web
│       ├── OrderController / ProductController / CartController
│       ├── PaymentController / InventoryController
│       └── ApiResponse / GlobalExceptionHandler
│
└── ddd-ecommerce-bootstrap/                   # 启动模块
    ├── ECommerceApplication / application.yml
    └── bootstrap/DemoDataInitializer(种子数据)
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
    C[Controller] --> S[ApplicationService]
    S --> P{{Port}}
    P --> A1[Spring AI 适配器]
    P --> A2[Mock 适配器]
    S --> D[Domain 聚合/规约]
```

**默认 Mock，零配置体验**（无需 API Key）：

```bash
mvn spring-boot:run
curl -X POST localhost:8080/api/ai/products/P1/copy-drafts
curl -X POST localhost:8080/api/ai/after-sales/suggestions \
  -H 'Content-Type: application/json' -d '{"orderId":"O1","message":"快递到哪了"}'
```

**切换真实模型**：设置 `SPRING_AI_OPENAI_API_KEY`，并把 `app.ai.provider` 改为 `spring-ai`。
兼容 OpenAI 协议的国产模型（DeepSeek/通义）通过 `spring.ai.openai.base-url` 指向即可；未配置 Key 时启动即失败并提示原因（fail fast）。

**面试可讲**：为什么 AI 不进领域层、为什么草稿要建聚合、为什么提示词不能替代领域校验、503/422/400 如何分级。
**本地真实验证**：已用本机 Ollama（qwen2.5:0.5b）与 Docker PostgreSQL 跑通真实链路，
记录见 [docs/ai/04-local-verification.md](docs/ai/04-local-verification.md)。
PostgreSQL 为可选 profile。启用时按上面的开发与测试隔离说明指定连接参数。


---

## 附：本案例验证记录

- ✅ `mvn clean test`：**56/56** 单元测试通过（37 领域 + 10 应用 + 9 基础设施）
- ✅ `mvn package` 构建 5 模块成功，可执行 Jar 启动约 9 秒
- ✅ 端到端冒烟验证通过：加购 → 下单（库存锁定 50→49/locked 1）→ 支付（订单 PAID、库存终扣 locked 0）→ 未支付取消（库存回补 50）→ 支付后取消（库存回补 + 退款）→ 库存不足拦截 → 非法状态流转拦截
