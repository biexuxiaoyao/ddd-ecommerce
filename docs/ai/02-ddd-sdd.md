# 02 · DDD 建模与 SDD 规格

## 1. 限界上下文与上下文映射

```
┌──────────────┐        ProductId         ┌───────────────────┐
│   catalog    │◄─────────────────────────│    copywriting     │
│ 商品/价格/上下架 │        只读引用            │  文案草稿/审核/发布事件 │
└──────────────┘                          └───────────────────┘
        ▲                                          │
        │ 订单/售后上下文通过 ID 引用，不共享聚合          │ CopyDraftApprovedEvent
        │                                          ▼
┌──────────────┐                          ┌───────────────────┐
│  aftersales  │  只读建议，不写库            │  下游：发布/索引/审计  │
└──────────────┘                          └───────────────────┘
```

| 上下文 | 职责 | 与其他上下文的关系 |
|---|---|---|
| catalog | 商品主数据、价格、上下架 | 文案上下文只读取商品信息，不反向修改 |
| copywriting（新增） | 文案草稿、合规、审核状态机 | 通过 `ProductId` 关联商品；审核通过发事件 |
| aftersales（新增） | 售后意图与回复建议 | 无状态，不持有订单聚合 |

> 关键点：AI 没有制造新的"智能上下文"，它被放在**支撑子域**里，仍然服从原有边界。

## 2. 领域模型（copywriting）

### 2.1 聚合

`CopyDraft`（聚合根）

| 元素 | 类型 | 说明 |
|---|---|---|
| id | CopyDraftId | 草稿标识 |
| productId | String | 关联商品（跨上下文只存 ID） |
| copy | ProductCopy | 标题/描述/卖点（值对象） |
| model / confidence | String / double | 可追溯的生成来源 |
| status | CopyDraftStatus | PENDING_REVIEW / APPROVED / REJECTED |

**不变量**

1. 生成时置信度必须在 `[0.6, 1]`；
2. 只有 `PENDING_REVIEW` 可以 `approve`/`reject`；
3. 审核人、驳回原因不能为空；
4. `ProductCopy` 结构合法（非空）是聚合创建的前提；
5. 合规性由 `CopyPolicy` 在进入聚合前裁决（结构 vs 合规分离）。

### 2.2 值对象

- `ProductCopy(title, description, sellingPoints)`：不可变、按值判等；
- `CopyDraftId`：强类型标识，避免把 String 到处传。

### 2.3 领域事件

| 事件 | 触发 | 订阅方（示例） |
|---|---|---|
| CopyDraftGeneratedEvent | 草稿生成 | 质量看板、审计 |
| CopyDraftApprovedEvent | 审核通过 | 商品发布、搜索索引 |
| CopyDraftRejectedEvent | 驳回 | 提示词迭代、模型评估 |

### 2.4 仓储

`CopyDraftRepository` 定义在领域层；教学实现是 `InMemoryCopyDraftRepository`，生产替换 JPA 即可，用例无需改动。

### 2.5 领域服务/规约

`CopyPolicy.violations(copy)` 返回全部违规项，`assertCompliant` 一次性抛出——便于运营一次看到所有问题，而不是挤牙膏式报错。

## 3. 领域模型（aftersales）

| 元素 | 类型 | 说明 |
|---|---|---|
| AfterSalesIntent | 枚举 | 六种意图白名单 |
| AfterSalesSuggestion | 值对象 | intent/confidence/reply/escalate/notes |
| AfterSalesPolicy | 领域服务 | 收紧建议：低置信度/OTHER 转人工；拦截越权承诺 |

读路径没有聚合与仓储：**没有状态变化，就不需要为它造一个聚合**。

## 4. 端口与防腐层（ACL）

| 端口 | 定义位置 | 实现 | 职责 |
|---|---|---|---|
| ProductCopyGenerator | application | SpringAiProductCopyGenerator / MockProductCopyGenerator | 把商品上下文变成结构化文案 |
| AfterSalesAssistant | application | SpringAiAfterSalesAssistant / MockAfterSalesAssistant | 把留言变成分类与建议 |

防腐层做三件事：

1. **协议翻译**：模型文本 → JSON → 应用层记录；
2. **失败翻译**：网络异常 → `AiUnavailableException`，解析失败 → `AiOutputInvalidException`；
3. **上下文最小化**：只传必要字段，不把 PII 带进提示词。

## 5. 关键设计决策

| 决策 | 选择 | 理由 | 代价 |
|---|---|---|---|
| AI 产物是否直接写商品 | 否，先建草稿 | AI 输出是建议，人工决策必须留痕 | 多一个聚合与审核流程 |
| 审核通过如何生效 | 发领域事件，下游异步消费 | 一个事务只改一个聚合 | 最终一致，需要补偿/重试 |
| 端口放领域层还是应用层 | 应用层 | 生成文案没有业务不变量；不变量在聚合/规约 | 领域层看不到"AI 能力"（刻意） |
| 默认用 Mock 还是真实模型 | Mock | 可离线、可重复、测试确定性 | 演示效果不如真实模型 |
| 草稿存储 | 内存 | 聚焦建模与测试；接口已抽象 | 重启丢失，生产需 JPA |

## 6. SDD：用户故事与验收标准

采用"规格即验收标准"的写法：每条 AC（Acceptance Criteria）都必须能映射到自动化测试。

### US-EC-AI-01 生成文案草稿

> 作为商品运营，我希望为商品生成一份待审核文案，以便减少初稿撰写时间。

| AC | Given | When | Then |
|---|---|---|---|
| AC1 | 商品存在且模型返回合规内容 | 请求生成 | 返回草稿 ID，状态为 PENDING_REVIEW，发布 Generated 事件 |
| AC2 | 商品不存在 | 请求生成 | 业务异常，不调用模型 |
| AC3 | 模型返回价格/绝对化用语/联系方式 | 请求生成 | 400，返回违规项，不落库 |
| AC4 | 模型置信度 < 0.6 | 请求生成 | 422，不落库 |
| AC5 | 模型返回非 JSON | 请求生成 | 422，提示输出非法 |
| AC6 | 模型超时 | 请求生成 | 503，可重试，不落库 |

### US-EC-AI-02 审核文案草稿

> 作为内容审核员，我希望通过或驳回草稿，并留下审核记录。

| AC | Given | When | Then |
|---|---|---|---|
| AC1 | 草稿为 PENDING_REVIEW | 审核通过 | 状态 APPROVED，记录审核人，发布 Approved 事件 |
| AC2 | 草稿为 PENDING_REVIEW | 驳回并填写原因 | 状态 REJECTED，记录原因，发布 Rejected 事件 |
| AC3 | 驳回原因为空 | 驳回 | 400 |
| AC4 | 草稿已审核 | 再次审核 | 400，状态机拒绝 |
| AC5 | 非审核人（空 reviewer） | 审核 | 400 |

### US-EC-AI-03 售后分诊

> 作为客服，我希望系统给出意图与回复建议，以便快速响应；不确定时必须转人工。

| AC | Given | When | Then |
|---|---|---|---|
| AC1 | 留言包含"退款" | 请求分诊 | intent=REFUND，返回建议回复 |
| AC2 | 置信度 < 0.65 | 请求分诊 | escalate=true，并记录原因 |
| AC3 | 意图无法判断 | 请求分诊 | intent=OTHER，escalate=true |
| AC4 | 回复含"保证退款" | 请求分诊 | 400，拦截 |
| AC5 | 留言为空 | 请求分诊 | 400 |

## 7. API 契约

| 方法 | 路径 | 请求 | 成功响应 |
|---|---|---|---|
| POST | `/api/ai/products/{productId}/copy-drafts` | — | `data: draftId` |
| GET | `/api/ai/copy-drafts/{draftId}` | — | `CopyDraftDTO` |
| POST | `/api/ai/copy-drafts/{draftId}/approve` | `{reviewer}` | `data: null` |
| POST | `/api/ai/copy-drafts/{draftId}/reject` | `{reviewer, reason}` | `data: null` |
| POST | `/api/ai/after-sales/suggestions` | `{orderId, message}` | `AfterSalesSuggestion` |

错误语义：

| 状态码 | 含义 | 客户端动作 |
|---|---|---|
| 400 | 领域规则/业务异常 | 修正输入，不要盲目重试 |
| 422 | AI 输出不合法 | 调整提示词/换模型；重试通常无效 |
| 503 | AI 服务不可用 | 指数退避重试或降级 |
| 500 | 未预期异常 | 告警 |

## 8. Prompt 规范（S1）

**System**

```text
你是资深电商文案编辑……只输出 JSON：
{"title":string,"description":string,"sellingPoints":string[],"confidence":number}
标题4~60字；描述20~500字；卖点1~5条且每条≤30字；
不得出现价格/金额/货币符号；不得使用"最""第一""顶级""100%""绝对"；
不得出现手机号/微信/QQ；confidence 为 0~1。
```

**User**

```text
商品名称：{name}
商品描述：{description}
SKU 规格：{specs}
```

注意：提示词只是"第一道防线"，最终裁决在 `CopyPolicy` 与聚合不变量。

## 9. 非功能要求

| 维度 | 要求 |
|---|---|
| 超时 | 单次模型调用 ≤ 10s（后续可配） |
| 重试 | 仅对 503/超时重试，最多 2 次，指数退避 |
| 幂等 | 生成接口非幂等（每次生成新草稿）；审核接口按状态机天然幂等保护 |
| 可观测 | 记录 model、confidence、耗时、违规项、采纳/驳回 |
| 安全 | 不记录完整提示词中的敏感字段；日志脱敏 |
| 成本 | 后续增加按商品/租户的配额与缓存 |
