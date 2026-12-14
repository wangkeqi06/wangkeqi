# 麒麟商城 QiLin Shop

麒麟商城是一个面向学习、演示和实习简历展示的电商微服务项目。后端采用 Java 17、Spring Boot 3 和 Spring Cloud，前端采用唯一的 Vue 3 + TypeScript 单页应用。项目保留 9 个 Maven 模块，包含 8 个可启动服务，不包含第二套前端。

项目基础设施默认部署在 `192.168.160.128`，业务服务可以在 Windows IDEA 中启动。浏览器统一通过 Gateway 访问前端和业务接口。

## 1. 项目目标

- 实现游客浏览、注册登录、购物车、下单、支付、发货、收货、评价、售后和退款闭环。
- 使用订单状态机、条件更新、防重键和补偿任务保证交易数据一致性。
- 实现 Redis Lua 秒杀、按用户限购和 RabbitMQ 异步建单。
- 接入支付宝 Page Pay、验签、主动查单、退款账本和对账。
- 实现最小会员积分体系、基础角色权限和管理后台。
- 提供 Maven、Vitest、Playwright、CI、Actuator 和真实接口验收脚本。

## 2. 总体架构

```mermaid
flowchart LR
  Browser[浏览器] --> Vue[Vue 3 前端]
  Vue --> GW[Gateway :8080]

  GW --> U[user :8000]
  GW --> P[product :8001]
  GW --> O[order :8002]
  GW --> C[coupon :9002]
  GW --> PAY[payment :9003]
  GW --> S[seckill :9004]
  GW --> AI[ai :9005]

  O -->|OpenFeign| U
  O -->|OpenFeign| P
  O -->|OpenFeign| C
  O -->|OpenFeign| PAY
  O -->|OpenFeign| S
  S -->|RabbitMQ| O
  AI -->|只读 OpenFeign| P
  AI -->|只读 OpenFeign| O
  AI -->|只读 OpenFeign| C

  U --> MySQL[(MySQL)]
  P --> MySQL
  O --> MySQL
  C --> MySQL
  PAY --> MySQL
  S --> MySQL
  AI --> MySQL

  U --> Redis[(Redis)]
  P --> Redis
  O --> Redis
  S --> Redis
  AI --> Redis

  P --> MinIO[(MinIO)]
  U --> MinIO
  S --> RabbitMQ[(RabbitMQ)]
  AI --> Ollama[Ollama]
  PAY --> Alipay[支付宝]
  U --> Mail[QQ SMTP]
```

Gateway 是浏览器唯一业务入口。所有外部 `/internal/` 请求都会被 Gateway 拒绝；服务间内部接口还需要 `X-Internal-Token`。

## 3. 技术栈

### 后端

| 技术 | 用途 |
|---|---|
| Java 17 | 后端开发语言 |
| Spring Boot 3.2.5 | 服务基础框架 |
| Spring Cloud 2023.0.1 | 微服务基础能力 |
| Spring Cloud Gateway | 统一路由、JWT 鉴权、CORS、安全响应头 |
| Spring Cloud OpenFeign | 服务间 HTTP 调用 |
| Spring Cloud LoadBalancer | 服务实例负载均衡 |
| Spring Cloud Alibaba Nacos Client | 可选服务发现 |
| Sentinel | 网关路由级限流与统一降级响应（默认宽松阈值，可接 Dashboard） |
| Seata AT | 下单链路分布式事务，默认开启；可关闭后回退为补偿 + 防重复方案 |
| Elasticsearch 7.17 + IK | 商品关键词分词检索，ES 异常时自动降级 MySQL |
| MyBatis-Plus 3.5.5 | ORM、分页、条件更新和基础 CRUD |
| MySQL 8.x | 每个服务独立业务数据库 |
| Flyway | 数据库版本迁移 |
| Redis / Lettuce | 缓存、购物车、验证码、限流、Token 撤销、秒杀库存 |
| Spring Data Redis | Redis 客户端整合 |
| Redis Lua | 秒杀库存和用户限购原子操作 |
| RabbitMQ / Spring AMQP | 秒杀异步创建订单 |
| MinIO SDK | 商品图片、用户头像等对象存储 |
| JJWT | JWT 签发、解析和撤销 |
| BCrypt | 用户密码哈希 |
| Alipay SDK | 支付宝网页支付、查单、关闭和退款 |
| Spring AI | 商城导购、流式回复和只读工具调用 |
| Actuator + Micrometer | 健康检查和运行指标 |
| JUnit 5 / Testcontainers | 后端自动化和迁移测试 |

### 前端

| 技术 | 用途 |
|---|---|
| Vue 3.5 | 单页应用框架 |
| TypeScript 5.7 | 类型检查 |
| Vite 6 | 开发服务器和生产构建 |
| Vue Router 4 | 页面路由和权限守卫 |
| Pinia 3 | 登录用户和 UI 状态 |
| Axios | HTTP 请求和统一响应处理 |
| ECharts | 管理后台图表 |
| marked + DOMPurify | AI Markdown 渲染与 XSS 清洗 |
| Vitest | 前端单元测试 |
| Playwright | 浏览器端到端测试 |

### 基础设施

| 组件 | 默认地址 | 用途 |
|---|---|---|
| MySQL | `192.168.160.128:3306` | 用户、商品、订单、优惠券、支付、秒杀、AI 数据 |
| Redis | `192.168.160.128:6379` | 购物车、缓存、验证码、登录锁定、秒杀、限流 |
| RabbitMQ | `192.168.160.128:5672` | 秒杀异步建单消息 |
| MinIO | `http://192.168.160.128:9000` | 商品图片和头像对象存储 |
| Nacos | `192.168.160.128:8848` | 服务注册发现，默认开启 |
| Elasticsearch | `192.168.160.128:9200` | 商品搜索（7.17.24，需安装 IK 分词器），默认开启；未就绪时自动降级 MySQL |
| Seata Server | `192.168.160.128:8091` | AT 事务协调器，默认开启；客户端默认 file 直连，可通过环境变量切回 Nacos |
| Sentinel Dashboard | `192.168.160.128:8858` | 可选限流控制台，不启动也能用代码默认规则 |
| Ollama | `http://127.0.0.1:11434` | 本机大模型推理；后端部署在虚拟机时改用 Windows 宿主机 IP（如 `192.168.160.1:11434`） |
| QQ SMTP | `smtp.qq.com:465` | 注册、找回密码和邮箱绑定验证码 |
| 支付宝沙箱 | `openapi-sandbox.dl.alipaydev.com` | 网页支付和退款 |

## 4. 项目功能

### 用户端

- 游客浏览首页、商品列表、商品详情、分类、品牌、搜索、排序和库存筛选。
- 注册、登录、退出、图形验证码、邮箱验证码、找回密码。
- 个人资料、头像、昵称、个性签名、地址管理和账户安全。
- 收藏、取消收藏、浏览历史和清空历史。
- 购物车加购、数量修改、勾选、取消勾选、删除和清空。
- 结算页选择地址、优惠券和积分，展示预计优惠和应付金额。
- 创建订单、订单快照、订单详情、订单列表、取消订单和继续支付。
- Mock 支付、支付宝网页支付和支付结果页。
- 确认收货、物流轨迹、商品评价、评价图片。
- 仅退款、退货退款、部分退款、累计全额退款、提交退货运单和查看通知。
- 会员积分余额、积分流水、下单抵扣、支付奖励、取消返还和退款冲正。
- AI 商城导购、多会话、SSE 流式输出和停止生成。

### 管理后台

- 分类新增、编辑、删除、启停、父分类和排序。
- 商品新增、编辑、上下架、删除、主图上传和多 SKU 库存维护。
- 品牌新增和启停。
- 订单查询、发货、物流轨迹录入。
- 售后审核、拒绝、退货签收、退货入库和退款。
- 用户查询、禁用、启用和角色调整。
- 全场券、分类券、商品券创建和发布。
- 秒杀活动创建、预热和下线。
- 低库存提醒、销售额统计和 AI 调用统计。
- 评价回复。

### 角色与安全

| 角色 | 值 | 能力 |
|---|---:|---|
| 会员 | 0 | 个人中心、购物车、订单、售后、积分 |
| 管理员 | 1 | 全部后台管理能力 |
| 运营/客服 | 2 | 订单、发货、物流和售后 |

- JWT 用于用户认证，登出后进入 Redis 黑名单。
- Gateway 对 `/internal/` 做统一隔离。
- 内部 Feign 调用附带 `X-Internal-Token`。
- 管理接口由 `@AdminOnly` 和服务端拦截器再次校验角色。
- 用户只能访问自己的订单、地址、优惠券、会话和通知。
- 密码使用 BCrypt，邮箱验证码和图形验证码具有失效与次数限制。

## 5. 订单与退款状态

### 订单状态

```text
0 待支付
1 已支付
2 已取消
3 已完成
4 已发货
5 售后中
6 退款中
7 已退款
8 退货中
9 部分退款
```

主要流转：

```text
0 → 1 → 4 → 3
0 → 2
1/3/4/9 → 5 → 6 → 7/9
1/3/4/9 → 5 → 8 → 6 → 7/9
```

### 售后状态

```text
0 待审核
1 仅退款审核通过，待退款
2 已拒绝
3 已退款
4 退货中，待买家提交退货运单
5 已退货入库，待退款
```

### 一致性机制

- 支付退款使用 `payment_refund` 账本；
- 同一退款单号只能成功一次；
- 累计退款不能超过支付金额；
- 部分退款完成后订单进入 9；
- 累计退款等于实付金额后订单进入 7；
- 未发货仅退款自动回补库存；
- 退货退款必须签收入库后再回补库存；
- 库存扣减和回补使用 `stock_operation` 防重键；
- 已购买购物车项在订单事务提交后删除；
- 远程调用失败写入 `order_compensation_task` 并由定时任务重试；
- 取消后迟到支付会自动原路退款；
- 全额退款会返还已核销优惠券、返还抵扣积分并冲正奖励积分。

## 6. 根目录说明

```text
shop/
├─ .github/             GitHub Actions CI
├─ .idea/               IDEA 本地工程配置，不参与业务代码
├─ .run/                IDEA 一键启动配置
├─ ai/                  AI 导购服务
├─ common/              公共依赖模块
├─ config/              共享配置与环境变量模板
├─ coupon/              优惠券服务
├─ frontend/            唯一 Vue 3 前端
├─ gateway/             API 网关
├─ order/               订单与售后核心服务
├─ payment/             支付与退款服务
├─ product/             商品、购物车和目录服务
├─ scripts/             验收、健康检查和压测脚本
├─ seckill/             秒杀服务
├─ user/                用户、地址和积分服务
├─ pom.xml              Maven 聚合父工程
├─ README.md            项目说明
└─ .gitignore           Git 忽略规则
```

根目录文件：

| 文件 | 作用 |
|---|---|
| `pom.xml` | 聚合 9 个 Maven 模块，统一 Java、Spring Boot、Spring Cloud、MyBatis-Plus、JWT、MinIO、支付宝 SDK 版本 |
| `README.md` | 项目介绍、架构、功能、目录、中间件、启动和测试说明 |
| `.gitignore` | 忽略 target、node_modules、dist、日志、本地 env 和测试输出 |
| `.run/Qilin All.run.xml` | IDEA Compound 启动配置，一次启动 8 个可执行服务 |
| `.github/workflows/ci.yml` | CI 执行 Maven 测试、Vitest 和前端构建 |

## 7. config 目录

```text
config/
├─ .env.example          环境变量模板
├─ .env                  本地真实配置，Git 忽略
├─ application-shared.yml 服务共享 Spring 配置
└─ ide.override.env      IDEA 本机服务地址覆盖配置
```

| 文件 | 作用 |
|---|---|
| `.env.example` | 列出 MySQL、Redis、RabbitMQ、MinIO、JWT、支付宝、邮件、AI 等配置项占位符 |
| `.env` | 保存当前机器真实密码和地址，不提交 Git |
| `application-shared.yml` | Redis、Nacos、JWT、内部令牌、邮件、MinIO、日志和 Actuator 的共享配置 |
| `ide.override.env` | 将服务间地址覆盖为 `127.0.0.1`，中间件仍指向 `192.168.160.128` |

## 8. common 模块

`common` 是被其他服务依赖的普通 JAR，不单独启动。

| 目录或文件 | 作用 |
|---|---|
| `pom.xml` | 公共模块依赖和构建配置 |
| `AppTest.java` | 公共工具基础测试 |
| `DotenvEnvironmentPostProcessor.java` | 在 Spring 启动早期加载 `.env` |
| `DotenvEnvironmentPostProcessorTest.java` | 验证 dotenv 加载行为 |
| `FastJson2JsonRedisSerializer.java` | Redis 的 Fastjson2 序列化器 |
| `CacheConfig.java` | Spring Cache 缓存配置 |
| `RedisConfig.java` | RedisTemplate 序列化配置 |
| `JwtConfig.java` | JWT 配置加载 |
| `JwtProperties.java` | JWT 密钥、前缀、有效期绑定 |
| `AdminOnly.java` | 管理接口角色权限注解 |
| `Constants.java` | 订单状态、用户角色、商品状态等常量 |
| `BizCodeEnum.java` | 统一业务错误码 |
| `BizException.java` | 业务异常 |
| `AdminInterceptor.java` | 管理接口角色校验 |
| `AdminInterceptorConfig.java` | 注册管理权限拦截器 |
| `InterceptorConfig.java` | 公共 Web 拦截器配置 |
| `InternalTokenFilter.java` | 校验内部接口令牌 |
| `LoginInterceptor.java` | 登录和用户身份校验 |
| `TraceIdFilter.java` | 生成并传递 TraceId |
| `CommonUtil.java` | 通用校验工具 |
| `JsonData.java` | 统一接口响应包装 |
| `JWTUtil.java` | JWT 签发、解析和剩余时间计算 |
| `LoginUserHolder.java` | 当前请求登录用户上下文 |
| `PaySignUtil.java` | 支付回调 HMAC-SHA256 签名与验签 |
| `TokenStore.java` | Token 黑名单和用户 Token 撤销 |
| `TokenStoreRevocationTest.java` | Token 撤销测试 |
| `LoginUser.java` | JWT 中的用户信息 |
| `CommonWebAutoConfiguration.java` | 公共 Web 自动配置 |
| `ServiceExceptionAdvice.java` | 统一异常响应 |
| `spring.factories` | Spring Boot 自动配置注册 |
| `org.springframework.boot.autoconfigure.AutoConfiguration.imports` | Spring Boot 3 自动配置清单 |

## 9. gateway 模块

`gateway` 是浏览器唯一业务入口。

| 文件 | 作用 |
|---|---|
| `pom.xml` | Gateway、JWT 和静态资源构建配置 |
| `Dockerfile` | Gateway 镜像构建文件 |
| `GatewayApp.java` | 网关启动类 |
| `CorsConfig.java` | 前后端跨域配置 |
| `GatewayDotenvEnvironmentPostProcessor.java` | 网关启动时加载 env |
| `GatewaySessionCookieFilter.java` | Cookie Token 兼容处理 |
| `JwtVerifier.java` | 网关 JWT 解析 |
| `StorefrontSpaConfig.java` | Vue history 路由回退到 `index.html` |
| `GatewayErrorHandler.java` | 网关统一错误响应 |
| `JwtAuthFilter.java` | 白名单、登录校验、内部接口隔离和用户头注入 |
| `SecurityHeadersFilter.java` | CSP、X-Frame-Options 等安全响应头 |
| `application.yml` | 8080 端口、路由、CORS、Actuator 和静态资源 |
| `spring.factories` | 网关 dotenv 自动配置注册 |
| `GatewayDotenvEnvironmentPostProcessorTest.java` | 网关 env 加载测试 |

## 10. user 模块

数据库：`shop_user`，端口：`8000`。

| 文件 | 作用 |
|---|---|
| `UserApp.java` | 用户服务启动类 |
| `MailConfig.java` / `MailProperties.java` | QQ 邮件发送与配置 |
| `UserExceptionHandler.java` | 用户业务异常响应 |
| `UserSchemaVerifier.java` | 启动时检查用户库结构 |
| `AddressController.java` | 地址增删改查与内部详情 |
| `UserController.java` | 注册、登录、验证码、资料、头像、角色、积分入口 |
| `UserDao.java` / `AddressDao.java` | 用户和地址 Mapper |
| `User.java` / `Address.java` | 用户、地址实体 |
| `UserDto.java` | 登录注册入参 |
| `EmailCodeRequest.java` | 邮箱验证码请求 |
| `PasswordResetRequest.java` / `PasswordChangeRequest.java` | 密码重置与修改 |
| `ProfileUpdateRequest.java` | 资料更新 |
| `BindEmailRequest.java` | 邮箱绑定 |
| `AdminStatusRequest.java` | 用户禁用/启用 |
| `AdminRoleRequest.java` | 用户角色修改 |
| `PointsChangeRequest.java` | 内部积分流水请求 |
| `AddressDto.java` | 地址入参 |
| `PasswordHasher.java` | BCrypt 密码哈希与旧格式兼容 |
| `UserService.java` / `UserServiceImpl.java` | 用户业务核心 |
| `AddressService.java` / `AddressServiceImpl.java` | 地址业务 |
| `AddressValidator.java` | 地址合法性和隔离校验 |
| `AvatarStorageService.java` | 头像文件或 MinIO 存储 |
| `ImageCaptchaService.java` | 图形验证码生成与校验 |
| `VerificationCodeService.java` | 邮箱验证码发送与校验 |
| `PointsService.java` | 积分余额、流水、奖励、抵扣、返还和冲正 |
| `UserVo.java` / `AddressVo.java` | 用户和地址返回对象 |
| `UserDao.xml` / `AddressDao.xml` | MyBatis SQL |
| `V1__base_schema.sql` | 用户库基础表 |
| `V2__bootstrap_admin.sql` / `V4__documented_bootstrap_admin_password.sql` | 初始化管理员 |
| `V3__account_lifecycle.sql` | 账户状态和审计 |
| `V5__account_security_and_profile.sql` | 账户安全与资料 |
| `V6__points_ledger.sql` | 积分流水 |
| `V7__role_and_points_index.sql` | 角色说明和积分索引 |
| `PasswordHasherTest.java` | 密码哈希测试 |
| `AddressValidatorTest.java` | 地址校验测试 |
| `ImageCaptchaServiceTest.java` | 图形验证码测试 |
| `VerificationCodeServiceTest.java` | 邮箱验证码测试 |
| `UserSchemaMigrationTest.java` | 用户库迁移测试 |

## 11. product 模块

数据库：`shop_product`，端口：`8001`。

| 文件 | 作用 |
|---|---|
| `ProductApp.java` | 商品服务启动类 |
| `CartInterceptorConfig.java` | 购物车登录拦截 |
| `InternalFeignConfig.java` | 内部 Feign Token |
| `MybatisPlusConfig.java` | 分页和 SQL 配置 |
| `ProductExceptionHandler.java` | 商品异常响应 |
| `ProductController.java` | 商品列表、详情、后台 CRUD、内部库存操作 |
| `ProductCategoryController.java` | 分类树和分类 CRUD |
| `CartController.java` | 购物车操作及下单后内部清理 |
| `CatalogExtrasController.java` | 品牌、收藏、历史、评价、低库存和上传 |
| `ProductDao.java` / `ProductSkuDao.java` / `ProductCategoryDao.java` | 商品、SKU、分类 Mapper |
| `Product.java` / `ProductSku.java` / `ProductCategory.java` | 商品实体 |
| `CartItem.java` | Redis 购物车条目 |
| `ProductDto.java` / `ProductSkuDto.java` / `ProductCategoryDto.java` | 后台商品、SKU、分类入参 |
| `ProductQuery.java` | 商品搜索筛选 |
| `ReviewCreateRequest.java` | 评价入参 |
| `OrderFeignService.java` | 评价前查询订单资格 |
| `ProductService.java` / `ProductServiceImpl.java` | 商品、SKU、库存防重和缓存 |
| `ProductCategoryService.java` / `ProductCategoryServiceImpl.java` | 分类业务 |
| `CartService.java` / `CartServiceImpl.java` | Redis 购物车业务 |
| `ImageStorageService.java` | 商品图片上传 |
| `ProductVo.java` / `ProductDetailVo.java` / `ProductSkuVo.java` | 商品返回对象 |
| `ProductCategoryVo.java` | 分类树返回对象 |
| `CartVo.java` | 购物车汇总 |
| `ProductDao.xml` / `ProductSkuDao.xml` | 商品和 SKU SQL |
| `V1__base_schema.sql` | 商品库基础表 |
| `V2__real_brand_catalog.sql` | 真实品牌商品数据 |
| `V3__favorites_reviews_brands.sql` | 收藏、评价、品牌 |
| `V4__recently_viewed.sql` | 浏览历史 |
| `V5__seata_undo_log.sql` | 兼容历史事务表 |
| `V6__ensure_seckill_iphone_product.sql` | 秒杀演示商品 |
| `V7__repair_catalog_integrity.sql` | 目录修复 |
| `V8__stock_rollback_idempotency.sql` | 库存回补兼容 |
| `V9__repair_brand_assignments.sql` | 品牌修复 |
| `V10__sku_soft_delete.sql` | SKU 软删除 |
| `V11__basic_catalog_cleanup.sql` | 目录清理 |
| `V12__restore_catalog_social_and_brand.sql` | 恢复目录、品牌和社交能力 |
| `V13__stock_operation_idempotency.sql` | 库存操作防重表 |
| `ProductCatalogMigrationTest.java` | 目录迁移测试 |
| `ProductDetailErrorTest.java` | 商品错误响应测试 |
| `ImageStorageServiceTest.java` | 图片存储测试 |

## 12. order 模块

数据库：`shop_order`，端口：`8002`。

| 文件 | 作用 |
|---|---|
| `OrderApp.java` | 订单服务启动类 |
| `FeignAuthConfig.java` | Feign 登录用户头 |
| `InternalFeignConfig.java` | 内部 Feign Token |
| `MybatisPlusConfig.java` | MyBatis-Plus 配置 |
| `OrderExceptionHandler.java` | 订单异常响应 |
| `OrderController.java` | 下单、详情、列表、取消、支付和回调 |
| `OrderLifecycleController.java` | 收货、物流、售后、发货和退款 |
| `OrderManagementController.java` | 后台订单分页和统计 |
| `AiOrderQueryController.java` | AI 只读订单查询 |
| `OrderDao.java` / `OrderItemDao.java` | 订单与明细 Mapper |
| `Order.java` / `OrderItem.java` | 订单与明细实体 |
| `OrderCreateDto.java` / `OrderItemDto.java` | 下单入参 |
| `AddressDto.java` / `ProductInfoDto.java` / `ProductSkuInfoDto.java` | Feign 返回映射 |
| `CouponOrderDto.java` / `CreatePaymentDto.java` / `PointsChangeDto.java` | 优惠券、支付、积分内部请求 |
| `SeckillOrderDto.java` | 秒杀异步建单 |
| `AfterSaleRequest.java` / `AfterSaleItemRequest.java` | 售后申请与退货商品 |
| `LogisticsEventRequest.java` / `ShipRequest.java` | 物流和发货入参 |
| `CouponFeignService.java` | 优惠券远程调用 |
| `PaymentFeignService.java` | 支付和退款远程调用 |
| `ProductFeignService.java` | 商品、库存和购物车清理 |
| `SeckillFeignService.java` | 秒杀库存释放 |
| `UserFeignService.java` | 地址和积分远程调用 |
| `OrderService.java` / `OrderServiceImpl.java` | 下单、支付、取消和库存回滚 |
| `OrderLifecycleService.java` | 发货、收货、售后、物流、退款和补偿 |
| `OrderStateMachine.java` | 订单状态迁移规则 |
| `OrderCompensationService.java` | 独立事务记录补偿任务 |
| `SeckillOrderService.java` | RabbitMQ 消费后创建秒杀订单 |
| `OrderTimeoutTask.java` | 超时取消和补偿重试 |
| `OrderVo.java` / `OrderItemVo.java` | 订单返回对象 |
| `OrderItemDao.xml` | 订单明细批量 SQL |
| `V1__base_schema.sql` | 订单基础表 |
| `V3__logistics_aftersales.sql` | 物流、售后和补偿 |
| `V4__invoice_notifications.sql` | 通知和历史兼容结构 |
| `V5__seata_undo_log.sql` | 历史事务表兼容 |
| `V6__order_activity_id.sql` | 秒杀活动关联 |
| `V7__order_compensation_and_seckill_idempotency.sql` | 补偿和秒杀防重复 |
| `V8__basic_order_cleanup.sql` | 订单清理 |
| `V9__order_lifecycle_coupon_logistics_aftersale.sql` | 生命周期、优惠券和物流 |
| `V10__seckill_order_activity.sql` | 秒杀订单关联 |
| `V11__refund_return_points_and_compensation.sql` | 退货、积分和补偿字段 |
| `V12__transactional_refund_return_and_points.sql` | 累计退款、售后商品和活动状态索引 |
| `OrderStateMachineTest.java` | 状态机测试 |
| `SeckillDuplicateRequestTest.java` | 秒杀下单防重复测试 |

## 13. coupon 模块

数据库：`shop_coupon`，端口：`9002`。

| 文件 | 作用 |
|---|---|
| `CouponApp.java` | 优惠券服务启动类 |
| `CouponWebConfig.java` | 公共 Web 和权限配置 |
| `CouponController.java` | 领券、预览、锁定、核销、释放、返还和后台管理 |
| `CouponFoundationController.java` | 服务信息 |
| `CouponCreateRequest.java` | 优惠券模板入参 |
| `CouponOrderRequest.java` | 订单优惠券报价/锁定 |
| `CouponCalculator.java` | 满减和折扣计算 |
| `CouponService.java` | 优惠券全生命周期 |
| `V1__coupon_foundation.sql` | 模板、用户券和防重操作表 |
| `CouponModuleSmokeTest.java` | 模块烟测 |
| `CouponCalculatorTest.java` | 优惠金额测试 |

## 14. payment 模块

数据库：`shop_payment`，端口：`9003`。

| 文件 | 作用 |
|---|---|
| `PaymentApp.java` | 支付服务启动类 |
| `PaymentExceptionHandler.java` | 支付异常响应 |
| `PaymentInterceptorConfig.java` | 支付权限拦截 |
| `PaymentProperties.java` | Mock、支付宝和回调配置 |
| `RestTemplateConfig.java` | 回调 HTTP 客户端 |
| `PaymentController.java` | 创建、支付、回调、表单、查单和退款 |
| `PaymentOrderDao.java` | 支付单 Mapper |
| `CreatePaymentRequest.java` | 创建支付单入参 |
| `PaymentOrder.java` | 支付单实体 |
| `PaymentService.java` / `PaymentServiceImpl.java` | 支付、回调、支付宝、退款和对账 |
| `PaymentVerifier.java` | 金额与累计退款校验 |
| `PaymentReconcileTask.java` | 回调和支付宝主动查单重试 |
| `V1__base_schema.sql` | 支付基础表 |
| `V3__refunds_reconciliation.sql` | 退款和对账字段 |
| `V4__basic_payment_cleanup.sql` | 支付清理 |
| `V5__restore_refund_reconciliation.sql` | 恢复退款与对账 |
| `V6__refund_ledger.sql` | 累计退款账本 |
| `PaymentVerifierTest.java` | 支付金额与退款测试 |

## 15. seckill 模块

数据库：`shop_seckill`，端口：`9004`。

| 文件 | 作用 |
|---|---|
| `SeckillApp.java` | 秒杀服务启动类 |
| `InternalFeignConfig.java` | 内部 Feign Token |
| `RabbitConfig.java` | 秒杀交换机、队列和路由 |
| `SeckillWebConfig.java` | Web 权限配置 |
| `SeckillController.java` | 活动、预约、状态查询和后台管理 |
| `SeckillFoundationController.java` | 服务信息 |
| `ActivityCreateRequest.java` | 秒杀活动入参 |
| `ReservationRequest.java` | 秒杀预约入参 |
| `OrderFeignService.java` | 异步创建订单 |
| `ProductFeignService.java` | 商品和库存查询 |
| `SeckillOrderMessage.java` | RabbitMQ 消息体 |
| `SeckillService.java` | Redis Lua、限购、异步消息、释放和超时 |
| `V1__seckill_foundation.sql` | 活动和请求表 |
| `V2__seckill_per_user_limit.sql` | 每人限购字段 |
| `V3__seed_demo_seckill_activity.sql` | 演示活动 |
| `SeckillModuleSmokeTest.java` | 秒杀模块烟测 |
| `SeckillRedisConcurrencyTest.java` | Redis 并发库存测试 |
| `SeckillReservationKeyTest.java` | 秒杀 Redis Key 测试 |

## 16. ai 模块

数据库：`shop_ai`，端口：`9005`。

| 文件 | 作用 |
|---|---|
| `AiApp.java` | AI 服务启动类 |
| `AiClientConfig.java` | Spring AI 模型客户端 |
| `AiProperties.java` | 模型、地址和调用参数 |
| `AiWebConfig.java` | Web 权限配置 |
| `AiChatController.java` | 会话、消息、SSE 对话、停止和后台统计 |
| `AiFoundationController.java` | 服务信息 |
| `ChatRequest.java` | 聊天入参 |
| `CouponQueryFeign.java` | 只读优惠券查询 |
| `OrderQueryFeign.java` | 只读订单查询 |
| `ProductQueryFeign.java` | 只读商品查询 |
| `InternalFeignConfig.java` | 内部 Feign Token |
| `AiCommerceTools.java` | 商城只读工具注册 |
| `AiConversationService.java` | 会话和消息持久化 |
| `AiRateLimiter.java` | AI 调用限流 |
| `V1__ai_foundation.sql` | 会话、消息和使用审计 |
| `AiModuleSmokeTest.java` | AI 模块烟测 |
| `AiClientConfigTest.java` | 模型客户端配置测试 |
| `AiCommerceToolsArgumentTest.java` | 工具参数测试 |
| `AiCommerceToolsTest.java` | 工具调用测试 |

## 17. frontend 目录

前端是项目唯一 UI，API 请求统一发送到 `/api`，生产构建后由 Gateway 托管 `dist`。

| 文件或目录 | 作用 |
|---|---|
| `package.json` | 依赖和开发、构建、测试命令 |
| `package-lock.json` | npm 锁定版本 |
| `index.html` | Vite HTML 入口 |
| `vite.config.ts` | Vite 插件和 `/api`、`/assets` 代理 |
| `playwright.config.ts` | Playwright Edge 配置和本地 env 加载 |
| `tsconfig.json` / `tsconfig.app.json` / `tsconfig.node.json` | TypeScript 根、应用和 Node 配置 |
| `README.md` | 前端局部说明 |
| `public/favicon.svg` | 浏览器站点图标 |
| `public/qilin-avatar.svg` | 默认用户头像 |
| `public/qilin-placeholder.svg` | 商品图片加载占位图 |
| `public/assets/products/real/` | 商品图片资源，文件名按商品 slug 命名 |
| `src/main.ts` | Vue 应用入口 |
| `src/App.vue` | 顶层布局 |
| `src/router.ts` | 页面路由和登录/角色守卫 |
| `src/styles.css` | 全局暖灰、深绿视觉和组件样式 |
| `src/env.d.ts` | Vite 环境类型 |
| `src/api/http.ts` | Axios 实例、Token、业务码和错误处理 |
| `src/stores/auth.ts` | 登录用户、Token、退出和角色状态 |
| `src/stores/ui.ts` | AI 抽屉等 UI 状态 |
| `src/utils/format.ts` | 金额、时间、订单状态和 Markdown 清洗 |
| `src/components/AppHeader.vue` | 顶部导航和用户菜单 |
| `src/components/ProductCard.vue` | 商品卡片 |
| `src/components/AiDrawer.vue` | AI 导购抽屉 |
| `src/components/EmptyState.vue` | 空列表占位 |
| `src/views/HomeView.vue` | 首页和场景分类 |
| `src/views/ProductsView.vue` | 商品列表、搜索和筛选 |
| `src/views/ProductDetailView.vue` | 商品详情、SKU、收藏和加购 |
| `src/views/CartView.vue` | 购物车 |
| `src/views/CheckoutView.vue` | 地址、优惠券、积分和结算 |
| `src/views/PaymentView.vue` | 支付宝或 Mock 支付 |
| `src/views/PaymentResultView.vue` | 支付结果 |
| `src/views/OrdersView.vue` | 我的订单 |
| `src/views/OrderDetailView.vue` | 订单详情、物流、收货和评价 |
| `src/views/AfterSalesView.vue` | 售后申请与退货运单 |
| `src/views/NotificationsView.vue` | 通知中心 |
| `src/views/CouponsView.vue` | 优惠券中心 |
| `src/views/SeckillView.vue` | 秒杀活动 |
| `src/views/FavoritesView.vue` | 收藏 |
| `src/views/HistoryView.vue` | 浏览历史 |
| `src/views/ProfileView.vue` | 资料、地址、安全、积分流水 |
| `src/views/AuthView.vue` | 登录、注册和找回密码 |
| `src/views/AdminView.vue` | 分类、商品、订单、售后、用户、优惠券和秒杀后台 |
| `tests/format.spec.ts` | Vitest 格式化和 XSS 测试 |
| `e2e/smoke.spec.ts` | 首页烟测 |
| `e2e/account-security.spec.ts` | 验证码和账户安全 |
| `e2e/api-lifecycle.spec.ts` | 商品、购物车、取消、接口生命周期 |
| `e2e/business-flow.spec.ts` | 浏览到支付退款主闭环 |
| `e2e/admin-console.spec.ts` | 分类、商品/SKU、库存和物流后台 |

生成目录：

| 目录 | 说明 |
|---|---|
| `frontend/node_modules/` | npm 依赖，不提交 |
| `frontend/dist/` | 前端生产构建，不提交 |
| `frontend/test-results/` | Playwright 输出，不提交 |

## 18. scripts 与 CI

| 文件 | 作用 |
|---|---|
| `scripts/run-all.ps1` | 一键启动 8 个服务（`-Build` 先构建后端，缺前端 dist 时自动构建），启动后自检健康状态 |
| `scripts/check-health.ps1` | 检查 Gateway 和服务健康状态 |
| `scripts/e2e.ps1` | 70 条真实接口回归：目录、购物车、优惠券、下单支付、物流售后、秒杀、AI、后台、支付宝渠道 |
| `scripts/acceptance-refund-flow.ps1` | 真实用户、订单、优惠券、积分、购物车、物流、退款和退货闭环验收 |
| `scripts/load-test-seckill.ps1` | 秒杀并发压测，只输出本次真实结果，不预设 QPS |
| `.github/workflows/ci.yml` | Java 17 Maven 测试、Node 22、Vitest 和前端构建 |

## 19. 数据库划分

| 数据库 | 所属服务 | 主要数据 |
|---|---|---|
| `shop_user` | user | 用户、地址、登录审计、验证码相关、积分流水 |
| `shop_product` | product | 商品、SKU、分类、品牌、收藏、历史、评价、库存防重 |
| `shop_order` | order | 订单、明细、状态历史、物流、售后、退款商品、补偿任务 |
| `shop_coupon` | coupon | 优惠券模板、用户优惠券、防重操作日志 |
| `shop_payment` | payment | 支付单、退款账本、对账日志 |
| `shop_seckill` | seckill | 活动、请求、用户限购和异步建单状态 |
| `shop_ai` | ai | 会话、消息、Token 使用和调用审计 |

Flyway 在服务启动时按版本自动迁移。`V*__*.sql` 文件不可随意修改或重命名，否则会导致已部署数据库校验失败。

## 20. 中间件中的数据

### Redis

- 商品详情缓存。
- 用户购物车 Hash：`cart_{userId}`。
- 图形验证码和尝试次数。
- 登录失败计数与账户锁定。
- JWT 黑名单和用户 Token 撤销。
- AI 调用限流。
- 秒杀库存：`qilinmall:seckill:stock:{activityId}`。
- 秒杀用户限购：`qilinmall:seckill:users:{activityId}:{userId}`。
- 秒杀预约释放防重键：`qilinmall:seckill:reservation:{token}`。
- 下单短期防重复键：`order:trade:*`。

### RabbitMQ

- 秒杀成功后发送 `SeckillOrderMessage`。
- Spring AMQP 交换机、队列和路由由 `RabbitConfig.java` 声明。
- order 服务消费消息后异步创建秒杀订单。
- 投递或建单失败时释放 Redis 预占库存并更新秒杀请求状态。

### MinIO

- 商品图片和用户头像等对象文件。
- 数据库只保存可访问 URL。
- 上传大小由 Spring Multipart 限制为 5 MB。

### Nacos

- 当前默认启用（`NACOS_ENABLED=true`），用于服务注册发现，Seata 的注册/配置也依赖它。
- 即使 Nacos 不可用，`spring.cloud.discovery.client.simple.instances` 仍提供固定服务地址，Feign 可按服务名调用。
- 需要完全关闭时在 `config/.env` 置 `NACOS_ENABLED=false`。

### Ollama

- 运行 AI 导购模型。
- 默认模型为 `qwen2.5:0.5b`。
- 本机运行时默认地址为 `http://127.0.0.1:11434`；若后端部署在虚拟机、Ollama 运行在 Windows 宿主机，则改为宿主机 VMnet8 地址 `http://192.168.160.1:11434`，并让 Ollama 监听 `0.0.0.0`（设置环境变量 `OLLAMA_HOST=0.0.0.0` 后重启 Ollama）。
- 模型质量受显存和模型规模影响。

## 21. 配置与启动

复制配置模板：

```powershell
Copy-Item config/.env.example config/.env
```

填充真实密码和密钥。`config/.env` 已被 Git 忽略，禁止提交数据库密码、JWT 密钥、内部令牌、邮箱授权码、支付宝私钥和 AI API Key。

管理员账号由 Flyway 迁移初始化，并在 `config/.env` 里用 `SHOP_ADMIN_EMAIL` / `SHOP_ADMIN_PASSWORD` 与脚本、E2E 共用（两者必须与库里一致，否则 `scripts/acceptance-refund-flow.ps1` 第一步就会失败）。
交付前请把 `.env.example` 中的占位口令改成你自己的强口令，并保证 `config/.env`、Flyway 初始化口令、验收脚本读到的值三者一致；首次部署后请立即改密。

IDEA 打开根目录 `pom.xml` 后，可运行 `.run/Qilin All.run.xml` 一次启动：

```text
UserApp      :8000
ProductApp   :8001
OrderApp     :8002
CouponApp    :9002
PaymentApp   :9003
SeckillApp   :9004
AiApp        :9005
GatewayApp   :8080
```

不要重复单独启动 GatewayApp，否则第二个实例会提示 8080 已占用。

前端开发：

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

前端生产构建：

```powershell
cd frontend
npm.cmd run build
```

Gateway 会自动读取 `frontend/dist`。浏览器入口为 `http://192.168.160.128:8080`。

## 22. 测试

后端：

```powershell
$env:MAVEN_OPTS='-Dfile.encoding=UTF-8 -Dmaven.repo.local=C:\Users\wangkeqi\.m2\repository'
mvn.cmd test
```

前端单元测试和构建：

```powershell
cd frontend
npm.cmd run test
npm.cmd run build
```

浏览器回归：

```powershell
$env:SHOP_FRONTEND_URL='http://127.0.0.1:8080'
npx.cmd playwright test
```

真实业务闭环：

```powershell
.\scripts\acceptance-refund-flow.ps1
```

接口全量回归（70 项，含支付宝渠道与 AI）：

```powershell
pwsh -NoProfile -File .\scripts\e2e.ps1
```

健康检查：

```powershell
.\scripts\check-health.ps1
```

秒杀压测：

```powershell
.\scripts\load-test-seckill.ps1 `
  -GatewayUrl http://127.0.0.1:8080 `
  -ActivityId 1 `
  -Token "<member-jwt>" `
  -AddressId 1 `
  -Requests 100 `
  -Concurrency 20
```

## 23. 当前边界

1. 支付宝沙箱表单、验签、查单、关闭、退款和回跳代码已完成，但真实扣款需要人工扫码或买家账号交互。
2. 本机没有 Docker 时，两个 Testcontainers 迁移测试会跳过。
3. AI 导购分两条路：消息里带品类/预算时用真实商品数据走规则推荐（不依赖模型，稳定）；其余问题走 Ollama（默认 `qwen2.5:0.5b`），0.5B 小模型的多轮和工具调用质量有限，会答非所问或把工具参数当正文吐出来，换更大模型即可改善。
4. 运费目前固定为 0，多券叠加规则未开放。
5. 当前项目适合作为大三 Java 后端实习简历主项目，不应虚构生产用户量、订单量或 QPS。

## 24. 搜索、限流与分布式事务（可选增强）

三个能力均默认关闭或采用宽松默认值，不改变原有启动、测试与补偿闭环；开启前请先准备对应中间件。

### 24.1 Elasticsearch + IK 商品搜索

- 服务端为 ES 7.17.24（`192.168.160.128:9200`）。当前镜像未安装 IK 分词器，需安装与版本一致的插件后才能创建 `ik_max_word` 索引：

  ```bash
  # 在 ES 容器内执行（容器名以实际为准），安装后重启 ES
  bin/elasticsearch-plugin install https://release.infinilabs.com/analysis-ik/stable/elasticsearch-analysis-ik-7.17.24.zip
  ```

- 默认启用（`ES_ENABLED=true`）；可用 `ES_URIS`、`ES_USERNAME/PASSWORD`、`ES_PRODUCT_INDEX` 调整连接。ES 不可用时自动降级 MySQL，也可在 `config/.env` 置 `ES_ENABLED=false` 关闭。
- 分词器自适应：启动时先按 `ik_max_word` 建索引；服务器没装 IK 就自动退回内置 `standard` 分词重建，并**校验线上索引实际使用的分词器**，与期望不一致（例如索引是被同步请求动态建出来的）会删除重建后再全量同步。
  因此**不装 IK 也能用**，只是中文按字切分、召回偏保守；装了 IK 会自动使用，不需要改代码。
- 行为：商品关键词检索走 ES（名称权重 3、`operator=AND` 保证"所有词元都命中"才召回，再叠加分类/品牌/价格/库存过滤与排序）；ES 未启用、索引重建失败或查询异常时自动降级回 MySQL `LIKE`，不影响商品浏览。
- 同步：新增、修改、上下架、删除、库存变更在本地事务提交后增量写入 ES；索引为空时启动自动全量重建，也可由管理员调用 `POST /api/product/v1/admin/es/reindex` 手动重建。

### 24.2 Sentinel 网关限流

- 网关已接入 `spring-cloud-alibaba-sentinel-gateway`，默认按路由加载宽松 QPS 规则（`SENTINEL_DEFAULT_QPS=2000`），超限返回统一 JSON `code=429`。
- 可选：启动 Sentinel Dashboard（如 `192.168.160.128:8858`），在 `.env` 配置 `SENTINEL_DASHBOARD`；规则也可在控制台动态推送。`SENTINEL_GATEWAY_RULES_ENABLED=false` 可关闭代码默认规则。

### 24.3 Seata AT 分布式事务

- order/product/coupon/user 已引入 `spring-cloud-starter-alibaba-seata`，四个业务库均有 `undo_log`（order/product 为 V5，coupon 为 V2，user 为 V8）。
- 默认 `SEATA_ENABLED=true`、`SEATA_GLOBAL_TX_ENABLED=true`：下单失败由 Seata AT 依据 `undo_log` 自动回滚库存、优惠券、积分分支；支付、退款等不适合 AT 的链路仍走本地事务 + 防重复校验 + 补偿任务。
- 环境前置（默认配置已开启，需确保以下就绪）：
  1. 启动 Seata Server（TC），确认注册到 Nacos（`SEATA_NACOS_GROUP=SEATA_GROUP`），并在 Nacos 配置中心或 Seata `file.conf` 中配置事务组映射 `default_tx_group -> default`（`SEATA_TX_GROUP`、`SEATA_CLUSTER` 可改）。
  2. Nacos 已启动（`NACOS_ENABLED=true`，Seata 注册/配置依赖 Nacos）。
  3. 各业务库已执行 `undo_log` 迁移（order/product 为 V5，coupon 为 V2，user 为 V8）。
- 回退方式：若 Seata Server/Nacos 暂未就绪，可在 `config/.env` 置 `SEATA_GLOBAL_TX_ENABLED=false`，下单失败改走手动补偿与定时重试；`SEATA_ENABLED=false` 则完全不初始化 Seata 数据源代理。
- 支付、退款、支付宝回调等跨外部系统的链路不使用 AT，仍由支付账本、防重复校验与补偿重试保证一致性。
- 说明：代码编译与单元测试在离线环境通过（测试配置会关闭外部中间件依赖）；Seata AT 的真实全局回滚需在 Seata Server/Nacos/MySQL 就绪后联调验证。
