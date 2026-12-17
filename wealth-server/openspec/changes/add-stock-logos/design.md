## Context
股票目录包含代码、名称和交易所。
## Goals / Non-Goals
统一默认与搜索资料，自选价格仍为示例。
## Decisions
复用搜索接口和供应商目录，后端统一常用中文名，前端按 symbol 构造 Logo.dev URL。
## Risks / Trade-offs
缺失公开令牌或加载失败时使用默认图标。
