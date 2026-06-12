# 当前 Review 整改执行单

## 状态

- 来源：2026-06-13 Codex 与 Claude 最终复核共识、`modify-procedure.md`。
- 已完成范围：M1 平台细粒度 RBAC、M2 停用租户外部入口、M3 生产安全门禁、M4 租户隔离扩面、M5 并发与限流、M6 低优先级维护、M7 匿名入口租户作用域修复、M8 真实模式演示回落清理、M9 默认测试门禁补强。
- 当前阶段：M10 移动草稿安全收敛。
- 当前判定：`No-Go`，销售工作台仍存在独立草稿实现，敏感业务文本存储边界尚未完成统一评估。
- 下一步待领取：连续执行 M10.1 至 M10.6，完成并验证后统一提交一次代码。
- 独立边界：产品迭代继续由 `procedure.md` 和 `plan.md` 管理；真实数据库、恢复、迁移和并发演练在 M13 统一执行。

## 本轮范围

- 删除销售工作台固定草稿实现，统一使用单一草稿存储服务。
- 禁止缺少真实租户或用户身份时写入共享默认桶。
- 完成 TTL、记录数量、总容量和损坏数据的统一清理语义。
- 覆盖退出、会话失效、账号切换和租户切换清理，且不误删其他身份草稿。
- 评估跟进、拜访和客户备注的敏感等级，高敏感内容迁移到受认证服务端草稿。
- 补充存储工具、Vuex、请求失效和销售工作台恢复行为测试。

## 建议文件

- `web-admin/src/views/SalesWorkbench.vue`
- `web-admin/src/utils/mobileDraftStorage.js`
- `web-admin/src/store/index.js`
- `web-admin/src/api/request.js`
- `web-admin/tests/mobileDrafts.test.js`
- `web-admin/tests/localStorageSafety.test.js`
- `web-admin/tests/requestLoginRedirect.test.js`

## 验证命令

- `cd web-admin && npm run test`
- `cd web-admin && npm run lint`
- `cd web-admin && npm run build`
- `node web-admin/tests/mobileDrafts.test.js`
- `git diff --check`

## 安全门禁

- 不允许使用固定共享草稿键保存不同租户或账号内容。
- 不允许把密码、Token、密钥、证书、连接信息或本机路径写入草稿。
- 服务端草稿接口必须使用 Cookie 会话和后端租户权限校验，前端身份字段不作为授权依据。
- 不读取或输出真实凭据，不修改 `application.yml` 默认激活的 `dev` profile。
- 提交前检查 `git status`，提交信息必须使用中文。
