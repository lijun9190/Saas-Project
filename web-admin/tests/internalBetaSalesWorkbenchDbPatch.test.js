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

function readSql(relativePath) {
  return fs.readFileSync(path.join(__dirname, '..', '..', relativePath), 'utf8')
}

test('销售工作台测试库结构修复脚本覆盖近期 CRM 工作台依赖字段', () => {
  const source = readSql('backend/saas-admin-api/src/main/resources/db/m1_sales_workbench_schema_patch.sql')

  assert(source.includes('crm_opportunity'))
  assert(source.includes('next_follow_at'))
  assert(source.includes('loss_reason'))
  assert(source.includes('updated_at'))
  assert(source.includes('crm_tenant_setting'))
  assert(source.includes('due_soon_task_hours'))
  assert(source.includes('opportunity_close_reminder_days'))
  assert(source.includes('customer_priority_score_weight'))
  assert(source.includes('customer_unfollowed_score_weight'))
  assert(source.includes('customer_opportunity_score_weight'))
  assert(source.includes('crm_customer'))
  assert(source.includes('priority'))
  assert(source.includes('crm_opportunity_stage_history'))
  assert(source.includes('crm_customer_score_history'))
})

test('销售工作台测试库结构修复脚本不得包含破坏性操作或敏感连接信息', () => {
  const source = readSql('backend/saas-admin-api/src/main/resources/db/m1_sales_workbench_schema_patch.sql')

  assert(!/\bdrop\s+(database|table)\b/i.test(source))
  assert(!/\btruncate\s+table\b/i.test(source))
  assert(!/\bdelete\s+from\b/i.test(source))
  assert(!/\bupdate\s+\w+/i.test(source))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
