# 准商业内测检查清单

> 本清单用于内测前人工核对，不包含生产发布授权。涉及真实数据库、支付渠道、短信邮件和外部服务时，只能使用测试环境。

## 1. 环境边界

- 后端使用测试配置启动，禁止连接生产数据库。
- 前端连接测试后端地址，禁止混用线上接口。
- MySQL 测试库名称必须包含 `test` 或 `integration`，禁止直接使用默认业务库 `saas_project` 做破坏性联调。
- 不提交 `.env`、数据库密码、支付密钥、Token、证书和私钥。
- 前后端服务由人工启动，AI 默认不启动服务。

## 2. 账号与权限

- 平台账号可以访问 `/api/platform/**`。
- 普通租户账号不能访问 `/api/platform/**`。
- 平台账号不能绕过租户角色边界访问 `/api/tenant/**`。
- 停用用户无法登录。
- 停用企业无法登录或访问租户后台接口。
- 关键操作后可在审计日志中看到脱敏记录。

## 3. 多租户隔离

- 租户后台接口不使用前端传入的 `tenantId` 决定数据范围。
- 客户、联系人、订单、订阅、成员查询只返回当前租户数据。
- 导入、导出、批量操作使用服务端租户上下文。
- 平台跨租户查看租户、用户、订单、订阅时保留平台角色校验。
- 真实 MySQL 集成测试默认跳过，显式启用时必须连接测试库。

## 4. CRM 主流程

- 租户可新增、编辑、查询客户。
- 租户可维护联系人，并且联系人不能串到其他租户客户下。
- 线索和客户导入使用当前租户和当前负责人上下文。
- 客户导出受套餐权益和租户隔离限制。
- 空状态、错误提示和加载态可正常显示。

## 5. 订单与订阅

- 注册后创建默认免费订阅。
- 订单创建、模拟支付、支付回调幂等记录可查询。
- 当前订阅只允许同一租户存在一条有效来源。
- 订阅到期提醒、批量提醒和提醒历史可查看。
- 订阅过期降级服务具备幂等处理能力。
- 真实支付、退款、渠道验签仍属于未完成能力，内测时必须明确说明。

## 6. 运营后台

- 平台可查看租户、用户、套餐、订单、登录日志、审计日志和订阅到期工作台。
- 平台可处理异常订单和租户状态。
- 平台概览指标为空时不显示 `undefined` 或异常占位。
- 跨租户读取审计仍未完全统一，内测期间要限制平台账号范围。

## 7. 必跑验证

```powershell
mvn -f backend\pom.xml -pl saas-admin-api test
```

```powershell
mvn -f backend\pom.xml -pl saas-admin-api -Dtest=RealMysqlTenantIsolationIntegrationTest test
```

```powershell
cd web-admin
npm run build
```

真实 MySQL 集成测试显式启用示例：

```powershell
mvn -f backend\pom.xml -pl saas-admin-api -Dtest=RealMysqlTenantIsolationIntegrationTest -Dsaas.mysql.integration.enabled=true "-Dsaas.mysql.integration.url=jdbc:mysql://127.0.0.1:13306/saas_project_integration_test?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai" -Dsaas.mysql.integration.user=测试账号 -Dsaas.mysql.integration.password=*** test
```

## 8. 内测风险说明

- 当前系统可用于准商业内测，不等同于正式商用上线。
- 未完成真实第三方支付、退款、邮件验证码、JWT 强制失效、全局数据权限和统一跨租户审计。
- 内测数据应可清理、可回滚、可重建，禁止导入生产客户敏感数据。
- 内测账号数量、租户数量和套餐权益应保持可控，避免超出当前审计和运维能力。
