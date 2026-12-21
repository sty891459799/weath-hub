## MODIFIED Requirements

### Requirement: 图表显示

自选和详情 SHALL 按需请求最近 270 条历史，展示最新日期，支持全屏和本地切换区间。日线保留 date/value 并提供 open/high/low/close/volume，净值仅展示走势。

#### Scenario: 切换区间

- **WHEN** 选择 5 日、1、3、6 或 12 个月
- **THEN** 以五个交易间隔或自然月回溯日及之前最近收盘为基准计算涨跌幅，历史不足显示横线

#### Scenario: 交易标记

- **WHEN** K 线收到匹配代码和交易日期的成交
- **THEN** 按成交价格标记方向，并提供数量，无记录时不生成交易
