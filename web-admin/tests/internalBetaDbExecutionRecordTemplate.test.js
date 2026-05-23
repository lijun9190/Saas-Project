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

test('M1 真实测试库执行记录模板覆盖脚本执行和页面复验字段', () => {
  const source = readDoc('docs/internal-beta-db-execution-record-template.md')

  assert(source.includes('执行脚本'))
  assert(source.includes('执行人'))
  assert(source.includes('执行时间'))
  assert(source.includes('测试租户'))
  assert(source.includes('执行环境'))
  assert(source.includes('执行结果'))
  assert(source.includes('复验页面'))
  assert(source.includes('回归命令'))
  assert(source.includes('销售工作台'))
  assert(source.includes('报表中心'))
  assert(source.includes('商机管理'))
  assert(source.includes('重点客户'))
})

test('M1 真实测试库执行记录模板覆盖失败处理和危险操作边界', () => {
  const source = readDoc('docs/internal-beta-db-execution-record-template.md')

  assert(source.includes('失败处理记录'))
  assert(source.includes('失败原因'))
  assert(source.includes('处置负责人'))
  assert(source.includes('复验结论'))
  assert(source.includes('不得执行清库'))
  assert(source.includes('不得执行删表'))
  assert(source.includes('不得执行截断表'))
  assert(source.includes('不得连接生产库'))
})

test('M1 真实测试库执行记录模板不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/internal-beta-db-execution-record-template.md')

  assert(source.includes('不得记录数据库密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(source.includes('脱敏'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
