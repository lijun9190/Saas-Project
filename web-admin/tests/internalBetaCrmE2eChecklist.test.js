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

test('M1 CRM 端到端试用验收清单覆盖主流程和商业边界', () => {
  const source = readDoc('docs/internal-beta-crm-e2e-checklist.md')

  assert(source.includes('线索进入'))
  assert(source.includes('线索分配'))
  assert(source.includes('转客户'))
  assert(source.includes('客户协作'))
  assert(source.includes('联系人'))
  assert(source.includes('跟进任务'))
  assert(source.includes('商机'))
  assert(source.includes('销售报表'))
  assert(source.includes('套餐权益'))
  assert(source.includes('服务端强制拦截'))
  assert(source.includes('当前登录态'))
  assert(source.includes('租户边界'))
  assert(source.includes('失败处理记录'))
})

test('M1 CRM 端到端试用验收清单不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/internal-beta-crm-e2e-checklist.md')

  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
