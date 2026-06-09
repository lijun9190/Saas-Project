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

function readProjectFile(relativePath) {
  return fs.readFileSync(path.join(__dirname, '..', relativePath), 'utf8')
}

test('团队报表成员排行支持按成员钻取业务明细', () => {
  const source = readProjectFile('src/views/TenantTeamReports.vue')

  assert(source.includes('openOwnerDetail'))
  assert(source.includes('ownerUserId'))
  assert(source.includes('/tenant/crm/customers'))
  assert(source.includes('/tenant/crm/leads'))
  assert(source.includes('/tenant/crm/opportunities'))
  assert(source.includes('/tenant/crm/sales-workbench'))
})

test('团队报表展示输赢单关闭复盘口径', () => {
  const source = readProjectFile('src/views/TenantTeamReports.vue')

  assert(source.includes('closeTypeStats'))
  assert(source.includes('关闭类型'))
  assert(source.includes('closeReason'))
  assert(source.includes('closeReview'))
  assert(source.includes('closeNextStep'))
  assert(source.includes('无效关闭'))
})
