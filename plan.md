# 当前任务执行单

## 状态

- 来源：`review.md`、`procedure.md`
- 当前阶段：Claude Review 整改闭环。
- 下一步待领取：6.1 SQL patch 幂等性清单。
- 当前目标：扫描数据库补丁脚本，区分已具备幂等保护和存在重复执行风险的脚本。
- 暂缓范围：直接修改数据库结构、执行高风险数据库操作、引入 Flyway/Liquibase。

## 后续待领取步骤

### 6.1 `[ ]` SQL patch 幂等性清单

范围：

- 对应 `review.md` 第 14 条。
- 扫描 `backend/saas-admin-api/src/main/resources/db/` 下补丁脚本。
- 区分已具备幂等保护的脚本和存在重复执行风险的脚本。
- 输出到项目文档或补丁注释时不得包含任何真实数据库连接信息。
- 明确哪些脚本本轮修复，哪些留到迁移工具规划。

验证：

- 高风险 `ALTER TABLE ADD COLUMN`、`ADD INDEX`、未带存在性检查的 `CREATE TABLE` 均有清单。
- 清单不包含真实数据库连接信息、凭据或生产数据。
