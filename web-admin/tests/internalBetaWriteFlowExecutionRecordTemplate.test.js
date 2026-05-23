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

test('M1 写入链路执行记录模板覆盖完整执行步骤', () => {
  const source = readDoc('docs/internal-beta-write-flow-execution-record-template.md')

  assert(source.includes('线索新增'))
  assert(source.includes('线索转客户'))
  assert(source.includes('客户联系人'))
  assert(source.includes('跟进任务'))
  assert(source.includes('商机创建'))
  assert(source.includes('商机阶段推进'))
  assert(source.includes('执行角色'))
})

test('M1 写入链路执行记录模板覆盖复验和风险字段', () => {
  const source = readDoc('docs/internal-beta-write-flow-execution-record-template.md')

  assert(source.includes('脱敏编号'))
  assert(source.includes('通过标准'))
  assert(source.includes('失败登记'))
  assert(source.includes('复验结论'))
  assert(source.includes('风险处置入口'))
  assert(source.includes('阻断首批试用'))
  assert(source.includes('M1-WRITE-YYYYMMDD'))
})

test('M1 写入链路执行记录模板不包含敏感凭证或业务明细', () => {
  const source = readDoc('docs/internal-beta-write-flow-execution-record-template.md')

  assert(source.includes('不得记录真实账号密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(source.includes('不得记录业务明细'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
