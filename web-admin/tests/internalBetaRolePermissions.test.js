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

test('M1 多角色权限核对清单覆盖核心角色和权限边界', () => {
  const source = readDoc('docs/internal-beta-role-permission-checklist.md')

  assert(source.includes('平台账号'))
  assert(source.includes('租户 owner'))
  assert(source.includes('租户 admin'))
  assert(source.includes('租户 member'))
  assert(source.includes('停用用户'))
  assert(source.includes('停用企业'))
  assert(source.includes('/api/platform/**'))
  assert(source.includes('/api/tenant/**'))
  assert(source.includes('当前登录态'))
  assert(source.includes('套餐入口'))
  assert(source.includes('失败处理记录'))
})

test('M1 多角色权限核对清单不包含敏感凭证或连接串', () => {
  const source = readDoc('docs/internal-beta-role-permission-checklist.md')

  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
