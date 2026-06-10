# R7.2 前端 XSS 与依赖入口审计记录

## 审计范围

- 扫描 `web-admin/src`、`web-admin/public` 和 `web-admin/vue.config.js`。
- 禁止新增不可信 `v-html`、`innerHTML`、`outerHTML`、`insertAdjacentHTML`、`document.write`、动态脚本、`eval`、`new Function` 和未审查远程资源。
- 当前未发现页面使用 `v-html`、动态脚本或远程 CDN 资源。

## 受控例外

- `URL.createObjectURL` 仅允许出现在导出和附件下载路径，包括 `csvDownload.js`、客户附件下载、报表导出和交叉分析 CSV 下载。
- Vue 开发服务器 CSP 中保留 `localhost`、`127.0.0.1` 和本地 WebSocket 来源，仅用于本地热更新和 API 调试。
- 受控例外不展示后端文件路径、不拼接 HTML，不作为安全边界。

## 依赖边界

- 当前生产依赖为 Vue 2.7.16、Element UI 2.15.14、axios、vue-router、vuex 和 core-js。
- Vue 2 与 Element UI 已进入存量维护阶段，短期通过 XSS 扫描、CSP 和依赖审计降低风险，中长期迁移见既有依赖升级路线。
- 生产依赖审计入口固定为 `npm audit --omit=dev --registry=https://registry.npmjs.org`，仅使用官方审计接口读取公告，不改变安装源和 lockfile；完整升级评估再运行 `npm audit` 和 `npm outdated`。
- 本轮审计识别 Vue 2.7.16 `parseHTML` ReDoS 低危公告，影响链路传导到 Element UI 与 Vuex；`npm audit fix --force` 会升级到 Vue 3 并产生破坏性迁移，因此不在 R7.2 直接执行，后续纳入 Vue 3/Vite 专项迁移。

## 自动化入口

- `npm run security:xss`：扫描前端源码中的 XSS 高风险模式和未审查远程资源。
- `npm run audit:prod`：只审计生产依赖，不读取凭据，不发布或部署；当安装镜像源不支持审计接口时，审计命令单独指定官方 registry。
- `npm run test`：产品行为测试会纳入 R7.2 审计入口检查。

## 验收口径

- 前端不得新增不可信 HTML 渲染、动态脚本注入或远程第三方脚本样式。
- 受控下载例外必须保持在脚本白名单中，新增例外需要说明业务原因。
- Vue 2 低危 ReDoS 风险已记录为生态迁移项，禁止用 `npm audit fix --force` 在本步骤隐式改造主框架。
- 审计过程不读取凭据、密钥、Token、证书或生产配置。
- 审计入口不执行 npm publish、镜像推送、生产部署或其他发布动作。
