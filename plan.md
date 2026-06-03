# 当前任务执行单

## 状态

- 来源：`review-codex.md`
- 当前阶段：评审问题修复目标二。
- 当前领取步骤：`procedure.md` 目标二 2.1「会话版本字段与 Schema 基线」。
- 暂缓范围：Redis 缓存、真实支付、外部审批、外部 IM、邮件、电话、短信、日历、外部 HR 系统、外部组织架构同步、生产部署。

## 本轮目标

为用户账号增加可校验的会话版本或凭证更新时间字段，确定 JWT 中写入的 claim 名称和认证过滤器校验规则。

## 建议执行

1. 阅读 `backend/saas-admin-api/src/main/resources/db/schema.sql`、用户账号模型和 `DatabaseSchemaTest`。
2. 先补 Schema 测试，覆盖会话版本字段、默认值和兼容旧数据。
3. 更新用户账号模型和受控补丁脚本；如 MySQL 脚本变更，按项目规则同步本地 dev 库。
4. 明确 JWT claim 名称和后续过滤器校验规则，为 2.2 做最小衔接。
5. 完成后更新 `procedure.md` 中 2.1 为 `[x]`，并将 `plan.md` 更新为 2.2。
