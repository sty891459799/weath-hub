# desktop-ui Specification

## Purpose

在现有 Vue 与 Vite 桌面应用中统一导航、表格、表单与反馈组件的视觉和交互，保持原有路由、主题控制和账户业务操作。

## Requirements

### Requirement: 桌面组件统一

站点 SHALL 使用 Nuxt UI 提供主要桌面交互，并保留既有业务操作。

#### Scenario: 使用桌面界面

- **WHEN** 用户切换主题或使用导航、表格、表单及弹窗
- **THEN** 界面使用统一的组件样式，保留原有路由、数据筛选、交易导入和金额口径。
