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

test('M1 写入链路服务启动后执行提示清单覆盖执行前检查', () => {
  const source = readDoc('docs/internal-beta-write-flow-run-prompt-checklist.md')

  assert(source.includes('PROMPT-M1-20260524-001'))
  assert(source.includes('登录角色'))
  assert(source.includes('页面/API入口'))
  assert(source.includes('测试数据前缀'))
  assert(source.includes('记录材料'))
  assert(source.includes('M1-WRITE-YYYYMMDD'))
})

test('M1 写入链路服务启动后执行提示清单明确失败停止和风险登记', () => {
  const source = readDoc('docs/internal-beta-write-flow-run-prompt-checklist.md')

  assert(source.includes('失败即停止'))
  assert(source.includes('不得扩大写入范围'))
  assert(source.includes('风险放行记录'))
  assert(source.includes('页面或后端接口优先'))
  assert(source.includes('不得直接写库绕过业务逻辑'))
  assert(source.includes('材料归档'))
})

test('M1 写入链路服务启动后执行提示清单不包含敏感凭证或业务明细', () => {
  const source = readDoc('docs/internal-beta-write-flow-run-prompt-checklist.md')

  assert(source.includes('不得记录真实账号密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(source.includes('不得记录业务明细'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
