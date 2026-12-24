## Why

首页应读取已保存的行情，机器恢复运行后应补查缺失的收盘价。

## What Changes

使用 RabbitMQ 在后台更新并发布完整的收盘行情快照。

## Capabilities

- 修改 `home-dashboard` 的持仓行情来源。
