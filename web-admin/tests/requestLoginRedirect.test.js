const assert = require('assert')
const fs = require('fs')
const path = require('path')

function test(name, fn) {
  try {
    fn()
    console.log(`PASS ${name}`)
  } catch (error) {
    console.error(`FAIL ${name}`)
    throw error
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

test('未配置接口地址时默认请求本地后端端口', () => {
  const axiosStub = createAxiosStub()
  loadRequestApi({
    axios: axiosStub.axios,
    message: { error() {} },
    router: {
      currentRoute: { path: '/login', query: {} },
      replace() {}
    }
  })

  assert.strictEqual(axiosStub.handlers.createConfig.baseURL, 'http://localhost:8088')
})

test('登录页收到 401 时不重复跳转登录页', () => {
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

  axiosStub.handlers.responseError({
    response: {
      status: 401,
      config: { url: '/api/auth/login' },
      data: { message: '账号或密码错误' }
    }
  }).catch(() => {})

  assert.deepStrictEqual(replaceCalls, [])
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

test('非登录页收到 401 时不再向页面 catch 传播错误', async () => {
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
  let settled = false
  result.then(() => {
    settled = true
  }).catch(() => {
    settled = true
  })
  await new Promise(resolve => setTimeout(resolve, 0))

  assert.deepStrictEqual(replaceCalls, ['/login'])
  assert.deepStrictEqual(messageCalls, [])
  assert.strictEqual(settled, false)
})
