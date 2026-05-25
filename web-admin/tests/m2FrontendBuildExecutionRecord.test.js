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

test('M2 前端构建执行记录覆盖执行命令、结论和环境边界', () => {
  const source = readDoc('docs/m2-frontend-build-execution-record.md')

  assert(source.includes('M2 前端构建执行记录'))
  assert(source.includes('npm run build'))
  assert(source.includes('执行环境'))
  assert(source.includes('执行结论'))
  assert(source.includes('失败阶段'))
  assert(source.includes('复跑计划'))
  assert(source.includes('风险回填'))
})

test('M2 前端构建执行记录明确未执行或失败不能写成通过', () => {
  const source = readDoc('docs/m2-frontend-build-execution-record.md')

  assert(source.includes('未执行原因'))
  assert(source.includes('失败处理'))
  assert(source.includes('不得把未执行或失败写成通过'))
  assert(source.includes('M2-RISK-002'))
  assert(/执行结论\s*\|\s*(通过|失败|未执行)/.test(source))
})

test('M2 前端构建执行记录包含验证输出摘要且不包含敏感信息', () => {
  const source = readDoc('docs/m2-frontend-build-execution-record.md')

  assert(source.includes('验证输出摘要'))
  assert(source.includes('不得记录真实账号'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/password\s*=/i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
  assert(!/(prod|production|生产库)[-_a-z0-9]*\.(mysql|db|rds|internal|corp)/i.test(source))
})
