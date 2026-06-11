const assert = require('assert')
const fs = require('fs')
const path = require('path')

// 加载前端异常分类工具，移除 ESM 导出语法以便 Node 行为测试直接执行。
function loadExpectedErrors() {
  const source = fs.readFileSync(path.resolve(__dirname, '../src/utils/expectedErrors.js'), 'utf8')
    .replace(/export function /g, 'function ')
  const factory = new Function(`${source}
return { isExpectedNavigationFailure, handleNavigationPromise, isExpectedDialogCancellation, reportSafeFrontendError }`)
  return factory()
}

async function run() {
  const errors = loadExpectedErrors()
  assert.strictEqual(errors.isExpectedNavigationFailure({ name: 'NavigationDuplicated' }), true)
  assert.strictEqual(errors.isExpectedNavigationFailure({ _isRouter: true, type: 8 }), true)
  assert.strictEqual(errors.isExpectedNavigationFailure(new Error('network failed')), false)
  assert.strictEqual(errors.isExpectedDialogCancellation('cancel'), true)
  assert.strictEqual(errors.isExpectedDialogCancellation('close'), true)
  assert.strictEqual(errors.isExpectedDialogCancellation(new Error('failed')), false)

  const warnings = []
  const originalWarn = console.warn
  console.warn = message => warnings.push(message)
  try {
    await errors.handleNavigationPromise(
      Promise.reject({ name: 'NavigationDuplicated' }),
      '测试跳转失败'
    )
    await errors.handleNavigationPromise(
      Promise.reject(new TypeError('sensitive response body')),
      '测试跳转失败'
    )
  } finally {
    console.warn = originalWarn
  }

  assert.deepStrictEqual(warnings, ['测试跳转失败: TypeError'])
  assert(!warnings[0].includes('sensitive response body'))
  console.log('PASS 前端只静默忽略预期异常并为未知异常保留安全诊断')
}

run().catch(error => {
  process.exitCode = 1
  throw error
})
