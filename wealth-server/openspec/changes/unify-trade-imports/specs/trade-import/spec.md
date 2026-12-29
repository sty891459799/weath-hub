## ADDED Requirements

### Requirement: 手工交易统一入账

系统 SHALL 将手工交易保存到与 PDF 相同的账户账本。

#### Scenario: 查看统一记录

- **WHEN** 用户保存手工交易后打开导入记录
- **THEN** 同一列表读取已持久化的导入来源。手工接口写入 MANUAL，PDF 确认接口写入 PDF。

#### Scenario: 删除手工交易

- **WHEN** 用户确认删除自己的一笔手工交易
- **THEN** 服务端仅删除归属当前用户且来源为 MANUAL 的记录。PDF 记录不提供删除操作。
