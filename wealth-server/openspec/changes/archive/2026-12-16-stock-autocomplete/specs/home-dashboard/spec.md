## MODIFIED Requirements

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
