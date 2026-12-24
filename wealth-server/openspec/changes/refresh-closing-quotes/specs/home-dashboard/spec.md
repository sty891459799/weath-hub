## ADDED Requirements

### Requirement: 后台收盘行情快照

系统 SHALL 通过 RabbitMQ 后台处理收盘行情刷新，完整行情发布后供首页查询。

#### Scenario: 开机补查

- **WHEN** 后端启动或到达定时检查且目标行情尚未齐备
- **THEN** 后台补查并保存可用报价，报价齐全后更新发布日期。
