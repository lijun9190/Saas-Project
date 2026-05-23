# CRM 设置真实库联调收口设计

## 背景

近期迭代新增了租户 CRM 设置字段、提醒规则、客户评分权重和线索导入冲突摘要。单元测试能覆盖服务逻辑，但还需要一个显式启用的真实 MySQL 联调入口，验证 schema、字段映射和真实查询边界。

## 范围

- 新增 `RealMysqlCrmSettingsIntegrationTest`。
- 复用项目已有 `RealMysqlIntegrationSupport`，默认跳过，必须显式设置真实 MySQL 测试参数才运行。
- 初始化只创建缺失表，并对旧测试库做非破坏性 CRM 设置补列。
- 验证 CRM 设置新增字段可真实写入和读取。
- 验证客户评分权重可基于真实库设置和商机金额计算。
- 验证线索导入冲突查询只统计当前租户历史线索，不串入其他租户联系方式。

## 安全边界

- 不读取 `.env`、`.env.local`、`credentials` 或 `secrets`。
- 不输出数据库密码、连接串、Token 或真实客户数据。
- 不执行清库、删表、截断表或重置仓库。
- 不启动前后端服务。

## 验证

- `mvn -f backend\pom.xml -pl saas-admin-api -Dtest=RealMysqlCrmSettingsIntegrationTest test`
- 当前未提供显式测试库参数时，测试按安全策略跳过并保持构建通过。
