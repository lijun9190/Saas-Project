const assert = require('assert')
const fs = require('fs')
const path = require('path')

const tests = []

function test(name, fn) {
  tests.push({ name, fn })
}

async function runTests() {
  for (const item of tests) {
    try {
      await item.fn()
      console.log(`PASS ${item.name}`)
    } catch (error) {
      console.error(`FAIL ${item.name}`)
      throw error
    }
  }
}

// 读取本地缓存工具源码，测试以真实工具函数驱动 store 和 router 初始化。
function loadLocalStorageUtils() {
  const sourcePath = path.resolve(__dirname, '../src/utils/localStorage.js')
  if (!fs.existsSync(sourcePath)) {
    return {}
  }
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/export function /g, 'function ')
  const exportedNames = Array.from(source.matchAll(/function\s+([A-Za-z0-9_]+)\s*\(/g)).map(match => match[1])
  const factory = new Function(`${source}\nreturn { ${exportedNames.join(', ')} }`)
  return factory()
}

// 构造可观察的 localStorage，便于断言损坏缓存会被主动移除。
function createLocalStorage(initialValues) {
  const data = Object.assign({}, initialValues)
  const removedKeys = []
  return {
    removedKeys,
    getItem(key) {
      return Object.prototype.hasOwnProperty.call(data, key) ? data[key] : null
    },
    setItem(key, value) {
      data[key] = String(value)
    },
    removeItem(key) {
      removedKeys.push(key)
      delete data[key]
    }
  }
}

// 加载 Vuex store 配置，替换框架 import 后保留初始化逻辑本身。
function loadStore(localStorage) {
  global.window = { localStorage }
  const utils = loadLocalStorageUtils()
  const clearedIdentities = []
  const sourcePath = path.resolve(__dirname, '../src/store/index.js')
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/import Vue from 'vue'\r?\n/, '')
    .replace(/import Vuex from 'vuex'\r?\n/, '')
    .replace(/import \{[^}]+} from '..\/utils\/localStorage'\r?\n/, '')
    .replace(/import \{ clearMobileFormDraftsForIdentity } from '..\/utils\/mobileDraftStorage'\r?\n/, '')
    .replace(/export default new Vuex.Store\(/, 'return new Vuex.Store(')
  const Vue = { use() {} }
  const Vuex = {
    Store: function Store(config) {
      return config
    }
  }
  const factory = new Function(
    'Vue',
    'Vuex',
    'window',
    'safeParseLocalStorage',
    'isValidStoredUser',
    'isValidStringArray',
    'isValidButtonPermissions',
    'isValidCommercialEntitlements',
    'clearMobileFormDraftsForIdentity',
    source
  )
  const store = factory(
    Vue,
    Vuex,
    { localStorage },
    utils.safeParseLocalStorage,
    utils.isValidStoredUser,
    utils.isValidStringArray,
    utils.isValidButtonPermissions,
    utils.isValidCommercialEntitlements,
    identity => clearedIdentities.push(identity)
  )
  store.clearedIdentities = clearedIdentities
  return store
}

// 加载路由配置并暴露 beforeEach 守卫，便于直接验证缓存解析失败场景。
function loadRouter(localStorage, options = {}) {
  global.window = { localStorage }
  const utils = loadLocalStorageUtils()
  const sourcePath = path.resolve(__dirname, '../src/router/index.js')
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/import Vue from 'vue'\r?\n/, '')
    .replace(/import Router from 'vue-router'\r?\n/, '')
    .replace(/import \{[^}]+} from '..\/utils\/localStorage'\r?\n/, '')
    .replace(/import \{ fetchCurrentUser } from '..\/api\/auth'\r?\n/, '')
    .replace(/import store from '..\/store'\r?\n/, '')
    .replace(/export default router\r?\n?/, 'return router')
  const Vue = { use() {} }
  function Router(config) {
    this.routes = config.routes
  }
  Router.prototype.beforeEach = function beforeEach(handler) {
    this.beforeEachHandler = handler
  }
  const factory = new Function(
    'Vue',
    'Router',
    'window',
    'safeParseLocalStorage',
    'isValidStoredUser',
    'fetchCurrentUser',
    'store',
    source
  )
  return factory(
    Vue,
    Router,
    { localStorage },
    utils.safeParseLocalStorage,
    utils.isValidStoredUser,
    options.fetchCurrentUser || (() => Promise.reject(new Error('未配置身份恢复'))),
    options.store || { commit() {} }
  )
}

test('Vuex 初始化遇到损坏缓存时清理并回退默认值', () => {
  const localStorage = createLocalStorage({
    saas_user: '{broken',
    saas_tenant_permissions: '{"bad":true}',
    saas_tenant_button_permissions: '{"crm":"bad"}',
    saas_tenant_commercial_entitlements: '{"enabledFeatureCodes":"bad"}'
  })

  const store = loadStore(localStorage)

  assert.strictEqual(store.state.user, null)
  assert.deepStrictEqual(store.state.tenantPermissions, [])
  assert.strictEqual(store.state.tenantButtonPermissions, null)
  assert.strictEqual(store.state.tenantCommercialEntitlements, null)
  assert.deepStrictEqual(localStorage.removedKeys.sort(), [
    'saas_tenant_button_permissions',
    'saas_tenant_commercial_entitlements',
    'saas_tenant_permissions',
    'saas_user'
  ])
})

test('Vuex 初始化保留合法缓存摘要', () => {
  const localStorage = createLocalStorage({
    saas_user: '{"userType":"tenant","email":"tenant@example.com"}',
    saas_tenant_permissions: '["crm.customer.manage"]',
    saas_tenant_button_permissions: '{"crm":["crm.customer.export"]}',
    saas_tenant_commercial_entitlements: '{"enabledFeatureCodes":["report.export"]}'
  })

  const store = loadStore(localStorage)

  assert.strictEqual(store.state.user.email, 'tenant@example.com')
  assert.deepStrictEqual(store.state.tenantPermissions, ['crm.customer.manage'])
  assert.deepStrictEqual(store.state.tenantButtonPermissions, { crm: ['crm.customer.export'] })
  assert.deepStrictEqual(store.state.tenantCommercialEntitlements, { enabledFeatureCodes: ['report.export'] })
  assert.deepStrictEqual(localStorage.removedKeys, [])
})

test('Vuex 退出和账号切换只清理旧身份草稿', () => {
  const localStorage = createLocalStorage({
    saas_user: '{"userType":"tenant","tenantId":88,"userId":10}'
  })
  const store = loadStore(localStorage)

  store.mutations.setUser(store.state, { userType: 'tenant', tenantId: 99, userId: 20 })
  store.mutations.clearUser(store.state)

  assert.deepStrictEqual(store.clearedIdentities, [
    { tenantId: 88, userId: 10 },
    { tenantId: 99, userId: 20 }
  ])
})

test('路由守卫在受保护页面通过 Cookie 会话恢复缺失用户缓存', async () => {
  const localStorage = createLocalStorage({})
  const commits = []
  const router = loadRouter(localStorage, {
    fetchCurrentUser() {
      return Promise.resolve({ data: { data: { userType: 'platform', email: 'platform@example.com' } } })
    },
    store: {
      commit(type, payload) {
        commits.push({ type, payload })
        localStorage.setItem('saas_user', JSON.stringify(payload))
      }
    }
  })
  const nextCalls = []

  await router.beforeEachHandler({ path: '/platform/dashboard', meta: { requiresAuth: true, space: 'platform' } }, {}, target => nextCalls.push(target))

  assert.deepStrictEqual(nextCalls, [undefined])
  assert.strictEqual(commits[0].type, 'setUser')
  assert.strictEqual(JSON.parse(localStorage.getItem('saas_user')).email, 'platform@example.com')
})

test('路由守卫遇到损坏用户缓存时清理本地摘要并跳转登录', async () => {
  const localStorage = createLocalStorage({
    saas_user: '{broken'
  })
  const router = loadRouter(localStorage, {
    fetchCurrentUser() {
      return Promise.reject(new Error('认证失败'))
    }
  })
  const nextCalls = []

  await router.beforeEachHandler({ path: '/tenant/dashboard', meta: { requiresAuth: true, space: 'tenant' } }, {}, target => nextCalls.push(target))

  assert.deepStrictEqual(nextCalls, ['/login'])
  assert.deepStrictEqual(localStorage.removedKeys, ['saas_user'])
})

runTests().catch(error => {
  process.exitCode = 1
  throw error
})
