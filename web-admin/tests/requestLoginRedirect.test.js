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

function loadRequestApi({ axios, message, router }) {
  const sourcePath = path.resolve(__dirname, '../src/api/request.js')
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/import axios from 'axios'\r?\n/, '')
    .replace(/import \{ Message \} from 'element-ui'\r?\n/, '')
    .replace(/import router from '..\/router'\r?\n/, '')
    .replace(/export default request\r?\n?/, 'return request')

  const window = {
    localStorage: {
      removeItem() {},
      getItem() {
        return null
      }
    }
  }
  const factory = new Function('axios', 'Message', 'router', 'window', source)
  return factory(axios, message, router, window)
}

function createAxiosStub() {
  const handlers = { request: null, responseError: null, createConfig: null }
  const request = {
    interceptors: {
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

test('非登录页收到 401 时跳转登录页', () => {
  const replaceCalls = []
  const axiosStub = createAxiosStub()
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

  axiosStub.handlers.responseError({
    response: {
      status: 401,
      config: { url: '/api/tenant/current' },
      data: { message: '未登录' }
    }
  }).catch(() => {})

  assert.deepStrictEqual(replaceCalls, ['/login'])
})

test('非登录页收到 401 时吞掉登录跳转取消错误', () => {
  const replaceCalls = []
  const catchCalls = []
  const axiosStub = createAxiosStub()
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

  axiosStub.handlers.responseError({
    response: {
      status: 401,
      config: { url: '/api/tenant/crm/sales-workbench' },
      data: { message: '未登录' }
    }
  }).catch(() => {})

  assert.deepStrictEqual(replaceCalls, ['/login'])
  assert.strictEqual(catchCalls.length, 1)
})

test('非登录页收到 401 时 reject 认证过期错误并执行 finally', async () => {
  const replaceCalls = []
  const messageCalls = []
  const axiosStub = createAxiosStub()
  loadRequestApi({
    axios: axiosStub.axios,
    message: { error(message) { messageCalls.push(message) } },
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
})

runTests().catch(error => {
  process.exitCode = 1
  throw error
})
