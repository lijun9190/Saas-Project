const assert = require('assert')
const fs = require('fs')
const path = require('path')
const vm = require('vm')
const babel = require('@babel/core')
const compiler = require('vue-template-compiler')
const Vue = require('vue')

// 创建组件测试使用的内存 localStorage。
function createLocalStorage() {
  const data = {}
  return {
    getItem(key) {
      return Object.prototype.hasOwnProperty.call(data, key) ? data[key] : null
    },
    setItem(key, value) {
      data[key] = String(value)
    },
    removeItem(key) {
      delete data[key]
    }
  }
}

// 通过真实 SFC 编译和 Babel 模块转换加载线索组件脚本，外部 API 仅替换为可观察桩。
function loadLeadComponent(apiCalls, draftStorage) {
  const filePath = path.resolve(__dirname, '../src/views/TenantLeads.vue')
  const descriptor = compiler.parseComponent(fs.readFileSync(filePath, 'utf8'))
  const transformed = babel.transformSync(descriptor.script.content, {
    plugins: ['@babel/plugin-transform-modules-commonjs']
  }).code
  const emptyResponse = () => {
    apiCalls.push('request')
    return Promise.resolve({ data: { data: {} } })
  }
  const tenantApi = new Proxy({}, { get: () => emptyResponse })
  const requireStub = request => {
    if (request === '../api/tenant') return tenantApi
    if (request === '../utils/mobileDraftStorage') return draftStorage
    if (request === '../utils/buttonPermissions') return { default: { canUseButton: () => true } }
    if (request === '../utils/csvDownload') return { downloadCsvFile() {} }
    if (request === '../utils/mobileDraftRetry') return { buildMobileDraftRetryState: () => ({ visible: false }) }
    if (request === '../utils/planLimitMessages') return { buildPlanLimitMessageFromError: () => '' }
    return { default: { name: 'StubComponent', render: h => h('div') } }
  }
  const module = { exports: {} }
  vm.runInNewContext(`(function(require, module, exports) { ${transformed} })`, {
    console,
    Promise,
    setTimeout,
    clearTimeout
  })(requireStub, module, module.exports)
  return module.exports.default
}

// 执行真实路由守卫源码，通过 Cookie 会话接口恢复用户并写入共享 store。
async function restoreCookieSession(localStorage) {
  const sourcePath = path.resolve(__dirname, '../src/router/index.js')
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/import Vue from 'vue'\r?\n/, '')
    .replace(/import Router from 'vue-router'\r?\n/, '')
    .replace(/import \{[^}]+} from '..\/utils\/localStorage'\r?\n/, '')
    .replace(/import \{ fetchCurrentUser } from '..\/api\/auth'\r?\n/, '')
    .replace(/import store from '..\/store'\r?\n/, '')
    .replace(/export default router\r?\n?/, 'return router')
  const Router = function Router() {}
  Router.prototype.beforeEach = function beforeEach(handler) {
    this.beforeEachHandler = handler
  }
  const store = {
    state: { user: null },
    commit(type, user) {
      assert.strictEqual(type, 'setUser')
      this.state.user = user
      localStorage.setItem('saas_user', JSON.stringify(user))
    }
  }
  const router = new Function(
    'Vue',
    'Router',
    'window',
    'safeParseLocalStorage',
    'isValidStoredUser',
    'fetchCurrentUser',
    'store',
    source
  )(
    { use() {} },
    Router,
    { localStorage },
    (key, fallback) => {
      const raw = localStorage.getItem(key)
      return raw ? JSON.parse(raw) : fallback
    },
    value => value && typeof value.userType === 'string',
    () => Promise.resolve({
      data: { data: { userType: 'tenant', tenantId: 88, userId: 10 } }
    }),
    store
  )
  const nextCalls = []
  await router.beforeEachHandler(
    { path: '/tenant/crm/leads', meta: { requiresAuth: true, space: 'tenant' } },
    {},
    target => nextCalls.push(target)
  )
  assert.deepStrictEqual(nextCalls, [undefined])
  return store
}

// 先恢复 Cookie 会话，再挂载真实 Vue 组件并验证 created 请求链和草稿恢复交互。
async function run() {
  const localStorage = createLocalStorage()
  global.window = { localStorage }
  global.document = undefined
  const sessionStore = await restoreCookieSession(localStorage)
  const draftModuleSource = fs.readFileSync(
    path.resolve(__dirname, '../src/utils/mobileDraftStorage.js'),
    'utf8'
  ).replace(/export const /g, 'const ').replace(/export function /g, 'function ')
  const draftStorage = new Function(
    'window',
    'TextEncoder',
    `${draftModuleSource}\nreturn { saveMobileFormDraft, restoreMobileFormDraft, discardMobileFormDraft };`
  )(global.window, global.TextEncoder)
  draftStorage.saveMobileFormDraft({
    tenantId: 88,
    userId: 10,
    objectType: 'lead',
    objectId: 'new',
    sourcePage: '/tenant/crm/leads'
  }, { name: 'Cookie 会话恢复后的草稿', source: '官网表单' })

  const apiCalls = []
  const component = loadLeadComponent(apiCalls, draftStorage)
  component.render = h => h('div')
  const Constructor = Vue.extend(component)
  const messages = []
  const instance = new Constructor()
  instance.$store = {
    state: {
      user: sessionStore.state.user,
      tenant: {},
      tenantPermissions: [],
      tenantButtonPermissions: null,
      tenantCommercialEntitlements: null
    }
  }
  instance.$route = { path: '/tenant/crm/leads' }
  instance.$message = {
    info(message) {
      messages.push(message)
    },
    success() {},
    warning() {},
    error() {}
  }
  instance.$mount()
  await instance.$nextTick()
  await Promise.resolve()

  assert(apiCalls.length >= 5)
  instance.openCreateDialog()
  assert.strictEqual(instance.leadDialog.form.name, 'Cookie 会话恢复后的草稿')
  assert(messages.includes('已恢复本机线索草稿'))
  console.log('PASS 线索组件挂载执行路由身份、初始化请求和草稿恢复链路')
}

run().catch(error => {
  console.error('FAIL 线索组件挂载执行路由身份、初始化请求和草稿恢复链路')
  process.exitCode = 1
  throw error
})
