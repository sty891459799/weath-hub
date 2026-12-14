# WealthHub 个人资产管理系统 · V1 技术方案

## 当前进度与启动

本仓库为 wealth-server，已有 Spring Boot 4.2.0 骨架和本地启动配置。以下业务均为规划。先做个人 PC Web，后续移动端复用 API。初期本地运行，无需云服务器。

在 PowerShell 中进入本目录，确保 8080 空闲。

~~~powershell
$env:JAVA_HOME = 'D:\javaDevelopment'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
.\mvnw.cmd spring-boot:run
~~~

访问 http://127.0.0.1:8080/actuator/health 检查 status。默认 local 仅监听本机，关闭数据源自动配置、Flyway 迁移及 Redis、RabbitMQ 健康探测。UP 仅验证应用。根路径尚无业务页面，保留 Spring Security。IDEA 以 Maven 导入 pom.xml，重新加载全部 Maven 项目，项目及模块 SDK、编译目标均为 21。IDEA 与命令行不要同时占用 8080。

## 架构与边界

- 模块化单体，Java 21、Maven Wrapper、Spring MVC、Security 会话认证、Validation、Actuator。按业务分包，接口统一 /api/v1，DTO 与实体分离，OpenAPI 记录契约。权限按用户及账户校验。
- MySQL 8.4、MyBatis-Plus、Flyway 管理账本与迁移。Redis 只缓存最新行情、汇总与任务进度。Spring Task 调度，RabbitMQ + Spring AMQP 处理异步任务。
- Vue 3、TypeScript、Vite、Pinia、Router、Axios、Element Plus、ECharts、Decimal.js。WebSocket 接收供应商行情，SSE 合并推送前端。Python FastAPI + PaddleOCR 按需本地启动。
- 后续在 deploy 中用 Docker Compose 管理 MySQL、Redis、RabbitMQ。新增 dev 环境，通过环境变量配置连接并启用迁移和健康检查。测试使用 Testcontainers，需要 Docker。公网部署前配置独立 prod、Nginx HTTPS、访问控制、加密备份与恢复演练。密钥、银行文件和真实资产均不得入库到 Git。

## V1 功能与流程

| 模块 | 交付范围 |
|---|---|
| 账户 | 个人登录、平台、账户、原币现金、期初持仓、内转、出入金及实际换汇。人民币汇总，保留美元明细 |
| 汇丰美股 | 买卖、费用税款、分红、拆合股、历史交易重放、余额与持仓对账 |
| 支付宝基金 | 申购赎回、确认份额、分红再投、每日净值。QDII 分开记录净值日、公布时间和抓取时间 |
| 招商银行 | 手动维护活期及定期存款、利息流水，现金不重复计入持仓 |
| 分析 | 按平台、产品、币种汇总，展示当日、月度、年度损益，区分浮盈、已实现收益、股息、费用和汇兑损益 |
| 运维 | 导入进度、失败重试、异常记录、Excel 导出、备份与恢复 |

### 汇丰历史单据

1. 文件受限保存。记录 SHA-256、账户、批次。消息仅携带 ID。先用 PDFBox 提取文字，图片或扫描页再走本地 OCR。按脱敏样本编写汇丰解析器。
2. 提取参考号、行号、证券、方向、成交与交收日期、数量、单价、币种、成交额、费用税款和交收净额。核对量价乘积与含费净额。以账户、参考号及明细序号去重，疑似重复交人工。
3. 人工确认后入账。识别可并发，同账户同证券按成交时间与成交序号重放，顺序不明先复核。以月结单对账，历史不全用期初持仓并标明覆盖期。纠错后重算受影响快照。

### 行情与结算

- 统一供应商接口，先用模拟数据验证，优先试接 Alpaca。确认地区、覆盖、授权和延迟后启用。断线重连，HTTP 每 30–60 秒补偿。记录来源、时间、交易时段及陈旧状态，丢弃乱序旧价，前端每 1–3 秒合并刷新。
- 股票按数量乘最新价估值，交易日按 America/New_York 和市场日历确定。正式收盘价齐备后结算；基金采用已公布净值，未更新时标注日期。时间戳用 UTC，默认上海时间展示。估值、日结、券商交收分别记录。
- Java BigDecimal，金额及数量 DECIMAL(24,8)，汇率 DECIMAL(24,12)，API 传十进制字符串。移动加权平均成本含买入费用，卖出净收入减对应成本为已实现收益。浮盈为市值减剩余成本。费用只扣一次。
- 同口径日损益 = 当前资产 − 期初资产 − 外部净流入。内部转账抵消。以交易时汇率和估值汇率区分价格及汇兑损益。缺价格或汇率时标记待补，不按零结算。启动时补齐关机期间缺失交易日，按账户、市场和日期幂等写入。

### 数据与异步任务

- 主数据为 sys_user、platform、account、asset、holding。账本含 trade_record、trade_fee、cash_flow、dividend_record、corporate_action、exchange_record。
- 定价及结算使用 stock_daily_price、fund_nav、exchange_rate、market_calendar、settlement_record、asset_snapshot、holding_snapshot。
- 导入使用 import_batch、import_document、ocr_result、trade_import_detail、reconciliation_record。保留原始单据到交易的追溯关系。
- 交易、余额、当前持仓与 mq_outbox_event 同事务提交。按 document、trade、market、settlement 路由到 OCR、解析、重算、对账、日结与快照队列。持久化、发布确认及退回处理，消费事务内用 mq_consume_record 按消息与消费者去重，提交后 ACK。暂时错误限次退避重试，死信留待检查。

## 迭代与验收

1. 基础环境及账本。验证买卖费用、部分卖出、内部转账与事务回滚。
2. OCR 及消息队列。用脱敏样本验证金额异常拦截、人工确认、重复上传和重复投递只入账一次。
3. 行情与日结。验证断线恢复、旧行情、夏令时、QDII 延迟、汇率变化和关机补算。
4. 资产汇总与备份。与汇丰月结单及基金持仓核对，清空缓存后可恢复汇总，完成数据库和文件恢复测试。
5. V2 按需扩展 Kafka 行情回放、XIRR/TWR、股息目标、移动端和阿里云部署。

## OpenSpec 工作流

在仓库根目录执行。脚本通过 npm 临时运行 Node 22 和固定版本 OpenSpec，首次需要联网。

~~~powershell
.\openspec.ps1 list --specs
.\openspec.ps1 new change add-hsbc-import
.\openspec.ps1 status --change add-hsbc-import
.\openspec.ps1 validate --all --strict
~~~

先在 openspec/changes 编写提案、设计、增量规范和任务，按场景测试通过后归档到 openspec/specs。当前基线仅覆盖本地启动。
