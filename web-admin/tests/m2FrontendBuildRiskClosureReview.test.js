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

test('M2 前端构建风险关闭复核记录覆盖风险编号和构建证据', () => {
  const source = readDoc('docs/m2-frontend-build-risk-closure-review.md')

  assert(source.includes('M2 前端构建风险关闭复核记录'))
  assert(source.includes('M2-RISK-002'))
  assert(source.includes('docs/m2-frontend-build-execution-record.md'))
  assert(source.includes('npm run build'))
  assert(source.includes('关闭结论'))
  assert(source.includes('已关闭'))
})

test('M2 前端构建风险关闭复核记录覆盖 warning 后续处理', () => {
  const source = readDoc('docs/m2-frontend-build-risk-closure-review.md')

  assert(source.includes('webpack 性能 warning'))
  assert(source.includes('包体积优化观察项'))
  assert(source.includes('不阻断 M2-RISK-002 关闭'))
  assert(source.includes('后续若修改前端核心页面、路由、依赖或构建配置，重新执行'))
})

test('M2 前端构建风险关闭复核记录不替代其他待验证门禁', () => {
  const source = readDoc('docs/m2-frontend-build-risk-closure-review.md')

  assert(source.includes('不替代真实库门禁'))
  assert(source.includes('不替代备份恢复演练'))
  assert(source.includes('不替代浏览器页面复验'))
  assert(source.includes('下一步优先项'))
})

test('M2 前端构建风险关闭复核记录不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/m2-frontend-build-risk-closure-review.md')

  assert(source.includes('不得记录真实账号'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/password\s*=/i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
  assert(!/(prod|production|生产库)[-_a-z0-9]*\.(mysql|db|rds|internal|corp)/i.test(source))
})
