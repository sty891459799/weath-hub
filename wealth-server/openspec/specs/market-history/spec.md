# market-history Specification

## Purpose

按需查询美股日线与国内场外基金净值，提供首页图表所需的统一时间序列。后端处理供应商请求和响应转换，前端展示最近一条数据的日期。

## Requirements

### Requirement: 第三方行情查询

开发环境的 GET /api/v1/market/history SHALL 要求用户已登录，接收 symbol 和 limit 参数，按日期升序返回 date 和 value。该接口按需调用上游。

#### Scenario: 查询美股日线

- **WHEN** 已登录用户查询 Twelve Data 支持的代码且后端已配置密钥
- **THEN** 后端请求日线，将交易日期和收盘价映射为 date 和 value 并返回

#### Scenario: 查询场外基金

- **WHEN** 已登录用户查询由六位基金代码和 .FUND 后缀构成的标的
- **THEN** 后端通过 AKShare 获取基金净值，将净值日期和单位净值映射为 date 和 value 并返回

#### Scenario: 密钥未配置

- **WHEN** 已登录用户查询美股日线且 TWELVE_DATA_API_KEY 为空
- **THEN** 后端返回 HTTP 503 和配置提示，前端在图表区域显示该提示

### Requirement: 图表显示

首页自选和标的详情 SHALL 按需获取最多 5000 条历史，展示面积走势、最新日期与区间涨跌幅。日线保留 date/value 和 open/high/low/close/volume。交易标记按代码、日期和价格显示在走势上。

#### Scenario: 切换周期

- **WHEN** 选择 1 天、5 天、1/3/6 个月、今年开始到现在、1/5/10 年或全部时间
- **THEN** 本地按交易日间隔、自然月回溯日或上年末及之前最近收盘、实际返回首日计算，缺少基准显示横线，全部时间注明覆盖日期

#### Scenario: 查看报价

- **WHEN** 标的详情正在请求历史行情
- **THEN** 显示带加载提示的全屏深色遮罩，并在请求成功、失败或离开详情页后关闭

#### Scenario: 查看最近收盘变化

- **WHEN** 股票详情有相邻两个交易日
- **THEN** 左侧显示标识，价格旁显示最近收盘相对前收盘的变化额和百分比

#### Scenario: 全屏区间测量

- **WHEN** 用户在全屏按住 Shift 并用鼠标左键拖选两日
- **THEN** 按时间先后显示两日收盘变化、百分比和自然日间隔，松开 Shift 后保留结果并恢复普通图表操作，可清除标注
