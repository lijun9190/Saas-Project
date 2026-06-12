# 租户控制器渐进拆分映射

## 当前边界

`TenantConsoleController` 继续承载尚未迁移的线索、商机、合同、导入、工作台、客户成功、拜访、开发者设置和计费入口。已迁移端点不再在该控制器注册路由，旧公开方法仅为历史单元测试兼容。

| 领域 | 路由控制器 | 依赖策略 | 安全边界 |
| --- | --- | --- | --- |
| 客户核心 | `TenantCustomerController` | 构造强制注入 | `TenantRequestGuard` + 领域服务数据范围 |
| 审批与附件 | `TenantApprovalAttachmentController` | 构造强制注入 | 统一守卫 + 审批/附件对象校验 |
| 业务配置 | `TenantBusinessConfigController` | 构造强制注入 | 统一守卫 + 配置权限码 |
| 分配配置 | `TenantAssignmentConfigController` | 构造强制注入 | 统一守卫 + 分配管理权限 |
| 销售内容 | `TenantSalesContentController` | 构造强制注入 | 统一守卫 + 配置权限 |
| 成员与组织 | `TenantMemberController` | 全部构造强制注入 | 统一守卫 + 成员、组织和交接服务范围校验 |
| 报表分析 | `TenantReportController` | 全部构造强制注入 | 统一守卫 + 报表服务数据范围与金额脱敏 |

## 路由兼容

- 拆分控制器保持原 `/api/tenant/**` 路径、HTTP 方法和 `ApiResponse` 结构。
- 成员、部门、所有者操作和客户交接路由已迁出旧控制器。
- 报表筛选、查询、钻取、视图、指标、交叉分析、快照、趋势、集团汇总和导出路由已全部迁出旧控制器。
- 客户、审批、附件、配置、分配和销售内容路由沿用既有拆分结果，并统一复用同一个租户请求守卫。
- 未迁移域继续保留在旧控制器，后续只能按领域小批迁移，不允许一次性重写。

## 装配门禁

- `TenantRequestGuard` 强制依赖租户状态和 RBAC 服务。
- 已拆分控制器禁止使用 `@Autowired(required = false)`。
- 成员域和报表域全部生产依赖通过构造器注入，缺失时应用启动失败，不在首次请求时返回组件不可用。
- 结构测试阻止成员、报表路由回流旧控制器或拆分控制器重新复制安全守卫。
