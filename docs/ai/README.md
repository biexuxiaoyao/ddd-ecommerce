# AI 接入总览（ddd-ecommerce）

本目录记录电商项目两个 AI 场景的完整落地过程：**需求分析 → DDD 建模 → SDD 规格 → TDD 测试**。
它不是"调通一个 API"的示例，而是一套可被面试追问的工程答案：

> 当 AI 输出不可信、不可控、可能违规时，如何把它安全地接进一个有领域模型的系统？

## 1. 两个场景

| 编号 | 场景 | 类型 | AI 的角色 | 人工的角色 |
|---|---|---|---|---|
| S1 | 商品文案生成与审核 | 写路径 | 生成草稿 | 审核通过/驳回，AI 不能发布 |
| S2 | 售后工单分诊与回复建议 | 读路径 | 分类 + 建议回复 | 客服确认后发送，低置信度转人工 |

选择这两个场景的原因：一个涉及**状态变更与合规**（写），一个涉及**分类与建议**（读），正好覆盖 AI 接入的两种典型形态。

## 2. 架构一句话

```
Controller → ApplicationService → Port(接口) ← SpringAiAdapter / MockAdapter
                    ↓
              Domain(聚合/规约/事件)  ← 不含任何 AI 代码
```

- AI 能力是**端口**，实现是可替换的适配器（Spring AI / 确定性 Mock）；
- AI 输出先解析、再校验、最后才允许进入聚合；
- 领域层对 AI 一无所知：不变量、状态机、合规规则全部在领域层；
- 默认 `mock` 模式，无需 API Key、无网络即可跑通全流程与全部测试。

## 3. 快速体验（默认 Mock，无需密钥）

```bash
# 1) 启动（JDK 17+，推荐 21；Boot 3.5 已兼容 JDK 25）
mvn spring-boot:run

# 2) 创建商品（使用 README 第 2 节的示例）
curl -s -X POST localhost:8080/api/products \
  -H 'Content-Type: application/json' \
  -d '{"name":"轻量通勤双肩包","description":"15.6英寸电脑仓，耐磨面料","skus":[{"spec":"黑色","price":"199.00"}]}'

# 3) 生成文案草稿
curl -s -X POST localhost:8080/api/ai/products/P1/copy-drafts
# => {"code":0,"message":"success","data":"CD-xxxxxxxx"}

# 4) 查看草稿
curl -s localhost:8080/api/ai/copy-drafts/CD-xxxxxxxx

# 5) 人工审核通过
curl -s -X POST localhost:8080/api/ai/copy-drafts/CD-xxxxxxxx/approve \
  -H 'Content-Type: application/json' -d '{"reviewer":"alice"}'

# 6) 售后分诊
curl -s -X POST localhost:8080/api/ai/after-sales/suggestions \
  -H 'Content-Type: application/json' \
  -d '{"orderId":"O1","message":"快递三天没动了，能查下吗"}'
```

## 4. 切换真实模型（Spring AI）

```bash
export SPRING_AI_OPENAI_API_KEY=sk-...
# 兼容 OpenAI 协议的国产模型再设置 base-url，例如：
# export SPRING_AI_OPENAI_BASE_URL=https://api.deepseek.com
export APP_AI_PROVIDER=spring-ai
mvn spring-boot:run
```

说明：
- `app.ai.provider=spring-ai` 但未配置 Key 时，应用**启动失败并给出明确提示**（fail fast），不会静默降级；
- 模型名通过 `spring.ai.openai.chat.options.model` 配置；
- 适配器只依赖 `ChatClient`，不绑定具体厂商。

## 5. 文档导航

| 文档 | 内容 |
|---|---|
| [01-requirements.md](01-requirements.md) | 需求分析：问题、角色、场景、非目标、风险、指标 |
| [02-ddd-sdd.md](02-ddd-sdd.md) | DDD 模型与 SDD 规格：聚合、不变量、API、Prompt、护栏 |
| [04-local-verification.md](04-local-verification.md) | 本地 Ollama + PostgreSQL 真实验证记录 |
| [03-tdd.md](03-tdd.md) | TDD：测试清单、红绿过程、覆盖矩阵、验证结果 |

## 6. 面试可讲的五个点

1. **AI 不进领域层**：领域模型不依赖模型厂商，换模型不改业务规则；
2. **草稿聚合**：用状态机把"AI 建议"与"人工决策"分开，审计可追溯；
3. **规则兜底**：提示词是软约束，领域规约是硬约束（价格、绝对化用语、联系方式）；
4. **失败分级**：网络问题 503 可重试，输出非法 422 应改提示词/模型，业务违规 400；
5. **可测试性**：端口 + Mock 适配器让全部用例离线、确定性运行，AI 调用不是测试盲区。
