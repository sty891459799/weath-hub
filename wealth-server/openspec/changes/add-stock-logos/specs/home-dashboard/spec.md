## MODIFIED Requirements

### Requirement: 股票搜索结果显示公司 Logo

股票搜索接口 SHALL 在每条结果中返回可空的 logoUrl。后端优先查询第一条结果并复用已缓存的地址。Logo 查询按分钟限流，精确代码查询保留额外额度。

#### Scenario: 供应商返回图片地址

- **WHEN** 股票搜索结果包含可用的 logoUrl
- **THEN** 搜索列表在股票图标位置显示公司 Logo

#### Scenario: 图片不可用

- **WHEN** Logo 地址缺失、请求失败或图片加载失败
- **THEN** 该行显示默认股票图标，仍可选择该标的

