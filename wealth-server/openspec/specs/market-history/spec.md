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

首页 SHALL 使用历史接口返回的日期和数值更新所选标的图表，并显示最近一条记录的日期。

#### Scenario: 切换历史条数

- **WHEN** 用户切换所选标的的历史条数
- **THEN** 首页按选定条数发起新查询，并使用最新请求结果更新图表
