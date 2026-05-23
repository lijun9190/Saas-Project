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

test('M1 真实测试库只读执行记录覆盖数据库元信息和核心表结果', () => {
  const source = readDoc('docs/internal-beta-db-readonly-execution-2026-05-24.md')

  assert(source.includes('DB-M1-20260524-001'))
  assert(source.includes('saas_project'))
  assert(source.includes('MySQL 8.0.12'))
  assert(source.includes('只读'))
  assert(source.includes('information_schema'))
  assert(source.includes('核心表总数'))
  assert(source.includes('30'))
  assert(source.includes('全部存在'))
})

test('M1 真实测试库只读执行记录覆盖 CRM、权限、套餐和审计表', () => {
  const source = readDoc('docs/internal-beta-db-readonly-execution-2026-05-24.md')

  assert(source.includes('tenant'))
  assert(source.includes('tenant_member'))
  assert(source.includes('sys_user'))
  assert(source.includes('crm_lead'))
  assert(source.includes('crm_customer'))
  assert(source.includes('crm_contact'))
  assert(source.includes('crm_follow_task'))
  assert(source.includes('crm_opportunity'))
  assert(source.includes('billing_order'))
  assert(source.includes('billing_subscription'))
  assert(source.includes('audit_log'))
  assert(source.includes('auth_login_log'))
})

test('M1 真实测试库只读执行记录不包含敏感凭证或连接串', () => {
  const source = readDoc('docs/internal-beta-db-readonly-execution-2026-05-24.md')

  assert(source.includes('未记录数据库密码'))
  assert(source.includes('未记录连接串'))
  assert(source.includes('未读取业务数据内容'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
