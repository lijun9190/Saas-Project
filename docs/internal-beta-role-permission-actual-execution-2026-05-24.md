# M1 多角色权限实际执行记录

## 记录编号

- 编号：`ROLE-ACTUAL-M1-20260524-001`
- 执行入口：后端 API。
- 执行环境：本地测试库和已运行后端服务。
- 测试数据：统一使用 `M1-ROLE-20260524-*` 和 `M1-INACTIVE-20260524-*` 脱敏测试数据。

## 敏感信息边界

- 不得记录真实账号密码。
- 不得记录连接串。
- 不得记录 Token。
- 不得记录真实客户、真实线索、真实联系人或真实手机号邮箱。
- 本记录只保留脱敏测试数据、角色类型、接口路径、执行结果和放行判断。

## 执行结果

| 角色或边界 | 核对项 | 接口路径 | 预期 | 结果 |
| --- | --- | --- | --- | --- |
| 平台账号 | 平台后台访问 | `/api/platform/overview` | 允许访问 | PASS |
| 平台账号 | 租户后台边界 | `/api/tenant/current` | 拒绝访问 | PASS |
| 租户 owner | 工作台访问 | `/api/tenant/crm/sales-workbench` | 允许访问 | PASS |
| 租户 owner | 平台后台禁止 | `/api/platform/overview` | 拒绝访问 | PASS |
| 租户 owner | 导出入口 | `/api/tenant/crm/leads/export` | 允许访问 | PASS |
| 租户 admin | 成员和报表数据 | `/api/tenant/members`、`/api/tenant/crm/boss-dashboard/summary` | 允许访问 | PASS |
| 租户 admin | 平台后台禁止 | `/api/platform/overview` | 拒绝访问 | PASS |
| 租户 member | 工作台访问 | `/api/tenant/crm/sales-workbench` | 允许访问 | PASS |
| 租户 member | 导出入口 | `/api/tenant/crm/leads/export` | 拒绝访问 | PASS |
| 租户 member | 分配管理入口 | `/api/tenant/crm/leads/owner-loads` | 拒绝访问 | PASS |
| 租户 member | 平台后台禁止 | `/api/platform/overview` | 拒绝访问 | PASS |
| 多租户参数伪造 | 伪造 `tenantId` 查询客户 | `/api/tenant/crm/customers?tenantId=999999` | 服务端仍以登录态租户为准 | PASS |
| 停用用户 | 登录拦截 | `/api/auth/login` | 拒绝登录 | PASS |
| 停用企业 | 企业下用户登录拦截 | `/api/auth/login` | 拒绝登录 | PASS |

## 夹具说明

- 停用用户和停用企业使用本轮新建的脱敏测试夹具，不使用既有演示账号。
- 平台 API 当前不能直接停用注册生成的租户用户和真实租户夹具，本轮对新建夹具做了定向状态更新后，再通过登录接口复核拦截结果。
- 本轮没有清库、删表、截断表、删除数据或重置仓库。

## 风险和放行判断

- 多角色权限、平台/租户后台边界、普通成员受限入口、停用用户和停用企业拦截全部 PASS。
- P0/P1 风险：0。
- 权限边界维度结论：M1 可进入首批小团队试用放行确认。
