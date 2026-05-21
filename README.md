# 团队型 CRM SaaS MVP

本项目使用 `Spring Boot 2.7.x + MySQL 8.x + MyBatis-Plus + Vue2 + Element UI`，目标是实现面向中小企业团队的 SaaS 商业闭环底座。

## 模块

- `backend/saas-admin-api`：Spring Boot 后台 API，当前包含登录认证、JWT、租户后台接口、平台后台接口、MyBatis-Plus Mapper 骨架和领域服务测试。
- `web-admin`：Vue2 + Element UI 单工程双后台，包含租户后台和平台管理后台。

## 演示账号

```text
免费版租户账号：tenant-free@example.com / Demo@123456
基础版租户账号：tenant-basic@example.com / Demo@123456
专业版租户账号：tenant-pro@example.com / Demo@123456
平台后台账号：platform-admin@example.com / Demo@123456
```

租户账号登录后进入 `/tenant/dashboard`，平台账号登录后进入 `/platform/dashboard`。

## 后台空间

租户后台：

```text
/tenant/dashboard
/tenant/members
/tenant/crm/leads
/tenant/crm/customers
/tenant/billing
```

平台管理后台：

```text
/platform/dashboard
/platform/tenants
/platform/users
/platform/orders
/platform/plans
/platform/audit-logs
```

## 后端验证

```bash
mvn -f pom.xml test
```

## 前端启动

```bash
cd web-admin
npm install
npm run serve
```

## 数据库

MySQL 建表脚本位于：

```text
backend/saas-admin-api/src/main/resources/db/schema.sql
```

`application.yml` 通过环境变量读取数据库配置：

```text
SAAS_DATASOURCE_URL
SAAS_DATASOURCE_USERNAME
SAAS_DATASOURCE_PASSWORD
```

如果不设置环境变量，会默认连接本机 `saas_project` 数据库。生产或共享环境不要把真实数据库密码写入代码仓库。
