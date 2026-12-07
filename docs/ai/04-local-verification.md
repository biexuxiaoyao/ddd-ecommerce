# 04 · 本地真实环境验证（Ollama + PostgreSQL）

> 目的：验证"Mock 全绿"之外的 Real Path——真实模型、真实数据库、真实 HTTP 链路。
> 结论先行：**链路与护栏全部生效；0.5B 模型的内容质量不足，恰好证明"草稿 + 人工审核"不是多余的。**

## 1. 环境

| 组件 | 配置 |
|---|---|
| Ollama | `qwen2.5:0.5b`（本地，仅此一个对话模型） |
| API | OpenAI 兼容：`http://localhost:11434`，Key 任意（如 `ollama`） |
| 数据库 | Docker `postgres:16-alpine`，库 `ddd_ecommerce` |
| 应用 | Spring Boot 3.5.16 + Spring AI 1.1.8，JDK 25 |

```bash
export AI_PROVIDER=spring-ai
export AI_MODEL=qwen2.5:0.5b
export SPRING_AI_OPENAI_BASE_URL=http://localhost:11434
export SPRING_AI_OPENAI_API_KEY=ollama
export SPRING_PROFILES_ACTIVE=postgres
export POSTGRES_URL=jdbc:postgresql://127.0.0.1:5432/ddd_ecommerce_dev
export POSTGRES_USER=ddd_ecommerce_dev
export POSTGRES_PASSWORD='***'
mvn spring-boot:run -pl ddd-ecommerce-bootstrap
```

## 2. 数据库验证

- 当时使用 PostgreSQL 的 `ddl-auto=update` 完成首次启动。当前 profile 由 Flyway 迁移并使用 `ddl-auto=validate` 校验，开发库初始化见 [README](../../README.md#postgresql-开发与测试隔离)。
- 创建商品 `P4` 后重启应用，`GET /api/products/P4` 仍可查到，`t_product` 行数一致；
- 说明：AI 草稿仓储仍是内存实现（教学取舍），重启丢失；生产应替换 JPA 并加审计表。

## 3. 场景验证结果

### S1 商品文案（真实模型）

- 请求：`POST /api/ai/products/P1/copy-drafts` → `CD-*`，状态 `PENDING_REVIEW`，耗时约 1.4s；
- 输出示例：标题「iPhone 15」、描述「Apple iPhone 15 首都特别版…」——**结构合法、合规通过，但内容幻觉**（"首都特别版""天然材质"均未在输入中提供）；
- 结论：护栏只能保证"不违规/结构对"，不能保证"事实对"；人工审核是必要环节。

### S2 售后分诊（真实模型，3 条留言）

| 留言 | 实际 intent | 问题 |
|---|---|---|
| 快递三天没动了，能查一下吗 | REFUND (0.97) | **误分类**，且高置信度未转人工 |
| 收到的耳机破损了，我要退款 | REFUND (0.9) | 正确 |
| 你们这个破东西到底怎么回事 | OTHER (1.0) | 正确，转人工 |

- 说明：`confidence` 是模型自报，**不可信**；0.5B 对"物流"类意图识别差；
- 改进方向：意图规则兜底、少样本示例、评测集回归、低置信度阈值上调；生产建议 ≥7B 模型。

## 4. 结论

| 验证项 | 结果 |
|---|---|
| Spring AI → Ollama OpenAI 兼容链路 | ✅ |
| JSON 输出模式（`response_format=json_object`） | ✅ 显著降低格式错误 |
| 领域护栏（价格/绝对化/联系方式/越权承诺） | ✅ 命中即拦截 |
| 失败分级（503/422/400） | ✅ |
| PostgreSQL 持久化 | ✅ 重启后数据仍在 |
| 0.5B 内容质量 | ⚠️ 不可用于生产；仅用于链路验证 |
| 模型自报置信度 | ⚠️ 不可作为唯一转人工依据 |

> 面试可讲：真实模型验证暴露的往往不是"接不进来"，而是"接进来之后怎么保证不添乱"——这正是草稿聚合、领域规约、人工审核存在的理由。
