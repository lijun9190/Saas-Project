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

test('M1 真实测试库写入链路验收方案覆盖 CRM 主写入流程', () => {
  const source = readDoc('docs/internal-beta-write-flow-acceptance-plan.md')

  assert(source.includes('线索新增'))
  assert(source.includes('线索转客户'))
  assert(source.includes('客户联系人'))
  assert(source.includes('跟进任务'))
  assert(source.includes('商机创建'))
  assert(source.includes('商机阶段推进'))
  assert(source.includes('执行顺序'))
})

test('M1 真实测试库写入链路验收方案明确测试边界和风险处置', () => {
  const source = readDoc('docs/internal-beta-write-flow-acceptance-plan.md')

  assert(source.includes('测试租户'))
  assert(source.includes('脱敏'))
  assert(source.includes('通过标准'))
  assert(source.includes('失败登记'))
  assert(source.includes('风险处置闭环'))
  assert(source.includes('M1-WRITE-YYYYMMDD'))
  assert(source.includes('不得执行清库'))
  assert(source.includes('不得执行删表'))
  assert(source.includes('不得执行截断表'))
  assert(source.includes('不得大批量删除'))
})

test('M1 真实测试库写入链路验收方案不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/internal-beta-write-flow-acceptance-plan.md')

  assert(source.includes('不得记录真实账号密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
