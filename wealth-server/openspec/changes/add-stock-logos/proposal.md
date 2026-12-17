## Why
股票目录的默认项与搜索结果名称不一致，逐条从行情供应商查询图片受额度限制。
## What Changes
- 空查询返回后端精选股票，前端按代码加载 Logo.dev 图片。
## Capabilities
### Modified Capabilities
- `home-dashboard`：统一股票名称与图标。
## Impact
股票搜索接口、Vue 首页、Logo.dev 公开令牌。
