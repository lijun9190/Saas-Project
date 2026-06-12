# 默认质量门禁说明

## 默认门禁

默认 CI 不读取开发机数据库、真实凭据或人工预置状态，执行以下命令：

```bash
mvn -f pom.xml test
cd web-admin && npm ci
cd web-admin && npm run test
cd web-admin && npm run lint
cd web-admin && npm run security:xss
cd web-admin && npm run build
```

后端 `AnonymousEntryTenantInterceptorIntegrationTest` 使用每个测试独立创建的 H2 内存库，并加载项目真实 `MybatisPlusInterceptor`。该测试覆盖公开表单 bootstrap、Open API Key scope 迁移、限流、调用日志，以及真实模式成员、线索和订单空结果，不依赖 Mock Mapper 绕过 SQL 拦截链。

前端产品测试默认执行移动草稿行为测试和 CRM 线索组件挂载测试。草稿测试覆盖身份隔离、退出或账号切换清理、TTL、数量与容量上限、损坏数据恢复；组件测试使用真实路由守卫源码恢复 Cookie 会话，再挂载 `TenantLeads` 并执行初始化请求和草稿恢复交互。

## 可选真实 MySQL

`RealMysqlTenantInterceptorIsolationIntegrationTest` 仅用于专项真实 MySQL 隔离演练，不属于默认门禁。执行前必须由用户明确确认，并提供一次性隔离数据库；不得连接开发共享库、生产库或包含真实业务数据的实例。

该专项测试所需连接参数只能通过受控测试环境注入，不得写入仓库、日志、文档或提交记录。数据库创建、清空、恢复、迁移和并发演练统一留到 M13，未确认前不得执行。
