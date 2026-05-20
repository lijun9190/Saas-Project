# 平台订阅到期运营工作台设计

## 目标

将平台租户详情中的订阅到期可见性升级为平台运营可批量处理的工作台。运营账号可以集中查看已到期、7 天内到期、无到期时间待核对的订阅，按状态、套餐和租户关键字筛选，导出 CSV，并记录一次人工提醒动作。

## 范围

- 新增平台接口：
  - `GET /api/platform/subscription-expiries`
  - `GET /api/platform/subscription-expiries/export`
  - `POST /api/platform/subscription-expiries/{tenantId}/reminders`
- 新增平台前端页面 `/platform/subscription-expiries` 和侧边栏入口“订阅到期”。
- 列表字段：租户编号、租户名称、租户状态、套餐编码、套餐名称、订阅状态、到期状态、剩余天数、到期时间、提醒次数或最近提醒时间。
- 筛选字段：到期状态、套餐编码、租户关键字。
- 导出字段只包含运营排查字段，不包含支付流水、失败原因、密码、Token、密钥或证书。
- 记录提醒仅写入 `audit_log`，动作为 `subscription.expiry_reminded`，不发送短信、邮件或站内信。

## 非目标

- 不实现定时扫描任务。
- 不实现自动降级。
- 不接入短信、邮件、企微或其他外部通知。
- 不修改真实支付回调或订单状态机。
- 不执行真实 MySQL 数据清理或迁移。

## 后端设计

实现位置复用现有 `SaasConsoleQueryService` 和 `PlatformConsoleController` 风格。订阅列表优先读取 `billing_subscription`，再按 `tenant_id` 补齐租户信息，按 `plan_code` 补齐套餐名称。到期状态复用当前服务内订阅到期判断语义：

- `expired`：`expires_at` 早于当前时间。
- `expiringSoon`：未过期且剩余天数小于等于 7。
- `active`：未过期且剩余天数大于 7。
- `unknown`：订阅缺少 `expires_at` 或没有当前订阅。

平台工作台默认只返回需要运营处理的记录：`expired`、`expiringSoon`、`unknown`。如果显式传入 `expiryStatus=active`，可以查看正常订阅。

提醒记录接口先校验租户存在，再写入平台审计日志。审计详情只记录租户编号、租户名称、提醒方式和备注，不写入手机号、邮箱、Token、支付流水或失败原因。

## 前端设计

新增 `PlatformSubscriptionExpiries.vue`，保持平台后台现有 Element UI 页面风格：

- 顶部筛选：到期状态、套餐编码、租户关键字。
- 主表格：订阅到期队列，使用标签展示状态。
- 操作：导出 CSV、记录提醒。
- 提醒弹窗：选择提醒方式，填写备注。提交后刷新列表。
- 空状态、加载态和提交态齐全。

新增 `web-admin/src/api/platform.js` 方法，并在路由和侧边栏注册入口。

## 测试设计

后端：

- 服务测试覆盖：默认只返回待处理订阅、按状态筛选、按套餐筛选、按租户关键字筛选、CSV 导出脱敏、记录提醒写审计。
- 接口安全测试覆盖：平台账号可访问列表和提醒接口；租户账号继续被 `/api/platform/**` 拦截。

前端：

- 轻量源码测试覆盖：API 方法路径和参数、路由和菜单入口、页面筛选控件、导出、提醒弹窗、敏感字段不出现。

验证命令：

- `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest,SaasApiSecurityTest" test`
- `node web-admin\tests\platformSubscriptionExpiries.test.js`
- `npm run build`

