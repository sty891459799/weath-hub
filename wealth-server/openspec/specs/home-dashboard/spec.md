# home-dashboard Specification

## Purpose

提供登录后的投资组合首页和标的搜索入口。用户可以从自选列表或搜索结果选择标的查看历史走势，并通过账户菜单退出登录。

## Requirements

### Requirement: 首页访问

应用 SHALL 在路由 /home 展示登录后的首页，包含投资组合、自选和账户菜单。

#### Scenario: 未登录访问首页

- **WHEN** 未登录访客直接访问 /home
- **THEN** 应用引导访客进入 /login

### Requirement: 标的分类和检索

搜索面板 SHALL 只展示股票、指数和基金三个分类，ETF 归入基金。股票联想合并本地匹配与供应商结果，指数和基金沿用本地目录，右侧自选列表的报价为示例数据。

#### Scenario: 选择搜索结果

- **WHEN** 用户在当前分类中按名称或代码搜索并选择一条结果
- **THEN** 搜索面板关闭，首页更新选中的标的并请求历史数据

#### Scenario: 美股联想
- **WHEN** 已登录用户在股票分类输入代码、英文名或中文名
- **THEN** 输入停顿后请求 GET /api/v1/market/stocks/search?q=关键词，返回 items 和 partial。每项包含 symbol、name、exchange 和 chineseName。供应商结果最多 15 条，精确代码优先，中文名由东方财富按代码补充到 Twelve Data 美股目录，旧请求不覆盖新结果

#### Scenario: 部分数据不可用
- **WHEN** 目录未就绪或供应商查询失败
- **THEN** 面板提示结果可能不完整，保留本地可匹配的标的

#### Scenario: 停止输入后搜索股票

- **WHEN** 用户在股票分类输入关键词并停止输入 650 毫秒，且未在输入法组字
- **THEN** 前端仅对最终关键词发出一次远程搜索，输入变化或关闭面板时取消旧请求
- **AND** 目录更新中的部分结果仅提示状态，不自动轮询

### Requirement: 股票搜索结果显示公司 Logo

股票搜索接口 SHALL 在每条结果中返回可空的 logoUrl。后端优先查询第一条结果并复用已缓存的地址。Logo 查询按分钟限流，精确代码查询保留额外额度。

#### Scenario: 供应商返回图片地址

- **WHEN** 股票搜索结果包含可用的 logoUrl
- **THEN** 搜索列表在股票图标位置显示公司 Logo

#### Scenario: 图片不可用

- **WHEN** Logo 地址缺失、请求失败或图片加载失败
- **THEN** 该行显示默认股票图标，仍可选择该标的

