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

test('M1 写入链路前置数据核对记录覆盖只读核对范围', () => {
  const source = readDoc('docs/internal-beta-write-flow-precheck-2026-05-24.md')

  assert(source.includes('PRECHECK-M1-20260524-001'))
  assert(source.includes('只读 SQL'))
  assert(source.includes('不执行写入'))
  assert(source.includes('不读取业务明细'))
  assert(source.includes('测试租户候选口径'))
  assert(source.includes('角色覆盖'))
  assert(source.includes('核心 CRM 表'))
  assert(source.includes('后续写入验收'))
})

test('M1 写入链路前置数据核对记录包含聚合结果和放行结论', () => {
  const source = readDoc('docs/internal-beta-write-flow-precheck-2026-05-24.md')

  assert(source.includes('租户数量'))
  assert(source.includes('成员数量'))
  assert(source.includes('用户数量'))
  assert(source.includes('角色数量'))
  assert(source.includes('crm_lead'))
  assert(source.includes('crm_customer'))
  assert(source.includes('crm_contact'))
  assert(source.includes('crm_follow_task'))
  assert(source.includes('crm_opportunity'))
  assert(source.includes('前置结论'))
})

test('M1 写入链路前置数据核对记录不包含敏感凭证或业务明细', () => {
  const source = readDoc('docs/internal-beta-write-flow-precheck-2026-05-24.md')

  assert(source.includes('未记录数据库密码'))
  assert(source.includes('未记录连接串'))
  assert(source.includes('未记录 Token'))
  assert(source.includes('未读取业务明细'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
