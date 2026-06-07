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

test('平台安全运维页面路由和菜单已注册', () => {
  const routerSource = readProjectFile('src/router/index.js')
  const appSource = readProjectFile('src/App.vue')

  assert(routerSource.includes('PlatformSecurityOps'))
  assert(routerSource.includes("path: '/platform/security-ops'"))
  assert(routerSource.includes("meta: { requiresAuth: true, space: 'platform' }"))
  assert(appSource.includes("path: '/platform/security-ops', label: '安全运维'"))
})

test('平台安全运维 API 提供只读汇总方法', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformSecurityOpsSummary()'))
  assert(source.includes("request.get('/api/platform/ops/summary')"))
})

test('平台安全运维页面展示健康、异常事件、容量和安全运营摘要', () => {
  const source = readProjectFile('src/views/PlatformSecurityOps.vue')

  assert(source.includes("name: 'PlatformSecurityOps'"))
  assert(source.includes('安全运维'))
  assert(source.includes('fetchPlatformSecurityOpsSummary'))
  assert(source.includes('loadSummary'))
  assert(source.includes('summary.health'))
  assert(source.includes('summary.events'))
  assert(source.includes('summary.capacity'))
  assert(source.includes('summary.security'))
  assert(source.includes('系统健康'))
  assert(source.includes('活动异常事件'))
  assert(source.includes('容量限额'))
  assert(source.includes('安全运营'))
  assert(source.includes('任务失败'))
})

test('平台安全运维页面只展示聚合字段和受控建议动作', () => {
  const source = readProjectFile('src/views/PlatformSecurityOps.vue')

  assert(source.includes('eventCount'))
  assert(source.includes('occurrenceCount'))
  assert(source.includes('latestAt'))
  assert(source.includes('riskLevel'))
  assert(source.includes('severity'))
  assert(source.includes('capacityLevel'))
  assert(source.includes('suggestedAction'))
  assert(source.includes('attachmentStorageBytes'))
  assert(source.includes('attachmentUsagePercent'))
})

test('平台安全运维页面提供刷新和模块筛选，不提供外部告警动作', () => {
  const source = readProjectFile('src/views/PlatformSecurityOps.vue')

  assert(source.includes('refreshSummary'))
  assert(source.includes('moduleFilter'))
  assert(source.includes('visibleSecurityRows'))
  assert(source.includes('placeholder="安全模块"'))
  assert(source.includes('刷新'))
  assert(!source.includes('发送告警'))
  assert(!source.includes('外部通知'))
  assert(!source.includes('webhook'))
})

test('平台安全运维页面不展示租户业务明细、附件路径、凭据或异常堆栈', () => {
  const source = readProjectFile('src/views/PlatformSecurityOps.vue')

  assert(!source.includes('tenantName'))
  assert(!source.includes('customerName'))
  assert(!source.includes('contactPhone'))
  assert(!source.includes('contactEmail'))
  assert(!source.includes('contractNo'))
  assert(!source.includes('filePath'))
  assert(!source.includes('storageKey'))
  assert(!source.includes('summaryFingerprint'))
  assert(!source.includes('stackTrace'))
  assert(!source.includes('exceptionDetail'))
  assert(!source.includes('password'))
  assert(!source.includes('token'))
  assert(!source.includes('secret'))
})
