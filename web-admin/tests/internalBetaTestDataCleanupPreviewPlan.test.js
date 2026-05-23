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

test('M1 测试数据清理只读预览预案覆盖清理范围', () => {
  const source = readDoc('docs/internal-beta-test-data-cleanup-preview-plan.md')

  assert(source.includes('CLEANUP-PREVIEW-M1-20260524-001'))
  assert(source.includes('线索'))
  assert(source.includes('客户'))
  assert(source.includes('联系人'))
  assert(source.includes('跟进任务'))
  assert(source.includes('商机'))
  assert(source.includes('M1-WRITE-YYYYMMDD'))
})

test('M1 测试数据清理只读预览预案明确危险操作边界', () => {
  const source = readDoc('docs/internal-beta-test-data-cleanup-preview-plan.md')

  assert(source.includes('只读预览 SQL'))
  assert(source.includes('影响行数'))
  assert(source.includes('人工确认'))
  assert(source.includes('不得执行 delete'))
  assert(source.includes('不得执行 truncate'))
  assert(source.includes('不得执行 drop'))
  assert(source.includes('不得大批量删除'))
  assert(source.includes('材料归档'))
})

test('M1 测试数据清理只读预览预案不包含敏感凭证或业务明细', () => {
  const source = readDoc('docs/internal-beta-test-data-cleanup-preview-plan.md')

  assert(source.includes('不得记录真实账号密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(source.includes('不得记录业务明细'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
