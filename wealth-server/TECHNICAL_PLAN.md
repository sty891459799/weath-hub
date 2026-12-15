# WealthHub 后端技术栈与开发指南

[返回项目总览与 V1 功能规划](../README.md) · [Maven 依赖清单](pom.xml) · [启动类](src/main/java/com/wealthhub/wealthserver/WealthServerApplication.java)

## 1. 先运行后端

安装 JDK 21，在仓库根目录打开 PowerShell。若终端未配置 JAVA_HOME，可先执行 `$env:JAVA_HOME = 'D:\javaDevelopment'`，路径以本机 JDK 为准。

~~~powershell
Set-Location wealth-server
.\mvnw.cmd -v
.\mvnw.cmd test-compile
.\mvnw.cmd spring-boot:run
~~~

启动后在另一个终端执行：

~~~powershell
(Invoke-RestMethod http://127.0.0.1:8080/actuator/health).status
~~~

预期返回 `UP`。按 Ctrl+C 停止。IDEA 中以 Maven 项目加载 pom.xml，选择 JDK 21，运行 WealthServerApplication。若提示端口占用，检查终端是否已有实例。

[application.yaml](src/main/resources/application.yaml) 将默认环境设为 local。[application-local.yaml](src/main/resources/application-local.yaml) 只监听 127.0.0.1，排除数据源自动配置，关闭 Redis、RabbitMQ 健康检查。因此 UP 只说明应用骨架可响应。test-compile 只编译主代码和测试代码，执行集成测试还需 Docker。

## 2. 当前工程已引入的技术

| 技术 | 职责 | 学习重点 |
| --- | --- | --- |
| Java 21、[Maven Wrapper](.mvn/wrapper/maven-wrapper.properties) | 固定编译目标和 Maven 版本 | pom.xml 管理依赖，Wrapper 统一构建工具版本 |
| Spring Boot 4.2.0、Spring MVC | 启动应用、接收 HTTP 请求并返回 JSON | 自动配置、依赖注入、请求映射 |
| Spring Validation、Security | 校验请求、认证和访问控制 | 字段合法与用户有权访问是两项独立检查 |
| MySQL Connector/J、MyBatis-Plus 3.5.19 | SysUserMapper 按用户名查询，底层经 JDBC 连接 MySQL | 在 DBeaver 手动执行 [SQL 脚本](sql/)，由 Git 管理版本 |
| Spring Data Redis | 读写缓存 | 过期、失效及缓存重建 |
| Spring AMQP、RabbitMQ | 发送和消费消息 | 确认、重试、幂等与死信 |
| Actuator、DevTools、Lombok | 健康检查、开发重启、编译期生成代码 | 区分运行期服务与编译期工具 |
| Spring Boot Test、Testcontainers | 测试应用上下文，按需启动真实中间件容器 | 单元测试与集成测试的边界 |

以上依赖已在 POM 声明。当前尚未实现业务接口、正式用户认证、持仓表和消息消费者。

## 3. 接下来按业务引入

| 阶段 | 技术选择 | 用途 |
| --- | --- | --- |
| 账本 | MySQL、Spring 事务 | Mapper 执行 SQL，Service 定义一笔交易的事务边界 |
| 接口 | Springdoc OpenAPI、MapStruct | 生成接口文档，转换请求、持久化对象和响应模型 |
| 导入 | PDFBox、FastAPI + PaddleOCR、Apache POI | 提取文字、识别扫描件、处理 Excel。Java 负责校验及入账 |
| 行情 | RestClient、WebSocket 客户端、SSE | HTTP 补取数据，订阅上游行情，向浏览器单向推送 |
| 结算 | Spring Task、Java Time、BigDecimal | 调度、跨时区处理、十进制精确计算 |
| 联调 | Docker Compose、独立 dev 环境 | 管理 MySQL、Redis、RabbitMQ，通过环境变量传入连接信息，启用健康检查 |

行情先实现模拟供应商，再验证 Alpaca 的访问、覆盖和授权。Kafka 放到有历史行情回放需求时评估。

## 4. 从一次买入理解后端分层

以下是计划实现的调用链，用于指导代码组织。初期保留单个 Maven 应用，按业务分包。

~~~text
POST /api/v1/trades
  → Controller 接收请求 DTO，校验字段
  → Service 检查账户归属和资金，开启事务
  → Calculator 计算持仓数量、成本和费用
  → Mapper 写入交易、资金流水、持仓和待发送事件
  → 事务提交后返回响应 VO
  → 后台投递事件，消费者异步更新统计
~~~

DTO 描述接口输入，类似 TypeScript 中的请求类型。Java 还可以通过 Validation 在运行时拒绝非法值。VO 只返回调用方需要的字段，避免把数据库实体直接暴露给前端。

**为什么把事务放在 Service 层？** 一次买入包含扣款、登记交易和更新持仓。即使前两条 SQL 成功，第三条失败也必须一起回滚。单独给每个 Mapper 方法加事务无法保证整笔买入的一致性。

## 5. 关键实现约定

### 账本与计算

- 以 trade_record 和 cash_flow 为依据，holding 保存当前持仓。买入费用计入移动加权平均成本，卖出净收入减对应成本得到已实现收益。费用只扣一次。计算器保持纯 Java，便于用 JUnit 测试。
- 金额和数量用 DECIMAL(24,8)，汇率用 DECIMAL(24,12)。Java 从十进制字符串构造 BigDecimal，除法显式指定精度和舍入规则。API 以字符串传输金额。
- 时间戳使用 UTC，美股按 America/New_York 交易日历结算，展示默认 Asia/Shanghai。区分成交日、交收日、净值日与发布时间。
- 行情缓存记录来源与时间，拒绝倒序覆盖。日行情和汇率落库。按账户、市场、交易日幂等写入快照，纠错后从受影响日期重算。

### 导入与消息可靠性

- 原件保存在仓库外的受限目录，消息只传任务与文件 ID。用文件 SHA-256 查重，按账户、交易参考号和明细序号识别重复交易。保留单据、识别结果、人工确认和正式交易的关联。
- OCR 可并行。同一账户同一证券按成交时间和顺序重放，顺序不明时先复核。禁止未经确认的识别结果直接扣款。
- 业务数据和待投递事件写入同一事务。后台读取 mq_outbox_event，处理发布确认和不可路由消息。消费者以消息 ID 和消费者名去重，消费记录与业务更新一起提交后再 ACK。暂时故障限次退避重试，失败进入死信，金额异常交人工复核。
- 账户访问按用户归属校验，日志脱敏。数据库密码、行情密钥和原始交易单不写入版本库。

## 6. OpenSpec 工作流

在 wealth-server 目录执行。脚本通过 npm 临时使用 Node 22 和固定版本的 OpenSpec，首次运行需要联网。

~~~powershell
.\openspec.ps1 list --specs
.\openspec.ps1 new change add-hsbc-import
.\openspec.ps1 status --change add-hsbc-import
.\openspec.ps1 validate --all --strict
~~~

第二条命令会创建示例变更，仅在开始开发该功能时执行。先在 openspec/changes 编写提案、设计、增量规范和任务，通过场景测试后归档。现有行为参见[本地启动规范](openspec/specs/local-startup/spec.md)。
