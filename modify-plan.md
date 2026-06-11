# 当前 Review 整改执行单

## 状态

- 来源：`review/review.md`、`modify-procedure.md`。
- 当前阶段：Review 整改完成。
- 完成范围：M1 平台细粒度 RBAC、M2 停用租户外部入口、M3 生产安全门禁、M4 租户隔离扩面、M5 并发与限流、M6 低优先级维护。
- 下一步待领取：无。
- 执行规则：新增 review 问题需先更新 `review/review.md` 和 `modify-procedure.md`，再在本文件登记下一轮任务。
- 独立边界：产品迭代继续由 `procedure.md` 和 `plan.md` 管理，不在本文件重复记录。

## 完成判断

- M1-M6 已全部完成并在 `modify-procedure.md` 保留一行高信号摘要。
- 不修改 `application.yml` 默认激活的 `dev` 配置。
- CommonJS/ESM 统一已记录为前端构建体系迁移项，不作为本轮整改阻塞条件。
- 最终以完整后端测试、前端产品测试、前端生产构建和 `git diff --check` 结果作为放行依据。
