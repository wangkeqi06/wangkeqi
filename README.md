# 麒麟商城 QiLin Shop

麒麟商城是一个保留现有数据的 Java 17 微服务商城。当前项目在原目录增量升级，根工程仍是 Maven 聚合工程，前端是独立的 Vue 3 + TypeScript + Vite 应用。

## 当前状态

已完成：

- Maven 10 个 Reactor 模块（9 个 Java 模块 + 1 个父工程）全量 `clean verify`。
- 用户、图形验证码、QQ 邮箱验证码、BCrypt、JWT 撤销、资料、头像、地址增改删、管理员启停账号。
- 商品、SKU、品牌、收藏、浏览历史、评价、图片上传、购物车价格/库存校验。
- 优惠券领取、锁定、核销、退回、管理端创建与发布。
- 订单状态机、幂等下单、超时取消、库存回滚、物流、通知、售后、退款调用。
- 开发环境 Mock 支付、支付宝官方 Java SDK 页面支付、回调验签、主动查询与对账。
- 秒杀活动、Redis Lua 原子库存与限购、RabbitMQ 异步建单、失败/超时/取消补偿。
- Spring AI Ollama 会话、SSE 流式输出、停止生成、只读商城工具、会话隔离。
- Vue 消费者页面、个人中心、管理后台、AI 右侧抽屉、ECharts、Vitest、Playwright。

自动验证结果：

- `mvn.cmd clean verify`：10 个 Reactor 项目全部成功。
- Java 测试：27 个通过，2 个 Testcontainers 迁移测试因本机无 Docker 跳过；Redis 认证和秒杀并发测试已真实执行。
- `npm.cmd run build`：TypeScript 检查与 Vite 生产构建通过。
- `npm.cmd run test`：2 个 Vitest 用例通过。
- `npm.cmd run test:e2e`：4 个 Edge/Playwright 用例通过，包含首页烟测、完整业务链路、账户安全和接口生命周期。
- `npm.cmd audit --audit-level=high`：无 high/critical 依赖漏洞；开发依赖链仍有 4 个 moderate 告警，目前无非破坏性上游修复。

已完成真实浏览器端到端验收：管理员登录、图形验证码错误/刷新/一次性校验、客户注册与邮箱验证码、客户登录、头像上传、地址增改删、优惠券创建/发布/领取、商品搜索/收藏/购物车、结算、Mock 支付、管理员发货、确认收货、商品评价、售后申请/审核、支付退款、通知中心、AI SSE 流式回复，以及 RabbitMQ 秒杀异步建单。管理员与客户 API 会话使用独立 Cookie 容器，避免测试凭据串号。

## 架构

```mermaid
flowchart LR
  Vue[Vue 3 前端 :5173] --> GW[Gateway :8080]
  GW --> U[user :8000]
  GW --> P[product :8001]
  GW --> O[order :8002]
  GW --> C[coupon :9002]
  GW --> PAY[payment :9003]
  GW --> S[seckill :9004]
  GW --> AI[ai :9005]
  O -->|Feign| U
  O -->|Feign| P
  O -->|Feign| C
  O -->|Feign| PAY
  O -->|Feign| S
  S -->|RabbitMQ| O
  AI -->|只读 Feign| P
  AI -->|只读 Feign| O
  AI -->|只读 Feign| C
  AI -->|Spring AI| Ollama[Windows Ollama :11434]
```

Gateway 是浏览器唯一业务入口。内部接口统一要求 `X-Internal-Token`，Gateway 拒绝所有外部 `/internal/` 请求。下游服务仍校验 JWT、管理员角色或资源归属。

## 模块与端口

| Maven 模块 | 服务名 | 端口 | 数据库 | 职责 |
|---|---|---:|---|---|
| `common` | - | - | - | 响应、异常、JWT、拦截器、Redis 基础能力 |
| `gateway` | `gateway` | 8080 | - | 路由、鉴权、跨域、静态资源、内部接口隔离 |
| `user` | `service-user` | 8000 | `shop_user` | 账户、QQ 邮箱、资料、头像、地址 |
| `product` | `product-service` | 8001 | `shop_product` | 分类、品牌、SPU、SKU、购物车、收藏、历史、评价 |
| `order` | `order-service` | 8002 | `shop_order` | 订单、状态机、物流、售后、退款、通知 |
| `coupon` | `qilin-coupon` | 9002 | `qilinmall_coupon` | 优惠券全生命周期 |
| `payment` | `payment-service` | 9003 | `shop_payment` | Mock、支付宝沙箱、回调、对账、退款 |
| `seckill` | `qilin-seckill` | 9004 | `qilinmall_seckill` | Redis 秒杀、Lua、RabbitMQ 异步订单 |
| `ai` | `qilin-ai` | 9005 | `qilinmall_ai` | 会话、SSE、Spring AI、只读工具 |

`frontend` 不加入 Maven Reactor。

## 目录对比

改造前：

```text
common  config  gateway  order  payment  product  user
pom.xml  docker-compose.yml  .gitignore
```

改造后：

```text
common  config  gateway  user  product  order  coupon  payment  seckill  ai
frontend
pom.xml  docker-compose.yml  .gitignore  README.md
```

没有迁移到第二个目录，也没有重建空工程。

## 数据迁移

没有修改任何已执行的旧 Flyway 文件。新增迁移：

- `user/V5__account_security_and_profile.sql`：用户状态注释、资料审计。
- `product/V12__restore_catalog_social_and_brand.sql`：恢复品牌、收藏、浏览历史、评价与目录审计。
- `order/V9__order_lifecycle_coupon_logistics_aftersale.sql`：恢复订单交易码、优惠券、物流、售后、通知和补偿任务。
- `order/V10__seckill_order_activity.sql`：订单关联秒杀活动。
- `coupon/V1__coupon_foundation.sql`：优惠券模板、用户券和幂等操作。
- `payment/V5__restore_refund_reconciliation.sql`：恢复退款、第三方交易号和对账日志。
- `seckill/V1__seckill_foundation.sql`：秒杀活动与请求。
- `ai/V1__ai_foundation.sql`：会话、消息和使用审计。

旧迁移中曾执行的表和字段删除记录保持不变；功能通过新版本迁移恢复。

## 本地配置

复制占位模板：

```powershell
Copy-Item config/.env.example config/.env
```

`config/.env` 已被 Git 忽略。不要把真实密码、JWT 密钥、内部令牌、QQ 邮箱授权码、支付宝私钥或 API Key 写进源码。

PowerShell 启动服务前只在当前进程加载 `.env`：

```powershell
Get-Content config/.env | ForEach-Object {
  if ($_ -match '^([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
    [Environment]::SetEnvironmentVariable($matches[1], $matches[2], 'Process')
  }
}
```

关键变量至少包括：

```text
INFRA_HOST MYSQL_HOST MYSQL_PORT MYSQL_USERNAME MYSQL_PASSWORD
REDIS_HOST REDIS_PORT REDIS_USERNAME REDIS_PASSWORD
NACOS_ADDR NACOS_USERNAME NACOS_PASSWORD NACOS_NAMESPACE
MINIO_ENDPOINT MINIO_PUBLIC_ENDPOINT MINIO_ACCESS_KEY MINIO_SECRET_KEY
RABBITMQ_HOST RABBITMQ_PORT RABBITMQ_USERNAME RABBITMQ_PASSWORD
JWT_SECRET INTERNAL_TOKEN PAY_SECRET
MAIL_HOST MAIL_PORT MAIL_USERNAME MAIL_PASSWORD MOCK_MAIL
ALIPAY_APP_ID ALIPAY_PRIVATE_KEY ALIPAY_PUBLIC_KEY ALIPAY_NOTIFY_URL
AI_PROVIDER AI_BASE_URL AI_API_KEY AI_CHAT_MODEL AI_EMBEDDING_MODEL
CORS_ALLOWED_ORIGINS SHOP_ADMIN_EMAIL SHOP_ADMIN_PASSWORD
```

`SHOP_ADMIN_PASSWORD` 仅供本机 Playwright 从忽略的 `config/.env` 读取；源码、示例和测试报告只保留占位符。

Nacos 默认关闭；需要服务发现时设置 `NACOS_ENABLED=true`。未启用认证的中心请保持 `NACOS_USERNAME`、`NACOS_PASSWORD` 为空，避免客户端发送不完整的登录参数。

## 数据库初始化

当前运行环境已创建新增数据库，并为专用应用账号授予对应权限。重建环境时可由数据库管理员执行：

```sql
CREATE DATABASE IF NOT EXISTS qilinmall_coupon
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS qilinmall_seckill
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS qilinmall_ai
  CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

-- 将 <app_user> 替换为已存在的应用账号；不要提交真实密码。
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
  ON qilinmall_coupon.* TO '<app_user>'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
  ON qilinmall_seckill.* TO '<app_user>'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
  ON qilinmall_ai.* TO '<app_user>'@'%';
FLUSH PRIVILEGES;
```

已有 `shop_user`、`shop_product`、`shop_order`、`shop_payment` 继续沿用，不需要更换库名。

## 构建与启动

后端：

```powershell
$env:MAVEN_OPTS='-Dfile.encoding=UTF-8 -Dmaven.repo.local=C:\Users\wangkeqi\.m2\repository'
mvn.cmd clean verify
```

IDEA：打开根目录 `C:\Develop\Projects\shop\pom.xml`，以 Maven 项目导入。各服务启动类：

- `com.qilin.user.UserApp`
- `com.qilin.product.ProductApp`
- `com.qilin.order.OrderApp`
- `com.qilin.coupon.CouponApp`
- `com.qilin.payment.PaymentApp`
- `com.qilin.seckill.SeckillApp`
- `com.qilin.ai.AiApp`
- `com.qilin.gateway.GatewayApp`

建议启动顺序：user → product → payment → coupon → order → seckill → ai → gateway。Flyway 会按版本创建或升级各库结构。

前端：

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

开发地址：`http://127.0.0.1:5173`。Vite 将 `/api` 和 `/assets` 代理到 Gateway `http://127.0.0.1:8080`。

## 第三方服务

QQ 邮箱：

- `MAIL_HOST=smtp.qq.com`
- `MAIL_PORT=465`
- `MAIL_PASSWORD` 必须填写 QQ 邮箱 SMTP 授权码，不是 QQ 登录密码。
- 默认要求真实邮件。开发验收可设置 `MOCK_MAIL=true`，此时接口返回明确的 `mockCode` 和 Mock 提示。

支付宝：

- 使用官方 `alipay-sdk-java`。
- AppID、应用私钥、支付宝公钥从环境变量读取。
- 回调验签并核对 `app_id`、`out_trade_no`、`total_amount` 和可选的 `seller_id`。
- 缺少凭据时创建支付宝支付返回 503；不会伪造成功。
- 没有公网可达的 `ALIPAY_NOTIFY_URL` 时，可用内部主动查询接口补偿，但不能宣称公网异步回调已验证。

Windows Ollama：

```text
AI_PROVIDER=ollama
AI_BASE_URL=http://192.168.160.1:11434
AI_CHAT_MODEL=qwen2.5:0.5b
```

禁止把 `AI_BASE_URL` 改为 localhost 或 Linux 虚拟机。当前已确认 Ollama 可连接且模型声明支持 completion/tools，但最小实测回答出现事实幻觉，因此模型仍只适合连接测试。需要更稳定工具调用时执行：

```powershell
ollama pull qwen2.5:3b
# 或
ollama pull qwen2.5:7b
```

## 关键安全规则

- 金额全程使用 `DECIMAL` / `BigDecimal`。
- 下单使用用户+交易码唯一索引；取消、支付、核销、退款均有条件更新或幂等键。
- 地址、收藏、历史、订单、优惠券和 AI 工具全部按 JWT 用户隔离。
- 内部 Feign 请求携带 `X-Internal-Token`，Gateway 禁止外部访问内部路径。
- 用户密码使用 BCrypt，旧密码哈希首次成功登录后升级。
- 头像和商品图片检查真实文件魔数、大小与固定扩展名，不使用原始文件名拼接路径。
- AI 没有取消订单、改价、扣库存或退款工具；退款只能引导到售后页面。
- `config/.env` 不进入 Git。

## 自动化测试

后端覆盖：密码哈希、JWT 伪造、Token 撤销、地址隔离校验、验证码冷却/Mock、图片魔数、商品错误、优惠券计算、订单状态机、支付金额与退款边界、AI 端点限制和用户绑定。

前端覆盖：金额/状态格式和安全 Markdown；Playwright 使用本机 Edge 验证首页无控制台错误，并覆盖图形验证码、账户恢复、密码与邮箱安全、购买、支付、履约、评价、售后退款、通知、AI 和秒杀异步建单全链路。

Testcontainers 迁移测试在 Docker 不可用时跳过。秒杀 Redis 并发测试读取本地 `.env`，本次已使用 Redis ACL 账号真实执行。

## 已验证边界

1. MySQL、Redis、RabbitMQ、MinIO 和 Nacos 服务间调用已完成实际集成验证；内部地址接口和秒杀 JSON 消息消费链路均由完整 E2E 覆盖。
2. 支付宝沙箱凭据和公网回调尚未验证；没有凭据时系统会明确报未配置。
3. `qwen2.5:0.5b` 已验证 SSE 连通和流式结束，但小模型的回答准确性有限；需要稳定工具推理时建议安装 3B/7B 模型。
4. 本机无 Docker，两个 Testcontainers 迁移测试跳过。
5. 旧静态 HTML 保留为回滚入口，不属于新 Vue 应用运行路径。
6. npm 的 4 个 moderate 告警位于 `@vue/test-utils -> js-beautify -> glob/editorconfig/minimatch` 的开发依赖链；生产依赖无 high/critical 告警，当前上游版本尚无非破坏性修复。

服务启动后执行：

```powershell
cd frontend
npm.cmd run test:e2e
```

浏览器完整验收路径为：注册 → 邮箱验证 → 登录 → 搜索 → 收藏 → 购物车 → 地址 → 领券 → 结算 → 建单 → Mock 支付 → 发货 → 收货 → 评价 → 售后 → 退款 → 通知中心。
