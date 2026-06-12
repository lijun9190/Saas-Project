const assert = require('node:assert')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')

const root = path.resolve(__dirname, '..')

test('P3 回收站页面展示真实恢复、影响范围和冲突说明', () => {
  const source = fs.readFileSync(path.join(root, 'src/views/TenantSettings.vue'), 'utf8')
  assert(source.includes('业务回收站'))
  assert(source.includes('impactScope'))
  assert(source.includes('恢复失败，请检查对象冲突和关联依赖'))
  assert(source.includes('restoreTenantRecycleBinRecord'))
})

test('P3 回收站 API 提供列表与恢复入口', () => {
  const source = fs.readFileSync(path.join(root, 'src/api/tenant.js'), 'utf8')
  assert(source.includes("request.get('/api/tenant/crm/recycle-bin')"))
  assert(source.includes("request.patch(`/api/tenant/crm/recycle-bin/${recordId}/restore`"))
})

test('P3 统一任务结构覆盖认领、心跳、重试和过期字段', () => {
  const schema = fs.readFileSync(path.resolve(root, '../backend/saas-admin-api/src/main/resources/db/p3_background_task_schema_patch.sql'), 'utf8')
  ;['claim_node', 'heartbeat_at', 'retry_count', 'max_retries', 'failure_summary', 'expires_at'].forEach(field => {
    assert(schema.includes(field))
  })
})
