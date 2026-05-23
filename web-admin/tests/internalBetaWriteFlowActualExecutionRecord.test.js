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

test('M1 真实写入链路执行记录覆盖六个执行步骤和只读复核', () => {
  const source = readDoc('docs/internal-beta-write-flow-actual-execution-2026-05-24.md')

  assert(source.includes('WRITE-ACTUAL-M1-20260524-001'))
  assert(source.includes('线索新增'))
  assert(source.includes('线索转客户'))
  assert(source.includes('客户联系人'))
  assert(source.includes('跟进任务'))
  assert(source.includes('商机创建'))
  assert(source.includes('商机阶段推进'))
  assert(source.includes('只读复核'))
})

test('M1 真实写入链路执行记录明确执行结果和放行结论', () => {
  const source = readDoc('docs/internal-beta-write-flow-actual-execution-2026-05-24.md')

  assert(source.includes('全部 PASS'))
  assert(source.includes('proposal'))
  assert(source.includes('converted'))
  assert(source.includes('P0/P1 风险：0'))
  assert(source.includes('M1 可进入首批小团队试用放行'))
})

test('M1 真实写入链路执行记录不包含敏感凭证或业务明细', () => {
  const source = readDoc('docs/internal-beta-write-flow-actual-execution-2026-05-24.md')

  assert(source.includes('不得记录真实账号密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(source.includes('脱敏测试数据'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
