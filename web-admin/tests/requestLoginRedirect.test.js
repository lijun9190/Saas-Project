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

function loadRequestApi({ axios, message, router, cookie = '', clearDrafts }) {
  const sourcePath = path.resolve(__dirname, '../src/api/request.js')
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/import axios from 'axios'\r?\n/, '')
    .replace(/import \{ Message \} from 'element-ui'\r?\n/, '')
    .replace(/import router from '..\/router'\r?\n/, '')
    .replace(/import \{ handleNavigationPromise \} from '..\/utils\/expectedErrors'\r?\n/, '')
    .replace(/import \{ clearMobileFormDraftsForStoredIdentity \} from '..\/utils\/mobileDraftStorage'\r?\n/, '')
    .replace(/export default request\r?\n?/, 'return request')

  const window = {
    localStorage: {
      removeItem() {},
      getItem() {
        return null
      }
    },
    document: { cookie: '' }
  }
  const document = { cookie }
  const handleNavigationPromise = navigation => {
    if (navigation && typeof navigation.catch === 'function') {
      navigation.catch(error => {
        if (error && error.name !== 'NavigationDuplicated' && !(error._isRouter && [4, 8, 16].includes(error.type))) {
          console.warn(`登录页跳转失败: ${error.name || 'UnknownError'}`)
        }
      })
    }
  }
  const factory = new Function('axios', 'Message', 'router', 'window', 'document',
    'handleNavigationPromise', 'clearMobileFormDraftsForStoredIdentity', source)
  return factory(axios, message, router, window, document, handleNavigationPromise,
    clearDrafts || (() => {
      window.localStorage.removeItem('saas-mobile-form-drafts')
    }))
}

function createAxiosStub() {
  const handlers = { request: null, responseError: null, createConfig: null, calls: [], nextResults: [] }
  const request = config => {
    handlers.calls.push(config)
    const next = handlers.nextResults.length > 0 ? handlers.nextResults.shift() : Promise.resolve({ data: {} })
    return Promise.resolve(next)
  }
  request.interceptors = {
    request: {
      use(resolve) {
        handlers.request = resolve
      }
    },
    response: {
      use(resolve, reject) {
        handlers.responseError = reject
      }
    }
  }
  return {
    handlers,
    axios: {
      create(config) {
        handlers.createConfig = config
        return request
      }
    }
  }
}

// 等待请求拦截器返回值 settle，超时结果用于识别永久 pending 的 Promise。
async function waitForSettlement(promise) {
  let capturedError = null
  let finallyRan = false
  const state = await Promise.race([
    promise
      .then(() => 'resolved')
      .catch(error => {
        capturedError = error
        return 'rejected'
      })
      .finally(() => {
        finallyRan = true
      }),
    new Promise(resolve => setTimeout(() => resolve('pending'), 10))
  ])
  return { state, error: capturedError, finallyRan }
}

test('未配置接口地址时默认使用同源相对接口路径', () => {
  const originalApiBase = process.env.VUE_APP_API_BASE
  delete process.env.VUE_APP_API_BASE
  const axiosStub = createAxiosStub()
  try {
    loadRequestApi({
      axios: axiosStub.axios,
      message: { error() {} },
      router: {
        currentRoute: { path: '/login', query: {} },
        replace() {}
      }
    })
  } finally {
    if (originalApiBase === undefined) {
      delete process.env.VUE_APP_API_BASE
    } else {
      process.env.VUE_APP_API_BASE = originalApiBase
    }
  }

  assert.strictEqual(axiosStub.handlers.createConfig.baseURL, '')
  assert.strictEqual(axiosStub.handlers.createConfig.withCredentials, true)
  assert.notStrictEqual(axiosStub.handlers.createConfig.baseURL, 'http://localhost:8088')
})

test('显式配置接口地址时使用构建配置', () => {
  const originalApiBase = process.env.VUE_APP_API_BASE
  process.env.VUE_APP_API_BASE = 'https://api.example.test'
  const axiosStub = createAxiosStub()
  try {
    loadRequestApi({
      axios: axiosStub.axios,
      message: { error() {} },
      router: {
        currentRoute: { path: '/login', query: {} },
        replace() {}
      }
    })
  } finally {
    if (originalApiBase === undefined) {
      delete process.env.VUE_APP_API_BASE
    } else {
      process.env.VUE_APP_API_BASE = originalApiBase
    }
  }

  assert.strictEqual(axiosStub.handlers.createConfig.baseURL, 'https://api.example.test')
  assert.strictEqual(axiosStub.handlers.createConfig.withCredentials, true)
})

test('非安全方法自动附加 CSRF 请求头', () => {
  const axiosStub = createAxiosStub()
  const originalDocument = global.document
  global.document = { cookie: 'SAAS_CSRF_TOKEN=csrf-token' }
  try {
    loadRequestApi({
      axios: axiosStub.axios,
      message: { error() {} },
      router: {
        currentRoute: { path: '/tenant/dashboard', query: {} },
        replace() {}
      },
      cookie: 'SAAS_CSRF_TOKEN=csrf-token'
    })
    const config = axiosStub.handlers.request({ method: 'post', headers: {} })
    assert.strictEqual(config.headers['X-CSRF-Token'], 'csrf-token')
  } finally {
    global.document = originalDocument
  }
})

test('登录页收到登录接口 401 时向页面传播账号密码错误', async () => {
  const replaceCalls = []
  const axiosStub = createAxiosStub()
  loadRequestApi({
    axios: axiosStub.axios,
    message: { error() {} },
    router: {
      currentRoute: { path: '/login', query: {} },
      replace(target) {
        replaceCalls.push(target)
      }
    }
  })

  const result = axiosStub.handlers.responseError({
    response: {
      status: 401,
      config: { url: '/api/auth/login' },
      data: { message: '账号或密码错误' }
    }
  })
  const settled = await waitForSettlement(result)

  assert.deepStrictEqual(replaceCalls, [])
  assert.strictEqual(settled.state, 'rejected')
  assert.strictEqual(settled.finallyRan, true)
  assert.strictEqual(settled.error.response.data.message, '账号或密码错误')
  assert.strictEqual(settled.error.isAuthExpired, undefined)
})

test('非登录页收到 401 且刷新失败时跳转登录页', async () => {
  const replaceCalls = []
  const axiosStub = createAxiosStub()
  axiosStub.handlers.nextResults.push(Promise.reject(new Error('refresh failed')))
  loadRequestApi({
    axios: axiosStub.axios,
    message: { error() {} },
    router: {
      currentRoute: { path: '/tenant/dashboard', query: {} },
      replace(target) {
        replaceCalls.push(target)
      }
    }
  })

  const result = axiosStub.handlers.responseError({
    response: {
      status: 401,
      config: { url: '/api/tenant/current' },
      data: { message: '未登录' }
    }
  })
  await result.catch(() => {})

  assert.strictEqual(axiosStub.handlers.calls[0].url, '/api/auth/refresh')
  assert.deepStrictEqual(replaceCalls, ['/login'])
})

test('非登录页收到 401 且刷新失败时吞掉登录跳转取消错误', async () => {
  const replaceCalls = []
  const catchCalls = []
  const axiosStub = createAxiosStub()
  axiosStub.handlers.nextResults.push(Promise.reject(new Error('refresh failed')))
  loadRequestApi({
    axios: axiosStub.axios,
    message: { error() {} },
    router: {
      currentRoute: { path: '/tenant/crm/sales-workbench', query: {} },
      replace(target) {
        replaceCalls.push(target)
        return {
          catch(handler) {
            catchCalls.push(handler)
          }
        }
      }
    }
  })

  const result = axiosStub.handlers.responseError({
    response: {
      status: 401,
      config: { url: '/api/tenant/crm/sales-workbench' },
      data: { message: '未登录' }
    }
  })
  await result.catch(() => {})

  assert.deepStrictEqual(replaceCalls, ['/login'])
  assert.strictEqual(catchCalls.length, 1)
})

test('非登录页收到 401 且刷新失败时 reject 认证过期错误并执行 finally', async () => {
  const replaceCalls = []
  const messageCalls = []
  const axiosStub = createAxiosStub()
  let draftClearCount = 0
  axiosStub.handlers.nextResults.push(Promise.reject(new Error('refresh failed')))
  loadRequestApi({
    axios: axiosStub.axios,
    message: { error(message) { messageCalls.push(message) } },
    clearDrafts() {
      draftClearCount += 1
    },
    router: {
      currentRoute: { path: '/tenant/dashboard', query: {} },
      replace(target) {
        replaceCalls.push(target)
      }
    }
  })

  const result = axiosStub.handlers.responseError({
    response: {
      status: 401,
      config: { url: '/api/tenant/dashboard' },
      data: { message: '登录已过期' }
    }
  })
  const settled = await waitForSettlement(result)

  assert.deepStrictEqual(replaceCalls, ['/login'])
  assert.deepStrictEqual(messageCalls, [])
  assert.strictEqual(settled.state, 'rejected')
  assert.strictEqual(settled.finallyRan, true)
  assert.strictEqual(settled.error.isAuthExpired, true)
  assert.strictEqual(draftClearCount, 1)
})

test('租户停用响应清理当前身份草稿并跳转带原因登录页', async () => {
  const replaceCalls = []
  const axiosStub = createAxiosStub()
  let draftClearCount = 0
  loadRequestApi({
    axios: axiosStub.axios,
    message: { error() {} },
    clearDrafts() {
      draftClearCount += 1
    },
    router: {
      currentRoute: { path: '/tenant/dashboard', query: {} },
      replace(target) {
        replaceCalls.push(target)
      }
    }
  })

  const result = axiosStub.handlers.responseError({
    response: {
      status: 400,
      config: { url: '/api/tenant/dashboard' },
      data: { message: '企业已停用，请联系平台运营' }
    }
  })
  await result.catch(() => {})

  assert.strictEqual(draftClearCount, 1)
  assert.deepStrictEqual(replaceCalls, [{
    path: '/login',
    query: { reason: 'tenant-inactive' }
  }])
})

test('非登录页收到 401 时刷新 Cookie 会话并重试原请求', async () => {
  const replaceCalls = []
  const axiosStub = createAxiosStub()
  axiosStub.handlers.nextResults.push(Promise.resolve({ data: { ok: true } }))
  axiosStub.handlers.nextResults.push(Promise.resolve({ data: { retried: true } }))
  loadRequestApi({
    axios: axiosStub.axios,
    message: { error() {} },
    router: {
      currentRoute: { path: '/tenant/dashboard', query: {} },
      replace(target) {
        replaceCalls.push(target)
      }
    }
  })

  const result = await axiosStub.handlers.responseError({
    response: {
      status: 401,
      config: { url: '/api/tenant/dashboard', method: 'get' },
      data: { message: '登录已过期' }
    }
  })

  assert.deepStrictEqual(replaceCalls, [])
  assert.deepStrictEqual(axiosStub.handlers.calls.map(call => call.url), ['/api/auth/refresh', '/api/tenant/dashboard'])
  assert.strictEqual(axiosStub.handlers.calls[1]._cookieSessionRetried, true)
  assert.deepStrictEqual(result.data, { retried: true })
})

runTests().catch(error => {
  process.exitCode = 1
  throw error
})
