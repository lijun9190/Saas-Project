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

test('M1 写入链路受控执行记录覆盖完整链路和执行边界', () => {
  const source = readDoc('docs/internal-beta-write-flow-controlled-execution-2026-05-24.md')

  assert(source.includes('WRITE-RUN-M1-20260524-001'))
  assert(source.includes('线索新增'))
  assert(source.includes('线索转客户'))
  assert(source.includes('客户联系人'))
  assert(source.includes('跟进任务'))
  assert(source.includes('商机创建'))
  assert(source.includes('商机阶段推进'))
  assert(source.includes('优先通过页面或后端接口执行'))
  assert(source.includes('不直接写库绕过业务逻辑'))
})

test('M1 写入链路受控执行记录明确未执行原因和下一步', () => {
  const source = readDoc('docs/internal-beta-write-flow-controlled-execution-2026-05-24.md')

  assert(source.includes('未执行'))
  assert(source.includes('未主动启动前后端服务'))
  assert(source.includes('用户手动启动服务后再执行'))
  assert(source.includes('脱敏编号'))
  assert(source.includes('执行角色'))
  assert(source.includes('通过标准'))
  assert(source.includes('失败登记'))
  assert(source.includes('复验结论'))
})

test('M1 写入链路受控执行记录不包含敏感凭证或业务明细', () => {
  const source = readDoc('docs/internal-beta-write-flow-controlled-execution-2026-05-24.md')

  assert(source.includes('不得记录真实账号密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(source.includes('不得记录业务明细'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
