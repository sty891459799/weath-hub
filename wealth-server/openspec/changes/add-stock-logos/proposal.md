## Why

股票搜索结果需要展示公司 Logo，方便快速识别标的。

## What Changes

- 后端按需读取并缓存 Twelve Data 返回的 Logo URL。
- 前端使用可选的 logoUrl 显示图片，加载失败时保留现有股票图标。

## Capabilities

### Modified Capabilities

- `home-dashboard`：股票搜索结果支持公司 Logo。

## Impact

影响行情模块和搜索面板，复用现有 Twelve Data 后端密钥。
