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

function readDoc(relativePath) {
  return fs.readFileSync(path.join(__dirname, '..', '..', relativePath), 'utf8')
}

test('M1 真实测试库页面复验记录覆盖核心 CRM 页面和路由', () => {
  const source = readDoc('docs/internal-beta-page-verification-2026-05-24.md')

  assert(source.includes('PAGE-M1-20260524-001'))
  assert(source.includes('销售工作台'))
  assert(source.includes('/tenant/crm/sales-workbench'))
  assert(source.includes('报表中心'))
  assert(source.includes('/tenant/crm/reports'))
  assert(source.includes('经营报表'))
  assert(source.includes('/tenant/crm/reports/revenue'))
  assert(source.includes('团队报表'))
  assert(source.includes('/tenant/crm/reports/team'))
  assert(source.includes('商机管理'))
  assert(source.includes('/tenant/crm/opportunities'))
  assert(source.includes('重点客户'))
  assert(source.includes('/tenant/crm/priority-customers'))
})

test('M1 真实测试库页面复验记录明确接口复验结果和浏览器边界', () => {
  const source = readDoc('docs/internal-beta-page-verification-2026-05-24.md')

  assert(source.includes('核心页面数据接口全部 PASS'))
  assert(source.includes('前端服务未运行'))
  assert(source.includes('浏览器页面复验未执行'))
  assert(source.includes('通过标准'))
  assert(source.includes('依赖表'))
  assert(source.includes('复验角色'))
  assert(source.includes('P0/P1 风险：0'))
})

test('M1 真实测试库页面复验记录不包含敏感凭证或连接串', () => {
  const source = readDoc('docs/internal-beta-page-verification-2026-05-24.md')

  assert(source.includes('脱敏'))
  assert(source.includes('不得记录真实账号密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
