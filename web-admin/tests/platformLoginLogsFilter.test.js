const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.join(__dirname, '..', relativePath), 'utf8')
}

function test(name, fn) {
  try {
    fn()
    console.log(`PASS ${name}`)
  } catch (error) {
    console.error(`FAIL ${name}`)
    throw error
  }
}

test('平台登录日志 API 透传筛选参数', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformLoginLogs(params = {})'))
  assert(source.includes("request.get('/api/platform/login-logs', { params })"))
  assert(source.includes('export function exportPlatformLoginLogs(params = {})'))
  assert(source.includes("request.get('/api/platform/login-logs/export', { params })"))
})

test('平台登录日志页面提供安全关键字筛选控件并参与查询导出', () => {
  const source = readProjectFile('src/views/PlatformLoginLogs.vue')

  assert(source.includes('keyword'))
  assert(source.includes('placeholder="IP / 脱敏账号 / 设备指纹"'))
  assert(source.includes('@keyup.enter.native="loadLogs"'))
  assert(source.includes('fetchPlatformLoginLogs(this.buildLoginLogParams())'))
  assert(source.includes('exportPlatformLoginLogs(this.buildLoginLogParams())'))
  assert(source.includes('buildLoginLogParams'))
  assert(source.includes('keyword: this.filters.keyword || undefined'))
})

test('平台登录日志重置会清理安全关键字且页面不出现敏感字段', () => {
  const source = readProjectFile('src/views/PlatformLoginLogs.vue')

  assert(source.includes("keyword: ''"))
  assert(source.includes('this.filters = createDefaultFilters()'))
  assert(!source.includes('passwordHash'))
  assert(!source.includes('passwordDigest'))
  assert(!source.includes('token'))
  assert(!source.includes('secret'))
})
