# local-startup Specification

## Purpose
本地开发者可以在配置金融数据服务前检查 Java 骨架。通过独立的本地配置与健康检查区分应用是否启动以及外部服务是否完成联调，避免将本地状态误认为生产可用。

## Requirements

### Requirement: 本地启动
应用在未指定活动环境时 SHALL 使用 local 环境，仅监听本机回环地址，并允许无数据库启动。

#### Scenario: 本机检查
- **WHEN** 开发者使用 JDK 21 启动应用且 8080 可用
- **THEN** GET http://127.0.0.1:8080/actuator/health 返回 HTTP 200 和 UP，范围仅为本地应用

