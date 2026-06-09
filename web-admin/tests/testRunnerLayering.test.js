const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.resolve(__dirname, '..', relativePath), 'utf8')
}

function test(name, fn) {
  try {
    fn()
    console.log(`PASS ${name}`)
  } catch (error) {
    console.error(`FAIL ${name}`)
    throw error
  }
}

test('前端测试脚本拆分产品行为和文档合规入口', () => {
  const packageJson = JSON.parse(readProjectFile('package.json'))
  const scripts = packageJson.scripts

  assert.strictEqual(scripts.test, 'node scripts/run-tests.js --category product')
  assert.strictEqual(scripts['test:docs'], 'node scripts/run-tests.js --category docs')
  assert.strictEqual(scripts['test:all'], 'node scripts/run-tests.js --category all')
})

test('前端测试运行器按分类筛选文档合规测试', () => {
  const source = readProjectFile('scripts/run-tests.js')

  assert(source.includes('category'))
  assert(source.includes('product'))
  assert(source.includes('docs'))
  assert(source.includes('all'))
  assert(source.includes('isDocumentComplianceTest'))
  assert(source.includes('readDoc\\s*\\('))
  assert(source.includes('docs\\/'))
})
